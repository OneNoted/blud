package io.github.onenoted.blud;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import android.view.View;
import android.widget.FrameLayout;
import org.bloodlang.ui.BloodView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;

public final class Blud extends Activity {
    private static final int ALERTS = 11;
    private static final int DOWNLOAD = 12;
    private static final int SHOOT = 13;
    private static final ScheduledExecutorService files = Executors.newSingleThreadScheduledExecutor();
    final Media media = new Media(this);
    FrameLayout glass;
    BloodView view;
    String room = "";
    private JSONArray all = new JSONArray();
    private boolean restored, returnToSettings;
    boolean scanning;
    String forget;
    private final String seed = UUID.randomUUID().toString();
    private volatile int turn;
    final Choices choices = new Choices(this);
    private String pendingNote;
    int mode;
    private float downX, downY;
    private int gesture;
    private boolean taken, pressing, carrying, inTool;
    void carry() {
        if (!pressing || taken) { ride(2, 0, 0); return; }
        carrying = true;
    }

    private void ride(int action, float x, float y) {
        float unit = view.getResources().getDisplayMetrics().density;
        view.postEvent(116, ByteBuffer.allocate(9).order(ByteOrder.LITTLE_ENDIAN).put((byte)action).putFloat(x / unit).putFloat(y / unit).array());
    }
    private final Runnable held = () -> view.postEvent(97, null);

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (view == null || storageDialog != null) return super.dispatchTouchEvent(event);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) inTool = media.apps.contains(event);
        if (inTool) return super.dispatchTouchEvent(event);
        float x = event.getX(), y = event.getY();
        float unit = getResources().getDisplayMetrics().density;
        if (action == MotionEvent.ACTION_DOWN) {
            if (carrying) ride(2, 0, 0);
            carrying = false;
            pressing = true;
            gesture = scanning ? 0 : mode == 6 ? (x < view.getWidth() / 2f ? 5 : 0) : mode;
            downX = x;
            downY = y;
            taken = false;
            if (!scanning && view != null) view.postDelayed(held, android.view.ViewConfiguration.getLongPressTimeout());
        }
        float dx = x - downX, dy = y - downY;
        if (view != null && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL || event.getPointerCount() > 1 || Math.hypot(dx, dy) > android.view.ViewConfiguration.get(this).getScaledTouchSlop())) view.removeCallbacks(held);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) pressing = false;
        if (carrying) {
            if (!taken) {
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                taken = true;
            }
            int next = action == MotionEvent.ACTION_CANCEL || event.getPointerCount() > 1 ? 2 : action == MotionEvent.ACTION_UP ? 1 : 0;
            ride(next, dx, dy);
            if (next != 0) { carrying = false; gesture = 3; }
            return true;
        }
        if (!taken && event.getPointerCount() > 1) gesture = 0;
        if (action == MotionEvent.ACTION_MOVE && gesture != 0 && !taken) {
            if (gesture == 5) {
                if (Math.abs(dy) > 10 * unit && Math.abs(dx) <= Math.abs(dy)) gesture = 0;
                else if (Math.abs(dx) > 10 * unit && Math.abs(dx) > Math.abs(dy)) taken = true;
            } else if (gesture == 1 || gesture == 2) {
                if (Math.abs(dy) > 10 * unit && Math.abs(dx) < Math.abs(dy) * 1.4f) gesture = 0;
                else if (Math.abs(dx) > 14 * unit && Math.abs(dx) > Math.abs(dy) * 1.4f && (gesture == 1 ? dx < 0 : dx > 0)) taken = true;
            }
            if (taken) {
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
            }
        }
        if (!taken) return super.dispatchTouchEvent(event);
        if (gesture == 5) {
            byte end = (byte)(action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL ? 1 : 0);
            view.postEvent(126, ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN).put(end).putFloat(dx / view.getResources().getDisplayMetrics().density).array());
        } else if (gesture != 3) {
            float travel = dx / Math.max(1, view.getWidth());
            if (action == MotionEvent.ACTION_UP && event.getEventTime() - event.getDownTime() < 260 && Math.abs(dx) > 40 * unit) travel = Math.signum(dx);
            view.postEvent(action == MotionEvent.ACTION_UP ? 82 : action == MotionEvent.ACTION_CANCEL ? 83 : 81,
                ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(travel).array());
        }
        return true;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        returnToSettings = state != null && state.getBoolean("settings");
        if (state != null) {
            attachRoom = state.getString("attach room");
            attachChat = state.getString("attach chat");
            shot = state.getParcelable("shot");
        }
        System.loadLibrary("pocket");
        Meter.start("launch");
        Core.ready(this);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        if (!prefs.getBoolean("imported", false) && Vault.inside("prefs.json").isFile()) {
            reading(files, () -> !isDestroyed() && !isFinishing(), () -> {
                byte[] saved = Vault.opened("prefs.json").bytes();
                try {
                    JSONObject old = new JSONObject(Shell.text(saved));
                    int steps = old.optInt("steps", old.optInt("size") * 2);
                    String theme = switch (old.optInt("theme")) {
                        case 1 -> "dark";
                        case 2 -> "light";
                        default -> "auto";
                    };
                    prefs.edit().putString("font", old.optString("font")).putString("code", old.optString("code"))
                        .putBoolean("retro", old.optBoolean("retro")).putString("theme", theme).putString("skin", old.optString("skin"))
                        .putInt("steps", Math.min(10, Math.max(-6, steps))).putBoolean("imported", true).apply();
                } catch (org.json.JSONException unreadable) {
                    pendingNote = "Cannot read appearance settings";
                }
                runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) startView(); });
            });
        } else startView();
    }

    private static final float HAND = 1.12f;
    private Configuration display;

    private void startView() {
        storage("opening");
        glass = new FrameLayout(this);
        display = new Configuration(getResources().getConfiguration());
        Configuration metrics = new Configuration(display);
        float size = 1f + getPreferences(MODE_PRIVATE).getInt("steps", 0) * .05f;
        float room = Math.min(display.screenWidthDp, display.screenHeightDp) / 262f;
        float factor = Math.max(.75f, Math.min(room, Math.max(.7f, metrics.fontScale) * size * HAND));
        metrics.densityDpi = Math.round(metrics.densityDpi * factor);
        view = new BloodView(new android.view.ContextThemeWrapper(createConfigurationContext(metrics), android.R.style.Theme_Material_NoActionBar));
        view.setId(1);
        glass.addView(view);
        Shell.active = this;
        setContentView(glass);
        if (Measure.PUBLISHED) view.postDelayed(() -> Newer.look(false), 2500);
    }

    @Override protected void onResume() {
        super.onResume();
        if (view != null) Shell.active = this;
        Core.front(true);
        checkAnswers();
        Scan.rest(false);
        if (Measure.PUBLISHED) Newer.back(this);
        if (restored) { view.postEvent(9, null); settings(); }
    }

    @Override protected void onPause() {
        if (view != null) view.removeCallbacks(held);
        media.pause();
        Scan.rest(true);
        Core.front(false);
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (Shell.active == this) {
            Shell.active = null;
            for (Core core : Core.all()) core.post(20, 0, null);
            Scan.close();
        }
        if (storageDialog != null) storageDialog.dismiss();
        media.close();
        super.onDestroy();
    }

    @Override public void onRequestPermissionsResult(int code, String[] what, int[] result) {
        super.onRequestPermissionsResult(code, what, result);
        boolean ok = result.length > 0 && result[0] == PackageManager.PERMISSION_GRANTED;
        if (code == DOWNLOAD) Shell.send(Shell.STORAGE, ok ? "Tap Save again to write to Downloads" : "Cannot write to Downloads");
        if (code == Scan.ASKED) Scan.answered(this, ok);
        if (code == SHOOT) { if (ok) shoot(); else note("blud may not use the camera. Android's settings can allow it."); }
        if (code == ALERTS) {
            if (ok) {
                Bell.prefs(this).edit().remove("denied").apply();
                Bell.choose(this, true, Bell.prefs(this).getBoolean("names", true));
            }
            else Bell.prefs(this).edit().putBoolean("denied", true).apply();
            settings();
        }
    }

    void rung() { Core.rung(Bell.asked(this)); }

    void allowDownloads() {
        requestPermissions(new String[] { Manifest.permission.WRITE_EXTERNAL_STORAGE }, DOWNLOAD);
    }

    private void alerts() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, ALERTS);
        } else Bell.choose(this, true, Bell.prefs(this).getBoolean("names", true));
    }

    private JSONObject find(String key) {
        for (int i = 0; i < all.length(); i++) {
            JSONObject item = all.optJSONObject(i);
            if (item != null && key.equals("c-" + item.optString("id"))) return item;
        }
        return null;
    }

    private JSONObject places;

    void restore(String choices) {
        String[] themes = choices.split("\n");
        SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        if (prefs.contains("skin")) {
            SharedPreferences.Editor change = prefs.edit().remove("skin");
            String skin = prefs.getString("skin", "");
            for (String item : themes) if (item.startsWith(skin + " ")) change.putString("theme", skin);
            change.apply();
        }
        reading(files, () -> Shell.active == this, () -> {
            Vault.Opened data = Vault.opened("places.json");
            try {
                JSONObject kept = data.state() == Vault.State.MISSING ? new JSONObject() : new JSONObject(Shell.text(data.bytes()));
                runOnUiThread(() -> {
                    if (Shell.active != this) return;
                    places = kept;
                    all = kept.optJSONArray("all");
                    if (all == null) all = new JSONArray();
                    for (int i = all.length() - 1; i >= 0; i--) {
                        JSONObject item = all.optJSONObject(i);
                        if (item == null || !Vault.inside("c-" + item.optString("id")).isDirectory()) all.remove(i);
                    }
                    restored = true;
                    String last = "c-" + kept.optString("on");
                    if (find(last) == null && all.length() > 0) last = "c-" + all.optJSONObject(0).optString("id");
                    select(last, "");

                });
            } catch (org.json.JSONException unreadable) {
                Vault.protect("places.json");
                Shell.ui(132, 0, "places.json");
            }
        });
    }

    @Override protected void onNewIntent(Intent in) {
        super.onNewIntent(in);
        setIntent(in);
        if (loaded) intent(in);
    }

    private record Incoming(String id, java.util.List<android.net.Uri> files, String text) {}
    private Incoming incoming;
    private static native String sharedText(java.util.List<android.net.Uri> streams, java.util.List<CharSequence> many,
            CharSequence single, android.content.ClipData items, java.util.List<android.net.Uri> files);
    private static native boolean shareCount(int count);
    private static native int shareMost();

    private void accept(Intent in, boolean multiple) {
        android.net.Uri stream = multiple ? null : in.getParcelableExtra(Intent.EXTRA_STREAM);
        java.util.List<android.net.Uri> streams = multiple ? in.getParcelableArrayListExtra(Intent.EXTRA_STREAM) :
                stream == null ? null : java.util.List.of(stream);
        var lines = multiple ? in.getCharSequenceArrayListExtra(Intent.EXTRA_TEXT) : null;
        var files = new java.util.ArrayList<android.net.Uri>();
        CharSequence single = lines == null || lines.isEmpty() ? in.getCharSequenceExtra(Intent.EXTRA_TEXT) : null;
        String text = sharedText(streams, lines, single, in.getClipData(), files);
        if (text == null) return;
        incoming = new Incoming(UUID.randomUUID().toString(), files, text);
        if (loaded) view.postEvent(102, Shell.bytes(incoming.id));
    }

    private void intent(Intent in) {
        String action = in.getAction();
        if (Bell.OPEN.equals(action) && find(in.getStringExtra("core")) != null) {
            openSession(in.getStringExtra("session"));
        } else if (Intent.ACTION_VIEW.equals(action) && in.getData() != null) {
            android.net.Uri uri = in.getData();
            String host = uri.getHost();
            java.util.List<String> path = uri.getPathSegments();
            boolean own = "blud".equals(uri.getScheme());
            if (own && "pair".equals(host)) {
                view.postEvent(139, Shell.bytes(uri.toString()));
            } else if (own && ("thread".equals(host) || "threads".equals(host) || "session".equals(host)) && !path.isEmpty() ||
                    "https".equals(uri.getScheme()) && "app.t3.codes".equals(host) && path.size() >= 2 && "threads".equals(path.get(0))) {
                openSession(path.get(path.size() - 1));
            }
        } else if (Intent.ACTION_SEND.equals(action) || Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            try { accept(in, Intent.ACTION_SEND_MULTIPLE.equals(action)); }
            catch (RuntimeException bad) { Shell.send(Shell.STORAGE, "Cannot read this share"); }
        }
        setIntent(new Intent());
    }

    void share(long n, String target) {
        String[] parts = target.split("\n", 2);
        if (incoming == null || !incoming.id.equals(parts[0])) return;
        Incoming share = incoming;
        incoming = null;
        Core core = Shell.which(n);
        if (core == null || parts.length < 2) return;
        receive(core.name, parts[1], share.files, share.text);
    }

    private void openSession(String session) {
        if (session != null && !session.isEmpty()) {
            if (loaded) view.postEvent(101, Shell.bytes(session));
            else requested = session;
        }
    }

    private void keep() {
        try {
            String saved = places.put("on", room.isEmpty() ? "" : room.substring(2)).put("all", all).toString();
            files.execute(() -> {
                if (!Core.put(Shell.bytes("places.json\n" + saved))) Shell.send(Shell.STORAGE, "Cannot save the list of computers");
            });
        } catch (org.json.JSONException impossible) { throw new IllegalStateException(impossible); }
    }

    private boolean loaded;
    private String requested;

    private String title(String key) {
        JSONObject one = find(key);
        return (one == null ? "Computers" : one.optString("alias", one.optString("name", "Computer"))).replace('\n', ' ');
    }

    private final java.util.LinkedHashSet<String> repairs = new java.util.LinkedHashSet<>();

    private static native String storageView(String previous, String event);
    private String storageState = "";
    private AlertDialog storageDialog;

    private void reading(ScheduledExecutorService worker, java.util.function.BooleanSupplier current, Vault.Read read) {
        Vault.whenReady(worker, current, event -> runOnUiThread(() -> {
            if (current.getAsBoolean()) storage(event);
        }), read);
    }

    void storage(String event) {
        if (isDestroyed() || isFinishing()) return;
        String next = storageView(storageState, event);
        if (storageState.equals(next)) return;
        storageState = next;
        if (storageDialog != null) storageDialog.dismiss();
        storageDialog = null;
        try {
            JSONObject page = new JSONObject(next);
            if (page.getString("title").isEmpty()) return;
            AlertDialog.Builder box = new AlertDialog.Builder(this).setTitle(page.getString("title")).setMessage(page.getString("message"));
            String action = page.getString("action"), cancel = page.getString("cancel");
            if (!action.isEmpty()) box.setPositiveButton(action, (dialog, button) -> storage("accept"));
            if (!cancel.isEmpty()) box.setNegativeButton(cancel, (dialog, button) -> storage("cancel"));
            box.setOnCancelListener(dialog -> { if (cancel.isEmpty()) finish(); else storage("cancel"); });
            storageDialog = box.setCancelable(!page.getBoolean("reset")).show();
            storageDialog.setCanceledOnTouchOutside(false);
            if (page.getBoolean("reset")) Core.files.execute(() -> {
                boolean done = Vault.startOver();
                if (done) Core.retire();
                runOnUiThread(() -> {
                    if (done) { turn++; recreate(); }
                    else storage("failed");
                });
            });
        } catch (org.json.JSONException impossible) { throw new IllegalStateException(impossible); }
    }

    void checkAnswers() {
        if (!loaded || !Bell.prefs(this).getBoolean("check-answers", false)) return;
        Bell.prefs(this).edit().remove("check-answers").apply();
        note("Some replies from notifications may not have been sent. Check the sessions before replying again.");
    }

    void damaged(String path) {
        if (path.equals("places.json")) storage("opening");
        if (repairs.add(path) && repairs.size() == 1 && (loaded || path.equals("places.json"))) repair();
    }

    private void repair() {
        if (repairs.isEmpty()) return;
        String path = repairs.iterator().next();
        String what = path.equals("places.json") ? "list of computers" : path.endsWith("/outbox") ? "waiting messages" : path.endsWith("/computer") ? "computer sign-in" : path.endsWith("/sheets") ? "saved sheets" : "drafts";
        Runnable next = () -> { repairs.remove(path); repair(); };
        choices.confirm("Cannot read the " + what, "Keep a separate copy of the damaged file and start fresh?", "Set aside", () -> Core.files.execute(() -> {
            boolean ok = Vault.aside(path);
            if (ok && (path.endsWith("/outbox") || path.endsWith("/computer"))) {
                Core one = Core.named(path.substring(0, path.indexOf('/')));
                if (one != null) {
                    if (path.endsWith("/computer")) one.retryStorage();
                    else one.post(26, 0, null);
                }
            }
            runOnUiThread(() -> {
                if (Shell.active != this) return;
                if (!ok) { note("Could not set the file aside"); return; }
                if (path.equals("places.json")) { places = new JSONObject(); restored = true; select("", ""); }
                else if (path.endsWith("/desk.json")) Vault.allow(path.substring(0, path.length() - 5));
                next.run();
            });
        }), next);
    }

    private static String damagedDesk(String path) {
        Vault.protect(path);
        if (path.endsWith(".json")) Vault.protect(path.substring(0, path.length() - 5));
        Shell.ui(132, 0, path);
        return "";
    }

    static String namedFiles(String desk) throws Vault.Unavailable {
        if (!desk.contains("@c-") || !desk.contains("/file")) return desk;
        int line = desk.indexOf('\n') + 1;
        try {
            JSONObject saved = new JSONObject(desk.substring(line));
            if (restoreNames(saved)) return desk.substring(0, line) + saved;
        } catch (org.json.JSONException ignored) { }
        return desk;
    }

    private static boolean restoreNames(JSONObject item) throws org.json.JSONException, Vault.Unavailable {
        boolean changed = false;
        String path = item.optString("path");
        if (!path.isEmpty() && path.matches("file-[a-zA-Z0-9-]+@c-[a-zA-Z0-9-]+/file")) {
            String id = path.substring(0, path.indexOf('/'));
            String name = Shell.text(Vault.opened(id.substring(id.indexOf('@') + 1) + "/" + id + ".name").bytes());
            if (!name.isEmpty() && !name.equals("file")) {
                item.put("path", id + "/" + name).put("name", name);
                return true;
            }
        }
        for (String key : new String[]{"boxes", "aside", "goes", "edits", "answers", "lines", "files"}) {
            JSONArray rows = item.optJSONArray(key);
            if (rows != null) for (int i = 0; i < rows.length(); i++) changed |= restoreNames(rows.getJSONObject(i));
        }
        JSONObject left = item.optJSONObject("left");
        if (left != null && restoreNames(left)) {
            JSONArray files = left.optJSONArray("files");
            if (left.optJSONObject("start") != null && left.optString("text").isEmpty() && files != null && files.length() > 0)
                item.put("title", files.getJSONObject(0).getString("name"));
            changed = true;
        }
        return changed;
    }

    private static String sheets(String room) throws Vault.Unavailable {
        byte[] pending = Core.pendingDesk(room + "/sheets");
        if (pending != null) return Shell.text(pending);
        Vault.Opened data = Vault.opened(room + "/sheets");
        return data.state() == Vault.State.DAMAGED ? damagedDesk(room + "/sheets") : Shell.text(data.bytes());
    }

    private static String desk(String room) throws Vault.Unavailable {
        if (room.isEmpty()) return "";
        byte[] pending = Core.pendingDesk(room + "/desk");
        if (pending != null) return namedFiles(Shell.text(pending));
        Vault.Opened current = Vault.opened(room + "/desk");
        if (current.state() == Vault.State.DAMAGED) return damagedDesk(room + "/desk");
        if (current.state() == Vault.State.CONTENT) {
            String value = Shell.text(current.bytes());
            try {
                int at = value.indexOf('\n');
                if (at < 0) return damagedDesk(room + "/desk");
                new JSONObject(value.substring(0, at));
                new JSONObject(value.substring(at + 1));
            } catch (org.json.JSONException bad) { return damagedDesk(room + "/desk"); }
            return namedFiles(value);
        }
        Vault.Opened before = Vault.opened(room + "/desk.json");
        if (before.state() == Vault.State.DAMAGED) return damagedDesk(room + "/desk.json");
        if (before.state() == Vault.State.MISSING) return "";
        String old = Shell.text(before.bytes());
        try { new JSONObject(old); } catch (org.json.JSONException bad) { return damagedDesk(room + "/desk.json"); }
        String outbox = android.util.Base64.encodeToString(Vault.opened(room + "/outbox").bytes(), android.util.Base64.NO_WRAP);
        return new JSONObject(java.util.Map.of("before", old, "outbox", outbox)) + "\n";
    }

    private void select(String key, String session) {
        int generation = ++turn;
        loaded = false;
        for (Core previous : Core.all()) previous.post(20, 0, null);
        room = find(key) == null ? "" : key;
        Core.visible("");
        long handle = room.isEmpty() ? 0 : Core.near(room);
        if (!room.isEmpty()) keep();
        String selected = room;
        String welcome = Long.toUnsignedString(handle) + "\n" + seed + "-" + generation + "\n" + title(room) + "\n" + session + "\n";
        java.util.List<String> others = new java.util.ArrayList<>();
        java.util.List<String> names = new java.util.ArrayList<>();
        for (int i = 0; i < all.length(); i++) {
            String id = "c-" + all.optJSONObject(i).optString("id");
            if (!id.equals(room) && Core.near(id) != 0) {
                others.add(id);
                names.add(title(id));
            }
        }
        reading(Core.files, () -> Shell.active == this && turn == generation, () -> {
            String saved = desk(selected);
            java.util.Map<String, String> desks = new java.util.HashMap<>();
            if (!selected.isEmpty()) desks.put(selected, saved);
            if (!saved.contains("\n")) saved += "\n";
            String sheets = selected.isEmpty() ? "" : sheets(selected);
            JSONArray extra = new JSONArray();
            for (int i = 0; i < others.size(); i++) {
                String id = others.get(i);
                Core core = Core.named(id);
                if (core == null) continue;
                try {
                    desks.put(id, desk(id));
                    extra.put(new JSONObject().put("id", id).put("name", names.get(i))
                        .put("handle", new java.math.BigInteger(Long.toUnsignedString(Core.near(id))))
                        .put("desk", desks.get(id))
                        .put("sheets", sheets(id)));
                } catch (org.json.JSONException impossible) { throw new IllegalStateException(impossible); }
            }
            if (desks.keySet().stream().noneMatch(id -> Core.pendingDesk(id + "/desk") != null))
                Vault.clean(desks, System.currentTimeMillis() - 86400000L);
            byte[] data = Shell.bytes(welcome + saved + "\n" + sheets + "\n" + extra);
            runOnUiThread(() -> {
                if (Shell.active != this || turn != generation) return;
                media.close();
                view.postEvent(70, data);
                loaded = true;
                storage("open");
                if (arriving != null) { arriving.run(); arriving = null; }
                if (pendingNote != null) { note(pendingNote); pendingNote = null; }
                if (incoming != null) view.postEvent(102, Shell.bytes(incoming.id));
                appearance();
                settings();
                if (returnToSettings) { returnToSettings = false; view.postEvent(145, null); }
                for (Core core : Core.all()) if (core != Core.pending && !core.name.equals(forget)) core.post(20, 1, null);
                joined();
                if (requested != null) { openSession(requested); requested = null; }
                intent(getIntent());
                repair();
                checkAnswers();
            });
        });
    }

    void joined() {
        Core one = Core.pending;
        if (!loaded || one == null || one.paired == null) return;
        Core.pending = null;
        String name = one.paired.isEmpty() ? "Computer " + (all.length() + 1) : one.paired;
        try {
            all.put(new JSONObject().put("id", one.name.substring(2)).put("name", name));
            if (room.isEmpty()) select(one.name, "");
            else {
                keep();
                JSONObject peer = new JSONObject().put("id", one.name).put("name", name)
                    .put("handle", new java.math.BigInteger(Long.toUnsignedString(Core.near(one.name))));
                view.postEvent(134, Shell.bytes(new JSONArray().put(peer).toString()));
                view.postEvent(137, Shell.bytes(one.joining + "\n" + one.name));
                one.post(20, 1, null);
            }
        } catch (org.json.JSONException impossible) { throw new IllegalStateException(impossible); }
        one.joining = 0;
        if (!Bell.asked(this)) alerts();
    }

    void named(long n, String status) {
        Core one = Shell.which(n);
        if (one == null) return;
        if (one == Core.pending) { joined(); return; }
        String[] parts = status.split("\n", 2);
        JSONObject item = find(one.name);
        if (item == null) return;
        if (parts.length == 2 && !parts[1].isEmpty() && !parts[1].equals(item.optString("name"))) {
            try { item.put("name", parts[1]); } catch (org.json.JSONException impossible) { return; }
            keep();
            view.postEvent(71, Shell.bytes(one.name + "\n" + title(one.name)));
        }
    }

    void note(String text) {
        if (!loaded) { pendingNote = text; return; }
        choices.note(text, "OK", null);
    }


    private static final String[] faces = { "inter", "geist-sans", "atkinson-next", "jetbrains", "geist", "atkinson", "own" };
    private static final String[] fonts = { "Inter", "Geist", "AtkinsonHyperlegibleNext", "JetBrainsMono", "GeistMono", "AtkinsonHyperlegibleMono", "OpenMonoKinky" };
    private static final String[] family = { "Inter", "Geist", "Atkinson Hyperlegible", "JetBrains Mono", "Geist Mono", "Atkinson Hyperlegible Mono", "Open Mono" };

    private int face(boolean code) {
        String name = getPreferences(MODE_PRIVATE).getString(code ? "code" : "font", "");
        for (int i = code ? 3 : 0; i < faces.length; i++) if (faces[i].equals(name)) return i;
        return code ? 3 : 0;
    }

    String family(boolean code) { return fonts[face(code)]; }

    void applyLook(String result) {
        String[] parts = result.split("\n", 6);
        if (parts.length != 6) return;
        SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        String font = "inter", code = "jetbrains";
        for (int i = 0; i < faces.length; i++) {
            if (family[i].equals(parts[2])) font = faces[i];
            if (family[i].equals(parts[3])) code = faces[i];
        }
        int steps = (Integer.parseInt(parts[4]) - 100) / 5;
        boolean reload = steps != prefs.getInt("steps", 0) || !font.equals(faces[face(false)]) || !code.equals(faces[face(true)]);
        prefs.edit().putString("theme", "desktop".equals(parts[0]) ? "auto" : parts[0])
            .putBoolean("retro", Boolean.parseBoolean(parts[1])).putString("font", font)
            .putString("code", code).putInt("steps", steps).putString("config", parts[5]).apply();
        if (reload) { returnToSettings = true; recreate(); }
        else appearance();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("settings", returnToSettings);
        state.putString("attach room", attachRoom);
        state.putString("attach chat", attachChat);
        state.putParcelable("shot", shot);
    }

    void settings() {
        if (!loaded) return;
        try {
            JSONObject data = new JSONObject().put("alerts", Bell.asked(this))
                .put("hidden", !Bell.prefs(this).getBoolean("names", true))
                .put("issue", Tones.problem(this));
            for (String key : new String[] { "needs", "finished", "failed" }) data.put(key, Tones.choice(this, key));
            view.postEvent(141, Shell.bytes(Newer.status(data)));
        } catch (org.json.JSONException impossible) { throw new IllegalStateException(impossible); }
    }

    void change(String action) {
        String[] parts = action.split(" ", 2);
        if (parts.length != 2) return;
        boolean enable = parts[1].equals("on");
        switch (parts[0]) {
            case "alerts" -> {
                if (enable) alerts();
                else Bell.choose(this, false, Bell.prefs(this).getBoolean("names", true));
            }
            case "hidden" -> Bell.choose(this, true, !enable);
            case "test" -> Bell.test(this);
            case "fix" -> Tones.fix(this);
            case "needs", "finished", "failed" -> Tones.choose(this, parts[0], parts[1]);
            case "update" -> Newer.look(true);
            case "auto" -> { if (Measure.PUBLISHED) Newer.looks(enable); }
        }
        settings();
    }

    private void appearance() {
        String theme = getPreferences(MODE_PRIVATE).getString("theme", "dark");
        if ("auto".equals(theme)) theme = "desktop";
        String system = (getResources().getConfiguration().uiMode & 48) == 32 ? "dark" : "light";
        SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        view.postEvent(87, Shell.bytes(theme + "\n" + (prefs.getBoolean("retro", false) ? "on" : "off") + "\n"
            + family[face(false)] + "\n" + family[face(true)] + "\n" + (100 + 5 * prefs.getInt("steps", 0))
            + "\n" + system + "\n" + prefs.getString("config", "")));
    }

    static boolean sizeChanged(Configuration before, Configuration now) {
        return before.densityDpi != now.densityDpi || before.fontScale != now.fontScale;
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (view != null && sizeChanged(display, config)) { view.postEvent(135, null); return; }
        if (restored) appearance();
    }

    void icons(boolean dark) {
        int flag = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        View decor = getWindow().getDecorView();
        decor.setSystemUiVisibility(dark ? decor.getSystemUiVisibility() & ~flag : decor.getSystemUiVisibility() | flag);
    }

    void rename(String change) {
        String[] parts = change.split("\n", 2);
        if (parts.length != 2) return;
        String key = parts[0].isEmpty() ? room : parts[0];
        JSONObject one = find(key);
        String alias = parts[1].replace('\n', ' ').trim();
        if (alias.isEmpty() || one == null) return;
        try { one.put("alias", alias); } catch (org.json.JSONException impossible) { return; }
        keep();
        view.postEvent(71, Shell.bytes(key + "\n" + title(key)));
    }

    void forgetComputer(String key) {
        if (find(key) == null) return;
        for (int i = all.length() - 1; i >= 0; i--) if (key.equals("c-" + all.optJSONObject(i).optString("id"))) all.remove(i);
        String next = find(room) != null ? room : all.length() == 0 ? "" : "c-" + all.optJSONObject(0).optString("id");
        forget = key;
        select(next, "");
        keep();
    }

    private String attachRoom, attachChat;
    private android.net.Uri shot;

    void attach(String where, String chat) {
        attachRoom = where;
        attachChat = chat;
        android.content.ClipboardManager clipboard = getSystemService(android.content.ClipboardManager.class);
        android.content.ClipDescription description = clipboard.getPrimaryClipDescription();
        java.util.LinkedHashMap<String, Runnable> ways = new java.util.LinkedHashMap<>();
        ways.put("photos", this::photos);
        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) ways.put("camera", this::shoot);
        ways.put("files", () -> choose(documents("*/*")));
        if (description != null && description.hasMimeType("image/*")) ways.put("paste", () -> {
            android.content.ClipData data = clipboard.getPrimaryClip();
            if (data == null || data.getItemCount() == 0) return;
            android.net.Uri uri = data.getItemAt(0).getUri();
            if (uri != null && "content".equals(uri.getScheme())) receive(where, chat, java.util.List.of(uri), "");
        });
        choices.ways(ways);
    }

    private static Intent documents(String type) {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
    }

    private void choose(Intent picker) {
        try { startActivityForResult(picker, 85); }
        catch (android.content.ActivityNotFoundException missing) { note("There is no app for this on this phone."); }
    }

    private void photos() {
        if (Build.VERSION.SDK_INT < 33) { choose(documents("image/*")); return; }
        choose(new Intent(android.provider.MediaStore.ACTION_PICK_IMAGES).setType("image/*")
                .putExtra(android.provider.MediaStore.EXTRA_PICK_IMAGES_MAX, Math.min(shareMost(), android.provider.MediaStore.getPickImagesMaxLimit())));
    }

    private void shoot() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.CAMERA }, SHOOT);
            return;
        }
        shot = SharedFiles.shot(this);
        if (shot == null) { note("There is no room for a photo."); return; }
        Intent camera = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).putExtra(android.provider.MediaStore.EXTRA_OUTPUT, shot)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        camera.setClipData(android.content.ClipData.newRawUri("", shot));
        try { startActivityForResult(camera, SHOOT); }
        catch (RuntimeException missing) { note("There is no camera app on this phone."); }
    }

    private static native byte[] webBytes(java.io.InputStream in);
    private String webRequest, webRoom;

    void chooseWebFile(String request) {
        if (webRequest != null) return;
        webRequest = request;
        webRoom = room;
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 117);
        } catch (android.content.ActivityNotFoundException missing) {
            webRequest = null;
            note("There is no file picker on this phone.");
        }
    }

    private void webFile(String request, String computer, android.net.Uri uri) {
        if (request == null || uri == null || !"content".equals(uri.getScheme())) return;
        files.execute(() -> {
            String name = "file";
            byte[] data = new byte[0];
            try (android.database.Cursor row = getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null);
                 java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                if (row != null && row.moveToFirst() && !row.isNull(0)) name = row.getString(0).replaceAll("[/\\\\\\p{Cntrl}\"]", "_");
                if (name.trim().isEmpty() || ".".equals(name) || "..".equals(name)) name = "file";
                byte[] read = in == null ? null : webBytes(in);
                if (read != null) data = read;
            } catch (Exception unreadable) { data = new byte[0]; }
            byte[] header = Shell.bytes(request + "\n" + name + "\0");
            byte[] reply = ByteBuffer.allocate(header.length + data.length).put(header).put(data).array();
            runOnUiThread(() -> { if (!isDestroyed() && room.equals(computer)) view.postEvent(117, reply); });
        });
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 117) {
            String key = webRequest;
            webRequest = null;
            if (result == RESULT_OK && data != null) webFile(key, webRoom, data.getData());
            return;
        }
        if (request == SHOOT) {
            if (result == RESULT_OK && shot != null && attachRoom != null) arrives(java.util.List.of(shot));
            return;
        }
        if (request != 85 || result != RESULT_OK || data == null || attachRoom == null) return;
        java.util.List<android.net.Uri> picked = selection(data);
        if (!picked.isEmpty() && shareCount(picked.size())) arrives(picked);
    }

    private Runnable arriving;

    private void arrives(java.util.List<android.net.Uri> all) {
        String where = attachRoom, chat = attachChat;
        Runnable takes = () -> receive(where, chat, all, "");
        if (loaded) takes.run(); else arriving = takes;
    }

    static java.util.List<android.net.Uri> selection(Intent data) {
        android.content.ClipData items = data.getClipData();
        java.util.List<android.net.Uri> picked = new java.util.ArrayList<>();
        int count = items == null ? 1 : items.getItemCount();
        for (int i = 0; i < count; i++) {
            android.net.Uri uri = items == null ? data.getData() : items.getItemAt(i).getUri();
            if (uri != null && "content".equals(uri.getScheme())) picked.add(uri);
        }
        return picked;
    }

    private String fileName(android.net.Uri uri) {
        try (android.database.Cursor row = getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (row != null && row.moveToFirst() && !row.isNull(0)) {
                String name = row.getString(0).replace('/', '_').replace('\n','_').replace('\r','_');
                if (!name.trim().isEmpty() && !".".equals(name) && !"..".equals(name)) return name;
            }
        } catch (RuntimeException unavailable) { }
        return "file";
    }

    public static void inputFault(Throwable error) { Shell.fault("Keyboard", error); }

    public static void thumbnail(String key, java.util.function.Consumer<android.graphics.Bitmap> show) {
        files.execute(() -> {
            byte[] data = Vault.cached(key);
            android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length, options);
            if (options.outWidth < 1 || options.outHeight < 1) return;
            options.inJustDecodeBounds = false;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 144) options.inSampleSize *= 2;
            show.accept(android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length, options));
        });
    }

    public static boolean keyboardImage(BloodView sender, String where, String chat, android.view.inputmethod.InputContentInfo image, boolean grant) {
        Blud on = Shell.active;
        return on != null && on.view == sender && on.takeImage(where, chat, image, grant);
    }

    private boolean takeImage(String where, String chat, android.view.inputmethod.InputContentInfo image, boolean grant) {
        if (find(where) == null) return false;
        try {
            if (grant) image.requestPermission();
        } catch (RuntimeException denied) { inputFault(denied); return false; }
        try {
            receive(where, chat, java.util.List.of(image.getContentUri()), "");
            return true;
        } finally {
            if (grant) files.execute(() -> {
                try { image.releasePermission(); } catch (RuntimeException denied) { inputFault(denied); }
            });
        }
    }

    private void receive(String where, String chat, java.util.Collection<android.net.Uri> uris, String text) {
        if (find(where) == null) return;
        JSONArray parts = new JSONArray().put(chat).put(text);
        for (int i = 0; i < uris.size(); i++) parts.put("file-" + UUID.randomUUID() + "@" + where + "/file");
        view.postEvent(103, Shell.bytes(parts.toString()));
        int i = 2;
        for (android.net.Uri uri : uris) {
            String path = parts.optString(i++);
            files.execute(() -> copy(where, path, uri));
        }
    }

    private void copy(String where, String path, android.net.Uri uri) {
        String name = fileName(uri);
        try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null || !Vault.putFile(where + "/" + path.substring(0, path.indexOf('/')), name, in)) throw new java.io.IOException();
        } catch (Exception problem) { Shell.send(Shell.STORAGE, "Cannot read this file or it exceeds 32 MB"); }
        runOnUiThread(() -> {
            Blud on = Shell.active;
            if (on != null) on.view.postEvent(127, Shell.bytes(path + "\n" + name));
        });
    }

    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (scanning && event.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == android.view.KeyEvent.ACTION_UP) Scan.cancel();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    void scanned(String value) {
        if (!scanning) return;
        scanning = false;
        Scan.close();
        view.postEvent(144, Shell.bytes(value));
    }

    void pair(long serial, String value) {
        int at = value.indexOf('\n');
        if (at < 0) { view.postEvent(131, Shell.bytes(Long.toString(serial))); return; }
        String key = value.substring(0, at);
        Core core = null;
        if ("-".equals(key)) {
            String id = "c-" + UUID.randomUUID();
            if (Core.beginPairing() && Vault.inside(id).mkdir()) {
                if (Core.near(id) == 0) Core.drop(id);
                else core = Core.pending = Core.named(id);
            }
        } else {
            if (key.isEmpty()) key = room;
            if (find(key) != null) core = Core.named(key);
        }
        if (core == null) {
            view.postEvent(131, Shell.bytes(Long.toString(serial)));
            return;
        }
        for (Core other : Core.all()) if (other.joining == serial) other.joining = 0;
        core.joining = serial;
        core.post(19, serial, Shell.bytes(value.substring(at + 1)));
    }

    void stopPairing(long serial) {
        for (Core core : Core.all()) if (core.joining == serial && (core != Core.pending || core.paired == null)) {
            core.joining = 0;
            if (core == Core.pending) Core.drop(core.name);
            else core.post(27, serial, null);
        }
    }

    void confirm(long n, String ways) {
        Core core = Shell.which(n);
        if (core == null) return;
        choices.confirm("Connect to these addresses?", ways, "Connect", () -> core.post(21, 1, null), () -> core.post(21, 0, null));
    }
}
