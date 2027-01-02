package io.github.onenoted.blud;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import java.nio.charset.StandardCharsets;

final class Report {
    private static native String log(int event, long a, long b, long c, long d, String extra);

    static void note(int event, long a, long b, long c, long d, String extra) {
        String line = log(event, a, b, c, d, extra);
        if (line != null) android.util.Log.i("Pocket", line);
    }
}

final class Shell {
    static final int CORE_OWES=39, CORE_RENEW=40, CORE_WRITE=41, CORE_CLOSE=42, CORE_KEEP=43, CORE_ADD=44, CORE_SIGN=45, CORE_STIR=48;
    static final int SCANNED=51, STORAGE=53;
    private static final Handler main = new Handler(Looper.getMainLooper());
    static volatile Blud active;

    static void fault(String call, Throwable error) { android.util.Log.w("Pocket", call + " failed with " + error.getClass().getName()); }

    static byte[] bytes(String text) { return text.getBytes(StandardCharsets.UTF_8); }
    static String text(byte[] data) { return data == null ? "" : new String(data, StandardCharsets.UTF_8); }

    static void send(int code, String value) {
        ui(code, 0, value);
    }

    static void ui(int code, long n, String value) {
        main.post(() -> {
            Blud on = active;
            if (code == 131 || code == 136 || code == 137 || code == 148) {
                Core core = which(n);
                String[] parts = value.split("\n", 2);
                if (core == null || core.joining == 0 || !parts[0].equals(Long.toString(core.joining))) return;
                if (code == 137 && core == Core.pending) {
                    core.paired = parts.length > 1 ? parts[1] : "";
                    if (on != null && !on.isFinishing()) on.joined();
                    return;
                }
                if (code == 131 || code == 137) core.joining = 0;
                if (code == 131 && core == Core.pending) Core.drop(core.name);
                if (on != null && !on.isFinishing()) on.view.postEvent(code, bytes(code == 137 ? parts[0] + "\n" + (core.name.equals(on.room) ? "" : core.name) : value));
                return;
            }
            if (code == 149) {
                Core one = which(n);
                if (one == null || one != Core.pending || one.joining == 0) return;
                String[] words = value.split("\n", 3);
                if (on == null || on.isFinishing() || words.length != 3) one.post(21, 0, null);
                else on.choices.confirm(words[0], words[2], words[1], () -> one.post(21, 1, null), () -> one.post(21, 0, null));
                return;
            }
            if (on == null || on.isFinishing()) return;
            switch (code) {
                case 141 -> on.change(value);
                case SCANNED -> on.scanned(value);
                case STORAGE, 62 -> on.note(value);
                case 132 -> on.damaged(value);
                case 146 -> on.storage("lost");
                case 147 -> on.checkAnswers();
                case 67 -> on.confirm(n, value);
                case 69 -> on.named(n, value);
                case 70 -> on.restore(value);
                case 87 -> on.icons(n != 0);
                case 88 -> Meter.start(value);
                case 72 -> Core.visible((which(n) == null ? on.room : which(n).name) + "\n" + value);
                case 73 -> {
                    boolean fine = Build.VERSION.SDK_INT >= 34;
                    on.view.performHapticFeedback(switch ((int) n) {
                        case 0 -> HapticFeedbackConstants.LONG_PRESS;
                        case 1 -> fine ? HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE : HapticFeedbackConstants.CONTEXT_CLICK;
                        case 2 -> fine ? HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE : HapticFeedbackConstants.CLOCK_TICK;
                        case 3 -> fine ? HapticFeedbackConstants.TOGGLE_ON : HapticFeedbackConstants.CONTEXT_CLICK;
                        case 4 -> fine ? HapticFeedbackConstants.TOGGLE_OFF : HapticFeedbackConstants.CLOCK_TICK;
                        default -> HapticFeedbackConstants.CONTEXT_CLICK;
                    });
                }
                case 74 -> on.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("blud", value));
                case 75 -> {
                    Uri uri = Uri.parse(value);
                    if ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) {
                        try { on.startActivity(new Intent(Intent.ACTION_VIEW, uri)); }
                        catch (android.content.ActivityNotFoundException ignored) {}
                    }
                }

                case 77 -> on.pair(n, value);
                case 138 -> on.stopPairing(n);
                case 140 -> main.postDelayed(() -> { if (active == on) on.view.postEvent(140, null); }, n);
                case 142 -> { on.scanning = true; Scan.open(on, value); }
                case 143 -> on.rename(value);
                case 79 -> {
                    if (on.forget != null && !on.forget.equals(on.room) && !on.forget.equals(value)) {
                        Core.forget(on.forget);
                        on.forget = null;
                    }
                }
                case 90 -> on.media.page(value);
                case 92, 93 -> { if (which(n) != null) on.media.event(code, n, value); }
                case 107 -> on.allowDownloads();
                case 106 -> on.applyLook(value);
                case 105 -> on.choices.note("Saved to Downloads", "Open", () -> Downloads.show(on, value));
                case 110 -> {
                    on.choices.answer(value);
                    if (n != 0) on.view.postEvent(135, null);
                }
                case 135 -> on.recreate();
                case 113 -> on.choices.dismiss(n == 1);
                case 114, 115 -> on.media.event(code, n, value);
                case 121, 122, 123, 124 -> on.media.apps.receive(code, Long.toUnsignedString(n), value);
                case 125 -> on.forgetComputer(value.isEmpty() ? on.room : value);
                case 117 -> on.chooseWebFile(value);
                case 116 -> on.carry();
                case 104 -> Downloads.show(on, value);
                case 102 -> on.share(n, value);
                case 94 -> { if (which(n) != null) on.choices.confirm("Open this PDF in another app?", "The app you choose will be able to read it.", "Open", () -> SharedFiles.open(on, value), null); }
                case 80 -> on.mode = (int)n;
                case 85 -> { if (which(n) != null) on.attach(which(n).name, value); }
            }
        });
    }

    static Core which(long n) {
        for (Core core : Core.all()) if (core.id == (n >>> 48)) return core;
        return null;
    }

    static final java.util.concurrent.Executor art = java.util.concurrent.Executors.newSingleThreadExecutor();
    static native boolean reach(byte[] address);
    private static native void draw(long batch, android.content.Context context);

    private static long history;
    private static native long beginHistory(String before);
    private static native String steps(long history, boolean past, byte[] input);

    private static synchronized String history(long field, byte[] note) {
        android.content.SharedPreferences prefs = Core.on.getSharedPreferences("history", 0);
        if (history == 0) history = beginHistory(prefs.getString("steps", ""));
        if (field == 1) return Newer.own(Core.on).versionName;
        String log = steps(history, field == 2, note);
        if (note != null && log != null) prefs.edit().putString("steps", log).apply();
        return log == null ? "" : log;
    }

    private static final java.util.concurrent.Executor web = java.util.concurrent.Executors.newFixedThreadPool(2);
    private static native byte[] request(int code, long id, byte[] data);

    private static java.net.HttpURLConnection openReport(String url) throws java.io.IOException {
        java.net.HttpURLConnection connection = (java.net.HttpURLConnection)new java.net.URL(url).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
        connection.setDoOutput(true);
        connection.setRequestMethod("POST");
        return connection;
    }

    private static void dispatch(Blud on, int code, long id, byte[] input) {
        String room = on.room;
        web.execute(() -> {
            byte[] result = request(code, id, input);
            main.post(() -> { if (!on.isDestroyed() && room.equals(on.room)) on.view.postEvent(code, result); });
        });
    }

    static byte[] ask(int code, long n, byte[] data) {
        if (code == 14 && active != null) return bytes(history(n, null));
        if (code == 13 && active != null) return bytes(active.face(n == 1));
        if (code == 12) return bytes(android.os.Build.MODEL);
        if (code == 10 || code == 15) {
            Blud on = active;
            if (on != null) try (java.io.InputStream in = on.getAssets().open(code == 15 ? "fonts/lucide.txt" : "fonts/Maths.ttf")) {
                java.io.ByteArrayOutputStream font = new java.io.ByteArrayOutputStream();
                byte[] block = new byte[16384];
                for (int k; (k = in.read(block)) >= 0;) font.write(block, 0, k);
                return font.toByteArray();
            } catch (java.io.IOException ignored) {}
            return null;
        }
        Blud current = active;
        if (code == 11) return current == null ? null : current.media.folio(text(data));
        if (code >= 6 && code <= 9 && current != null) return current.media.read(code, n, data);
        return null;
    }

    static long tell(int code, long n, byte[] data) {
        if (code >= 39 && code <= 48) return Core.tell(code, n, data) ? 1 : 0;
        if (code == 14) return android.os.Build.VERSION.SDK_INT;
        if (code == 118 && active != null) history(0, data);
        else if ((code == 119 || code == 120) && active != null) dispatch(active, code, n, data);
        else if (code == 99 || code == 96) {
            main.post(() -> {
                Blud on = active;
                if (on == null || which(n) == null) return;
                if (code == 96) SharedFiles.picture(on, data);
                else on.view.postEvent(99, SharedFiles.copy(on, data) ? new byte[] {1} : null);
            });
        }
        else if (code == 133) {
            Core one = which(n);
            if (one != null) main.post(() -> one.forgotten(text(data).equals("ended")));
        }
        else if (code == 76 || code == 78 || code == 129 || code == 130) Core.edit((int)(n >>> 48), code, data);
        else if (code == 60) art.execute(() -> {
            Core one = which(n);
            if (one != null && Core.put(data)) Vault.thin(one.name, false);
        });
        else if (code == 95) {
            if (Measure.ENABLED) android.util.Log.i("BludFrame", "ticks=" + (n / 10 % 1000) + " reason=" + n % 10 + " events=" + n / 10000000 + " external=" + (n / 10000 % 1000));
        }
        else if (code == 59) art.execute(() -> draw(n, Core.on));
        else if (code == 50) Core.spawn(n);
        else if (code == 58) Vault.protect(text(data));
        else if (code == 9) {
            Blud on = active;
            if (on != null && which(n) != null) on.view.postEvent(9, null);
        } else if (code == 1) return System.currentTimeMillis();
        else if (code == 3 && active != null) return active.view.getResources().getDisplayMetrics().densityDpi;
        else if (code == 4 && active != null) return active.getResources().getDisplayMetrics().densityDpi;
        else if (code == 2) return 86400L + java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000;
        else ui(code, n, text(data));
        return 0;
    }
}
