package io.github.onenoted.blud;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

final class Meter {
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static long began, received, sent;
    private static String action;
    private static final Runnable end = Meter::finish;

    static void start(String name) {
        if (!Measure.ENABLED) return;
        finish();
        received = Pipe.in.get();
        sent = Pipe.out.get();
        began = SystemClock.elapsedRealtime();
        action = name;
        ui.postDelayed(end, 3000);
    }

    private static void finish() {
        if (action == null) return;
        ui.removeCallbacks(end);
        Log.i("BludMeter", action + " ms=" + (SystemClock.elapsedRealtime() - began) +
            " rx=" + (Pipe.in.get() - received) + " tx=" + (Pipe.out.get() - sent));
        action = null;
    }
}
