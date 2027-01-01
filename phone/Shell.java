package io.github.onenoted.blud;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import java.nio.charset.StandardCharsets;

final class Report {
    static void add(String line) {
        if (line.startsWith("line ") || line.startsWith("watched for ") || line.startsWith("signed in ")) android.util.Log.i("Pocket", Lines.clean(line));
    }
}

final class Shell {
    static final int CORE_OWES=39, CORE_DIAL=40, CORE_WRITE=41, CORE_CLOSE=42, CORE_KEEP=43, CORE_ADD=44, CORE_SIGN=45, CORE_STIR=48, CORE_BELL=49;
    static final int SCANNED=51, STORAGE=53, NEWER=54;
    private static final Handler main = new Handler(Looper.getMainLooper());
    static volatile Blud active;

    static byte[] bytes(String text) { return text.getBytes(StandardCharsets.UTF_8); }
    static String text(byte[] data) { return data == null ? "" : new String(data, StandardCharsets.UTF_8); }

    static void send(int code, String value) {
        ui(code, 0, value);
    }

    static void ui(int code, long n, String value) {
        main.post(() -> {
            Blud on = active;
            if (code == 131 || code == 136 || code == 137) {
                Core core = which(n);
                String[] parts = value.split("\n", 2);
                if (core == null || core.joining == 0 || !parts[0].equals(Long.toString(core.joining))) return;
                if (code == 137 && core == Core.pending) {
                    core.paired = parts.length > 1 ? parts[1] : "";
                    if (on != null && !on.isFinishing()) on.joined();
                    return;
                }
                if (code != 136) core.joining = 0;
                if (code == 131 && core == Core.pending) Core.drop(core.name);
                if (on != null && !on.isFinishing()) on.view.postEvent(code, bytes(code == 137 ? parts[0] + "\n" + (core.name.equals(on.room) ? "" : core.name) : value));
                return;
            }
            if (on == null || on.isFinishing()) return;
            switch (code) {
                case NEWER -> { on.updates.change(value); on.settings(); }
                case 141 -> on.change(value);
                case SCANNED -> on.scanned(value);
                case STORAGE, 62 -> on.note(value);
                case 132 -> on.damaged(value);
                case 67 -> on.confirm(n, value);
                case 69 -> on.named(n, value);
                case 70 -> on.restore(value);
                case 87 -> on.icons(n != 0);
                case 88 -> Meter.start(value);
                case 72 -> Core.visible((which(n) == null ? on.room : which(n).name) + "\n" + value);
                case 73 -> on.view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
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
                case 92 -> { if (which(n) != null) on.media.play(value); }
                case 107 -> on.allowDownloads();
                case 106 -> on.applyLook(value);
                case 105 -> on.choices.note("Saved to Downloads", "Open", () -> Downloads.show(on, value));
                case 110 -> {
                    on.choices.answer(value);
                    if (n != 0) on.view.postEvent(135, null);
                }
                case 135 -> on.recreate();
                case 113 -> on.choices.dismiss(n == 1);
                case 114 -> on.media.screen(value);
                case 121, 122, 123, 124 -> on.media.apps.receive(code, Long.toUnsignedString(n), value);
                case 125 -> on.forgetComputer(value.isEmpty() ? on.room : value);
                case 117 -> on.chooseWebFile(value);
                case 116 -> on.carry();
                case 115 -> on.media.control(n, value);
                case 104 -> Downloads.show(on, value);
                case 102 -> on.share(n, value);
                case 96 -> { if (which(n) != null) on.mark(value); }
                case 94 -> { if (which(n) != null) on.choices.confirm("Open this PDF in another app?", "The app you choose will be able to read it.", "Open", () -> SharedFiles.open(on, value), null); }
                case 93 -> { if (which(n) != null) on.media.stop(); }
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
    static native boolean valid(byte[] invite);
    static native boolean reach(byte[] address);
    private static native void draw(long batch);

    static byte[] ask(int code, long n, byte[] data) {
        if (code >= 20 && code <= 23) return Downloads.write(code, n, data);
        if (code == 14 && active != null) return bytes(PhoneLog.read(active, n));
        if (code == 13 && active != null) return bytes(active.family(n == 1));
        if (code == 12) return bytes(android.os.Build.MODEL);
        if (code == 4) {
            boolean kept = Core.put(data);
            if (kept) {
                int i = 0;
                while (i < data.length && data[i] != '\n') i++;
                String key = new String(data, 0, i, StandardCharsets.UTF_8);
                if (key.contains("/media-") || key.contains("/poster-")) trim(key.substring(0, key.indexOf('/')));
            }
            return new byte[] { (byte)(kept ? 1 : 0) };
        }
        if (code == 5 || code == 10 || code == 15) {
            Blud on = active;
            if (on != null) try (java.io.InputStream in = on.getAssets().open(code == 15 ? "fonts/lucide.txt" : code == 5 ? "fonts/Inter-Medium.ttf" : "fonts/Maths.ttf")) {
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
        return Core.ask(code, n, data);
    }

    static void trim(String room) {
        synchronized (Vault.class) {
            java.io.File[] files = Vault.inside(room).listFiles((dir, name) ->
                name.startsWith("read-") || name.startsWith("poster-") || name.startsWith("media-"));
            if (files == null) return;
            java.util.Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            long used = 0;
            for (int i = 0; i < files.length; i++) {
                used += files[i].length();
                if (i >= 256 || used > 96L * 1024 * 1024) files[i].delete();
            }
        }
    }

    static long tell(int code, long n, byte[] data) {
        if (code >= 39 && code <= 49) return Core.tell(code, n, data) ? 1 : 0;
        if (code == 14) return android.os.Build.VERSION.SDK_INT;
        if (code == 118 && active != null) PhoneLog.add(active, text(data));
        else if ((code == 119 || code == 120) && active != null) PhoneLog.request(active, code, n, data);
        else if (code == 99) {
            main.post(() -> {
                Blud on = active;
                if (on != null && which(n) != null) on.view.postEvent(99, SharedFiles.copy(on, data) ? new byte[] {1} : null);
            });
        }
        else if (code == 133) {
            Core one = which(n);
            if (one != null) main.post(() -> one.forgotten(text(data).equals("ended")));
        }
        else if (code == 128) {
            Core one = which(n);
            return one != null && one.retryStorage() ? 1 : 0;
        }
        else if (code == 129 || code == 130) {
            Core one = which(n);
            if (one != null) Core.desks.after(one.name + "/desk", () -> one.post(code == 129 ? 23 : 24, 0, data));
        }
        else if (code == 76 || code == 78) {
            Core one = which(n);
            if (one != null) Core.desks.write(one.name + (code == 76 ? "/desk" : "/sheets"), data);
        }
        else if (code == 60) art.execute(() -> {
            Core one = which(n);
            if (one != null && Core.put(data)) trim(one.name);
        });
        else if (code == 95) {
            if (Measure.ENABLED) android.util.Log.i("BludFrame", "ticks=" + (n / 10 % 1000) + " reason=" + n % 10 + " events=" + n / 10000000 + " external=" + (n / 10000 % 1000));
        }
        else if (code == 59) art.execute(() -> draw(n));
        else if (code == 50) Core.spawn(n, data);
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
