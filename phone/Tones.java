package io.github.onenoted.blud;

import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

final class Tones {
    private static final String PREFIX = "bell.2.", THREAD = "thread:";
    private static final String[] kinds = { "needs", "finished", "failed" };
    private static final String[] sounds = { "chime", "bloom", "wood", "drop" };

    private static String label(String kind) {
        return kind.equals("needs") ? "needs you" : kind.equals("failed") ? "failed or hit a limit" : "finished";
    }

    private static String choice(Context on, String kind) {
        return Bell.prefs(on).getString(kind, sounds[Arrays.asList(kinds).indexOf(kind)]);
    }

    private static Uri uri(Context on, String sound) {
        return Uri.parse("android.resource://" + on.getPackageName() + "/raw/" + sound);
    }

    private static boolean personal(NotificationChannel c, int importance, Uri sound) {
        return c.getImportance() != importance || !Objects.equals(c.getSound(), sound)
                || (Build.VERSION.SDK_INT >= 29 && c.hasUserSetImportance())
                || (Build.VERSION.SDK_INT >= 30 && c.hasUserSetSound());
    }

    private static String custom(Context on, String kind) {
        if (kind.equals("failed")) return "";
        String old = kind.equals("needs") ? "needs" : "done";
        NotificationManager desk = on.getSystemService(NotificationManager.class);
        NotificationChannel c = desk.getNotificationChannel(old);
        if (c == null) return "";
        int importance = old.equals("needs") ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_LOW;
        if (personal(c, importance, Settings.System.DEFAULT_NOTIFICATION_URI)) return old;
        desk.deleteNotificationChannel(old);
        return "";
    }

    private static String channel(Context on, String kind, String sound) {
        String id = PREFIX + kind + "." + sound;
        NotificationManager desk = on.getSystemService(NotificationManager.class);
        if (desk.getNotificationChannel(id) == null) {
            NotificationChannel c = new NotificationChannel(id, label(kind) + " · " + sound, NotificationManager.IMPORTANCE_HIGH);
            c.setSound(uri(on, sound), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            c.enableVibration(true);
            desk.createNotificationChannel(c);
        }
        return id;
    }

    static String forEvent(Context on, String kind, String core, String session) {
        String sound = choice(on, kind);
        String thread = Bell.prefs(on).getString(THREAD + core + "\n" + session, "default");
        if (sound.equals("off") || thread.equals("mute")) return "";
        String old = custom(on, kind);
        if (!old.isEmpty()) return old;
        String base = channel(on, kind, sound);
        if (thread.equals("default")) return base;
        NotificationChannel c = on.getSystemService(NotificationManager.class).getNotificationChannel(base);
        if (personal(c, NotificationManager.IMPORTANCE_HIGH, uri(on, sound))) return base;
        return channel(on, kind, thread);
    }

    static void refresh(Context on) {
        Set<String> used = new HashSet<>();
        for (String kind : kinds) used.add(forEvent(on, kind, "", ""));
        Bell.prefs(on).getAll().forEach((key, sound) -> {
            if (key.startsWith(THREAD) && !sound.equals("mute")) for (String kind : kinds) used.add(PREFIX + kind + "." + sound);
        });
        NotificationManager desk = on.getSystemService(NotificationManager.class);
        for (NotificationChannel c : desk.getNotificationChannels()) {
            String id = c.getId();
            if (!id.startsWith(PREFIX) || used.contains(id)) continue;
            if (!personal(c, NotificationManager.IMPORTANCE_HIGH, uri(on, id.substring(id.lastIndexOf('.') + 1)))) desk.deleteNotificationChannel(id);
        }
    }

    private static void settings(Activity on, Intent to) {
        try { on.startActivity(to); } catch (RuntimeException missing) {
            on.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + on.getPackageName())));
        }
    }

    private static void android(Activity on, String channel) {
        Intent to = new Intent(channel.isEmpty() ? Settings.ACTION_APP_NOTIFICATION_SETTINGS : Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
        if (!channel.isEmpty()) to.putExtra(Settings.EXTRA_CHANNEL_ID, channel);
        settings(on, to.putExtra(Settings.EXTRA_APP_PACKAGE, on.getPackageName()));
    }

    private static boolean unrestricted(Context on) {
        return on.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(on.getPackageName());
    }

    private static void battery(Blud on) {
        if (Bell.prefs(on).getBoolean("asked battery", false)) {
            settings(on, new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            return;
        }
        on.choices.confirm("Keep listening while the phone sleeps?", "Running in the background helps alerts arrive on time. It uses more battery.", "Allow", () -> {
            Bell.prefs(on).edit().putBoolean("asked battery", true).apply();
            settings(on, new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + on.getPackageName())));
        }, null);
    }

    private record Issue(String words, String fix) { }

    private static Issue issue(Context on) {
        NotificationManager desk = on.getSystemService(NotificationManager.class);
        if (!desk.areNotificationsEnabled()) return new Issue("android blocks notifications", "android");
        boolean any = false;
        for (String kind : kinds) {
            String id = forEvent(on, kind, "", "");
            if (id.isEmpty()) continue;
            any = true;
            NotificationChannel c = desk.getNotificationChannel(id);
            if (c == null || c.getImportance() == NotificationManager.IMPORTANCE_NONE) return new Issue(label(kind) + " is blocked", id);
            if (c.getSound() == null || c.getImportance() < NotificationManager.IMPORTANCE_DEFAULT) return new Issue(label(kind) + " is silent", id);
            if (c.getImportance() < NotificationManager.IMPORTANCE_HIGH) return new Issue(label(kind) + " won’t pop up", id);
        }
        if (!any) return new Issue("all alerts are off", "finished");
        if (!unrestricted(on)) return new Issue("battery limits can delay alerts", "battery");
        if (!Watch.runs || Watch.refused) return new Issue("listening has stopped", "start");
        if (!Core.road()) return new Issue("no network", "network");
        if (desk.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL) return new Issue("do not disturb is on", "quiet");
        AudioManager audio = on.getSystemService(AudioManager.class);
        if (audio.getRingerMode() != AudioManager.RINGER_MODE_NORMAL || audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) == 0) return new Issue("notification sound is off", "quiet");
        return new Issue("notifications work", "");
    }

    static void add(Blud on, Choices.Menu menu) {
        for (String kind : kinds) {
            String label = label(kind);
            menu.row("", Character.toUpperCase(label.charAt(0)) + label.substring(1), choice(on, kind), false, () -> choose(on, kind));
        }
        Issue issue = issue(on);
        if (!issue.fix.isEmpty()) menu.row("settings", Character.toUpperCase(issue.words.charAt(0)) + issue.words.substring(1), () -> fix(on));
    }

    private static void fix(Blud on) {
        String fix = issue(on).fix;
        switch (fix) {
            case "battery": battery(on); break;
            case "android": android(on, ""); break;
            case "network": settings(on, new Intent(Settings.ACTION_WIRELESS_SETTINGS)); break;
            case "quiet": settings(on, new Intent(Settings.ACTION_SOUND_SETTINGS)); break;
            case "start": Watch.ensure(on.getApplicationContext()); on.rung(); break;
            case "finished": choose(on, "finished"); break;
            default: android(on, fix);
        }
    }

    private static void choose(Blud on, String key) {
        SharedPreferences prefs = Bell.prefs(on);
        String was = choice(on, key);
        Choices.Menu menu = on.choices.new Menu(false);
        for (String sound : new String[] { "chime", "bloom", "wood", "drop", "off" }) {
            menu.row("", Character.toUpperCase(sound.charAt(0)) + sound.substring(1), "", sound.equals(was), () -> {
                SharedPreferences.Editor change = prefs.edit();
                String before = was.equals("off") ? prefs.getString("before " + key, "") : was;
                if (sound.equals("off")) change.putString("before " + key, before);
                else if (!before.isEmpty()) {
                    String old = custom(on, key);
                    String id = old.isEmpty() ? PREFIX + key + "." + before : old;
                    NotificationChannel c = on.getSystemService(NotificationManager.class).getNotificationChannel(id);
                    if (c != null && personal(c, NotificationManager.IMPORTANCE_HIGH, uri(on, before))) {
                        change.putString(key, before).apply();
                        on.rung();
                        if (!sound.equals(before) || !was.equals("off")) android(on, id);
                        return;
                    }
                }
                change.putString(key, sound).apply();
                refresh(on);
                Bell.soon(0);
                on.rung();
            });
        }
        menu.show();
    }
}
