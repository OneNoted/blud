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
    private static Ringtone voice;

    private static void hear(Context on, String sound) {
        if (voice != null) voice.stop();
        voice = sound.equals("off") ? null : RingtoneManager.getRingtone(on.getApplicationContext(), uri(on, sound));
        if (voice == null) return;
        voice.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        voice.play();
    }

    static native String choice(Context on, String kind);
    static native String forEvent(Context on, String kind, String config, String core, String root);
    static native void choose(Blud on, String key, String sound);
    private static native void reconcile(Context on, String config, List<String> ids);

    private static String read(Context on, String key) {
        return Bell.prefs(on).getString(key, null);
    }

    private static Uri uri(Context on, String sound) {
        return Uri.parse("android.resource://" + on.getPackageName() + "/raw/" + sound);
    }

    private static NotificationChannel channel(Context on, String id) {
        return on.getSystemService(NotificationManager.class).getNotificationChannel(id);
    }

    private static int check(Context on, String id, String expected, boolean low) {
        NotificationChannel c = channel(on, id);
        if (c == null) return 0;
        int importance = low || expected.equals("off") ? NotificationManager.IMPORTANCE_LOW : NotificationManager.IMPORTANCE_HIGH;
        Uri sound = expected.equals("off") ? null : expected.isEmpty() ? Settings.System.DEFAULT_NOTIFICATION_URI : uri(on, expected);
        boolean personal = c.getImportance() != importance || !Objects.equals(c.getSound(), sound)
                || (Build.VERSION.SDK_INT >= 29 && c.hasUserSetImportance())
                || (Build.VERSION.SDK_INT >= 30 && c.hasUserSetSound());
        return personal ? 2 : 1;
    }

    private static void create(Context on, String id, String label, String sound) {
        boolean silent = sound.equals("off");
        NotificationChannel c = new NotificationChannel(id, label, silent ? NotificationManager.IMPORTANCE_LOW : NotificationManager.IMPORTANCE_HIGH);
        c.setSound(silent ? null : uri(on, sound), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        c.enableVibration(!silent);
        on.getSystemService(NotificationManager.class).createNotificationChannel(c);
    }

    private static void remove(Context on, String id) {
        on.getSystemService(NotificationManager.class).deleteNotificationChannel(id);
    }

    static void refresh(Context on) {
        List<String> ids = new ArrayList<>();
        for (NotificationChannel c : on.getSystemService(NotificationManager.class).getNotificationChannels()) ids.add(c.getId());
        reconcile(on, Blud.look(on).getString("config", ""), ids);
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

    private static native String diagnose(Blud on, boolean asked, boolean denied, boolean enabled,
            boolean unrestricted, boolean running, boolean network, boolean quiet, boolean silent);

    static String problem(Blud on) {
        boolean asked = Bell.asked(on);
        NotificationManager desk = on.getSystemService(NotificationManager.class);
        AudioManager audio = on.getSystemService(AudioManager.class);
        return diagnose(on, asked, Bell.prefs(on).getBoolean("denied", false), desk.areNotificationsEnabled(),
                asked && on.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(on.getPackageName()),
                Watch.runs && !Watch.refused, asked && Core.road(),
                asked && desk.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL,
                asked && (audio.getRingerMode() != AudioManager.RINGER_MODE_NORMAL || audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) == 0));
    }

    static void fix(Blud on, String fix) {
        switch (fix) {
            case "battery": battery(on); break;
            case "android": android(on, ""); break;
            case "network": settings(on, new Intent(Settings.ACTION_WIRELESS_SETTINGS)); break;
            case "quiet": settings(on, new Intent(Settings.ACTION_SOUND_SETTINGS)); break;
            case "start": Watch.ensure(on.getApplicationContext()); on.rung(); break;
            case "": break;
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
