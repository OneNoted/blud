package org.bloodlang.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.os.Build;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;

public final class KeyboardPull {
    private final BloodView view;
    private int tall;
    private float shown = 1f;
    private ValueAnimator rest;

    public KeyboardPull(BloodView on) { view = on; }

    public void move(int by) {
        if (rest != null) { rest.cancel(); rest = null; }
        if (tall == 0) {
            WindowInsets now = Build.VERSION.SDK_INT >= 30 ? view.getRootWindowInsets() : null;
            tall = now == null ? 0 : now.getInsets(WindowInsets.Type.ime()).bottom;
        }
        if (tall == 0) return;
        shown = Math.max(0f, 1f - by / (float) tall);
        view.followIme(shown);
    }

    public void end(int by, boolean falls) {
        move(by);
        if (tall == 0) {
            if (falls) view.getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(view.getWindowToken(), 0);
            return;
        }
        float to = falls ? 0f : 1f;
        tall = 0;
        rest = ValueAnimator.ofFloat(shown, to);
        rest.setDuration(Math.round(40 + 190 * Math.abs(shown - to)));
        rest.setInterpolator(new DecelerateInterpolator(1.6f));
        rest.addUpdateListener(step -> view.followIme((float) step.getAnimatedValue()));
        rest.addListener(new AnimatorListenerAdapter() {
            private boolean stopped;
            @Override public void onAnimationCancel(Animator a) { stopped = true; }
            @Override public void onAnimationEnd(Animator a) { if (!stopped) { rest = null; view.releaseImeFollow(!falls); } }
        });
        rest.start();
    }
}
