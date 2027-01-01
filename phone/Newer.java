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

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Newer extends BroadcastReceiver {
    private static final String ANSWER = "io.github.onenoted.blud.INSTALLED", CHANNEL = "updates";
    private static final ExecutorService hands = Executors.newSingleThreadExecutor();
    private static final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private static Intent asks;
    private static long updates;
    private static native String news();
    private static native String stage(long packageHandle, String folder);
    private static native long create(long installed, String cached);
    private static native String settings(long updates, String json);
    private static native void check(long updates, boolean asked, boolean enabled, long at, long now);
    private static native boolean result(long updates, String json);
    private static native void accept(long updates, String hash, boolean allowed);
    private static native void resume(long updates, boolean allowed);
    private static native void progress(long updates, long percent);
    private static native void submitted(long updates);
    private static native void finish(long updates, int status);

    private static SharedPreferences kept(Context on) { return on.getSharedPreferences("newer", 0); }

    private static PackageInfo own(Context on) {
        try { return on.getPackageManager().getPackageInfo(on.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES); } catch (PackageManager.NameNotFoundException never) { throw new IllegalStateException(never); }
    }

    private static long state() {
        if (updates == 0) updates = create(own(Core.on).getLongVersionCode(), kept(Core.on).getString("said", ""));
        if (updates == 0) throw new IllegalStateException("updates unavailable");
        return updates;
    }

    static String status(org.json.JSONObject data) throws org.json.JSONException {
        data.put("updates", Measure.PUBLISHED).put("auto", kept(Core.on).getBoolean("looks", true));
        return Measure.PUBLISHED ? settings(state(), data.toString()) : data.toString();
    }

    private static void refresh() {
        Blud on = Shell.active;
        if (on != null) on.settings();
    }

    static void look(boolean asked) {
        if (!Measure.PUBLISHED) return;
        SharedPreferences had = kept(Core.on);
        check(state(), asked, had.getBoolean("looks", true), had.getLong("at", 0), System.currentTimeMillis());
        refresh();
    }

    static void looks(boolean yes) {
        kept(Core.on).edit().putBoolean("looks", yes).apply();
        if (yes) look(false);
    }

    private static void note(String text, String action) {
        Blud on = Shell.active;
        if (on == null) return;
        if (text == null) on.choices.dismiss(false);
        else if (action == null) on.note(text);
        else on.choices.note(text, action, () -> look(true));
    }

    private static void review(String title, long bytes, String notes, String label, String hash) {
        Blud on = Shell.active;
        if (on == null) return;
        on.choices.confirm(title + " · " + android.text.format.Formatter.formatShortFileSize(on, bytes), notes, label,
                () -> { accept(state(), hash, on.getPackageManager().canRequestPackageInstalls()); refresh(); }, null);
    }

    private static void lookup() {
        hands.execute(() -> {
            String text = news();
            main.post(() -> {
                if (result(state(), text)) kept(Core.on).edit().putString("said", text).putLong("at", System.currentTimeMillis()).apply();
                refresh();
            });
        });
    }

    private static HttpURLConnection open(String name, long offset) throws IOException {
        String at = Core.on.getString(R.string.newer) + name;
        HttpURLConnection c = (HttpURLConnection)new URL(at).openConnection();
        c.setConnectTimeout(20_000);
        c.setReadTimeout(20_000);
        c.setRequestProperty("User-Agent", "blud");
        c.setRequestProperty("Accept-Encoding", "identity");
        if (offset > 0) c.setRequestProperty("Range", "bytes=" + offset + "-");
        return c;
    }

    private static void postProgress(long percent) {
        main.post(() -> { progress(state(), percent); refresh(); });
    }

    private static void allow() {
        Blud on = Shell.active;
        on.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + on.getPackageName())));
    }

    private static void download(long packageHandle, long code) {
        hands.execute(() -> {
            try {
                String path = stage(packageHandle, new File(Core.on.getCacheDir(), "newer").getPath());
                if (path == null) throw new IOException();
                install(Core.on, new File(path), code);
            } catch (IOException | RuntimeException bad) {
                Shell.fault("Newer.download", bad);
                main.post(() -> {
                    finish(state(), bad instanceof SecurityException ? PackageInstaller.STATUS_FAILURE_INVALID : PackageInstaller.STATUS_FAILURE_BLOCKED);
                    refresh();
                });
            }
        });
    }

    static void back(Blud on) {
        if (asks != null) {
            on.startActivity(asks);
            asks = null;
        }
        resume(state(), on.getPackageManager().canRequestPackageInstalls());
        refresh();
    }

    private static void install(Context on, File from, long code) throws IOException {
        PackageInfo found = on.getPackageManager().getPackageArchiveInfo(from.getPath(), PackageManager.GET_SIGNING_CERTIFICATES);
        if (found == null || !on.getPackageName().equals(found.packageName) || found.getLongVersionCode() != code || code <= own(on).getLongVersionCode()) throw new SecurityException("not a newer blud");
        PackageInfo here = own(on);
        if (found.signingInfo == null || here.signingInfo == null ||
                !java.util.Arrays.equals(here.signingInfo.getApkContentsSigners(), found.signingInfo.getApkContentsSigners()))
            throw new SecurityException("another signing certificate");
        main.post(() -> { submitted(state()); refresh(); });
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
        Core.ready(on);
        int how = said.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (how == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent ask = said.getParcelableExtra(Intent.EXTRA_INTENT);
            if (ask != null) {
                ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (Core.seen) on.startActivity(ask); else asks = ask;
            }
        } else {
            finish(state(), how);
            refresh();
        }
    }

    private static void ready(Context on) {
        if (kept(on).getString("said", "").isEmpty()) return;
        NotificationManager by = on.getSystemService(NotificationManager.class);
        by.createNotificationChannel(new NotificationChannel(CHANNEL, "Updates", NotificationManager.IMPORTANCE_HIGH));
        Notification.Builder note = new Notification.Builder(on, CHANNEL);
        by.notify(4711, note.setSmallIcon(R.drawable.bell).setColor(0xffdc1f3a).setContentTitle("blud " + own(on).versionName + " is installed").setContentText("Tap to open it").setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(on, 4711, new Intent(on, Blud.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)).build());
    }
}
