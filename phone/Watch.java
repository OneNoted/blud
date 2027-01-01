package io.github.onenoted.blud;

import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;

public final class Watch extends Service {
    static volatile boolean runs, refused;
    private static final long CALM = 1_000;
    private static Tally.Said last;
    private static long told;
    private long began, wakes, in, out;

    static void ensure(Context on) {
        Check.plan(on);
        if (!Bell.may(on)) {
            stop(on);
            return;
        }
        Bell.channels(on);
        refused = false;
        start(on);
    }

    static void start(Context on) {
        if (runs) {
            Tally.Said said = Bell.quiet();
            long wait = told + CALM - SystemClock.uptimeMillis();
            if (said.equals(last)) return;
            if (wait > 0) Bell.soon(wait);
            else on.getSystemService(NotificationManager.class).notify(Bell.WATCH, say(on, said));
            return;
        }
        if (refused) return;
        try {
            on.startForegroundService(new Intent(on, Watch.class));
            runs = true;
            Core.hold();
        } catch (RuntimeException late) {
            refused = true;
            Report.add("the quiet line could not start, " + late.getClass().getName());
        }
    }

    private static android.app.Notification say(Context on, Tally.Said said) {
        last = said;
        told = SystemClock.uptimeMillis();
        return Bell.watching(on, said);
    }

    static void stop(Context on) {
        if (!runs) return;
        runs = false;
        on.stopService(new Intent(on, Watch.class));
        Core.hold();
    }

    @Override public int onStartCommand(Intent asked, int flags, int id) {
        Core.ready(this);
        if (!Bell.may(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        Bell.channels(this);
        runs = true;
        began = SystemClock.elapsedRealtime();
        wakes = Core.wakes.get();
        in = Pipe.in.get();
        out = Pipe.out.get();
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(Bell.WATCH, say(this, Bell.quiet()), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(Bell.WATCH, say(this, Bell.quiet()));
        } catch (RuntimeException refused) {
            Report.add("the quiet line was refused, " + refused.getClass().getName());
            runs = false;
            Watch.refused = true;
            stopSelf();
            return START_NOT_STICKY;
        }
        Core.rung(true);
        Check.glance();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        runs = false;
        Core.hold();
        Report.add("watched for " + (SystemClock.elapsedRealtime() - began) / 1000 + " s, woke " + (Core.wakes.get() - wakes) + " times, " + (Pipe.in.get() - in) + " bytes in, " + (Pipe.out.get() - out) + " out");
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent asked) { return null; }
}
