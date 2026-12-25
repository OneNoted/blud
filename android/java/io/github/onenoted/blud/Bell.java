package io.github.onenoted.blud;

import android.app.KeyguardManager;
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
    private static final String NEEDS = "needs", DONE = "done", WORKING = "working", LOCKED = "locked", WHAT = "what";
    private static final int NEED = 1, ENDED = 2, LOST = 3, SHUT = 4, MOST = 8, TRIES = 4;
    private static final long CALM = 400, SHOWS_AFTER = 1_200, READS_FOR = 2_500;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Map<String, JSONObject> heard = new LinkedHashMap<>();
    private static final Set<String> posted = new HashSet<>();
    private static final Map<String, Integer> tries = new HashMap<>();
    private static final Map<String, Long> unread = new HashMap<>();
    private static Set<String> behind = new HashSet<>();
    private static boolean covered;
    private static long due = Long.MAX_VALUE, shown;

    static SharedPreferences prefs(Context on) { return on.getSharedPreferences("bell", 0); }

    static boolean asked(Context on) { return prefs(on).getBoolean("on", false); }

    static boolean may(Context on) {
        return asked(on) && on.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    private static Set<String> marks(Context on, String list) { return new HashSet<>(prefs(on).getStringSet(list, Set.of())); }

    private static void mark(Context on, String list, Set<String> all) { prefs(on).edit().putStringSet(list, all).apply(); }

    static boolean gone(Context on, String core) { return marks(on, "gone").contains(core); }

    static void begin(Context on) {
        IntentFilter wants = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        wants.addAction(Intent.ACTION_SCREEN_ON);
        wants.addAction(Intent.ACTION_USER_PRESENT);
        wants.addAction(Intent.ACTION_TIME_CHANGED);
        on.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent said) {
                if (Intent.ACTION_TIME_CHANGED.equals(said.getAction())) for (Core one : Core.all()) one.post(Core.CLOCK, 0, null);
                else soon(0);
            }
        }, wants);
    }

    static void choose(Context on, boolean rings, boolean names) {
        prefs(on).edit().putBoolean("on", rings).putBoolean("names", names).apply();
        channels(on);
        Core.rung(may(on));
        if (!rings) main.post(() -> {
            on.getSystemService(NotificationManager.class).cancelAll();
            posted.clear();
            Watch.stop(on);
        });
        soon(0);
        Check.plan(on, false);
    }

    private static void channels(Context on) {
        NotificationManager desk = on.getSystemService(NotificationManager.class);
        NotificationChannel needs = new NotificationChannel(NEEDS, "needs you", NotificationManager.IMPORTANCE_HIGH);
        needs.setDescription("an agent waits for an approval or an answer");
        NotificationChannel done = new NotificationChannel(DONE, "finished", NotificationManager.IMPORTANCE_LOW);
        done.setDescription("an agent finished or failed while you were away");
        NotificationChannel working = new NotificationChannel(WORKING, "working", NotificationManager.IMPORTANCE_MIN);
        working.setDescription("one quiet line while agents work");
        working.setShowBadge(false);
        for (NotificationChannel one : new NotificationChannel[] { needs, done, working }) desk.createNotificationChannel(one);
    }

    private static boolean names(Context on) { return prefs(on).getBoolean("names", false); }

    private static boolean shut(Context on) {
        KeyguardManager guard = on.getSystemService(KeyguardManager.class);
        return guard.isDeviceSecure() && (guard.isKeyguardLocked() || !on.getSystemService(PowerManager.class).isInteractive());
    }

    private static Notification.Builder plain(Context on, String channel) {
        return new Notification.Builder(on, channel).setSmallIcon(R.drawable.bell).setColor(0xffdc1f3a);
    }

    private static Notification.Builder base(Context on, String channel) {
        return plain(on, channel).setVisibility(names(on) ? Notification.VISIBILITY_PUBLIC : Notification.VISIBILITY_SECRET);
    }

    private static void hush(Notification.Builder made, String tag) { made.setGroup(tag).setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY); }

    private static PendingIntent open(Context on, String core, String session) {
        Intent to = new Intent(on, MainActivity.class).setAction(OPEN).putExtra("core", core).putExtra("session", session).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(on, ("open " + core + session).hashCode(), to, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent enter(Context on) {
        Intent to = new Intent(on, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(on, 0, to, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static Notification.Action press(Context on, String core, JSONObject need, String decision, String label) {
        String session = need.optString("session"), request = need.optString("request");
        Intent to = new Intent(on, Bell.class).setAction(PRESS).putExtra("core", core).putExtra("words", session + "\n" + request + "\n" + decision);
        PendingIntent does = PendingIntent.getBroadcast(on, (decision + " " + core + request).hashCode(), to, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Action.Builder made = new Notification.Action.Builder((Icon)null, label, does);
        if (Build.VERSION.SDK_INT >= 31 && decision.equals("accept")) made.setAuthenticationRequired(true);
        return made.build();
    }

    private static PendingIntent swiped(Context on, String tag) {
        Intent to = new Intent(on, Bell.class).setAction(AWAY).putExtra("tag", tag);
        return PendingIntent.getBroadcast(on, ("away " + tag).hashCode(), to, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @Override public void onReceive(Context context, Intent asked) {
        if (AWAY.equals(asked.getAction())) {
            Set<String> all = marks(context, "swiped");
            all.add(asked.getStringExtra("tag"));
            mark(context, "swiped", all);
            return;
        }
        if (!PRESS.equals(asked.getAction())) return;
        PendingResult late = goAsync();
        Core.ready(context);
        String core = asked.getStringExtra("core"), words = asked.getStringExtra("words");
        new Thread(() -> {
            if (core != null && words != null && Core.near(core) != 0) {
                Core one = Core.named(core);
                if (one != null) {
                    one.post(Core.PRESS, 0, words.getBytes(StandardCharsets.UTF_8));
                    Check.deliver(context, core, true);
                    try { Thread.sleep(4000); } catch (InterruptedException ignored) { }
                }
            }
            late.finish();
        }, "press").start();
    }

    private static String clock(long at) { return DateFormat.getTimeFormat(Core.on).format(new Date(at)); }

    private static Tally.One one(String core, JSONObject now) {
        JSONArray needs = now.optJSONArray("needs");
        return new Tally.One(core, now.optString("name"), now.optBoolean("live"), now.optBoolean("fresh"), now.optBoolean("holds"), now.optBoolean("quit"), now.optBoolean("gone"), now.optBoolean("sleeps"),
                now.optString("trouble"), now.optLong("since"), now.optInt("working"), needs == null ? 0 : needs.length(), now.optInt("unsent"), now.optString("titles"));
    }

    static Tally.Said quiet() {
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

    private static void show() {
        Context on = Core.on;
        if (on == null) return;
        if (!may(on)) {
            Watch.stop(on);
            return;
        }
        channels(on);
        NotificationManager desk = on.getSystemService(NotificationManager.class);
        Map<String, StatusBarNotification> up = new HashMap<>();
        for (StatusBarNotification old : desk.getActiveNotifications()) if (old.getTag() != null) up.put(old.getTag(), old);
        boolean covers = !names(on) && shut(on);
        Set<String> keep = new HashSet<>(), waits = new HashSet<>(), swiped = marks(on, "swiped"), still = new HashSet<>();
        String[] last = new String[2];
        int rung = 0;
        boolean busy = false, held = false, more = false;
        for (Map.Entry<String, JSONObject> each : heard.entrySet()) {
            String core = each.getKey();
            JSONObject now = each.getValue();
            Tally.One sum = one(core, now);
            JSONArray needs = now.optJSONArray("needs"), done = now.optJSONArray("done");
            busy |= sum.working() + sum.needs() > 0;
            held |= sum.holds();
            for (int i = 0; needs != null && i < needs.length(); i++) {
                JSONObject one = needs.optJSONObject(i);
                String request = one.optString("request"), tag = "need " + core + " " + one.optString("session") + " " + (request.isEmpty() ? "at" + one.optLong("at") : request);
                still.add(tag);
                keep.add(tag);
                if (Core.looked(core) || one.optBoolean("known") || (swiped.contains(tag) && !up.containsKey(tag)) || ++rung > MOST) continue;
                if (!need(on, desk, core, one, tag, up.get(tag), now.optInt("looks") > 0, covers) || one.optBoolean("sending")) continue;
                waits.add(tag);
                more |= !up.containsKey(tag) && !behind.contains(tag);
                if (last[0] == null) {
                    last[0] = core;
                    last[1] = one.optString("session");
                }
            }
            for (int i = 0; done != null && !Core.looked(core) && i < done.length(); i++) {
                JSONObject one = done.optJSONObject(i);
                String tag = "done " + core + " " + one.optString("session");
                keep.add(tag);
                if (!posted.add(tag + " " + one.optString("says"))) continue;
                posted.add(tag);
                desk.notify(tag, ENDED, base(on, DONE).setContentTitle(one.optString("title")).setSubText(one.optString("place")).setContentText(one.optString("says"))
                        .setStyle(new Notification.BigTextStyle().bigText(one.optString("says"))).setAutoCancel(true).setContentIntent(open(on, core, one.optString("session"))).build());
            }
            lost(on, desk, core, sum, keep);
        }
        for (StatusBarNotification old : up.values()) {
            String tag = old.getTag(), core = Tally.core(tag);
            if (tag.equals(LOCKED)) continue;
            JSONObject now = heard.get(core);
            if (Core.looked(core) || Tally.over(tag, now == null ? null : one(core, now), false, keep, posted)) desk.cancel(tag, old.getId());
        }
        if (swiped.removeIf(tag -> heard.containsKey(Tally.core(tag)) && one(Tally.core(tag), heard.get(Tally.core(tag))).fresh() && !still.contains(tag))) mark(on, "swiped", swiped);
        cover(on, desk, covers ? waits : Set.of(), last, more, up.containsKey(LOCKED));
        behind = waits;
        if (Core.seen) Watch.refused = false;
        if (Core.seen || !held) Watch.stop(on);
        else Watch.start(on);
        if (!heard.isEmpty()) Check.plan(on, busy);
    }

    private static void cover(Context on, NotificationManager desk, Set<String> waits, String[] last, boolean more, boolean up) {
        if (waits.isEmpty()) {
            covered = false;
            if (up) desk.cancel(LOCKED, SHUT);
            return;
        }
        if (covered && !more && behind.equals(waits)) return;
        covered = true;
        Notification.Builder made = plain(on, NEEDS).setVisibility(Notification.VISIBILITY_PUBLIC).setContentTitle(waits.size() == 1 ? "a session needs you" : waits.size() + " sessions need you").setCategory(Notification.CATEGORY_MESSAGE)
                .setAutoCancel(true).setContentIntent(waits.size() == 1 ? open(on, last[0], last[1]) : enter(on));
        if (!more) hush(made, LOCKED);
        desk.notify(LOCKED, SHUT, made.build());
    }

    private static void lost(Context on, NotificationManager desk, String core, Tally.One sum, Set<String> keep) {
        Tally.Said said = Tally.lost(sum, Bell::clock);
        String tag = "lost " + core + " " + (sum.gone() ? "gone" : "silent");
        if (said == null) {
            if (sum.live()) posted.removeIf(one -> one.startsWith("lost " + core + " "));
            return;
        }
        keep.add(tag);
        if (Core.looked(core) || (sum.gone() && gone(on, core)) || !posted.add(tag)) return;
        if (sum.gone()) {
            Set<String> all = marks(on, "gone");
            all.add(core);
            mark(on, "gone", all);
        }
        desk.notify(tag, LOST, base(on, DONE).setContentTitle(said.head()).setContentText(said.text()).setStyle(new Notification.BigTextStyle().bigText(said.text())).setAutoCancel(true).setContentIntent(enter(on)).build());
    }

    private static boolean need(Context on, NotificationManager desk, String core, JSONObject one, String tag, StatusBarNotification old, boolean reads, boolean covered) {
        String words = one.optString("words"), says = one.optString("says"), title = one.optString("title");
        boolean buttons = one.optBoolean("buttons"), sending = one.optBoolean("sending");
        String what = words + "\n" + says + "\n" + title + "\n" + buttons + names(on);
        if (old == null && sending) return false;
        if (old != null && what.equals(old.getNotification().extras.getString(WHAT))) {
            tries.remove(tag + what);
            unread.remove(tag);
            return true;
        }
        if (words.isEmpty() && reads) {
            long now = SystemClock.uptimeMillis(), since = unread.computeIfAbsent(tag, first -> now);
            if (now < since + READS_FOR) {
                soon(since + READS_FOR - now);
                return false;
            }
        }
        if (tries.merge(tag + what, 1, Integer::sum) > TRIES) return true;
        if (title.isEmpty() && old != null) title = old.getNotification().extras.getString(Notification.EXTRA_TITLE, "");
        String text = words.isEmpty() ? says : words, place = one.optString("place");
        Bundle more = new Bundle();
        more.putString(WHAT, what);
        Notification.Builder made = base(on, NEEDS).setContentTitle(title).setSubText(place.isEmpty() ? says : place + ", " + says).setExtras(more)
                .setContentText(text.split("\n", 2)[0]).setStyle(new Notification.BigTextStyle().bigText(text)).setCategory(Notification.CATEGORY_MESSAGE).setOnlyAlertOnce(true)
                .setContentIntent(open(on, core, one.optString("session"))).setDeleteIntent(swiped(on, tag));
        if (covered) hush(made, tag);
        if (one.optLong("at") > 0) made.setWhen(one.optLong("at")).setShowWhen(true);
        if (buttons) made.addAction(press(on, core, one, "decline", "decline")).addAction(press(on, core, one, "accept", "approve"));
        desk.notify(tag, NEED, made.build());
        soon(SHOWS_AFTER);
        return true;
    }
}
