package io.github.onenoted.blud;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.WindowManager;

import org.bloodlang.ui.BloodView;

import java.nio.charset.StandardCharsets;

final class Shell {
    static final int VERB = 38, NEWER = 37, THEME = 1, REPORT = 2, NEWS = 3, HERE = 4, PIXELS = 7, CHOSEN = 8,
            READY = 9, SAVER = 10, FRONT = 11, WEB_SAYS = 12, LINKED = 13, PUT = 14, SAMPLE = 15, GIVEN = 16, KEPT = 17, FOLD = 18, PASTED = 19, STORED = 20, STORAGE = 39, ROAD = 21, SHARED = 22, FELL = 23, AT = 24, RUNG = 25, FIGURE_LOST = 26, FIGURE_SAYS = 27, FIGURE_BYTES = 28, FIGURE_GOT = 30, SCANNED = 29, PROBED_PEER = 36;
    private static final int UPDATE = 84, COPY = 1, BUZZ = 2, WAKE = 3, SHARE = 4, LOG = 5, AGE = 6, SPAWN = 7, DIAL = 8, WAKE_UI = 9,
            DYE = 10, GUARD = 11, BROWSE = 12, PICTURE = 14, BURN = 90, CHOOSE = 15, COMPOSER = 57, READ = 16, UPLOAD = 17, FORGET = 18,
            WRITE = 19, ZOOM = 20, WEB = 21, WEB_AT = 22, WEB_SHUT = 23, SHARE_PICTURE = 25,
            WEB_POST = 28, GIVE_PAGE = 29, KEEP = 30, SHEET = 31, PASTE = 32, COUNT = 33, JOT = 34, SHOWN = 35, TELL_ALL = 36, SPAWN_CORE = 50, NEAR = 51, TURN = 52, DROP_CORE = 53, PUT_FILE = 54, PROTECT = 58, RING = 55, FIGURE = 60, PLATE = 61, POSTER = 62, WEB_SNAP = 63, DENSE = 64, PULL = 65, LET_GO = 66, FENCE = 67, SCAN = 68, LOOK = 69, PROBE_PEER = 76, WEB_LOCAL = 80, WEB_NAV = 81, HALT = 82, FACE = 83, SHEET_SAY = 85, SHEET_SHUT = 86, READING = 87, SOUND = 88, SELECTION = 89;
    static final int CORE_OWES = 39, CORE_DIAL = 40, CORE_WRITE = 41, CORE_CLOSE = 42, CORE_KEEP = 43, CORE_ADD = 44, CORE_SIGN = 45, CORE_DOOR = 46, CORE_WAY = 47, CORE_STIR = 48, CORE_BELL = 49;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static volatile BloodView view;
    private static volatile MainActivity home;

    private static native void wire(long far, byte[] home);

    private static native byte[] chip();

    static void show(MainActivity activity, BloodView shown) {
        home = activity;
        view = shown;
        Vault.failures().forEach(Shell::failure);
    }

    static void hide(MainActivity activity) {
        if (home != activity) return;
        home = null;
        view = null;
    }

    static boolean send(int code, byte[] data) {
        BloodView v = view;
        return v != null && v.postEvent(code, data);
    }

    static boolean send(int code, String words) { return send(code, words.getBytes(StandardCharsets.UTF_8)); }

    static boolean post(int code) { return send(code, (byte[])null); }

    private static final Runnable frame = () -> { if (view != null) view.requestFrame(); };

    private interface Job { void run(MainActivity on); }

    private static void ui(Job job) {
        main.post(() -> {
            MainActivity on = home;
            try {
                if (on != null) job.run(on);
            } catch (RuntimeException bad) { Report.fault("the window", bad); }
        });
    }

    static long tell(int code, long n, byte[] data) {
        if (code >= CORE_OWES && code <= CORE_BELL) return Core.tell(code, n, data) ? 1 : 0;
        try { return does(code, n, data); } catch (RuntimeException | OutOfMemoryError bad) {
            Report.fault("call " + code, bad);
            return 0;
        }
    }

    private static boolean face(String name) {
        MainActivity on = home;
        if (on == null || !name.matches("[A-Za-z-]+\\.ttf")) return false;
        java.io.File room = new java.io.File(on.getFilesDir(), "fonts/raw"), to = new java.io.File(room, name);
        if (to.length() > 0) return true;
        room.mkdirs();
        try (java.io.InputStream in = on.getAssets().open("fonts/" + name)) { java.nio.file.Files.copy(in, to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); } catch (java.io.IOException full) { return false; }
        return true;
    }

    private static void shown(MainActivity on) {
        on.shown();
        Report.add("graphics " + new String(chip(), StandardCharsets.UTF_8));
        Report.stands();
    }

    private static void failure(String name, long why) {
        String file = switch (new java.io.File(name).getName()) {
            case "prefs.json" -> "settings";
            case "places.json" -> "computers";
            case "computer", "token", "server.json" -> "sign-in";
            case "desk.json" -> "drafts";
            case "outbox" -> "waiting messages";
            default -> "saved data";
        };
        send(STORAGE, name + "\n" + (why == 1 ? "a newer blud saved your " : "can’t read your ") + file);
    }

    private static long does(int code, long n, byte[] data) {
        switch (code) {
            case SPAWN_CORE: Core.spawn(n, data); break;
            case UPDATE: ui(on -> { if (n == 1) Newer.get(on); else if (n >= 2) Newer.looks(on, n == 2); else Newer.look(on, true); }); break;
            case NEAR: return Core.near(text(data));
            case TURN: Core.turn(text(data)); break;
            case PROBE_PEER: new Thread(() -> probe(n, text(data)), "peer").start(); break;
            case LOOK: Core.look(n == 1); break;
            case DROP_CORE: Core.drop(text(data)); break;
            case COPY: ui(on -> { if (n == 1) both(on, data); else copy(on, text(data)); }); break;
            case SELECTION: ui(on -> on.selection.update((int)n, data)); break;
            case BUZZ: ui(on -> buzz(on, n)); break;
            case WAKE:
                main.removeCallbacks(frame);
                main.postDelayed(frame, n);
                break;
            case SHARE: ui(on -> { if (n == 1) Media.shareFile(on, text(data)); else share(on, text(data)); }); break;
            case LOG: Log.i("blud", text(data)); break;
            case SPAWN: new Thread(() -> wire(n, data), "glass").start(); break;
            case DIAL: return Core.reach(text(data));
            case WAKE_UI: return post(NEWS) ? 1 : 0;
            case DENSE: return Math.round(android.content.res.Resources.getSystem().getDisplayMetrics().density * 1000);
            case AGE: return SystemClock.uptimeMillis() - Process.getStartUptimeMillis();
            case DYE: ui(on -> on.dye(n == 1)); break;
            case GUARD: ui(on -> guard(on, n == 1)); break;
            case BROWSE: ui(on -> browse(on, Uri.parse(text(data)))); break;
            case PICTURE: Media.picture(home, (int)(n >>> 32), (int)n, text(data)); break;
            case BURN: Media.burn(home, n, text(data)); break;
            case FIGURE: Figures.fetch(home, (int)(n >>> 32), (int)n, text(data)); break;
            case FACE: return face(text(data)) ? 1 : 0;
            case HALT: Figures.halt(text(data)); break;
            case PLATE: ui(on -> Plates.draw(on, (int)(n >>> 32), (int)n, text(data))); break;
            case POSTER: Figures.poster(home, (int)n, text(data)); break;
            case WEB_SNAP: ui(Web::copy); break;
            case SCAN: ui(on -> { if (n == 1) Scan.open(on, text(data)); else if (n == 2) Scan.say(text(data)); else Scan.close(); }); break;
            case COMPOSER: Core.composer = text(data); break;
            case CHOOSE: ui(on -> Media.choose(on, (int)n, text(data))); break;
            case READ: Media.read(home, n, text(data)); break;
            case UPLOAD: Media.upload(home, n, text(data)); break;
            case FORGET: Media.forget(home, n, text(data)); break;
            case WRITE: Core.write(data); break;
            case PROTECT: {
                String name = text(data);
                if (n == 3) return Vault.aside(name) ? 1 : 0;
                if (Vault.protect(name, n)) failure(name, n);
                break;
            }
            case READING: Core.visible(text(data)); break;
            case SOUND: ui(on -> Tones.choose(on, text(data))); break;
            case RING: ui(on -> on.rings((int)n)); break;
            case PUT_FILE: return (n == 1 ? Core.flush(data) : Core.put(data)) ? 1 : 0;
            case ZOOM: ui(on -> on.resize((int)n)); break;
            case WEB_LOCAL: ui(on -> Web.local(on, text(data))); break;
            case WEB_NAV: ui(on -> Web.navigate(n)); break;
            case WEB: ui(on -> Web.open(on, text(data))); break;
            case SHEET: ui(on -> Sheets.draw(on, (int)(n >>> 32), (int)n, text(data))); break;
            case SHEET_SAY: ui(on -> Sheets.say(text(data))); break;
            case SHEET_SHUT: ui(on -> Sheets.shut(text(data))); break;
            case WEB_AT: ui(on -> Web.place(text(data))); break;
            case WEB_SHUT: ui(Web::shut); break;
            case SHARE_PICTURE: ui(on -> Media.share(on, text(data))); break;
            case WEB_POST: ui(on -> Web.post(text(data))); break;
            case GIVE_PAGE: ui(on -> Media.give(on, (int)n, text(data))); break;
            case KEEP: {
                if (n == 1) ui(on -> Download.open(on, text(data)));
                else {
                    String[] parts = text(data).split("\n", 2);
                    Download.start(Core.on, "", parts[0], parts[1], null, true, "");
                }
                break;
            }
            case PASTE: ui(on -> paste(on)); break;
            case COUNT: Media.count(home, n == 1); break;
            case JOT: Report.add(text(data)); break;
            case SHOWN: ui(Shell::shown); break;
            case PULL: ui(on -> on.view.pullKeyboard((int)n)); break;
            case LET_GO: ui(on -> on.view.releaseKeyboard(n == 1)); break;
            case FENCE: ui(on -> on.view.keepGestures((int)(n >>> 32), (int)n)); break;
            case TELL_ALL: ui(on -> Plain.report(on, text(data))); break;
        }
        return 0;
    }

    private static void probe(long serial, String origin) {
        String body = "";
        java.net.HttpURLConnection connection = null;
        try {
            connection = (java.net.HttpURLConnection)new java.net.URL(origin + "/.well-known/t3/environment").openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(3000);
            if (connection.getResponseCode() == 200) {
                try (java.io.InputStream in = connection.getInputStream()) {
                    byte[] data = new byte[65536];
                    int size = 0;
                    while (size < data.length) {
                        int n = in.read(data, size, data.length - size);
                        if (n < 0) {
                            body = new String(data, 0, size, StandardCharsets.UTF_8);
                            break;
                        }
                        size += n;
                    }
                }
            }
        } catch (java.io.IOException | RuntimeException ignored) {
        } finally {
            if (connection != null) connection.disconnect();
            send(PROBED_PEER, serial + "\n" + body);
        }
    }

    private static String text(byte[] data) { return new String(data, StandardCharsets.UTF_8); }

    private static void copy(MainActivity on, String words) {
        on.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("blud", words));
    }

    private static void both(MainActivity on, byte[] asked) {
        int cut = 0;
        while (asked[cut] != '\n') cut++;
        int from = cut + 1, size = Integer.parseInt(new String(asked, 0, cut, StandardCharsets.UTF_8));
        on.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newHtmlText("blud", new String(asked, from, size, StandardCharsets.UTF_8), new String(asked, from + size, asked.length - from - size, StandardCharsets.UTF_8)));
    }

    private static void paste(MainActivity on) {
        ClipData held = on.getSystemService(ClipboardManager.class).getPrimaryClip();
        CharSequence words = held == null || held.getItemCount() == 0 ? null : held.getItemAt(0).coerceToText(on);
        send(PASTED, words == null ? "" : words.toString());
    }

    private static void share(MainActivity on, String words) {
        offer(on, new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, words));
    }

    static void offer(MainActivity on, Intent what) {
        on.startActivity(Intent.createChooser(what, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, new android.content.ComponentName[] { on.getComponentName() }));
    }

    private static boolean bare;

    static void unguard(MainActivity on) {
        bare = true;
        guard(on, false);
    }

    private static void guard(MainActivity on, boolean secret) {
        if (secret && !bare) on.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else on.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    static void browse(MainActivity on, Uri to) {
        String scheme = String.valueOf(to.getScheme());
        if (!scheme.equals("https") && !scheme.equals("http")) return;
        Bundle tab = new Bundle();
        tab.putBinder("android.support.customtabs.extra.SESSION", null);
        try {
            on.startActivity(new Intent(Intent.ACTION_VIEW, to).putExtras(tab));
        } catch (android.content.ActivityNotFoundException none) {
            copy(on, to.toString());
        }
    }

    private static void buzz(MainActivity on, long kind) {
        int how = HapticFeedbackConstants.LONG_PRESS;
        if (kind == 1) how = HapticFeedbackConstants.CLOCK_TICK;
        if (kind == 2) how = Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY;
        if (kind == 3) how = HapticFeedbackConstants.TEXT_HANDLE_MOVE;
        on.view.performHapticFeedback(how);
    }
}
