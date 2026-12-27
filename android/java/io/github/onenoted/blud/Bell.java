package io.github.onenoted.blud;

import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.app.RemoteInput;
import android.net.Uri;
import android.widget.Toast;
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
import android.text.format.DateFormat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Bell extends BroadcastReceiver {
    static final String OPEN = "io.github.onenoted.blud.OPEN", PRESS = "io.github.onenoted.blud.PRESS", AWAY = "io.github.onenoted.blud.AWAY";
    static final int WATCH = 1;
    private static final String WORKING = "working", TEST = "test", WHAT = "what";
    private static final int EVENT = 2, LOST = 3;
    private static final long CALM = 400, SHOWS_AFTER = 1_200, READS_FOR = 2_500;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Map<String, JSONObject> heard = new LinkedHashMap<>();
    private static final Set<String> lost = new HashSet<>();
    private static final Map<String, Long> retry = new HashMap<>(), unread = new HashMap<>();
    private static long due = Long.MAX_VALUE, shown;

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
        IntentFilter wants = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        wants.addAction(Intent.ACTION_SCREEN_ON);
        wants.addAction(Intent.ACTION_USER_PRESENT);
        wants.addAction(Intent.ACTION_TIME_CHANGED);
        wants.addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED);
        on.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent said) {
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
            heard.clear();
            lost.clear();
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
        Intent to = new Intent(on, MainActivity.class).setAction(OPEN).setData(identity(core, session, "open")).putExtra("core", core).putExtra("session", session).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(on, ("open " + core + session).hashCode(), to, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent enter(Context on) {
        Intent to = new Intent(on, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(on, 0, to, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent action(Context on, String core, String key, String act) {
        Intent to = new Intent(on, Bell.class).setAction(act.equals("away") ? AWAY : PRESS)
                .setData(identity(core, key, act)).putExtra("core", core).putExtra("key", key).putExtra("act", act);
        int flags = act.equals("reply") ? PendingIntent.FLAG_MUTABLE : PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(on, 0, to, PendingIntent.FLAG_UPDATE_CURRENT | flags);
    }

    private static Notification.Action press(Context on, String core, String key, String act, String label) {
        Notification.Action.Builder made = new Notification.Action.Builder((Icon)null, label, action(on, core, key, act));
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
        String words = new JSONObject(Map.of("key", key, "act", act, "text", text)).toString();
        PendingResult late = goAsync();
        new Thread(() -> {
            boolean posted = false;
            try {
                if (!Vault.inside(core).isDirectory() || Core.near(core) == 0) return;
                Core one = Core.named(core);
                if (one == null) return;
                if (away) receipt(core, key, true);
                else {
                    one.post(Core.PRESS, 0, words.getBytes(StandardCharsets.UTF_8));
                    Check.deliver(context, core, true);
                }
                main.postDelayed(late::finish, away ? 1200 : 4500);
                posted = true;
            } finally { if (!posted) late.finish(); }
        }, "press").start();
    }

    private static String clock(long at) { return DateFormat.getTimeFormat(Core.on).format(new Date(at)); }

    private static Tally.One one(String core, JSONObject now) {
        JSONArray needs = now.optJSONArray("needs");
        return new Tally.One(core, now.optString("name"), now.optBoolean("live"), now.optBoolean("fresh"), now.optBoolean("holds"), now.optBoolean("quit"), now.optBoolean("gone"), now.optBoolean("sleeps"),
                now.optString("trouble"), now.optLong("since"), now.optInt("working"), needs == null ? 0 : needs.length(), now.optInt("unsent"), now.optString("titles"));
    }

    static Tally.Said quiet() {
        if (!names(Core.on) && shut(Core.on)) return new Tally.Said("blud is listening", "");
        List<Tally.One> all = new ArrayList<>();
        for (Map.Entry<String, JSONObject> each : heard.entrySet()) all.add(one(each.getKey(), each.getValue()));
        return Tally.quiet(all, Bell::clock);
    }

    static Notification watching(Context on, Tally.Said said) {
        Notification.Builder made = base(on, WORKING).setContentTitle(said.head()).setContentText(said.text()).setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true).setContentIntent(enter(on));
        if (Build.VERSION.SDK_INT >= 31) made.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return made.build();
    }

    static void ring(Core core, String said) {
        JSONObject now;
        try { now = new JSONObject(said); } catch (JSONException odd) { return; }
        main.post(() -> {
            if (Core.named(core.name) != core) return;
            if (now.optBoolean("seen")) heard.remove(core.name);
            else heard.put(core.name, now);
            core.told(now.optBoolean("holds"), now.optBoolean("quit"));
            boolean gone = now.optBoolean("gone");
            if (gone(Core.on, core.name) && !gone) {
                Set<String> all = marks(Core.on, "gone");
                all.remove(core.name);
                mark(Core.on, "gone", all);
            }
            soon(0);
            Check.heard(core, now);
        });
    }

    static void forget(Context on, String core) {
        main.post(() -> {
            heard.remove(core);
            NotificationManager desk = on.getSystemService(NotificationManager.class);
            for (StatusBarNotification old : desk.getActiveNotifications()) if (old.getTag() != null && Tally.core(old.getTag()).equals(core)) desk.cancel(old.getTag(), old.getId());
            soon(0);
        });
    }

    private static final Runnable look = () -> {
        due = Long.MAX_VALUE;
        shown = SystemClock.uptimeMillis();
        show();
    };

    static void soon(long wait) {
        main.post(() -> {
            long at = Math.max(SystemClock.uptimeMillis() + wait, shown + CALM);
            if (at >= due) return;
            due = at;
            main.removeCallbacks(look);
            main.postAtTime(look, at);
        });
    }

    private static void lost(Context on, NotificationManager desk, String core, Tally.One sum, Set<String> keep) {
        Tally.Said said = Tally.lost(sum, Bell::clock);
        String tag = "lost " + core + " " + (sum.gone() ? "gone" : "silent");
        if (said == null) {
            if (sum.live()) lost.removeIf(one -> one.startsWith("lost " + core + " "));
            return;
        }
        keep.add(tag);
        if (Core.looked(core) || (sum.gone() && gone(on, core)) || !lost.add(tag)) return;
        if (sum.gone()) {
            Set<String> all = marks(on, "gone");
            all.add(core);
            mark(on, "gone", all);
        }
        if (!names(on)) said = new Tally.Said("blud lost a connection", "open blud to check");
        desk.notify(tag, LOST, base(on, WORKING).setContentTitle(said.head()).setContentText(said.text()).setStyle(new Notification.BigTextStyle().bigText(said.text())).setAutoCancel(true).setContentIntent(enter(on)).build());
    }

    static void test(Context on) {
        if (!may(on)) {
            Toast.makeText(on, "allow notifications in android first", Toast.LENGTH_LONG).show();
            return;
        }
        if (testKind(on).isEmpty()) {
            Toast.makeText(on, "turn on an alert first", Toast.LENGTH_LONG).show();
            return;
        }
        long at = System.currentTimeMillis() + 10_000;
        prefs(on).edit().putLong(TEST, at).commit();
        PendingIntent alarm = PendingIntent.getBroadcast(on, 0, new Intent(on, Bell.class).setAction(TEST), PendingIntent.FLAG_IMMUTABLE);
        on.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm);
        soon(10_000);
        Toast.makeText(on, "lock your phone. the test rings in 10 seconds", Toast.LENGTH_LONG).show();
    }

    private static String testKind(Context on) {
        for (String k : new String[] { "finished", "needs", "failed" }) {
            if (!Tones.forEvent(on, k, "", "").isEmpty()) return k;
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
        int count = 0;
        for (Map.Entry<String, JSONObject> each : heard.entrySet()) {
            String core = each.getKey();
            JSONObject now = each.getValue();
            for (String group : new String[] { "needs", "done" }) {
                JSONArray all = now.optJSONArray(group);
                for (int i = 0; all != null && i < all.length(); i++) {
                    JSONObject e = all.optJSONObject(i);
                    if (e == null || e.optBoolean("sending") || Core.reading(core, e.optString("session"))) continue;
                    String tag = "event " + core + " " + e.optString("key");
                    keep.add(tag);
                    if (count >= 4) { soon(SHOWS_AFTER); continue; }
                    if (post(on, desk, core, tag, e, up.get(tag))) count++;
                }
            }
            lost(on, desk, core, one(core, now), keep);
        }
        long test = prefs(on).getLong(TEST, 0);
        if (test == 0) {
            for (StatusBarNotification old : up.values()) if (old.getTag().startsWith("test ")) test = old.getNotification().when;
        }
        if (test > 0) {
            long left = test - System.currentTimeMillis();
            if (left > 0) soon(left);
            else {
                String kind = testKind(on);
                JSONObject e = new JSONObject(Map.of("kind", kind, "key", TEST, "title", "test notification", "says", "blud is listening", "at", test, "read", true));
                String tag = "test " + test;
                if (!kind.isEmpty()) post(on, desk, "", tag, e, up.get(tag));
            }
        }
        for (StatusBarNotification old : up.values()) {
            String tag = old.getTag(), core = Tally.core(tag);
            if (tag.startsWith("test ")) {
                if (!tag.equals("test " + test)) desk.cancel(tag, EVENT);
                continue;
            }
            if (keep.contains(tag)) continue;
            JSONObject now = heard.get(core);
            if (Tally.clear(tag, now != null && now.optBoolean("fresh"), now != null && now.optBoolean("live"), Core.reading(core, old.getNotification().extras.getString("session", "")))) desk.cancel(tag, old.getId());
        }
        retry.keySet().retainAll(keep);
        unread.keySet().retainAll(keep);
        if (Watch.runs) Watch.start(on);
    }

    private static boolean post(Context on, NotificationManager desk, String core, String tag, JSONObject e, StatusBarNotification old) {
        String kind = e.optString("kind"), session = e.optString("session"), key = e.optString("key");
        boolean known = e.optBoolean("known");
        if (old == null && known) return false;
        if (old != null && !known) receipt(core, key, false);
        String channel = Tones.forEvent(on, kind, core, session);
        if (channel.isEmpty()) {
            if (old != null) desk.cancel(tag, EVENT);
            if (!known) receipt(core, key, true);
            return false;
        }
        NotificationChannel c = desk.getNotificationChannel(channel);
        if (c == null || c.getImportance() == NotificationManager.IMPORTANCE_NONE) return false;
        long now = SystemClock.uptimeMillis();
        if (!e.optBoolean("read") && old == null) {
            long wait = unread.computeIfAbsent(tag, first -> now) + READS_FOR - now;
            if (wait > 0) { soon(wait); return false; }
        }
        JSONObject answers = e.optJSONObject("answers");
        if (answers == null) answers = new JSONObject();
        String says = e.optString("says"), words = answers.optString("words"), status = e.optString("status");
        int cut = says.indexOf(". ");
        String state = cut < 0 ? says : says.substring(0, cut);
        String text = !status.isEmpty() ? status : !words.isEmpty() ? words : cut < 0 ? says : says.substring(cut + 2);
        boolean hide = !names(on) && shut(on);
        String what = hide ? "locked" : text + "\n" + answers + "\n" + e.optString("guess") + names(on);
        if (hide) text = "unlock to read";
        if (old != null && what.equals(old.getNotification().extras.getString(WHAT))) return false;
        long wait = retry.getOrDefault(tag, 0L) - now;
        if (wait > 0) { soon(wait); return false; }
        Bundle extras = new Bundle();
        extras.putString(WHAT, what);
        extras.putString("session", session);
        PendingIntent enter = core.isEmpty() ? enter(on) : open(on, core, session);
        Notification.Builder made = base(on, channel).setContentTitle(hide ? "blud" : e.optString("title")).setSubText(hide ? "" : state)
                .setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setExtras(extras)
                .setCategory(Notification.CATEGORY_MESSAGE).setAutoCancel(true).setOnlyAlertOnce(true)
                .setContentIntent(enter).setDeleteIntent(action(on, core, key, "away"));
        if (e.optLong("at") > 0) made.setWhen(e.optLong("at")).setShowWhen(true);
        if (!hide && !core.isEmpty() && status.isEmpty()) {
            int count = 0;
            if (answers.optBoolean("buttons")) {
                made.addAction(press(on, core, key, "decline", "decline")).addAction(press(on, core, key, "accept", "approve"));
                count = 2;
            }
            JSONArray choices = answers.optJSONArray("options");
            for (int i = 0; choices != null && i < choices.length() && count < 3; i++, count++)
                made.addAction(press(on, core, key, "pick" + i, choices.optJSONObject(i).optString("label")));
            if (!e.optString("guess").isEmpty() && count < 3) {
                made.addAction(press(on, core, key, "guess", e.optString("guess")));
                count++;
            }
            if ((kind.equals("finished") || answers.optBoolean("reply")) && count < 3) {
                made.addAction(press(on, core, key, "reply", "reply"));
                count++;
            }
            if (count < 3) made.addAction(new Notification.Action.Builder((Icon)null, "open", enter).build());
        }
        try {
            desk.notify(tag, EVENT, made.build());
            retry.put(tag, now + SHOWS_AFTER);
            soon(SHOWS_AFTER);
            return true;
        } catch (RuntimeException refused) {
            Report.add("notification refused, " + refused.getClass().getName());
            retry.put(tag, now + 30_000);
            soon(30_000);
            return false;
        }
    }
}
