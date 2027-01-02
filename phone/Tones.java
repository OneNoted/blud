package io.github.onenoted.blud;

import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Objects;
import java.util.List;

final class Tones {
    private static final String[] kinds = { "needs", "finished", "failed" };

    private static Ringtone voice;

    private static void hear(Context on, String sound) {
        if (voice != null) voice.stop();
        voice = sound.equals("off") ? null : RingtoneManager.getRingtone(on.getApplicationContext(), uri(on, sound));
        if (voice == null) return;
        voice.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        voice.play();
    }

    static native String choice(Context on, String kind);
    static native String forEvent(Context on, String kind, String core, String session);
    static native void choose(Blud on, String key, String sound);
    private static native void reconcile(Context on, List<String> threads, List<String> ids);

    private static String read(Context on, String key) {
        return Bell.prefs(on).getString(key, null);
    }

    private static Uri uri(Context on, String sound) {
        return Uri.parse("android.resource://" + on.getPackageName() + "/raw/" + sound);
    }

    private static int check(Context on, String id, String expected, boolean low) {
        NotificationChannel c = on.getSystemService(NotificationManager.class).getNotificationChannel(id);
        if (c == null) return 0;
        int importance = low ? NotificationManager.IMPORTANCE_LOW : NotificationManager.IMPORTANCE_HIGH;
        Uri sound = expected.isEmpty() ? Settings.System.DEFAULT_NOTIFICATION_URI : uri(on, expected);
        boolean personal = c.getImportance() != importance || !Objects.equals(c.getSound(), sound)
                || (Build.VERSION.SDK_INT >= 29 && c.hasUserSetImportance())
                || (Build.VERSION.SDK_INT >= 30 && c.hasUserSetSound());
        return personal ? 2 : 1;
    }

    private static void create(Context on, String id, String label, String sound) {
        NotificationChannel c = new NotificationChannel(id, label, NotificationManager.IMPORTANCE_HIGH);
        c.setSound(uri(on, sound), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        c.enableVibration(true);
        on.getSystemService(NotificationManager.class).createNotificationChannel(c);
    }

    private static void remove(Context on, String id) {
        on.getSystemService(NotificationManager.class).deleteNotificationChannel(id);
    }

    static void refresh(Context on) {
        List<String> threads = new ArrayList<>(), ids = new ArrayList<>();
        Bell.prefs(on).getAll().forEach((key, sound) -> {
            if (key.startsWith("thread:") && sound instanceof String name) threads.add(name);
        });
        for (NotificationChannel c : on.getSystemService(NotificationManager.class).getNotificationChannels()) ids.add(c.getId());
        reconcile(on, threads, ids);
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

    private record Issue(String reason, String fix) { }

    private static Issue issue(Context on) {
        NotificationManager desk = on.getSystemService(NotificationManager.class);
        if (!desk.areNotificationsEnabled()) return new Issue("android", "android");
        boolean any = false;
        for (String kind : kinds) {
            String id = forEvent(on, kind, "", "");
            if (id == null) return new Issue("android", "android");
            if (id.isEmpty()) continue;
            any = true;
            NotificationChannel c = desk.getNotificationChannel(id);
            if (c == null || c.getImportance() == NotificationManager.IMPORTANCE_NONE) return new Issue(kind + " blocked", id);
            if (c.getSound() == null || c.getImportance() < NotificationManager.IMPORTANCE_DEFAULT) return new Issue(kind + " silent", id);
            if (c.getImportance() < NotificationManager.IMPORTANCE_HIGH) return new Issue(kind + " quiet", id);
        }
        if (!any) return new Issue("off", "finished");
        if (!unrestricted(on)) return new Issue("battery", "battery");
        if (!Watch.runs || Watch.refused) return new Issue("start", "start");
        if (!Core.road()) return new Issue("network", "network");
        if (desk.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL) return new Issue("quiet", "quiet");
        AudioManager audio = on.getSystemService(AudioManager.class);
        if (audio.getRingerMode() != AudioManager.RINGER_MODE_NORMAL || audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) == 0) return new Issue("silent", "quiet");
        return new Issue("", "");
    }

    static String problem(Blud on) {
        if (Bell.asked(on)) return issue(on).reason;
        if (Bell.prefs(on).getBoolean("denied", false) && !on.getSystemService(NotificationManager.class).areNotificationsEnabled()) return "android";
        return "";
    }

    static void fix(Blud on) {
        String fix = issue(on).fix;
        switch (fix) {
            case "battery": battery(on); break;
            case "android": android(on, ""); break;
            case "network": settings(on, new Intent(Settings.ACTION_WIRELESS_SETTINGS)); break;
            case "quiet": settings(on, new Intent(Settings.ACTION_SOUND_SETTINGS)); break;
            case "start": Watch.ensure(on.getApplicationContext()); on.rung(); break;
            case "finished": case "": break;
            default: android(on, fix);
        }
    }

    private static void apply(Blud on, String key, String preview, String selected, String remember, String settings) {
        hear(on, preview);
        SharedPreferences.Editor change = Bell.prefs(on).edit();
        if (remember != null) change.putString("before " + key, remember);
        change.putString(key, selected).apply();
        if (settings == null) {
            refresh(on);
            Bell.refresh();
        }
        on.rung();
        if (settings != null && !settings.isEmpty()) android(on, settings);
    }
}
