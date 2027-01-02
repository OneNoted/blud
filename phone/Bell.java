package io.github.onenoted.blud;

import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.app.RemoteInput;
import android.net.Uri;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class Bell extends BroadcastReceiver {
    static final String OPEN = "io.github.onenoted.blud.OPEN", PRESS = "io.github.onenoted.blud.PRESS", AWAY = "io.github.onenoted.blud.AWAY";
    static final int WATCH = 1;
    private static final String WORKING = "working", TEST = "test", WHAT = "what";
    private static final int EVENT = 2, LOST = 3;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static long board;
    private static native long create();
    private static native int update(long board, String room, long item);
    private static native void remove(long board, String room);
    private static native String summary(long board, Context context, boolean hidden);
    private static native String display(long board, Context context, boolean names, boolean locked, boolean seen, String reading, String active, long now);
    private static native void refused(long board, String tag, long now, boolean disabled);
    private static native void channelsChanged(long board);
    private static native boolean schedule(long board, long when);
    private static native void woke(long board);
    private static native boolean cancel(long board, String tag, String removed, String session, String reading);

    static SharedPreferences prefs(Context on) { return on.getSharedPreferences("bell", 0); }

    static boolean asked(Context on) { return prefs(on).getBoolean("on", false); }

    static boolean may(Context on) {
        return asked(on) && on.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    private static Set<String> marks(Context on, String list) { return new HashSet<>(prefs(on).getStringSet(list, Set.of())); }

    private static void mark(Context on, String list, Set<String> all) { prefs(on).edit().putStringSet(list, all).apply(); }

    static boolean gone(Context on, String core) { return marks(on, "gone").contains(core); }

    static synchronized long since(Context on) {
        if (!asked(on)) return 0;
        long at = prefs(on).getLong("since", 0);
        if (at == 0) {
            at = System.currentTimeMillis();
            prefs(on).edit().putLong("since", at).commit();
        }
        return at;
    }

    static void begin(Context on) {
        board = create();
        SharedPreferences.Editor old = prefs(on).edit();
        for (String key : prefs(on).getAll().keySet()) if (key.startsWith("thread:")) old.remove(key);
        old.apply();
        IntentFilter wants = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        wants.addAction(Intent.ACTION_SCREEN_ON);
        wants.addAction(Intent.ACTION_USER_PRESENT);
        wants.addAction(NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED);
        wants.addAction(NotificationManager.ACTION_NOTIFICATION_CHANNEL_GROUP_BLOCK_STATE_CHANGED);
        wants.addAction(NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED);
        wants.addAction(Intent.ACTION_TIME_CHANGED);
        wants.addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED);
        on.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent said) {
                if (NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED.equals(said.getAction())
                        || NotificationManager.ACTION_NOTIFICATION_CHANNEL_GROUP_BLOCK_STATE_CHANGED.equals(said.getAction())
                        || NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED.equals(said.getAction())) channelsChanged(board);
                for (Core one : Core.all()) one.post(Core.CLOCK, 0, null);
                Core.focus();
                if (asked(on) && !Watch.runs) Check.glance();
            }
        }, wants);
    }

    static void choose(Context on, boolean rings, boolean names) {
        SharedPreferences.Editor change = prefs(on).edit().putBoolean("on", rings).putBoolean("names", names);
        if (!rings) change.remove("since").remove(TEST);
        else if (!asked(on)) change.putLong("since", System.currentTimeMillis());
        change.commit();
        Core.rung(rings);
        Watch.ensure(on);
        if (rings) Check.glance();
        else {
            on.getSystemService(NotificationManager.class).cancelAll();
            remove(board, "");
        }
        soon(0);
    }

    static void channels(Context on) {
        NotificationChannel working = new NotificationChannel(WORKING, "working", NotificationManager.IMPORTANCE_MIN);
        working.setDescription("one quiet line while listening");
        working.setShowBadge(false);
        on.getSystemService(NotificationManager.class).createNotificationChannel(working);
        Tones.refresh(on);
    }

    private static boolean names(Context on) { return prefs(on).getBoolean("names", true); }

    static boolean shut(Context on) {
        KeyguardManager guard = on.getSystemService(KeyguardManager.class);
        return guard.isKeyguardLocked() || !on.getSystemService(PowerManager.class).isInteractive();
    }

    private static Notification.Builder plain(Context on, String channel) {
        return new Notification.Builder(on, channel).setSmallIcon(R.drawable.bell).setColor(0xffdc1f3a);
    }

    private static Notification.Builder base(Context on, String channel) {
        Notification.Builder made = plain(on, channel);
        if (names(on)) return made.setVisibility(Notification.VISIBILITY_PUBLIC);
        return made.setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(plain(on, channel)
                .setContentTitle("blud").setContentText("unlock to read").setVisibility(Notification.VISIBILITY_PUBLIC).build());
    }

    private static Uri identity(String core, String key, String act) {
        return new Uri.Builder().scheme("blud").authority("notification").appendPath(core).appendPath(key).appendPath(act).build();
    }

    private static PendingIntent open(Context on, String core, String session) {
        Intent to = new Intent(on, Blud.class).setAction(OPEN).setData(identity(core, session, "open")).putExtra("core", core).putExtra("session", session).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(on, ("open " + core + session).hashCode(), to, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent enter(Context on) {
        Intent to = new Intent(on, Blud.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(on, 0, to, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent action(Context on, String core, String key, String act, String session) {
        Intent to = new Intent(on, Bell.class).setAction(act.equals("away") ? AWAY : PRESS)
                .setData(identity(core, key, act)).putExtra("core", core).putExtra("key", key).putExtra("act", act).putExtra("session", session);
        int flags = act.equals("reply") ? PendingIntent.FLAG_MUTABLE : PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(on, 0, to, PendingIntent.FLAG_UPDATE_CURRENT | flags);
    }

    private static Notification.Action press(Context on, String core, String key, String session, String act, String label) {
        Notification.Action.Builder made = new Notification.Action.Builder((Icon)null, label, action(on, core, key, act, session));
        if (act.equals("reply")) made.addRemoteInput(new RemoteInput.Builder("reply").setLabel("reply").build());
        if (Build.VERSION.SDK_INT >= 31) made.setAuthenticationRequired(true);
        return made.build();
    }

    private static void receipt(String core, String key, boolean dismiss) {
        if (core.isEmpty()) {
            prefs(Core.on).edit().remove(TEST).commit();
            return;
        }
        Core one = Core.named(core);
        if (one != null) one.post(Core.RECEIPT, dismiss ? 1 : 0, key.getBytes(StandardCharsets.UTF_8));
    }

    @Override public void onReceive(Context context, Intent asked) {
        if (!asked(context)) return;
        Core.ready(context);
        String action = asked.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            Watch.ensure(Core.on);
            Check.glance();
            soon(0);
            return;
        }
        if (TEST.equals(action)) {
            soon(0);
            return;
        }
        String core = asked.getStringExtra("core"), key = asked.getStringExtra("key");
        if (core == null || key == null) return;
        boolean away = AWAY.equals(action);
        if (core.isEmpty()) { receipt(core, key, true); return; }
        if (!away && !PRESS.equals(action)) return;
        String act = asked.getStringExtra("act");
        Bundle input = RemoteInput.getResultsFromIntent(asked);
        String text = input == null ? "" : input.getCharSequence("reply", "").toString();
        if (!away && (act == null || act.equals("reply") && text.trim().isEmpty())) return;
        String session = asked.getStringExtra("session");
        String words = new JSONObject(Map.of("key", key, "act", act, "text", text, "session", session == null ? "" : session)).toString();
        PendingResult late = goAsync();
        new Thread(() -> {
            boolean posted = false;
            try {
                if (!Vault.inside(core).isDirectory() || Core.near(core) == 0) return;
                Core one = Core.named(core);
                if (one == null) return;
                if (away) receipt(core, key, true);
                else Check.press(context, one, words.getBytes(StandardCharsets.UTF_8));
                main.postDelayed(late::finish, away ? 1200 : 4500);
                posted = true;
            } finally { if (!posted) late.finish(); }
        }, "press").start();
    }

    static String quiet() { return summary(board, Core.on, !names(Core.on) && shut(Core.on)); }

    static Notification watching(Context on, String said) {
        String[] parts = said.split("\n", 2);
        Notification.Builder made = base(on, WORKING).setContentTitle(parts[0]).setContentText(parts[1]).setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true).setContentIntent(enter(on));
        if (Build.VERSION.SDK_INT >= 31) made.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return made.build();
    }

    private static boolean publish(int id, long item) {
        long through = Check.through(Core.byId(id));
        return main.post(() -> {
            Core core = Core.byId(id);
            int flags = update(board, core == null ? null : core.name, item);
            if (core == null) return;
            core.told((flags & 1) != 0, (flags & 2) != 0);
            if ((flags & 4) == 0 && gone(Core.on, core.name)) {
                Set<String> all = marks(Core.on, "gone");
                all.remove(core.name);
                mark(Core.on, "gone", all);
            }
            if ((flags & 8) != 0) Check.heard(core.name, through);
            soon(0);
        });
    }

    static void forget(Context on, String core) {
        main.post(() -> {
            remove(board, core);
            NotificationManager desk = on.getSystemService(NotificationManager.class);
            for (StatusBarNotification old : desk.getActiveNotifications())
                if (old.getTag() != null && cancel(board, old.getTag(), core, null, null)) desk.cancel(old.getTag(), old.getId());
            soon(0);
        });
    }

    private static final Runnable look = () -> { woke(board); show(); };

    static void refresh() { channelsChanged(board); soon(0); }

    static void soon(long wait) {
        if (Looper.myLooper() != main.getLooper()) { main.post(() -> soon(wait)); return; }
        long when = SystemClock.uptimeMillis() + wait;
        if (!schedule(board, when)) return;
        main.removeCallbacks(look);
        main.postAtTime(look, when);
    }

    static void test(Context on) {
        if (!may(on)) {
            Shell.send(Shell.STORAGE, "Allow notifications in Android first");
            return;
        }
        if (testKind(on).isEmpty()) {
            Shell.send(Shell.STORAGE, "Turn on an alert first");
            return;
        }
        long at = System.currentTimeMillis() + 10_000;
        prefs(on).edit().putLong(TEST, at).commit();
        PendingIntent alarm = PendingIntent.getBroadcast(on, 0, new Intent(on, Bell.class).setAction(TEST), PendingIntent.FLAG_IMMUTABLE);
        on.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm);
        soon(10_000);
        Shell.send(Shell.STORAGE, "Lock your phone, the test rings in 10 seconds");
    }

    private static String testKind(Context on) {
        for (String k : new String[] { "finished", "needs", "failed" }) {
            String id = Tones.forEvent(on, k, "", "", "");
            if (id != null && !id.isEmpty()) return k;
        }
        return "";
    }

    private static void show() {
        Context on = Core.on;
        if (on == null) return;
        if (!may(on)) {
            Watch.stop(on);
            return;
        }
        NotificationManager desk = on.getSystemService(NotificationManager.class);
        Map<String, StatusBarNotification> up = new HashMap<>();
        for (StatusBarNotification old : desk.getActiveNotifications()) if (old.getTag() != null) up.put(old.getTag(), old);
        Set<String> keep = new HashSet<>();
        String reading = Core.seen && !shut(on) ? Core.visible : "";
        try {
            JSONObject active = new JSONObject();
            for (var entry : up.entrySet()) active.put(entry.getKey(), entry.getValue().getNotification().extras.getString(WHAT, ""));
            JSONObject plan = new JSONObject(display(board, on, names(on), shut(on), Core.seen, reading, active.toString(), SystemClock.elapsedRealtime()));
            long after = plan.getLong("after");
            if (after > 0) soon(after);
            JSONArray alerts = plan.getJSONArray("events");
            for (int i = 0; i < alerts.length(); i++) {
                JSONObject one = alerts.getJSONObject(i), event = one.getJSONObject("event");
                String core = one.getString("core"), tag = one.getString("tag");
                keep.add(tag);
                if (one.getBoolean("receipt")) receipt(core, event.getString("key"), false);
                if (one.getBoolean("post")) post(on, desk, core, tag, event, up.get(tag), one.getString("what"));
            }
            JSONArray lost = plan.getJSONArray("lost");
            for (int i = 0; i < lost.length(); i++) {
                JSONObject loss = lost.getJSONObject(i), said = loss.getJSONObject("caption");
                String core = loss.getString("core");
                boolean gone = loss.getBoolean("gone");
                String tag = "lost " + core + " " + (gone ? "gone" : "silent");
                keep.add(tag);
                if (!loss.getBoolean("show") || gone && gone(on, core)) continue;
                if (gone) {
                    Set<String> all = marks(on, "gone");
                    all.add(core);
                    mark(on, "gone", all);
                }
                String text = said.getString("text");
                desk.notify(tag, LOST, base(on, WORKING).setContentTitle(said.getString("head")).setContentText(text)
                        .setStyle(new Notification.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(enter(on)).build());
            }
        } catch (JSONException bad) { throw new IllegalStateException(bad); }
        long test = prefs(on).getLong(TEST, 0);
        if (test == 0) {
            for (StatusBarNotification old : up.values()) if (old.getTag().startsWith("test ")) test = old.getNotification().when;
        }
        if (test > 0) {
            long left = test - System.currentTimeMillis();
            if (left > 0) soon(left);
            else {
                String kind = testKind(on);
                JSONObject e = new JSONObject(Map.of("kind", kind, "key", TEST, "title", "test notification", "text", "blud is listening", "at", test, "read", true));
                String tag = "test " + test;
                if (!kind.isEmpty()) post(on, desk, "", tag, e, up.get(tag), e.toString());
            }
        }
        for (StatusBarNotification old : up.values()) {
            String tag = old.getTag();
            if (tag.startsWith("test ")) {
                if (!tag.equals("test " + test)) desk.cancel(tag, EVENT);
                continue;
            }
            if (keep.contains(tag)) continue;
            if (cancel(board, tag, null, old.getNotification().extras.getString("session", ""), reading)) desk.cancel(tag, old.getId());
        }
        if (Watch.runs) Watch.start(on);
    }

    private static void post(Context on, NotificationManager desk, String core, String tag, JSONObject e, StatusBarNotification old, String what) {
        String kind = e.optString("kind"), session = e.optString("session"), key = e.optString("key");
        String channel = Tones.forEvent(on, kind, Blud.look(on).getString("config", ""), core, e.optString("root", session));
        if (channel == null) {
            refused(board, tag, SystemClock.elapsedRealtime(), false);
            return;
        }
        if (channel.isEmpty()) {
            if (old != null) desk.cancel(tag, EVENT);
            receipt(core, key, true);
            return;
        }
        NotificationChannel c = desk.getNotificationChannel(channel);
        if (c == null || c.getImportance() == NotificationManager.IMPORTANCE_NONE) {
            refused(board, tag, SystemClock.elapsedRealtime(), true);
            return;
        }
        JSONArray actions = e.optJSONArray("actions");
        String text = e.optString("text");
        if (old != null && what.equals(old.getNotification().extras.getString(WHAT))) return;
        Bundle extras = new Bundle();
        extras.putString(WHAT, what);
        extras.putString("session", session);
        PendingIntent enter = core.isEmpty() ? enter(on) : open(on, core, session);
        Notification.Builder made = base(on, channel).setContentTitle(e.optString("title")).setSubText(e.optString("state"))
                .setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setExtras(extras)
                .setCategory(Notification.CATEGORY_MESSAGE).setAutoCancel(true).setOnlyAlertOnce(true)
                .setContentIntent(enter).setDeleteIntent(action(on, core, key, "away", session));
        if (e.optLong("at") > 0) made.setWhen(e.optLong("at")).setShowWhen(true);
        for (int i = 0; actions != null && i < actions.length(); i++) {
            JSONObject button = actions.optJSONObject(i);
            String act = button.optString("act"), label = button.optString("label");
            made.addAction(act.equals("open") ? new Notification.Action.Builder((Icon)null, label, enter).build() : press(on, core, key, session, act, label));
        }
        try {
            desk.notify(tag, EVENT, made.build());
        } catch (RuntimeException refused) {
            Shell.fault("NotificationManager.notify", refused);
            refused(board, tag, SystemClock.elapsedRealtime(), false);
        }
    }
}
