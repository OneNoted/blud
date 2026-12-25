package io.github.onenoted.blud;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;

import java.io.IOException;
import java.util.Collections;

final class Film {
    private static final int TICK = 100, SHOWS = 2_400;
    private static Film now;
    private final MainActivity on;
    private final FrameLayout stage;
    private final MediaPlayer player = new MediaPlayer();
    private final Bar bar;
    private final boolean sound;
    private TextureView seen;
    private Surface surface;
    private AudioFocusRequest focus;
    private boolean ready, over;
    private long touched;

    private Film(MainActivity on, boolean sound, int ground) {
        this.on = on;
        this.sound = sound;
        stage = new FrameLayout(on);
        stage.setBackgroundColor(sound ? ground : Color.BLACK);
        bar = new Bar(on, sound && Color.luminance(ground) > 0.5f ? Color.BLACK : Color.WHITE);
        if (!sound) {
            seen = new TextureView(on);
            seen.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                @Override public void onSurfaceTextureAvailable(SurfaceTexture t, int w, int h) {
                    if (over) return;
                    surface = new Surface(t);
                    player.setSurface(surface);
                }

                @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t, int w, int h) { }
                @Override public void onSurfaceTextureUpdated(SurfaceTexture t) { }

                @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture t) {
                    if (!over) player.setSurface(null);
                    if (surface != null) surface.release();
                    surface = null;
                    return true;
                }
            });
            stage.addView(seen, new FrameLayout.LayoutParams(1, 1, Gravity.CENTER));
            stage.setOnClickListener(v -> turn());
        }
        stage.addView(bar, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, bar.px(56), sound ? Gravity.CENTER : Gravity.BOTTOM));
        stage.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (r - l != or - ol || b - t != ob - ot) stage.post(this::fit); });
    }

    static void open(MainActivity on, String address, boolean far, boolean sound, int ground) {
        shut();
        Film f = new Film(on, sound, ground);
        now = f;
        f.stage.setVisibility(View.INVISIBLE);
        on.glass.addView(f.stage, 1, 1);
        Media.hands.execute(() -> {
            boolean fine = !far || Web.outside(Uri.parse(address));
            f.stage.post(() -> {
                if (now != f) return;
                if (fine) f.load(address);
                else f.fail("blud does not open addresses inside your network for an agent");
            });
        });
    }

    static boolean place(int x, int y, int w, int h) {
        if (now == null) return false;
        FrameLayout.LayoutParams at = (FrameLayout.LayoutParams)now.stage.getLayoutParams();
        at.leftMargin = x;
        at.topMargin = y;
        at.width = w;
        at.height = h;
        now.stage.setLayoutParams(at);
        now.stage.setVisibility(View.VISIBLE);
        return true;
    }

    static void rest() { if (now != null && now.ready && now.player.isPlaying()) now.turn(); }

    static void shut() {
        Film f = now;
        now = null;
        if (f == null) return;
        f.over = true;
        f.quiet();
        f.player.release();
        f.on.glass.removeView(f.stage);
    }

    private void load(String address) {
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(sound ? AudioAttributes.CONTENT_TYPE_MUSIC : AudioAttributes.CONTENT_TYPE_MOVIE).build());
        player.setOnPreparedListener(p -> {
            if (now != this) return;
            ready = true;
            fit();
            Shell.send(Shell.WEB_SAYS, "ready");
            turn();
        });
        player.setOnVideoSizeChangedListener((p, w, h) -> fit());
        player.setOnCompletionListener(p -> {
            quiet();
            bar.invalidate();
        });
        player.setOnErrorListener((p, what, extra) -> {
            if (now == this) fail(sound ? "this sound could not be played" : "this film could not be played");
            return true;
        });
        try {
            player.setDataSource(on, Uri.parse(address), Collections.singletonMap("android-allow-cross-domain-redirect", "0"));
            player.prepareAsync();
        } catch (IOException | RuntimeException none) { fail(sound ? "this sound could not be loaded" : "this film could not be loaded"); }
    }

    private void fail(String why) {
        shut();
        Shell.send(Shell.WEB_SAYS, "why " + why);
    }

    private void fit() {
        if (seen == null || over || !ready) return;
        int w = player.getVideoWidth(), h = player.getVideoHeight(), wide = stage.getWidth(), tall = stage.getHeight();
        if (w < 1 || h < 1 || wide < 2 || tall < 2) return;
        float k = Math.min(wide / (float)w, tall / (float)h);
        seen.setLayoutParams(new FrameLayout.LayoutParams(Math.round(w * k), Math.round(h * k), Gravity.CENTER));
    }

    private void turn() {
        if (!ready || over) return;
        touched = System.currentTimeMillis();
        if (player.isPlaying()) {
            player.pause();
            quiet();
        } else {
            AudioManager ears = on.getSystemService(AudioManager.class);
            focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setOnAudioFocusChangeListener(change -> { if (change < 0 && now == this && player.isPlaying()) turn(); }).build();
            ears.requestAudioFocus(focus);
            player.start();
            stage.setKeepScreenOn(!sound);
        }
        bar.setContentDescription(player.isPlaying() ? "pause" : "play");
        bar.invalidate();
    }

    private void quiet() {
        stage.setKeepScreenOn(false);
        if (focus != null) on.getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);
        focus = null;
    }

    private static String clock(int ms) {
        int s = ms / 1000, h = s / 3600, m = s % 3600 / 60;
        String low = (s % 60 < 10 ? "0" : "") + s % 60;
        return h > 0 ? h + ":" + (m < 10 ? "0" : "") + m + ":" + low : m + ":" + low;
    }

    private final class Bar extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(), words = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path sign = new Path();
        private final int ink;
        private final float unit;
        private float held = -1;

        Bar(Context on, int ink) {
            super(on);
            this.ink = ink;
            unit = getResources().getDisplayMetrics().density;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(1.4f * unit);
            line.setStrokeJoin(Paint.Join.MITER);
            words.setTextSize(14 * unit);
            try { words.setTypeface(Typeface.createFromAsset(on.getAssets(), "fonts/OpenMonoKinky-SemiCondensed.ttf")); } catch (RuntimeException none) { words.setTypeface(Typeface.MONOSPACE); }
            setContentDescription("play");
            setOnClickListener(v -> turn());
        }

        int px(float n) { return Math.round(n * unit); }

        private float from() { return px(56); }

        private float to() { return getWidth() - px(20) - words.measureText(clock(length()) + " / " + clock(length())) - px(14); }

        private int length() { return ready ? Math.max(player.getDuration(), 0) : 0; }

        @Override protected void onDraw(Canvas c) {
            boolean plays = ready && player.isPlaying(), shows = sound || !plays || held >= 0 || System.currentTimeMillis() < touched + SHOWS;
            if (plays) postInvalidateDelayed(TICK);
            if (!shows || !ready) return;
            if (!sound) c.drawColor(0xb0000000);
            float mid = getHeight() / 2f, s = 18 * unit / 16, x = px(28) - 8 * s, y = mid - 8 * s;
            line.setColor(ink);
            sign.rewind();
            if (plays) {
                sign.moveTo(x + 5.4f * s, y + 3 * s);
                sign.lineTo(x + 5.4f * s, y + 13 * s);
                sign.moveTo(x + 10.6f * s, y + 3 * s);
                sign.lineTo(x + 10.6f * s, y + 13 * s);
            } else {
                sign.moveTo(x + 4.6f * s, y + 2.8f * s);
                sign.lineTo(x + 12.8f * s, y + 8 * s);
                sign.lineTo(x + 4.6f * s, y + 13.2f * s);
                sign.close();
            }
            c.drawPath(sign, line);
            int all = length(), at = held >= 0 ? Math.round(held * all) : Math.min(player.getCurrentPosition(), all);
            float a = from(), b = to(), h = px(held >= 0 ? 4 : 2);
            fill.setColor(ink & 0x40ffffff);
            c.drawRect(a, mid - h / 2, b, mid + h / 2, fill);
            fill.setColor(ink);
            float here = all > 0 ? a + (b - a) * at / all : a;
            c.drawRect(a, mid - h / 2, here, mid + h / 2, fill);
            c.drawRect(here - px(1.5f), mid - px(6), here + px(1.5f), mid + px(6), fill);
            words.setColor(ink & 0xc0ffffff);
            c.drawText(clock(at) + " / " + clock(all), b + px(14), mid + 5 * unit, words);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            boolean track = ready && e.getX() > from() - px(8) && e.getX() < to() + px(8);
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && !track) return super.onTouchEvent(e);
            if (held < 0 && e.getActionMasked() != MotionEvent.ACTION_DOWN) return super.onTouchEvent(e);
            held = Math.min(Math.max((e.getX() - from()) / Math.max(to() - from(), 1), 0), 1);
            touched = System.currentTimeMillis();
            if (e.getActionMasked() == MotionEvent.ACTION_UP) player.seekTo(Math.round(held * length()), MediaPlayer.SEEK_CLOSEST);
            if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) held = -1;
            invalidate();
            return true;
        }
    }
}
