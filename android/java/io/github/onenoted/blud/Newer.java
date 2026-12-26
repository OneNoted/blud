package io.github.onenoted.blud;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Looks for a newer blud beside the newest release, and hands it to Android's own installer. */
public final class Newer extends BroadcastReceiver {
    private static final String ANSWER = "io.github.onenoted.blud.INSTALLED", CHANNEL = "updates";
    private static final long REST = 4 * 3_600_000L;
    private static final ExecutorService hands = Executors.newSingleThreadExecutor();
    private static volatile boolean busy, waits;
    private static Intent asks;

    private static SharedPreferences kept(Context on) { return on.getSharedPreferences("newer", 0); }

    private static PackageInfo own(Context on) {
        try { return on.getPackageManager().getPackageInfo(on.getPackageName(), 0); } catch (PackageManager.NameNotFoundException never) { throw new IllegalStateException(never); }
    }

    private static long code(PackageInfo of) { return Build.VERSION.SDK_INT >= 28 ? of.getLongVersionCode() : of.versionCode; }

    private static void say(String... words) { Shell.send(Shell.NEWER, String.join("\n", words)); }

    static void look(Context on, boolean asked) {
        say("mine", String.valueOf(own(on).versionName));
        if (busy) return;
        SharedPreferences had = kept(on);
        String known = had.getString("said", "");
        if (!known.isEmpty()) tell(on, known, false);
        if (!asked && (!had.getBoolean("looks", true) || System.currentTimeMillis() < had.getLong("at", 0) + REST)) return;
        if (asked) say("looking");
        hands.execute(() -> {
            try {
                tell(on, news(on), asked);
            } catch (IOException | JSONException | RuntimeException bad) {
                Report.add("no news of a newer version: " + bad.getClass().getSimpleName());
                if (asked) say("missed");
            }
        });
    }

    private static String news(Context on) throws IOException, JSONException {
        String said = new String(read(on.getString(R.string.newer) + "latest.json"), StandardCharsets.UTF_8);
        new JSONObject(said).getInt("code");
        kept(on).edit().putString("said", said).putLong("at", System.currentTimeMillis()).apply();
        return said;
    }

    static void looks(Context on, boolean yes) {
        kept(on).edit().putBoolean("looks", yes).apply();
        if (yes) look(on, false);
    }

    private static void tell(Context on, String said, boolean asked) {
        try {
            JSONObject all = new JSONObject(said);
            if (all.getInt("code") <= code(own(on))) {
                if (asked) say("latest");
                return;
            }
            StringBuilder out = new StringBuilder("here\n" + all.getString("version") + "\n" + all.getJSONObject("android").getLong("size"));
            JSONArray notes = all.optJSONArray("notes");
            for (int i = 0; notes != null && i < Math.min(notes.length(), 12); i++) out.append('\n').append(notes.getString(i).replace('\n', ' '));
            say(out.toString());
        } catch (JSONException odd) { if (asked) say("missed"); }
    }

    private static HttpURLConnection open(String at) throws IOException {
        HttpURLConnection c = (HttpURLConnection)new URL(at).openConnection();
        c.setConnectTimeout(20_000);
        c.setReadTimeout(20_000);
        c.setRequestProperty("User-Agent", "blud");
        c.setRequestProperty("Accept-Encoding", "identity");
        return c;
    }

    private static byte[] read(String at) throws IOException {
        HttpURLConnection c = open(at);
        try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] some = new byte[8192];
            for (int n; (n = in.read(some)) >= 0; ) {
                out.write(some, 0, n);
                if (out.size() > 65_536) throw new IOException("too long");
            }
            return out.toByteArray();
        } finally { c.disconnect(); }
    }

    static void get(MainActivity on) {
        if (busy) return;
        if (Build.VERSION.SDK_INT >= 26 && !on.getPackageManager().canRequestPackageInstalls()) {
            waits = true;
            say("asks");
            on.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + on.getPackageName())));
            return;
        }
        waits = false;
        busy = true;
        say("got", "0");
        Context all = on.getApplicationContext();
        hands.execute(() -> {
            try {
                tell(all, news(all), false);
                say("got", "0");
                install(all, fetch(all));
            } catch (IOException | JSONException | RuntimeException | NoSuchAlgorithmException bad) {
                busy = false;
                Report.add("the update failed: " + bad.getClass().getSimpleName() + " " + String.valueOf(bad.getMessage()).replaceAll("https?://\\S+", "address"));
                say("failed", bad instanceof SecurityException ? "that file is not a blud signed with the same key, so it was thrown away" : "the download broke off. try again");
            }
        });
    }

    static void back(MainActivity on) {
        if (asks != null) {
            on.startActivity(asks);
            asks = null;
        }
        if (!waits) return;
        waits = false;
        if (Build.VERSION.SDK_INT < 26 || on.getPackageManager().canRequestPackageInstalls()) get(on);
        else tell(on, kept(on).getString("said", ""), false);
    }

    private static File fetch(Context on) throws IOException, JSONException, NoSuchAlgorithmException {
        JSONObject what = new JSONObject(kept(on).getString("said", "{}")).getJSONObject("android");
        String name = what.getString("file"), sum = what.getString("sha256");
        if (!name.matches("[A-Za-z0-9._-]+\\.apk") || !sum.matches("[0-9a-f]{64}")) throw new IOException("an odd name");
        File room = new File(on.getCacheDir(), "newer"), to = new File(room, sum + ".apk"), part = new File(room, sum + ".part");
        room.mkdirs();
        File[] old = room.listFiles();
        if (old != null) for (File one : old) if (!one.getName().startsWith(sum)) one.delete();
        if (!to.exists() || !sum.equals(sum(to))) {
            long had = part.length(), size = what.getLong("size"), told = 0;
            HttpURLConnection c = open(on.getString(R.string.newer) + name);
            if (had > 0 && had < size) c.setRequestProperty("Range", "bytes=" + had + "-");
            try {
                boolean goes = c.getResponseCode() == 206;
                if (!goes) had = 0;
                try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part, goes)) {
                    byte[] some = new byte[65_536];
                    for (int n; (n = in.read(some)) >= 0; ) {
                        out.write(some, 0, n);
                        if ((had += n) > size) throw new IOException("longer than it said");
                        long now = had * 100 / size;
                        if (now > told) say("got", String.valueOf(told = now));
                    }
                }
            } finally { c.disconnect(); }
            if (!sum.equals(sum(part))) {
                part.delete();
                throw new IOException("its sum is wrong");
            }
            if (!part.renameTo(to)) throw new IOException("no room");
        }
        PackageInfo found = on.getPackageManager().getPackageArchiveInfo(to.getPath(), 0);
        if (found == null || !on.getPackageName().equals(found.packageName) || code(found) <= code(own(on))) throw new SecurityException("not a newer blud");
        return to;
    }

    private static String sum(File of) throws IOException, NoSuchAlgorithmException {
        MessageDigest all = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(of)) {
            byte[] some = new byte[65_536];
            for (int n; (n = in.read(some)) >= 0; ) all.update(some, 0, n);
        }
        StringBuilder out = new StringBuilder();
        for (byte b : all.digest()) out.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        return out.toString();
    }

    private static void install(Context on, File from) throws IOException {
        say("installs");
        PackageInstaller by = on.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams how = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        how.setAppPackageName(on.getPackageName());
        how.setSize(from.length());
        if (Build.VERSION.SDK_INT >= 31) how.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = by.createSession(how);
        try (PackageInstaller.Session to = by.openSession(id)) {
            try (InputStream in = new FileInputStream(from); OutputStream out = to.openWrite("blud", 0, from.length())) {
                byte[] some = new byte[65_536];
                for (int n; (n = in.read(some)) >= 0; ) out.write(some, 0, n);
                to.fsync(out);
            }
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            IntentSender answer = PendingIntent.getBroadcast(on, id, new Intent(ANSWER).setClass(on, Newer.class), flags).getIntentSender();
            to.commit(answer);
        }
    }

    @Override public void onReceive(Context on, Intent said) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(said.getAction())) {
            ready(on);
            return;
        }
        if (!ANSWER.equals(said.getAction())) return;
        busy = false;
        int how = said.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (how == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent ask = said.getParcelableExtra(Intent.EXTRA_INTENT);
            if (ask != null) {
                ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (Core.seen) on.startActivity(ask); else asks = ask;
            }
            say("confirm");
        } else if (how != PackageInstaller.STATUS_SUCCESS) {
            Report.add("the installer said no, " + how);
            if (how == PackageInstaller.STATUS_FAILURE_ABORTED) tell(on, kept(on).getString("said", ""), false);
            else say("failed", how == PackageInstaller.STATUS_FAILURE_STORAGE ? "this phone has no room for it" : "android did not install it");
        }
    }

    private static void ready(Context on) {
        if (kept(on).getString("said", "").isEmpty()) return;
        NotificationManager by = on.getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) by.createNotificationChannel(new NotificationChannel(CHANNEL, "updates", NotificationManager.IMPORTANCE_HIGH));
        Notification.Builder note = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(on, CHANNEL) : new Notification.Builder(on);
        by.notify(4711, note.setSmallIcon(R.drawable.bell).setColor(0xffdc1f3a).setContentTitle("blud " + own(on).versionName + " is installed").setContentText("tap to open it").setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(on, 4711, new Intent(on, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)).build());
    }
}
