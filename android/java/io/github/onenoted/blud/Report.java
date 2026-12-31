package io.github.onenoted.blud;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.system.Os;
import android.system.OsConstants;
import android.util.DisplayMetrics;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class Report {
    private static final int MOST = 400;
    private static final ArrayDeque<String> ring = new ArrayDeque<>();
    private static final ExecutorService pen = Executors.newSingleThreadExecutor(job -> {
        Thread made = new Thread(job, "report");
        made.setDaemon(true);
        return made;
    });
    private static File file;
    private static SharedPreferences health;
    private static boolean fell;

    private Report() { }

    static void begin(Context on) {
        if (file != null) return;
        file = new File(on.getFilesDir(), "report.log");
        health = on.getSharedPreferences("health", 0);
        try {
            for (String line : new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).split("\n")) if (!line.isEmpty()) push(Lines.clean(line));
        } catch (IOException | RuntimeException none) { }
        Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, bad) -> {
            try {
                add("stopped by an exception");
                for (String line : Lines.fault(bad)) push(line);
                save();
            } catch (Throwable worse) { }
            if (before != null) before.uncaughtException(thread, bad);
        });
        add("start " + version(on) + ", android " + Build.VERSION.RELEASE);
        try { fell = look(on); } catch (RuntimeException none) { add("exit reasons could not be read"); }
    }

    private static void push(String line) {
        synchronized (ring) {
            ring.addLast(line);
            while (ring.size() > MOST) ring.removeFirst();
        }
    }

    private static void save() {
        if (file == null) return;
        String all;
        synchronized (ring) { all = String.join("\n", ring) + "\n"; }
        try (FileOutputStream out = new FileOutputStream(file)) { out.write(all.getBytes(StandardCharsets.UTF_8)); } catch (IOException full) { }
    }

    private static final Runnable keep = Report::save;
    private static final android.os.Handler later = new android.os.Handler(android.os.Looper.getMainLooper());

    static void add(String line) {
        line = Lines.clean(line);
        push(new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.ROOT).format(new Date()) + " " + line);
        android.util.Log.i("blud", line);
        later.removeCallbacks(write);
        later.postDelayed(write, 400);
    }

    private static final Runnable write = () -> pen.execute(keep);

    static void flush() { pen.execute(keep); }

    static void fault(String where, Throwable bad) {
        add("exception in " + where);
        for (String line : Lines.fault(bad)) push(line);
    }

    private static String version(Context on) {
        try {
            android.content.pm.PackageInfo found = on.getPackageManager().getPackageInfo(on.getPackageName(), 0);
            return "blud " + (String.valueOf(found.versionName).matches("[0-9.]{1,32}") ? found.versionName : "0");
        } catch (PackageManager.NameNotFoundException none) { return "blud 0"; }
    }

    static String screen(Context on) {
        DisplayMetrics m = on.getResources().getDisplayMetrics();
        Configuration c = on.getResources().getConfiguration();
        return "screen " + m.widthPixels + "x" + m.heightPixels + " px, " + c.screenWidthDp + "x" + c.screenHeightDp + " dp, density " + m.density + ", text " + c.fontScale + (c.orientation == Configuration.ORIENTATION_LANDSCAPE ? ", landscape" : ", portrait");
    }

    static boolean fell() { return fell; }

    static void told() { fell = false; }

    private static String reason(int why) {
        switch (why) {
            case ApplicationExitInfo.REASON_CRASH: return "java crash";
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "native crash";
            case ApplicationExitInfo.REASON_ANR: return "did not respond";
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "low memory";
            case ApplicationExitInfo.REASON_SIGNALED: return "signal";
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: return "could not start";
            case ApplicationExitInfo.REASON_EXIT_SELF: return "ended itself";
            case ApplicationExitInfo.REASON_USER_REQUESTED: return "closed by hand";
            case ApplicationExitInfo.REASON_USER_STOPPED: return "user stopped";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return "used too much";
            case ApplicationExitInfo.REASON_DEPENDENCY_DIED: return "something it needs died";
            case ApplicationExitInfo.REASON_PERMISSION_CHANGE: return "permission change";
            default: return "reason " + why;
        }
    }

    static boolean bad(int why) {
        return why == ApplicationExitInfo.REASON_CRASH || why == ApplicationExitInfo.REASON_CRASH_NATIVE || why == ApplicationExitInfo.REASON_ANR || why == ApplicationExitInfo.REASON_INITIALIZATION_FAILURE;
    }

    private static boolean look(Context on) {
        if (Build.VERSION.SDK_INT < 30) return false;
        long seen = health.getLong("seen", 0);
        boolean recover = seen != 0 && !health.getBoolean("trapPlaces", false);
        List<ApplicationExitInfo> all = on.getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(on.getPackageName(), 0, recover ? 0 : 5);
        SimpleDateFormat when = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT);
        boolean out = false;
        for (int i = all.size() - 1; i >= 0; i--) {
            ApplicationExitInfo one = all.get(i);
            if (one.getTimestamp() <= seen) {
                if (recover && one.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE) {
                    for (String line : trace(one)) if (line.startsWith("blood trap:")) {
                        add("earlier end at " + when.format(new Date(one.getTimestamp())) + ": native crash");
                        push(line);
                    }
                }
                continue;
            }
            add("earlier end at " + when.format(new Date(one.getTimestamp())) + ": " + reason(one.getReason()) + ", status " + one.getStatus() + ", memory " + one.getPss() / 1024 + " MB");
            if (bad(one.getReason())) {
                out = i == 0;
                for (String line : trace(one)) push(line);
            }
            seen = one.getTimestamp();
        }
        health.edit().putLong("seen", seen).putBoolean("trapPlaces", true).apply();
        return out;
    }

    private static List<String> trace(ApplicationExitInfo of) {
        try (InputStream in = of.getTraceInputStream()) {
            if (in == null) return java.util.Collections.emptyList();
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] some = new byte[65_536];
            for (int n; all.size() < 16_000_000 && (n = in.read(some)) >= 0; ) all.write(some, 0, n);
            return of.getReason() == ApplicationExitInfo.REASON_ANR ? Lines.stacks(all.toString("UTF-8")) : Lines.tomb(all.toByteArray());
        } catch (IOException | RuntimeException none) { return java.util.Collections.emptyList(); }
    }

    static boolean loops() {
        int falls = health.getBoolean("starting", false) && (fell || Build.VERSION.SDK_INT < 30) ? health.getInt("falls", 0) + 1 : 0;
        health.edit().putBoolean("starting", true).putInt("falls", falls).commit();
        return falls >= 2;
    }

    static void stands() { health.edit().putBoolean("starting", false).putInt("falls", 0).apply(); }

    static String text(Context on) {
        StringBuilder out = new StringBuilder(version(on)).append(" android\n");
        out.append("phone: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(" (").append(Build.DEVICE).append(")\n");
        out.append("android: ").append(Build.VERSION.RELEASE).append(", api ").append(Build.VERSION.SDK_INT).append(", patch ").append(Build.VERSION.SECURITY_PATCH).append("\n");
        out.append("processor: ").append(String.join(", ", Build.SUPPORTED_ABIS)).append(Build.VERSION.SDK_INT >= 31 ? ", " + Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL : "").append(", pages of ").append(Os.sysconf(OsConstants._SC_PAGESIZE)).append("\n");
        PackageManager has = on.getPackageManager();
        out.append("vulkan 1.1 promised: ").append(has.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x401000) ? "yes" : "no").append("\n");
        out.append(screen(on)).append("\n\n");
        synchronized (ring) { return Lines.report(out.toString(), ring); }
    }

    static String send(String address, String text) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(address);
            if (!url.getProtocol().equals("https") && !url.getHost().equals("127.0.0.1")) throw new IOException();
            conn = (HttpURLConnection)url.openConnection();
            conn.setRequestProperty("User-Agent", "blud");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(10000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
            byte[] body = text.getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(body.length);
            try (java.io.OutputStream out = conn.getOutputStream()) { out.write(body); }
            if (conn.getResponseCode() == 201) {
                try (InputStream in = conn.getInputStream()) {
                    StringBuilder code = new StringBuilder();
                    for (int c; code.length() < 8 && (c = in.read()) != -1; ) code.append((char)c);
                    if (code.toString().matches("[A-Z2-9]{3}-[A-Z2-9]{3}")) return "report code " + code;
                }
            }
        } catch (IOException | RuntimeException failed) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return "no report code received. try again later.";
    }
}
