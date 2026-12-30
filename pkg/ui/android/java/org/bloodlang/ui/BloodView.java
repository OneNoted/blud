package org.bloodlang.ui;

import android.content.Context;
import android.graphics.Insets;
import android.hardware.display.DisplayManager;
import android.view.Display;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Parcelable;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.DisplayCutout;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowInsetsAnimation;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.hardware.SensorManager;
import android.os.CancellationSignal;
import android.os.PerformanceHintManager;
import android.view.WindowInsetsAnimationController;
import android.view.WindowInsetsAnimationControlListener;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.LinearInterpolator;

import android.view.KeyEvent;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class BloodView extends FrameLayout implements SurfaceHolder.Callback, DisplayManager.DisplayListener {
    private static native long open(Context context, byte[] state, boolean encoded, boolean translucent);
    private static native android.graphics.Typeface typeface(long token, int face);
    private static native void close(long token);
    private static native boolean window(long token, Surface surface, int w, int h, float scale);
    private static native int event(long token, int kind, int mods, int a, int b, long ns, long presentNs, byte[] text, boolean[] surface, boolean reduced);
    final BloodEditor editor;
    private static native byte[] readerState(long token);
    private static native byte[] editorState(long token);
    private static native byte[] save(long token);

    private static final int TICK = 1, RESIZE = 2, MOVE = 3, DOWN = 4, UP = 5, SCROLL = 6;
    private static final int BLUR = 12, FOCUS = 13;
    private static final int EDGES = 257, PINCH = 259, IME = 268;
    private static final int FRAME = 1, SNAPSHOT = 4, DRAGGING = 16, BACK = 32, CAPTURE = 64;
    private static final int PREVIEW = 128, BACK_GESTURE = 267;
    private static final int BEGAN = 2, CHANGED = 3, ENDED = 5, CANCELLED = 6;
    private static final int PRECISE = 1 << 22;
    private final Choreographer clock = Choreographer.getInstance();
    private final ViewConfiguration config;
    private final FlingAxis horizontal = new FlingAxis(), vertical = new FlingAxis();
    private static final int STOP_FLING = CAPTURE;
    private volatile Handler worker;
    private HandlerThread thread;
    private final Handler main = new Handler(android.os.Looper.getMainLooper());
    private volatile byte[] restored;
    private static final int LIVE = 0, BUSY = 1;
    private boolean[] surfaceLive;
    private volatile float density;
    private volatile boolean visible, ready;
    private volatile boolean reduced;
    private static final int OVERLAP = 2;
    private boolean scheduled, pending;
    private int underWay;
    private Boolean darkIcons;
    private WindowInsets edges;
    private int animations;
    private long token;
    private boolean configured, dragging;
    private final SurfaceView canvas;
    private boolean intercept;

    public SurfaceView surfaceView() { return canvas; }

    public void interceptTouches(boolean on) { intercept = on; }

    public enum Blending { LINEAR, SRGB }
    public enum SurfaceMode { OPAQUE, TRANSLUCENT }
    private final Blending blending;
    private final SurfaceMode surfaceMode;

    public BloodView(Context context) {
        this(context, Blending.LINEAR);
    }

    public BloodView(Context context, Blending blending) {
        this(context, blending, SurfaceMode.OPAQUE);
    }

    public BloodView(Context context, Blending blending, SurfaceMode surfaceMode) {
        super(context);
        this.blending = blending;
        this.surfaceMode = surfaceMode;
        config = ViewConfiguration.get(context);
        canvas = new SurfaceView(context);
        if (surfaceMode == SurfaceMode.TRANSLUCENT) {
            canvas.setZOrderMediaOverlay(true);
            canvas.getHolder().setFormat(android.graphics.PixelFormat.TRANSLUCENT);
        }
        canvas.getHolder().addCallback(this);
        addView(canvas, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        reader = new BloodAccessibility(this);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        canvas.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        editor = new BloodEditor(this);
        editor.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(editor, 1, 1);
        setFocusableInTouchMode(true);
        setDefaultFocusHighlightEnabled(false);
        if (Build.VERSION.SDK_INT >= 30) observeAnimations();
    }

    private void observeAnimations() {
        setWindowInsetsAnimationCallback(new WindowInsetsAnimation.Callback(
                WindowInsetsAnimation.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
            private WindowInsetsAnimation keyboard;
            private int low, high;

            private void reportKeyboard(WindowInsets current, int phase) {
                if (!ready || current == null) return;
                int nav = current.getInsets(WindowInsets.Type.navigationBars()).bottom;
                int ime = current.getInsets(WindowInsets.Type.ime()).bottom;
                int height = dp(Math.max(0, ime - nav));
                byte[] upper = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
                        .putInt(dp(Math.max(0, high - nav))).array();
                send(IME, phase, height, dp(Math.max(0, low - nav)), System.nanoTime(), upper);
            }

            @Override public void onPrepare(WindowInsetsAnimation animation) {
                animations++;
            }
            @Override public WindowInsetsAnimation.Bounds onStart(WindowInsetsAnimation animation,
                    WindowInsetsAnimation.Bounds bounds) {
                if ((animation.getTypeMask() & WindowInsets.Type.ime()) != 0) {
                    keyboard = animation;
                    slides(true);
                    low = bounds.getLowerBound().bottom;
                    high = bounds.getUpperBound().bottom;
                }
                return bounds;
            }
            @Override public WindowInsets onProgress(WindowInsets current, List<WindowInsetsAnimation> running) {
                updateEdges(current);
                if (keyboard != null && running.contains(keyboard)) {
                    reportKeyboard(current, 1);
                    drawInsetsFrame();
                }
                return current;
            }
            @Override public void onEnd(WindowInsetsAnimation animation) {
                if (keyboard == animation) {
                    keyboard = null;
                    slides(false);
                    reportKeyboard(getRootWindowInsets(), 0);
                    if (animation.getDurationMillis() < 0L) resyncImeInsets();
                }
                if (--animations == 0) updateEdges(getRootWindowInsets());
            }
        });
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        DisplayManager displays = getContext().getSystemService(DisplayManager.class);
        if (Build.VERSION.SDK_INT >= 36) displays.registerDisplayListener(main::post, 15L, this);
        else displays.registerDisplayListener(this, main);
        if (thread == null) {
            thread = new HandlerThread("BloodView");
            thread.start();
        }
        Handler owner = new Handler(thread.getLooper());
        owner.post(() -> token = open(getContext(), restored,
                blending == Blending.SRGB, surfaceMode == SurfaceMode.TRANSLUCENT));
        int uiTid = android.os.Process.myTid();
        owner.post(() -> openHintSession(getContext(), uiTid));
        worker = owner;
        reduced = !android.animation.ValueAnimator.areAnimatorsEnabled();
        lastFontScale = 0;
        reportTextScale();
        reader.attach();
        if (getRootView().findFocus() == null) requestFocus();
        applyIcons();
        requestApplyInsets();
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        surfaceLive = new boolean[] { true, false };
    }

    private volatile float zoom = 1;
    private SurfaceHolder shown;
    private int shownFormat, shownWidth, shownHeight;

    public void setZoom(float next) {
        if (next == zoom || !(next > 0)) return;
        zoom = next;
        if (shown != null && ready) surfaceChanged(shown, shownFormat, shownWidth, shownHeight);
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
        shown = holder;
        shownFormat = format;
        shownWidth = w;
        shownHeight = h;
        density = getResources().getDisplayMetrics().density * zoom;
        float d = density;
        Surface surface = holder.getSurface();
        boolean[] live = surfaceLive;
        Handler owner = worker;
        ready = true;
        target = surface;
        if (Build.VERSION.SDK_INT >= 37) SurfaceApi37.disableProducerThrottling(surface);
        refreshRate();
        owner.post(() -> {
            cancelTouch(System.nanoTime());
            synchronized (live) {
                if (!live[LIVE]) return;
                live[BUSY] = true;
            }
            try {
                configured = window(token, surface, w, h, d);
            } finally {
                finishGpuWork(live);
            }
            boolean works = configured;
            post(() -> { if (worker == owner && windowListener != null) windowListener.accept(works); });
            if (!configured) {
                post(() -> { if (worker == owner) ready = false; });
                return;
            }
            event(token, RESIZE, 0, Math.round(16 * w / d), Math.round(16 * h / d), System.nanoTime(), 0, null, null, reduced);
        });
        accessChanged();
        edges = null;
        updateEdges(getRootWindowInsets());
        requestFrame();
    }

    private java.util.function.Consumer<Boolean> windowListener;

    public void setWindowListener(java.util.function.Consumer<Boolean> hears) { windowListener = hears; }

    private static void finishGpuWork(boolean[] live) {
        synchronized (live) {
            live[BUSY] = false;
            live.notifyAll();
        }
    }

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        ready = false;
        stopFrames();
        target = null;
        voted = 0;
        synchronized (surfaceLive) {
            surfaceLive[LIVE] = false;
            long end = android.os.SystemClock.uptimeMillis() + 400;
            while (surfaceLive[BUSY]) {
                long remaining = end - android.os.SystemClock.uptimeMillis();
                if (remaining <= 0) break;
                try {
                    surfaceLive.wait(remaining);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        if (worker == null) return;
        worker.post(() -> {
            window(token, null, 0, 0, 0);
            configured = false;
        });
    }

    private void snapshot() {
        if (token != 0) restored = save(token);
    }

    @Override protected Parcelable onSaveInstanceState() {
        if (worker != null) {
            CountDownLatch saved = new CountDownLatch(1);
            worker.post(() -> {
                snapshot();
                saved.countDown();
            });
            try {
                saved.await(150, TimeUnit.MILLISECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
        Bundle state = new Bundle();
        state.putParcelable("view", super.onSaveInstanceState());
        state.putByteArray("snapshot", restored);
        return state;
    }

    @Override protected void onRestoreInstanceState(Parcelable parcel) {
        Bundle state = (Bundle)parcel;
        restored = state.getByteArray("snapshot");
        super.onRestoreInstanceState(state.getParcelable("view"));
    }

    @Override protected void onDetachedFromWindow() {
        backMode = 0;
        backDown = false;
        updateBack();
        stopFrames();
        Handler owner = worker;
        worker = null;
        owner.post(() -> {
            snapshot();
            closeHintSession();
            if (token != 0) close(token);
            token = 0;
            requestedBack = 0;
            main.post(() -> {
                if (worker == null && thread == owner.getLooper().getThread()) {
                    thread.quitSafely();
                    thread = null;
                }
            });
        });
        reader.detach();
        pendingKeys.clear();
        changingFocus = false;
        ready = visible = false;
        underWay = 0;
        getContext().getSystemService(DisplayManager.class).unregisterDisplayListener(this);
        super.onDetachedFromWindow();
    }

    @Override public void onVisibilityAggregated(boolean shown) {
        super.onVisibilityAggregated(shown);
        visible = shown;
        updateBack();
        if (shown) requestFrame();
        else stopFrames();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            reduced = !android.animation.ValueAnimator.areAnimatorsEnabled();
            applyIcons();
        } else { cancelImeFollow(); stopTouch(); }
        send(focused ? FOCUS : BLUR, 0, 0, 0, System.nanoTime(), null);
    }

    public boolean isComposingText() {
        return editor.hasFocus() &&
                android.view.inputmethod.BaseInputConnection.getComposingSpanStart(editor.getText()) >= 0;
    }

    public void setDarkStatusBarIcons(boolean dark) {
        darkIcons = dark;
        applyIcons();
    }

    private void applyIcons() {
        if (darkIcons == null) return;
        if (Build.VERSION.SDK_INT < 30) {
            int appearance = getSystemUiVisibility();
            setSystemUiVisibility(darkIcons ? appearance | SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    : appearance & ~SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            return;
        }
        WindowInsetsController controller = getWindowInsetsController();
        if (controller == null) return;
        int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
        controller.setSystemBarsAppearance(darkIcons ? mask : 0, mask);
    }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets current) {
        if (animations == 0) updateEdges(current);
        return current;
    }

    private static final int TEXT_SCALE = 266;
    private int lastFontScale;

    private void reportTextScale() {
        android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
        int scale = Math.round(getResources().getConfiguration().fontScale * 1000);
        if (scale == lastFontScale) return;
        lastFontScale = scale;
        ByteBuffer table = ByteBuffer.allocate(101 * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (int sp = 0; sp <= 100; sp++) {
            float pixels = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics);
            table.putFloat(pixels / metrics.density);
        }
        send(TEXT_SCALE, 0, scale, 0, System.nanoTime(), table.array());
    }

    @Override protected void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        if (worker != null) reportTextScale();
        refreshRate();
    }

    private void updateEdges(WindowInsets current) {
        if (!ready || current == null || current.equals(edges)) return;
        edges = current;
        ByteBuffer data = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN);
        if (Build.VERSION.SDK_INT >= 30) putEdges(data, current);
        else putLegacyEdges(data, current);
        int fontScale = Math.round(getResources().getConfiguration().fontScale * 1000);
        send(EDGES, 0, fontScale, 0, System.nanoTime(), data.array());
    }

    private void putLegacyEdges(ByteBuffer data, WindowInsets current) {
        data.position(4);
        data.putInt(dp(current.getStableInsetTop()));
        data.position(16);
        data.putInt(dp(current.getStableInsetLeft())).putInt(0)
                .putInt(dp(current.getStableInsetRight())).putInt(dp(current.getStableInsetBottom()));
        DisplayCutout cutout = current.getDisplayCutout();
        if (cutout != null) {
            data.putInt(dp(cutout.getSafeInsetLeft())).putInt(dp(cutout.getSafeInsetTop()))
                    .putInt(dp(cutout.getSafeInsetRight())).putInt(dp(cutout.getSafeInsetBottom()));
        }
        if (current.getSystemWindowInsetBottom() > current.getStableInsetBottom())
            data.putInt(60, dp(current.getSystemWindowInsetBottom()));
    }

    private void putEdges(ByteBuffer data, WindowInsets current) {
        put(data, current.getInsets(WindowInsets.Type.statusBars()));
        put(data, current.getInsets(WindowInsets.Type.navigationBars()));
        put(data, current.getInsets(WindowInsets.Type.displayCutout()));
        put(data, current.getInsets(WindowInsets.Type.ime()));
    }

    private void put(ByteBuffer data, Insets insets) {
        data.putInt(dp(insets.left)).putInt(dp(insets.top)).putInt(dp(insets.right)).putInt(dp(insets.bottom));
    }

    private final BloodAccessibility reader;

    void accessChanged() {
        if (ready) send(263, 0, reader.enabled ? 1 : 0, 0, System.nanoTime(), null);
    }

    void accessAction(int action, long key, String text) {
        byte[] payload = text == null ? null : text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        send(action <= 2 ? 17 : 264, action, (int)key, (int)(key >>> 32), System.nanoTime(), payload);
    }

    @Override public android.view.accessibility.AccessibilityNodeProvider getAccessibilityNodeProvider() {
        return reader != null && reader.enabled ? reader : null;
    }

    @Override public boolean dispatchHoverEvent(MotionEvent event) {
        if (reader.enabled && reader.explore(event)) return true;
        return super.dispatchHoverEvent(event);
    }

    void editorEvent(int kind, int a, int b, byte[] data) {
        send(kind, 0, a, b, System.nanoTime(), data);
    }

    private final ArrayDeque<KeyEvent> pendingKeys = new ArrayDeque<>();
    private boolean changingFocus;
    private long lastNavigationKey;

    void tab(boolean reverse) {
        navigate(reverse ? 2 : 0, System.nanoTime());
    }

    private void navigate(int mods, long time) {
        changingFocus = true;
        send(7, mods, 9, KeyEvent.KEYCODE_TAB, time, null);
        requestFrame();
    }

    private void resumeKeys() {
        lastNavigationKey = android.os.SystemClock.uptimeMillis();
        changingFocus = false;
        while (!changingFocus && !pendingKeys.isEmpty()) dispatchKeyEvent(pendingKeys.removeFirst());
    }

    private int backMode;
    private int requestedBack;
    private boolean backDown;
    private android.window.OnBackInvokedCallback backCallback;

    private final class Preview implements android.window.OnBackAnimationCallback {
        private int edge = -1;

        private void move(int phase, android.window.BackEvent event) {
            if ((backMode & PREVIEW) == 0) return;
            int side = event.getSwipeEdge();
            if (side != android.window.BackEvent.EDGE_LEFT && side != android.window.BackEvent.EDGE_RIGHT) return;
            edge = side;
            send(BACK_GESTURE, phase, Math.round(event.getProgress() * 10000), edge, System.nanoTime(), null);
        }

        @Override public void onBackStarted(android.window.BackEvent event) { move(BEGAN, event); }
        @Override public void onBackProgressed(android.window.BackEvent event) { move(CHANGED, event); }

        @Override public void onBackCancelled() {
            if (edge != -1) send(BACK_GESTURE, CANCELLED, 0, edge, System.nanoTime(), null);
            edge = -1;
        }

        @Override public void onBackInvoked() {
            back(edge);
            edge = -1;
        }
    }

    private void back(int edge) {
        if ((backMode & PREVIEW) != 0) {
            send(BACK_GESTURE, ENDED, 10000, edge, System.nanoTime(), null);
            return;
        }
        long time = System.nanoTime();
        send(7, 0, 27, KeyEvent.KEYCODE_BACK, time, null);
        send(18, 0, 27, KeyEvent.KEYCODE_BACK, time, null);
    }

    private void updateBack() {
        if (Build.VERSION.SDK_INT < 33) return;
        android.window.OnBackInvokedDispatcher dispatcher = findOnBackInvokedDispatcher();
        if (dispatcher == null) return;
        if (backMode != 0 && visible) {
            if (backCallback != null) return;
            backCallback = Build.VERSION.SDK_INT >= 34 ? new Preview() : () -> back(-1);
            dispatcher.registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        } else if (backCallback != null) {
            dispatcher.unregisterOnBackInvokedCallback(backCallback);
            backCallback = null;
        }
    }

    @Override public boolean dispatchKeyEventPreIme(KeyEvent e) {
        boolean burst = editor.hasFocus() && e.getEventTime() - lastNavigationKey < ViewConfiguration.getDoubleTapTimeout();
        if (burst && !e.isPrintingKey()) lastNavigationKey = e.getEventTime();
        if (e.getKeyCode() == KeyEvent.KEYCODE_TAB ||
                ((changingFocus || burst) && e.getKeyCode() != KeyEvent.KEYCODE_BACK)) {
            return dispatchKeyEvent(e);
        }
        return super.dispatchKeyEventPreIme(e);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                backDown = backMode != 0;
            }
            if (!backDown) return super.dispatchKeyEvent(e);
            if (e.getAction() == KeyEvent.ACTION_UP) {
                backDown = false;
                if (!e.isCanceled()) back(-1);
            }
            return true;
        }
        if (changingFocus) {
            pendingKeys.addLast(new KeyEvent(e));
            return true;
        }
        int code = e.getKeyCode();
        int key;
        switch (code) {
            case KeyEvent.KEYCODE_TAB: key = 9; break;
            case KeyEvent.KEYCODE_ESCAPE: key = 27; break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_ENTER: key = 13; break;
            case KeyEvent.KEYCODE_SPACE: key = 32; break;
            case KeyEvent.KEYCODE_DPAD_UP: key = 63232; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: key = 63233; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: key = 63234; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: key = 63235; break;
            default: return super.dispatchKeyEvent(e);
        }
        if (editor.hasFocus() && key != 9 && key != 27) return super.dispatchKeyEvent(e);
        int mods = (e.isMetaPressed() ? 1 : 0) | (e.isShiftPressed() ? 2 : 0)
                | (e.isAltPressed() ? 4 : 0) | (e.isCtrlPressed() ? 8 : 0)
                | (e.getRepeatCount() > 0 ? 16 : 0);
        if (key == 9 && e.getAction() == KeyEvent.ACTION_DOWN) {
            navigate(mods, e.getEventTime() * 1000000L);
            return true;
        }
        send(e.getAction() == KeyEvent.ACTION_UP ? 18 : 7, mods, key, code, e.getEventTime() * 1000000L, null);
        return true;
    }
    private int dp(float px) { return Math.round(16 * px / density); }

    private void send(int kind, int mods, int a, int b, long ns, byte[] bytes) {
        Handler owner = worker;
        if (owner == null) return;
        if (owner.getLooper().isCurrentThread()) dispatch(owner, kind, mods, a, b, ns, bytes);
        else owner.post(() -> dispatch(owner, kind, mods, a, b, ns, bytes));
    }

    private int dispatch(Handler owner, int kind, int mods, int a, int b, long ns, byte[] bytes) {
        return dispatch(owner, kind, mods, a, b, ns, bytes, true);
    }

    private int dispatch(Handler owner, int kind, int mods, int a, int b, long ns, byte[] bytes, boolean request) {
        int flags = event(token, kind, mods, a, b, ns, 0, bytes, null, reduced);
        if ((flags & SNAPSHOT) != 0) snapshot();
        reportBack(owner, flags);
        if (kind == DOWN) {
            dragging = (flags & DRAGGING) != 0;
            scrubbing = (flags & CAPTURE) != 0;
        }
        if (request && (flags & FRAME) != 0) post(() -> {
            if (worker == owner) requestFrame();
        });
        return flags;
    }

    private void reportBack(Handler owner, int flags) {
        int enabled = flags & (BACK | PREVIEW);
        if (enabled != requestedBack) {
            requestedBack = enabled;
            main.post(() -> {
                if (worker != owner) return;
                backMode = enabled;
                updateBack();
            });
        }
    }

    public boolean postEvent(int code, byte[] data) {
        Handler owner = worker;
        if (owner == null) return false;
        long ns = System.nanoTime();
        byte[] copy = data == null ? null : data.clone();
        return owner.post(() -> {
            if (worker == owner && token != 0) dispatch(owner, 265, 0, code, 0, ns, copy);
        });
    }

    private Surface target;
    private static final int FRAME_RATE_COMPATIBILITY_AT_LEAST = 2;
    private float voted, displayPeakHz, flingSpeed;
    private int votedCompatibility;
    private boolean touching, flinging, animating, sliding, boosting, displayArr, boostAnimations = true;
    private float[] velocityMap;
    private long intervalNs = 16_666_667L, lastFrameNs, lastVsyncNs, deadline, expectedPresentationNs;
    private final VsyncApi33 vsync = Build.VERSION.SDK_INT >= 33 ? new VsyncApi33(this) : null;
    private final Choreographer.FrameCallback frame = ns -> onVsync(ns, 0, 0);
    private final Runnable releaseRate = () -> vote(0, false);
    private final Runnable stationary = () -> { touching = false; updateRate(); };
    private final Runnable behindInsets = () -> {
        if (pending && visible && ready && underWay < OVERLAP) paint(lastVsyncNs);
    };

    private static final long MIN_HINT_TARGET_NS = 1_000_000L;
    private static final long MAX_HINT_TARGET_NS = 23_333_333L;
    private long grantedHintTargetNs = hintTargetNs(60f);
    private volatile long desiredHintTargetNs = grantedHintTargetNs;
    private HintApi31 hint;
    private long appliedHintTargetNs;
    private long lastHintTargetUpdateNs;

    private static boolean isValidHz(float hz) {
        return Float.isFinite(hz) && hz > 0f;
    }

    private static long hintTargetNs(float hz) {
        if (!isValidHz(hz)) hz = 60f;
        long targetNs = Math.round(700_000_000.0 / hz);
        return Math.max(MIN_HINT_TARGET_NS, Math.min(MAX_HINT_TARGET_NS, targetNs));
    }

    private static final class HintApi31 {
        private final PerformanceHintManager.Session session;
        final long preferredUpdateRateNs;

        private HintApi31(PerformanceHintManager.Session session, long preferredUpdateRateNs) {
            this.session = session;
            this.preferredUpdateRateNs = preferredUpdateRateNs;
        }

        static HintApi31 open(Context context, int[] tids, long targetNs) {
            try {
                PerformanceHintManager manager = context.getSystemService(PerformanceHintManager.class);
                if (manager == null) return null;
                long rateNs = manager.getPreferredUpdateRateNanos();
                PerformanceHintManager.Session session = manager.createHintSession(tids, targetNs);
                if (session == null) return null;
                return new HintApi31(session, rateNs > 0L ? rateNs : 0L);
            } catch (RuntimeException ignored) {
                return null;
            }
        }

        boolean updateTarget(long targetNs) {
            try {
                session.updateTargetWorkDuration(targetNs);
                return true;
            } catch (RuntimeException ignored) {
                return false;
            }
        }

        void reportActual(long elapsedNs) {
            try {
                session.reportActualWorkDuration(elapsedNs);
            } catch (RuntimeException ignored) {
            }
        }

        void close() {
            try {
                session.close();
            } catch (RuntimeException ignored) {
            }
        }
    }

    private static final class DisplayApi31 {
        static float[] alternativeRefreshRates(Display.Mode mode) {
            return mode.getAlternativeRefreshRates();
        }
    }

    private static final class VsyncApi33 {
        private final Choreographer.VsyncCallback callback;

        VsyncApi33(BloodView owner) {
            this.callback = data -> {
                long frameTimeNs = data.getFrameTimeNanos();
                Choreographer.FrameTimeline timeline = data.getPreferredFrameTimeline();
                long deadlineNs = timeline != null ? timeline.getDeadlineNanos() : 0L;
                owner.onVsync(frameTimeNs, deadlineNs, timeline != null ? timeline.getExpectedPresentationTimeNanos() : 0L);
            };
        }

        void post(Choreographer clock) {
            clock.postVsyncCallback(callback);
        }

        void remove(Choreographer clock) {
            clock.removeVsyncCallback(callback);
        }
    }

    private static final class DisplayApi37 {
        private static final java.lang.reflect.Method GET_VELOCITY_MAPPING = findVelocityMapping();
        private static final java.lang.reflect.Method GET_DP_PER_SECOND;
        private static final java.lang.reflect.Method GET_FRAME_PER_SECOND;

        static {
            java.lang.reflect.Method dp = null;
            java.lang.reflect.Method fps = null;
            try {
                Class<?> point = Class.forName("android.view.FrameRateVelocityPoint");
                dp = point.getMethod("getDpPerSecond");
                fps = point.getMethod("getFramePerSecond");
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
            GET_DP_PER_SECOND = dp;
            GET_FRAME_PER_SECOND = fps;
        }

        private static java.lang.reflect.Method findVelocityMapping() {
            try {
                return Display.class.getMethod("getFrameRateVelocityMapping");
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return null;
            }
        }

        static float[] velocityMapping(Display display) {
            if (display == null || GET_VELOCITY_MAPPING == null
                    || GET_DP_PER_SECOND == null || GET_FRAME_PER_SECOND == null) {
                return null;
            }
            try {
                Object raw = GET_VELOCITY_MAPPING.invoke(display);
                if (!(raw instanceof List<?>)) return null;
                List<?> list = (List<?>) raw;
                int n = list.size();
                if (n == 0 || n > 64) return null;
                float[] out = new float[n * 2];
                int count = 0;
                for (int i = 0; i < n; i++) {
                    Object item = list.get(i);
                    if (item == null) continue;
                    Object dpObj = GET_DP_PER_SECOND.invoke(item);
                    Object fpsObj = GET_FRAME_PER_SECOND.invoke(item);
                    if (!(dpObj instanceof Float) || !(fpsObj instanceof Float)) continue;
                    float dp = (Float) dpObj;
                    float fps = (Float) fpsObj;
                    if (!Float.isFinite(dp) || dp < 0f || !isValidHz(fps)) continue;
                    out[count * 2] = dp;
                    out[count * 2 + 1] = fps;
                    count++;
                }
                if (count == 0) return null;
                if (count * 2 == out.length) return out;
                float[] trimmed = new float[count * 2];
                System.arraycopy(out, 0, trimmed, 0, count * 2);
                return trimmed;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return null;
            }
        }
    }

    private static final class SurfaceApi37 {
        private static final java.lang.reflect.Method SET_PRODUCER_THROTTLING = findSetProducerThrottling();

        private static java.lang.reflect.Method findSetProducerThrottling() {
            try {
                return Surface.class.getMethod("setProducerThrottlingEnabled", boolean.class);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return null;
            }
        }

        static void disableProducerThrottling(Surface surface) {
            if (surface == null || SET_PRODUCER_THROTTLING == null) return;
            try {
                SET_PRODUCER_THROTTLING.invoke(surface, Boolean.FALSE);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
    }

    private void openHintSession(Context context, int uiTid) {
        if (Build.VERSION.SDK_INT < 31 || context == null) return;
        int workerTid = android.os.Process.myTid();
        if (workerTid <= 0) return;
        int[] tids = (uiTid > 0 && uiTid != workerTid)
                ? new int[] { workerTid, uiTid }
                : new int[] { workerTid };
        long targetNs = desiredHintTargetNs;
        hint = HintApi31.open(context, tids, targetNs);
        appliedHintTargetNs = hint != null ? targetNs : 0L;
        lastHintTargetUpdateNs = 0L;
    }

    private void syncHintTarget(long nowNs) {
        if (Build.VERSION.SDK_INT < 31 || hint == null) return;
        long targetNs = desiredHintTargetNs;
        if (targetNs == appliedHintTargetNs) return;
        long minGapNs = hint.preferredUpdateRateNs;
        if (minGapNs > 0L && lastHintTargetUpdateNs != 0L && nowNs - lastHintTargetUpdateNs < minGapNs) {
            return;
        }
        lastHintTargetUpdateNs = nowNs;
        if (hint.updateTarget(targetNs)) {
            appliedHintTargetNs = targetNs;
        }
    }

    private void reportHintWork(long elapsedNs, long nowNs) {
        if (Build.VERSION.SDK_INT < 31 || hint == null || elapsedNs <= 0L) return;
        syncHintTarget(nowNs);
        hint.reportActual(elapsedNs);
    }

    private void closeHintSession() {
        if (Build.VERSION.SDK_INT < 31 || hint == null) return;
        HintApi31 current = hint;
        hint = null;
        appliedHintTargetNs = 0L;
        lastHintTargetUpdateNs = 0L;
        current.close();
    }

    private static float peakRefreshRate(Display display) {
        Display.Mode current = display.getMode();
        float fallback = display.getRefreshRate();
        if (!isValidHz(fallback)) fallback = 60f;
        if (current == null) return fallback;
        float peak = isValidHz(current.getRefreshRate()) ? current.getRefreshRate() : 0f;
        boolean hasAlternatives = false;
        if (Build.VERSION.SDK_INT >= 31) {
            float[] alts = DisplayApi31.alternativeRefreshRates(current);
            if (alts != null) {
                for (float rate : alts) {
                    if (isValidHz(rate)) {
                        hasAlternatives = true;
                        if (rate > peak) peak = rate;
                    }
                }
            }
        }
        if (!hasAlternatives) {
            Display.Mode[] modes = display.getSupportedModes();
            if (modes != null) {
                int w = current.getPhysicalWidth();
                int h = current.getPhysicalHeight();
                for (Display.Mode mode : modes) {
                    if (mode == null) continue;
                    if (mode.getPhysicalWidth() == w && mode.getPhysicalHeight() == h) {
                        float rate = mode.getRefreshRate();
                        if (isValidHz(rate) && rate > peak) peak = rate;
                    }
                }
            }
        }
        return peak > 0f ? peak : fallback;
    }

    private float arrFlingFrameRate(float dpPerSec, float peak) {
        if (!Float.isFinite(dpPerSec) || dpPerSec < 0f) dpPerSec = 0f;
        float[] map = velocityMap;
        if (map != null && map.length >= 2) {
            float bestDp = -1f;
            float bestFps = 0f;
            float minDp = Float.POSITIVE_INFINITY;
            float minDpFps = 0f;
            for (int i = 0; i + 1 < map.length; i += 2) {
                float dp = map[i];
                float fps = map[i + 1];
                if (dp < minDp) {
                    minDp = dp;
                    minDpFps = fps;
                }
                if ((dpPerSec > dp || dp == 0f)
                        && (dp > bestDp || (dp == bestDp && fps > bestFps))) {
                    bestDp = dp;
                    bestFps = fps;
                }
            }
            float chosen = bestDp >= 0f ? bestFps : minDpFps;
            if (isValidHz(chosen)) return Math.min(chosen, peak);
        }
        if (dpPerSec > 300f) return peak;
        if (dpPerSec > 125f) return Math.min(80f, peak);
        return Math.min(60f, peak);
    }

    private void applyVsyncDeadline(long frameTimeNs, long deadlineNs) {
        if (deadlineNs <= frameTimeNs) return;
        long budgetNs = deadlineNs - frameTimeNs;
        long deadlineTargetNs = Math.round(budgetNs * 0.70);
        long capNs = Math.min(MAX_HINT_TARGET_NS, grantedHintTargetNs);
        desiredHintTargetNs = Math.max(MIN_HINT_TARGET_NS, Math.min(capNs, deadlineTargetNs));
    }

    public void setBoostAnimations(boolean enabled) {
        if (!main.getLooper().isCurrentThread()) {
            main.post(() -> setBoostAnimations(enabled));
            return;
        }
        boostAnimations = enabled;
        updateRate();
    }

    private void updateRate() {
        if (!visible || !ready || target == null || Build.VERSION.SDK_INT < 30) return;
        boolean active = touching || flinging || sliding || (animating && boostAnimations);
        if (active) {
            if (!boosting) main.removeCallbacks(releaseRate);
            boolean coast = displayArr && flinging && !touching && !sliding;
            vote(coast ? arrFlingFrameRate(flingSpeed, displayPeakHz) : displayPeakHz, displayArr);
        } else if (boosting) main.postDelayed(releaseRate, 750);
        boosting = active;
    }

    private void refreshRate() {
        Display display = getDisplay();
        if (display == null) return;
        displayPeakHz = peakRefreshRate(display);
        displayArr = Build.VERSION.SDK_INT >= 36 && display.hasArrSupport();
        velocityMap = displayArr && Build.VERSION.SDK_INT >= 37 ? DisplayApi37.velocityMapping(display) : null;
        float hz = display.getRefreshRate();
        if (!isValidHz(hz)) hz = 60f;
        intervalNs = Math.max(1_000_000L, Math.min(16_666_667L, Math.round(1_000_000_000.0 / hz)));
        desiredHintTargetNs = grantedHintTargetNs = hintTargetNs(hz);
        updateRate();
    }

    private void vote(float hz, boolean arr) {
        int compatibility = (Build.VERSION.SDK_INT >= 36 && arr && isValidHz(hz))
                ? FRAME_RATE_COMPATIBILITY_AT_LEAST
                : Surface.FRAME_RATE_COMPATIBILITY_DEFAULT;
        voteWithCompatibility(hz, compatibility);
    }

    @android.annotation.SuppressLint("WrongConstant")
    private void voteWithCompatibility(float hz, int compatibility) {
        if (Build.VERSION.SDK_INT < 30 || target == null || !target.isValid()) return;
        if (!isValidHz(hz)) {
            hz = 0f;
            compatibility = Surface.FRAME_RATE_COMPATIBILITY_DEFAULT;
        }
        if (hz == voted && compatibility == votedCompatibility) return;
        try {
            target.setFrameRate(hz, compatibility);
            voted = hz;
            votedCompatibility = compatibility;
        } catch (IllegalArgumentException | IllegalStateException ignored) {
        }
    }

    @Override public void onDisplayAdded(int id) {}
    @Override public void onDisplayRemoved(int id) {}
    @Override public void onDisplayChanged(int id) {
        Display display = getDisplay();
        if (display != null && display.getDisplayId() == id) refreshRate();
    }

    private void postVsync() {
        if (Build.VERSION.SDK_INT >= 33 && vsync != null) vsync.post(clock);
        else clock.postFrameCallback(frame);
    }

    private void removeVsync() {
        if (Build.VERSION.SDK_INT >= 33 && vsync != null) vsync.remove(clock);
        else clock.removeFrameCallback(frame);
    }

    public void requestFrame() {
        pending = true;
        armVsync();
    }

    private void armVsync() {
        if (!visible || !ready || scheduled || underWay >= OVERLAP) return;
        scheduled = true;
        postVsync();
    }

    private void stopFrames() {
        main.removeCallbacks(releaseRate);
        main.removeCallbacks(stationary);
        main.removeCallbacks(behindInsets);
        touching = flinging = animating = sliding = boosting = false;
        vote(0, false);
        removeVsync();
        scheduled = pending = false;
        cancelImeFollow();
        stopTouch();
    }

    private static boolean awaitUntil(CountDownLatch latch, long deadlineNs) {
        if (latch == null) return true;
        long remaining = deadlineNs - System.nanoTime();
        if (remaining <= 0) return latch.getCount() == 0;
        try {
            return latch.await(remaining, TimeUnit.NANOSECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return latch.getCount() == 0;
        }
    }

    private void slides(boolean on) {
        sliding = on;
        updateRate();
        requestFrame();
    }

    private void onVsync(long ns, long deadlineNs, long presentNs) {
        expectedPresentationNs = presentNs;
        scheduled = false;
        lastVsyncNs = ns;
        deadline = deadlineNs;
        applyVsyncDeadline(ns, deadlineNs);
        if (!visible || !ready || worker == null) return;
        if (sliding) {
            main.post(behindInsets);
        } else if ((pending || flinging || animating) && underWay < OVERLAP) paint(ns);
        if (flinging || animating) armVsync();
    }

    private CountDownLatch presented;

    private void drawInsetsFrame() {
        if (!visible || !ready || worker == null) return;
        main.removeCallbacks(behindInsets);
        long now = System.nanoTime();
        long until = now + Math.max(1_000_000L, Math.min(12_000_000L, intervalNs - 3_000_000L));
        if (deadline > now) until = Math.min(until, deadline);
        if (underWay >= OVERLAP || !awaitUntil(presented, until)) {
            requestFrame();
            return;
        }
        paint(now - lastVsyncNs < intervalNs ? lastVsyncNs : now);
        awaitUntil(presented, until);
    }

    private void paint(long rawNs) {
        flushMove();
        pending = false;
        underWay++;
        long ns = lastFrameNs = Math.max(lastFrameNs, rawNs);
        long interval = intervalNs;
        long presentNs = expectedPresentationNs > ns ? expectedPresentationNs : ns + interval;
        CountDownLatch done = presented = new CountDownLatch(1);
        boolean afterTab = changingFocus;
        boolean[] live = surfaceLive;
        Handler owner = worker;
        owner.post(() -> {
            long start = System.nanoTime();
            boolean draw = visible && ready && configured && surfaceLive == live;
            int flags;
            try {
                if (draw) advanceFling(owner, ns, interval, scrolledSinceTick);
                scrolledSinceTick = false;
                flags = draw ? event(token, TICK, 0, 0, 0, ns, presentNs, null, live, reduced) : 0;
            } finally {
                finishGpuWork(live);
                done.countDown();
            }
            if (draw) reportHintWork(System.nanoTime() - start, start);
            boolean moving = coasting();
            float speed = moving ? (float)Math.hypot(horizontal.viewportSpeed(), vertical.viewportSpeed()) / density : 0f;
            if ((flags & SNAPSHOT) != 0) snapshot();
            if (draw) reportBack(owner, flags);
            byte[] tree = reader.enabled && draw ? readerState(token) : null;
            byte[] state = (flags & 2) != 0 ? editorState(token) : null;
            android.graphics.Typeface font = state == null ? null : typeface(token, state[68] & 255);
            main.post(() -> {
                if (worker != owner) return;
                underWay--;
                if (visible && ready && surfaceLive == live) {
                    flinging = moving;
                    flingSpeed = speed;
                    animating = (flags & FRAME) != 0;
                    updateRate();
                    editor.sync(state, density, font);
                    if (afterTab) resumeKeys();
                    if (tree != null) reader.update(tree, density);
                    if (animating || moving) pending = true;
                }
                if (pending) armVsync();
            });
        });
    }

    private VelocityTracker velocity;
    private float x, y;
    private boolean scrolling, scrubbing, scrolledSinceTick;
    private int flingX, flingY;

    private void stopTouch() {
        touching = flinging = false;
        updateRate();
        if (latestMove != null) {
            latestMove.recycle();
            latestMove = null;
        }
        long ns = System.nanoTime();
        if (worker != null) worker.post(() -> cancelTouch(ns));
    }

    private void cancelTouch(long ns) {
        if (coasting()) {
            horizontal.finish();
            vertical.finish();
            send(SCROLL, PRECISE | CANCELLED << 19, 0, 0, ns, null);
        }
        if (velocity != null) {
            if (scrolling) send(SCROLL, PRECISE | CANCELLED << 16, 0, 0, ns, null);
            else send(BLUR, 0, 0, 0, ns, null);
            velocity.recycle();
            velocity = null;
        }
        span = 0;
        dragging = scrolling = scrubbing = scrolledSinceTick = false;
    }

    private static final class FlingAxis {
        private static final float INFLEXION = 0.35f;
        private static final float START_TENSION = 0.5f;
        private static final float END_TENSION = 1.0f;
        private static final float P1 = START_TENSION * INFLEXION;
        private static final float P2 = 1.0f - END_TENSION * (1.0f - INFLEXION);
        private static final float DECELERATION_RATE = (float)(Math.log(0.78) / Math.log(0.9));
        private static final int SAMPLES = 100;
        private static final float[] SPLINE = new float[SAMPLES + 1];

        static {
            float xMin = 0.0f;
            for (int i = 0; i < SAMPLES; i++) {
                float alpha = (float)i / SAMPLES;
                float xMax = 1.0f;
                float x, coef;
                while (true) {
                    x = xMin + (xMax - xMin) / 2.0f;
                    coef = 3.0f * x * (1.0f - x);
                    float tx = coef * ((1.0f - x) * P1 + x * P2) + x * x * x;
                    if (Math.abs(tx - alpha) < 1e-5f) break;
                    if (tx > alpha) xMax = x;
                    else xMin = x;
                }
                SPLINE[i] = coef * ((1.0f - x) * START_TENSION + x) + x * x * x;
            }
            SPLINE[SAMPLES] = 1.0f;
        }

        boolean finished = true;
        int position;
        private boolean started;
        private long startNs;
        private double durationNs;
        private double distance;
        private float velocity;

        void fling(int initialVelocity, float density) {
            finish();
            if (initialVelocity == 0 || !(density > 0)) return;
            float friction = ViewConfiguration.getScrollFriction();
            float physicalCoeff = SensorManager.GRAVITY_EARTH * 39.37f * (density * 160.0f) * 0.84f;
            double l = Math.log(INFLEXION * Math.abs((double)initialVelocity) / (friction * physicalCoeff));
            double decelMinusOne = DECELERATION_RATE - 1.0;
            durationNs = 1_000_000_000.0 * Math.exp(l / decelMinusOne);
            double total = friction * physicalCoeff * Math.exp(DECELERATION_RATE / decelMinusOne * l);
            distance = initialVelocity < 0 ? -total : total;
            if (!(durationNs > 0) || Math.round(distance) == 0) {
                finish();
                return;
            }
            velocity = initialVelocity;
            finished = false;
        }

        void update(long frameNs, long intervalNs, boolean hadDragMove) {
            if (finished) return;
            if (!started) {
                started = true;
                if (hadDragMove) {
                    startNs = frameNs;
                    return;
                }
                startNs = frameNs - intervalNs;
            }
            long elapsedNs = frameNs - startNs;
            if (elapsedNs <= 0) return;
            if (elapsedNs >= durationNs) {
                position = (int)Math.round(distance);
                velocity = 0;
                finished = true;
                return;
            }
            double t = elapsedNs / durationNs;
            int index = (int)(SAMPLES * t);
            double distanceCoef = 1.0;
            double velocityCoef = 0.0;
            if (index < SAMPLES) {
                double tInf = (double)index / SAMPLES;
                double tSup = (double)(index + 1) / SAMPLES;
                double dInf = SPLINE[index];
                double dSup = SPLINE[index + 1];
                velocityCoef = (dSup - dInf) / (tSup - tInf);
                distanceCoef = dInf + (t - tInf) * velocityCoef;
            }
            position = (int)Math.round(distanceCoef * distance);
            velocity = (float)(velocityCoef * distance * 1_000_000_000.0 / durationNs);
        }

        float viewportSpeed() {
            return finished ? 0 : -velocity;
        }

        void finish() {
            finished = true;
            started = false;
            startNs = 0;
            durationNs = 0;
            distance = 0;
            position = 0;
            velocity = 0;
        }
    }

    private boolean coasting() {
        return !horizontal.finished || !vertical.finished;
    }

    private static byte[] speeds(float vx, float vy) {
        return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                .putFloat(vx).putFloat(vy).array();
    }

    private void finishFling(long ns) {
        horizontal.finish();
        vertical.finish();
        send(SCROLL, PRECISE | ENDED << 19, 0, 0, ns, null);
    }

    private void advanceFling(Handler owner, long ns, long intervalNs, boolean hadDragMove) {
        if (!coasting()) return;
        horizontal.update(ns, intervalNs, hadDragMove);
        vertical.update(ns, intervalNs, hadDragMove);
        int nextX = horizontal.position, nextY = vertical.position;
        if (coasting() && nextX == flingX && nextY == flingY) return;
        int phase = coasting() ? CHANGED : ENDED;
        byte[] speed = phase == ENDED ? null : speeds(horizontal.viewportSpeed(), vertical.viewportSpeed());
        int flags = dispatch(owner, SCROLL, PRECISE | phase << 19,
                dp(nextX) - dp(flingX), dp(nextY) - dp(flingY), ns, speed, !configured);
        if (phase == CHANGED && ((flags & STOP_FLING) != 0 || (flags & FRAME) == 0)) {
            finishFling(ns);
        }
        flingX = nextX;
        flingY = nextY;
    }

    private MotionEvent latestMove;

    private void flushMove() {
        if (latestMove == null) return;
        MotionEvent move = latestMove;
        latestMove = null;
        postTouch(move);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!ready) return false;
        int action = e.getActionMasked();
        touching = action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL;
        main.removeCallbacks(stationary);
        if (touching) main.postDelayed(stationary, 3000);
        updateRate();
        if (e.getActionMasked() == MotionEvent.ACTION_MOVE && e.getPointerCount() == 1) {
            if (latestMove != null) {
                for (int i = 0; i < e.getHistorySize(); i++) {
                    latestMove.addBatch(e.getHistoricalEventTime(i), e.getHistoricalX(i),
                            e.getHistoricalY(i), e.getHistoricalPressure(i), e.getHistoricalSize(i), e.getMetaState());
                }
                latestMove.addBatch(e.getEventTime(), e.getX(), e.getY(), e.getPressure(), e.getSize(), e.getMetaState());
                return true;
            }
            latestMove = MotionEvent.obtain(e);
            requestFrame();
            return true;
        }
        flushMove();
        postTouch(MotionEvent.obtain(e));
        requestFrame();
        return true;
    }

    private void postTouch(MotionEvent copy) {
        Handler owner = worker;
        editor.afterTyping(() -> {
            if (worker != owner || !ready) {
                copy.recycle();
                return;
            }
            owner.post(() -> {
                handleTouch(owner, copy);
                copy.recycle();
            });
        });
    }

    private float startX, startY;

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (intercept) return true;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            startX = e.getX();
            startY = e.getY();
            return false;
        }
        if (action != MotionEvent.ACTION_MOVE || e.getPointerCount() != 1 || !ready) return false;
        float dx = e.getX() - startX, dy = e.getY() - startY;
        if (dy <= config.getScaledTouchSlop() || dy < Math.abs(dx) * 1.5f) return false;
        if (e.getEventTime() - e.getDownTime() >= ViewConfiguration.getLongPressTimeout()) return false;
        if (editor.canScrollVertically(-1)) return false;
        MotionEvent start = MotionEvent.obtain(e.getDownTime(), e.getEventTime(), MotionEvent.ACTION_DOWN, startX, startY, e.getMetaState());
        touching = true;
        flushMove();
        postTouch(start);
        requestFrame();
        return true;
    }

    public void keepGestures(int from, int to) {
        if (Build.VERSION.SDK_INT < 29) return;
        setSystemGestureExclusionRects(to > from
                ? java.util.List.of(new android.graphics.Rect(0, from, getWidth(), to)) : java.util.List.of());
    }

    private final ImeFollower imeFollower = Build.VERSION.SDK_INT >= 30 ? new ImeFollower() : null;
    private int imeHeight;
    private android.animation.ValueAnimator settling;

    public void pullKeyboard(int down) {
        if (imeFollower == null) return;
        if (settling != null) settling.cancel();
        if (!imeFollower.isActive() && edges != null) {
            imeHeight = edges.getInsets(WindowInsets.Type.ime()).bottom - edges.getInsets(WindowInsets.Type.navigationBars()).bottom;
        }
        if (imeHeight > 0) imeFollower.follow(1f - (float)down / imeHeight);
    }

    public void releaseKeyboard(boolean shuts) {
        if (imeFollower == null || imeFollower.controller == null || reduced) {
            if (imeFollower != null) imeFollower.release(!shuts);
            if (shuts) editor.hideKeyboard();
            return;
        }
        settling = android.animation.ValueAnimator.ofFloat(imeFollower.fraction, shuts ? 0f : 1f);
        settling.setDuration(160);
        settling.setInterpolator(new android.view.animation.DecelerateInterpolator());
        settling.addUpdateListener(a -> {
            if (imeFollower.isActive()) imeFollower.follow((float)a.getAnimatedValue());
        });
        settling.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationCancel(android.animation.Animator a) { settling = null; }
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (a == settling) {
                    settling = null;
                    imeFollower.release(!shuts);
                }
            }
        });
        settling.start();
    }

    private void cancelImeFollow() {
        if (settling != null) settling.cancel();
        if (imeFollower != null) imeFollower.release(true);
    }

    private boolean isTouchExplorationEnabled() {
        AccessibilityManager am = getContext().getSystemService(AccessibilityManager.class);
        return am != null && am.isTouchExplorationEnabled();
    }

    private void resyncImeInsets() {
        if (!isAttachedToWindow() || worker == null) return;
        if (animations == 0) updateEdges(getRootWindowInsets());
        requestApplyInsets();
        postOnAnimation(() -> {
            if (!isAttachedToWindow() || worker == null) return;
            if (animations == 0) updateEdges(getRootWindowInsets());
            requestApplyInsets();
        });
    }
    private final class ImeFollower {
        private WindowInsetsAnimationController controller;
        private CancellationSignal cancellation;
        private boolean requested;
        private boolean refused;
        private boolean orphanShown = true;
        private float fraction = 1f;
        private int generation;

        boolean isActive() {
            return requested || controller != null;
        }

        void follow(float rawFraction) {
            if (Build.VERSION.SDK_INT < 30 || !isAttachedToWindow() || !hasWindowFocus()
                    || isTouchExplorationEnabled()) {
                release(true);
                return;
            }
            fraction = clampFraction(rawFraction);
            if (controller != null) {
                apply(controller);
                return;
            }
            if (requested || refused) return;
            WindowInsetsController insetsController = getWindowInsetsController();
            if (insetsController == null) return;
            final int gen = ++generation;
            final CancellationSignal signal = new CancellationSignal();
            requested = true;
            cancellation = signal;
            WindowInsetsAnimationControlListener listener = new WindowInsetsAnimationControlListener() {
                @Override public void onReady(WindowInsetsAnimationController c, int types) {
                    if (c == null) return;
                    if (!requested || gen != generation || signal.isCanceled()
                            || !isAttachedToWindow() || !hasWindowFocus()
                            || isTouchExplorationEnabled()) {
                        boolean shown = (requested && gen == generation)
                                ? clampFraction(fraction) >= 0.5f : orphanShown;
                        if (gen == generation) reset();
                        finishSafely(c, shown);
                        resyncImeInsets();
                        return;
                    }
                    controller = c;
                    apply(c);
                }

                @Override public void onFinished(WindowInsetsAnimationController c) {
                    if (gen == generation && (controller == null || controller == c)) {
                        reset();
                    }
                    resyncImeInsets();
                }

                @Override public void onCancelled(WindowInsetsAnimationController c) {
                    if (gen == generation && (c == null || controller == null || controller == c)) {
                        boolean wasRequested = requested;
                        reset();
                        if (wasRequested && !signal.isCanceled()) refused = true;
                    }
                    resyncImeInsets();
                }
            };
            try {
                insetsController.controlWindowInsetsAnimation(
                        WindowInsets.Type.ime(), -1L, new LinearInterpolator(), signal, listener);
            } catch (RuntimeException ignored) {
                if (gen == generation) {
                    reset();
                    refused = true;
                }
            }
        }

        void release(boolean shown) {
            refused = false;
            WindowInsetsAnimationController current = controller;
            CancellationSignal pending = cancellation;
            if (current == null && !requested && pending == null) return;
            orphanShown = shown;
            generation++;
            reset();
            if (current != null) {
                end(current, shown);
            } else if (pending != null) {
                try {
                    pending.cancel();
                } catch (RuntimeException ignored) {
                }
            }
        }

        private float clampFraction(float f) {
            if (Float.isNaN(f) || f <= 0f) return 0f;
            if (f >= 1f) return 1f;
            return f;
        }

        private void apply(WindowInsetsAnimationController c) {
            try {
                if (!c.isReady() || c.isFinished() || c.isCancelled()) return;
                float clamped = clampFraction(fraction);
                int hidden = c.getHiddenStateInsets().bottom;
                int shown = c.getShownStateInsets().bottom;
                int bottom = Math.max(0, hidden + Math.round((shown - hidden) * clamped));
                c.setInsetsAndAlpha(Insets.of(0, 0, 0, bottom), 1f, clamped);
            } catch (RuntimeException ignored) {
            }
        }

        private void end(WindowInsetsAnimationController c, boolean shown) {
            try {
                if (c.isReady() && !c.isFinished() && !c.isCancelled()) {
                    fraction = shown ? 1f : 0f;
                    apply(c);
                    c.finish(shown);
                }
            } catch (RuntimeException ignored) {
            }
            resyncImeInsets();
        }

        private void finishSafely(WindowInsetsAnimationController c, boolean shown) {
            try {
                if (c.isReady() && !c.isFinished() && !c.isCancelled()) {
                    c.finish(shown);
                }
            } catch (RuntimeException ignored) {
            }
        }

        private void reset() {
            controller = null;
            cancellation = null;
            requested = false;
        }
    }

    private float span;
    private int centerX, centerY;
    private void pinch(MotionEvent e, long ns) {
        int action = e.getActionMasked();
        if (e.getPointerCount() != 2 || action == MotionEvent.ACTION_POINTER_UP ||
                action == MotionEvent.ACTION_CANCEL) {
            span = 0;
            return;
        }
        float dx = e.getX(1) - e.getX(0);
        float dy = e.getY(1) - e.getY(0);
        float next = (float)Math.hypot(dx, dy);
        float ratio = span > 0 && next > 0 ? next / span : 1;
        int cx = dp(e.getX(0) + dx / 2);
        int cy = dp(e.getY(0) + dy / 2);
        byte[] pan = null;
        if (action == MotionEvent.ACTION_MOVE && span > 0) {
            pan = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                    .putInt(cx - centerX).putInt(cy - centerY).array();
        }
        span = next;
        centerX = cx;
        centerY = cy;
        send(PINCH, Float.floatToIntBits(ratio), cx, cy, ns, pan);
    }

    private void moveTouch(MotionEvent e, long ns) {
        float dx = e.getX() - x, dy = e.getY() - y;
        if (!scrolling && !scrubbing) {
            if (Math.hypot(dx, dy) <= config.getScaledTouchSlop()) return;
            scrubbing = dragging && Math.abs(dx) >= Math.abs(dy);
            if (dragging && !scrubbing) send(BLUR, 0, 0, 0, ns, null);
        }
        if (scrubbing) {
            send(MOVE, 0, dp(e.getX()), dp(e.getY()), ns, null);
        } else {
            send(SCROLL, PRECISE | (scrolling ? CHANGED : BEGAN) << 16,
                    dp(e.getX()) - dp(x), dp(e.getY()) - dp(y), ns, null);
            scrolling = scrolledSinceTick = true;
            x = e.getX();
            y = e.getY();
        }
    }

    private void handleTouch(Handler owner, MotionEvent e) {
        long ns = e.getEventTime() * 1000000L;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            cancelTouch(ns);
            x = e.getX();
            y = e.getY();
            velocity = VelocityTracker.obtain();
            send(DOWN, 0, dp(x), dp(y), ns, null);
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN) cancelTouch(ns);
        if (e.getPointerCount() > 1) {
            pinch(e, ns);
            return;
        }
        if (velocity == null) return;
        velocity.addMovement(e);
        if (action == MotionEvent.ACTION_CANCEL) cancelTouch(ns);
        else if (action == MotionEvent.ACTION_MOVE) moveTouch(e, ns);
        else if (action == MotionEvent.ACTION_UP) {
            if (!scrubbing && (e.getX() != x || e.getY() != y)) moveTouch(e, ns);
            if (scrolling) {
                velocity.computeCurrentVelocity(1000, config.getScaledMaximumFlingVelocity());
                int vx = (int)velocity.getXVelocity(), vy = (int)velocity.getYVelocity();
                byte[] speed = speeds(-vx, -vy);
                int flags = dispatch(owner, SCROLL, PRECISE | ENDED << 16, 0, 0, ns, speed);
                if ((flags & STOP_FLING) == 0 && Math.hypot(vx, vy) >= config.getScaledMinimumFlingVelocity()) {
                    flingX = flingY = 0;
                    flags = dispatch(owner, SCROLL, PRECISE | BEGAN << 19, 0, 0, ns, speed);
                    if ((flags & STOP_FLING) != 0) {
                        finishFling(ns);
                    } else {
                        horizontal.fling(vx, density);
                        vertical.fling(vy, density);
                        if (coasting()) main.post(this::requestFrame);
                        else finishFling(ns);
                    }
                }
            } else send(UP, 0, dp(e.getX()), dp(e.getY()), ns, null);
            velocity.recycle();
            velocity = null;
        }
    }

    @Override public boolean onHoverEvent(MotionEvent e) {
        boolean exit = e.getActionMasked() == MotionEvent.ACTION_HOVER_EXIT;
        send(MOVE, 0, exit ? -16 : dp(e.getX()), exit ? -16 : dp(e.getY()), e.getEventTime() * 1000000L, null);
        return true;
    }

    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        if (e.getActionMasked() != MotionEvent.ACTION_SCROLL) return super.onGenericMotionEvent(e);
        long ns = e.getEventTime() * 1000000L;
        send(MOVE, 0, dp(e.getX()), dp(e.getY()), ns, null);
        send(SCROLL, 0, dp(-e.getAxisValue(MotionEvent.AXIS_HSCROLL) * config.getScaledHorizontalScrollFactor()),
                dp(e.getAxisValue(MotionEvent.AXIS_VSCROLL) * config.getScaledVerticalScrollFactor()), ns, null);
        return true;
    }
}
