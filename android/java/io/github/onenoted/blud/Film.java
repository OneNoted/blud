package io.github.onenoted.blud;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaPlayer;
import android.net.Uri;
import android.text.Html;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

final class Film {
    private static final int SHOWS = 2_600, FADE = 180, PULSE = 620, RED = 0xffdc1f3a, DARK = 0xff0a0a0a, BARS = 160;
    private static final float[] PACES = { 1, 1.25f, 1.5f, 2, 0.5f };
    private static final Map<String, Integer> spots = new HashMap<>();
    private static final Map<String, String> none = Collections.singletonMap("android-allow-cross-domain-redirect", "0");
    private static Film now;
    private final MainActivity on;
    private final String key, title;
    private final FrameLayout stage;
    private final MediaPlayer player = new MediaPlayer();
    private final Face face;
    private final boolean sound, still;
    private TextureView seen;
    private Surface surface;
    private AudioFocusRequest focus;
    private boolean ready, over, ended;
    private float pace = 1;

    private Film(MainActivity on, String key, String page, int ground) {
        this.on = on;
        this.key = key;
        sound = page.contains("<body class=\"sound");
        still = page.contains(" still\"");
        int a = page.indexOf("<title>"), b = page.indexOf("</title>");
        title = a < 0 || b < a ? "" : Html.fromHtml(page.substring(a + 7, b), 0).toString();
        stage = new FrameLayout(on);
        stage.setBackgroundColor(sound ? ground : Color.BLACK);
        face = new Face(on, sound && Color.luminance(ground) > 0.5f ? Color.BLACK : Color.WHITE);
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
        }
        stage.addView(face, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        stage.addOnLayoutChangeListener((v, l, t, r, bottom, ol, ot, or, ob) -> { if (r - l != or - ol || bottom - t != ob - ot) stage.post(this::fit); });
    }

    static void open(MainActivity on, String key, String address, boolean far, String page, int ground) {
        shut();
        Film f = new Film(on, key, page, ground);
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
            if (fine && f.sound) f.hears(address);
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

    static void rest() { if (now != null && now.plays()) now.turn(); }

    static void shut() {
        Film f = now;
        now = null;
        if (f == null) return;
        if (f.ready) spots.put(f.key, f.ended ? 0 : f.player.getCurrentPosition());
        f.over = true;
        f.quiet();
        f.player.release();
        f.on.glass.removeView(f.stage);
    }

    private boolean plays() { return ready && !over && player.isPlaying(); }

    private int length() { return ready ? Math.max(player.getDuration(), 0) : 0; }

    private void load(String address) {
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(sound ? AudioAttributes.CONTENT_TYPE_MUSIC : AudioAttributes.CONTENT_TYPE_MOVIE).build());
        player.setOnPreparedListener(p -> {
            if (now != this) return;
            ready = true;
            fit();
            Shell.send(Shell.WEB_SAYS, "ready");
            int from = spots.getOrDefault(key, 0);
            if (from > 1_000 && from < length() - 1_500) player.seekTo(from, MediaPlayer.SEEK_CLOSEST);
            turn();
        });
        player.setOnVideoSizeChangedListener((p, w, h) -> fit());
        player.setOnSeekCompleteListener(p -> face.sought());
        player.setOnCompletionListener(p -> {
            ended = true;
            quiet();
            face.show();
        });
        player.setOnErrorListener((p, what, extra) -> {
            if (now == this) fail(sound ? "this sound could not be played" : "this film could not be played");
            return true;
        });
        try {
            player.setDataSource(on, Uri.parse(address), none);
            player.prepareAsync();
        } catch (IOException | RuntimeException bad) { fail(sound ? "this sound could not be loaded" : "this film could not be loaded"); }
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
        if (player.isPlaying()) {
            player.pause();
            quiet();
        } else {
            AudioManager ears = on.getSystemService(AudioManager.class);
            focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setOnAudioFocusChangeListener(change -> { if (change < 0 && now == this && player.isPlaying()) turn(); }).build();
            ears.requestAudioFocus(focus);
            ended = false;
            player.start();
            hurry(pace);
            stage.setKeepScreenOn(!sound);
        }
        face.show();
    }

    private void hurry(float to) {
        try { if (plays() && player.getPlaybackParams().getSpeed() != to) player.setPlaybackParams(player.getPlaybackParams().setSpeed(to)); } catch (RuntimeException unable) { Report.add("no speed: " + unable.getClass().getSimpleName()); }
    }

    private void quiet() {
        stage.setKeepScreenOn(false);
        if (focus != null) on.getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);
        focus = null;
    }

    private void keep() {
        Bitmap still = seen == null || !ready ? null : seen.getBitmap(player.getVideoWidth(), player.getVideoHeight());
        if (still == null) return;
        int s = player.getCurrentPosition() / 1000;
        String name = (title.isEmpty() ? "video" : title.replaceAll("[/\\\\\\n]", " ")) + " at " + s / 60 + "m" + (s % 60 < 10 ? "0" : "") + s % 60 + "s.png";
        String owner = Core.composer;
        Media.hands.execute(() -> {
            try {
                File to = Shares.fresh(Attic.room(on), name);
                try (FileOutputStream out = new FileOutputStream(to)) {
                    if (!still.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException();
                }
                Media.add(Attic.uri(to), owner);
            } catch (IOException full) { on.runOnUiThread(() -> face.pulse("couldn’t save the picture", 0)); }
        });
    }

    private void hears(String address) {
        MediaExtractor from = new MediaExtractor();
        MediaCodec ear = null;
        try {
            from.setDataSource(on, Uri.parse(address), none);
            MediaFormat kind = from.getTrackFormat(0);
            long all = kind.getLong(MediaFormat.KEY_DURATION);
            if (all < 1 || all > 1_200_000_000L) return;
            from.selectTrack(0);
            ear = MediaCodec.createDecoderByType(String.valueOf(kind.getString(MediaFormat.KEY_MIME)));
            ear.configure(kind, null, null, 0);
            ear.start();
            float[] found = new float[BARS];
            MediaCodec.BufferInfo at = new MediaCodec.BufferInfo();
            for (boolean fed = false; !over; ) {
                int in = fed ? -1 : ear.dequeueInputBuffer(5_000);
                if (in >= 0) {
                    int n = from.readSampleData(ear.getInputBuffer(in), 0);
                    fed = n < 0;
                    ear.queueInputBuffer(in, 0, Math.max(n, 0), Math.max(from.getSampleTime(), 0), fed ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                    from.advance();
                }
                int out = ear.dequeueOutputBuffer(at, 5_000);
                if (out < 0) continue;
                ByteBuffer raw = ear.getOutputBuffer(out);
                if (raw != null && at.size > 0) {
                    ShortBuffer some = raw.order(ByteOrder.nativeOrder()).asShortBuffer();
                    int slot = (int)Math.min(at.presentationTimeUs * BARS / all, BARS - 1);
                    for (int i = 0; i < some.limit(); i += 7) found[slot] = Math.max(found[slot], Math.abs(some.get(i)) / 32_768f);
                }
                ear.releaseOutputBuffer(out, false);
                if ((at.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
            }
            float top = 0.01f;
            for (float x : found) top = Math.max(top, x);
            for (int i = 0; i < BARS; i++) found[i] = (float)Math.pow(found[i] / top, 0.8);
            stage.post(() -> face.peaks(found));
        } catch (IOException | RuntimeException unread) { Report.add("no waveform: " + unread.getClass().getSimpleName()); } finally {
            if (ear != null) ear.release();
            from.release();
        }
    }

    private static String clock(int ms) {
        int s = ms / 1000, h = s / 3600, m = s % 3600 / 60;
        String low = (s % 60 < 10 ? "0" : "") + s % 60;
        return h > 0 ? h + ":" + (m < 10 ? "0" : "") + m + ":" + low : m + ":" + low;
    }

    private static float grain(double n) {
        double x = Math.sin(n * 127.1) * 43_758.5453;
        return (float)(x - Math.floor(x));
    }

    private static float drift(double x, int k) {
        double i = Math.floor(x), p = x - i, s = p * p * (3 - 2 * p);
        return (float)(grain(i + k * 57) * (1 - s) + grain(i + 1 + k * 57) * s);
    }

    private static float worn(float s, int k) { return 2.6f * (drift(s / 13, k) * 0.58f + drift(s / 3.6, k + 9) * 0.42f); }

    private static Path stamp(float w, float h, float u) {
        Path p = new Path();
        p.moveTo(0, worn(0, 1) * u);
        for (float x = 0; x <= w; x += 2) p.lineTo(x * u, worn(x, 1) * u);
        for (float y = 0; y <= h; y += 2) p.lineTo((w - worn(y, 4)) * u, y * u);
        for (float x = w; x >= 0; x -= 2) p.lineTo(x * u, (h - worn(x, 2)) * u);
        for (float y = h; y >= 0; y -= 2) p.lineTo(worn(y, 3) * u, y * u);
        p.close();
        return p;
    }

    private static Path stroke(float w, float u) {
        Path p = new Path();
        for (float x = 0; x <= w + 3; x += 3) {
            float y = middle(x) - thick(x);
            if (x == 0) p.moveTo(0, y * u);
            else p.lineTo(x * u, y * u);
        }
        for (float x = w + 3 - (w + 3) % 3; x >= 0; x -= 3) p.lineTo(x * u, (middle(x) + thick(x)) * u);
        p.close();
        return p;
    }

    private static float middle(float x) { return (drift(x / 9, 5) - 0.5f) * 1.6f + drift(x / 4, 8) - 0.5f; }

    private static float thick(float x) { return 1.9f + (drift(x / 8, 21) - 0.5f) * 0.8f; }

    private final class Face extends View {
        private static final int NONE = 0, LINE = 1, GO = 2, FAST = 3, TAKE = 4;
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG), words = new Paint(Paint.ANTI_ALIAS_FLAG), veil = new Paint();
        private final Path sign = new Path(), seal = new Path();
        private final RectF rail = new RectF(), go = new RectF(), fast = new RectF(), take = new RectF(), box = new RectF();
        private final GestureDetector hand;
        private final int ink;
        private final float u;
        private Path brush = new Path();
        private float held = -1;
        private boolean open = true, went, quick, waits;
        private long turned, touched, pulsed, risen;
        private String said = "";
        private int side, jumped, grip;
        private float[] peaks;

        @SuppressLint("ClickableViewAccessibility")
        Face(Context on, int ink) {
            super(on);
            this.ink = ink;
            u = getResources().getDisplayMetrics().density;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeJoin(Paint.Join.MITER);
            try { words.setTypeface(Typeface.createFromAsset(on.getAssets(), "fonts/OpenMonoKinky-SemiCondensed.ttf")); } catch (RuntimeException missing) { words.setTypeface(Typeface.MONOSPACE); }
            setContentDescription("play");
            hand = new GestureDetector(on, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }

                @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                    if (!sound) flip();
                    return true;
                }

                @Override public boolean onDoubleTap(MotionEvent e) {
                    if (!ready || sound) return true;
                    float third = getWidth() / 3f;
                    if (e.getX() > third && e.getX() < third * 2) turn();
                    else jump(e.getX() < third ? -10 : 10);
                    return true;
                }

                @Override public void onLongPress(MotionEvent e) {
                    if (!plays() || grip != NONE) return;
                    quick = true;
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    hurry(2);
                    invalidate();
                }
            });
        }

        private int px(float n) { return Math.round(n * u); }

        void show() {
            if (!open) turned = System.currentTimeMillis();
            open = true;
            touched = System.currentTimeMillis();
            setContentDescription(plays() ? "pause" : "play");
            invalidate();
        }

        private void flip() {
            if (!open || ended) {
                show();
                return;
            }
            open = false;
            turned = System.currentTimeMillis();
            invalidate();
        }

        void pulse(String what, int where) {
            said = what;
            side = where;
            pulsed = System.currentTimeMillis();
            invalidate();
        }

        private void jump(int by) {
            jumped = System.currentTimeMillis() < pulsed + PULSE && side == Integer.signum(by) ? jumped + by : by;
            ended = false;
            player.seekTo(Math.min(Math.max(player.getCurrentPosition() + by * 1000, 0), length()), MediaPlayer.SEEK_CLOSEST);
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            pulse((jumped > 0 ? "+" : "−") + Math.abs(jumped) + " s", Integer.signum(by));
        }

        void peaks(float[] found) {
            peaks = found;
            risen = System.currentTimeMillis();
            invalidate();
        }

        void sought() {
            waits = false;
            if (held >= 0) scrub();
            invalidate();
        }

        private void scrub() {
            if (waits) return;
            int to = Math.round(held * length());
            if (Math.abs(to - player.getCurrentPosition()) < 60) return;
            waits = true;
            player.seekTo(to, MediaPlayer.SEEK_CLOSEST);
        }

        private float part(long from, int takes) { return still ? 1 : Math.min(Math.max((System.currentTimeMillis() - from) / (float)takes, 0), 1); }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            float side = px(18), low = h - px(18);
            if (sound) {
                float mid = h / 2f;
                go.set(side, mid - px(30), side + px(66), mid + px(30));
                rail.set(go.right + px(18), mid - px(34), w - side, mid + px(34));
                fast.set(w - side - px(56), rail.bottom + px(4), w - side + px(8), rail.bottom + px(48));
                take.setEmpty();
            } else {
                rail.set(side, low - px(56), w - side, low - px(40));
                go.set(w / 2f - px(38), h / 2f - px(35), w / 2f + px(38), h / 2f + px(35));
                take.set(w - side - px(38), low - px(34), w - side + px(8), low + px(8));
                fast.set(take.left - px(58), take.top, take.left - px(2), take.bottom);
                veil.setShader(new LinearGradient(0, h - px(150), 0, h, new int[] { 0, 0x70000000, 0xd8000000 }, new float[] { 0, 0.45f, 1 }, Shader.TileMode.CLAMP));
            }
            brush = stroke(rail.width() / u, u);
            seal.set(stamp(go.width() / u, go.height() / u, u));
        }

        private int faded(int color, float by) { return color & 0xffffff | Math.round((color >>> 24) * by) << 24; }

        private void sign(Canvas c, RectF in, float size, int color, float weight, boolean full, float... d) {
            float s = size / 16 * u, x = in.centerX() - 8 * s, y = in.centerY() - 8 * s;
            sign.rewind();
            for (int i = 0; i + 2 < d.length + 1; i += 3) {
                if (d[i] == 0) sign.moveTo(x + d[i + 1] * s, y + d[i + 2] * s);
                else sign.lineTo(x + d[i + 1] * s, y + d[i + 2] * s);
            }
            if (full) sign.close();
            Paint with = full ? fill : line;
            with.setColor(color);
            line.setStrokeWidth(weight * u);
            c.drawPath(sign, with);
        }

        private void mark(Canvas c, RectF in, float size, int color) {
            float s = size / 16 * u;
            if (ended) {
                line.setColor(color);
                line.setStrokeWidth(2 * u);
                box.set(in.centerX() - 5.4f * s, in.centerY() - 5.4f * s, in.centerX() + 5.4f * s, in.centerY() + 5.4f * s);
                c.drawArc(box, 12, 294, false, line);
                sign(c, in, size, color, 2, false, 0, 12.2f, 0.8f, 1, 12.2f, 4.4f, 1, 8.6f, 4.4f);
            } else if (plays()) sign(c, in, size, color, 2.4f, false, 0, 5.4f, 3, 1, 5.4f, 13, 0, 10.6f, 3, 1, 10.6f, 13);
            else sign(c, in, size, color, 0, true, 0, 4.6f, 2.8f, 1, 12.8f, 8, 1, 4.6f, 13.2f);
        }

        private void chip(Canvas c, String text, float x, float y, float alpha) {
            words.setTextSize(16 * u);
            float w = words.measureText(text);
            box.set(x - w / 2 - px(14), y - px(20), x + w / 2 + px(14), y + px(20));
            fill.setColor(faded(0xc00a0a0a, alpha));
            c.drawRoundRect(box, px(3), px(3), fill);
            words.setColor(faded(Color.WHITE, alpha));
            c.drawText(text, x - w / 2, y + px(6), words);
        }

        @Override protected void onDraw(Canvas c) {
            if (!ready) return;
            boolean plays = plays();
            long clock = System.currentTimeMillis();
            if (open && plays && !sound && held < 0 && clock > touched + SHOWS) {
                open = false;
                turned = clock;
            }
            float p = part(turned, FADE), a = sound ? 1 : open ? p : 1 - p;
            int all = length(), at = held >= 0 ? Math.round(held * all) : ended ? all : Math.min(player.getCurrentPosition(), all);
            float share = all > 0 ? at / (float)all : 0;
            if (a > 0) {
                if (!sound) {
                    veil.setAlpha(Math.round(255 * a));
                    c.drawRect(0, getHeight() - px(150), getWidth(), getHeight(), veil);
                }
                if (held < 0) {
                    c.save();
                    c.translate(go.left, go.top);
                    fill.setColor(faded(plays && !sound ? 0xd8dc1f3a : RED, a));
                    c.drawPath(seal, fill);
                    c.restore();
                    mark(c, go, sound ? 26 : 32, faded(DARK, a));
                }
                if (sound) bars(c, share);
                else track(c, share, a);
                words.setTextSize(15 * u);
                float low = sound ? rail.bottom + px(31) : take.centerY() + px(5);
                words.setColor(faded(ink, a));
                String here = Film.clock(at);
                c.drawText(here, rail.left, low, words);
                float w = words.measureText(here);
                words.setColor(faded(ink & 0x90ffffff, a));
                c.drawText(" / " + Film.clock(all), rail.left + w, low, words);
                words.setColor(faded(pace == 1 ? ink : 0xffe9bd62, a));
                String speed = (pace == Math.round(pace) ? String.valueOf(Math.round(pace)) : String.valueOf(pace)) + "×";
                c.drawText(speed, fast.centerX() - words.measureText(speed) / 2, low, words);
                if (!sound) {
                    int color = faded(ink, a);
                    sign(c, take, 22, color, 1.6f, false, 0, 2.2f, 5, 1, 4.9f, 5, 1, 6.1f, 3.2f, 1, 9.9f, 3.2f, 1, 11.1f, 5, 1, 13.8f, 5, 1, 13.8f, 12.8f, 1, 2.2f, 12.8f, 1, 2.2f, 5);
                    c.drawCircle(take.centerX(), take.centerY() + 0.9f * u, 3.2f * u, line);
                }
            }
            if (quick) chip(c, "2×", getWidth() / 2f, px(44), 1);
            float gone = part(pulsed, PULSE);
            if (!still && gone < 1 || still && clock < pulsed + PULSE) chip(c, said, getWidth() * (side < 0 ? 0.2f : side > 0 ? 0.8f : 0.5f), getHeight() * (side == 0 ? 0.3f : 0.5f), still ? 1 : Math.min(1, (1 - gone) * 3));
            if (a > 0 && a < 1 || gone < 1 || part(risen, 420) < 1) postInvalidateOnAnimation();
            else if (plays) postInvalidateDelayed(open ? 40 : 250);
        }

        private void track(Canvas c, float share, float a) {
            float y = rail.centerY(), x = rail.left + rail.width() * share, by = held >= 0 ? 1.7f : 1;
            fill.setColor(faded(0x48ffffff, a));
            c.drawRect(rail.left, y - u * by, rail.right, y + u * by, fill);
            c.save();
            c.clipRect(rail.left, y - px(8), x, y + px(8));
            c.translate(rail.left, y);
            c.scale(1, by);
            fill.setColor(faded(RED, a));
            c.drawPath(brush, fill);
            c.restore();
            fill.setColor(faded(RED, a));
            c.drawCircle(x, y, px(held >= 0 ? 10 : 6), fill);
            if (held >= 0) chip(c, Film.clock(Math.round(share * length())), Math.min(Math.max(x, rail.left + px(28)), rail.right - px(28)), y - px(42), 1);
        }

        private void bars(Canvas c, float share) {
            int n = Math.max(1, Math.round(rail.width() / px(5)));
            float rise = peaks == null ? 0 : part(risen, 420), up = 1 - (float)Math.pow(1 - rise, 3);
            for (int i = 0; i < n; i++) {
                float tall = Math.max(px(3), rail.height() * (peaks == null ? 0 : peaks[Math.min(i * BARS / n, BARS - 1)]) * up), x = rail.left + i * px(5);
                fill.setColor((i + 0.5f) / n <= share ? RED : ink & 0x50ffffff);
                c.drawRect(x, rail.centerY() - tall / 2, x + px(3), rail.centerY() + tall / 2, fill);
            }
        }

        private boolean in(RectF r, MotionEvent e, float slack) { return e.getX() > r.left - px(slack) && e.getX() < r.right + px(slack) && e.getY() > r.top - px(slack) && e.getY() < r.bottom + px(slack); }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            int what = e.getActionMasked();
            if (what == MotionEvent.ACTION_DOWN) {
                boolean on = ready && (open || sound);
                grip = !on ? NONE : in(rail, e, sound ? 0 : 14) ? LINE : in(fast, e, 2) ? FAST : !sound && in(take, e, 2) ? TAKE : in(go, e, 10) ? GO : NONE;
                if (grip == LINE) {
                    went = plays();
                    if (went) player.pause();
                    ended = false;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
            }
            if (grip == LINE) {
                held = Math.min(Math.max((e.getX() - rail.left) / rail.width(), 0), 1);
                if (what == MotionEvent.ACTION_UP || what == MotionEvent.ACTION_CANCEL) {
                    player.seekTo(Math.round(held * length()), MediaPlayer.SEEK_CLOSEST);
                    held = -1;
                    waits = false;
                    if (went) turn();
                    grip = NONE;
                } else scrub();
                show();
                return true;
            }
            if (grip != NONE) {
                if (what != MotionEvent.ACTION_UP) return true;
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (grip == GO) turn();
                else if (grip == TAKE) keep();
                else {
                    int i = 0;
                    while (PACES[i] != pace) i++;
                    pace = PACES[(i + 1) % PACES.length];
                    hurry(pace);
                }
                grip = NONE;
                show();
                return true;
            }
            if (quick && (what == MotionEvent.ACTION_UP || what == MotionEvent.ACTION_CANCEL)) {
                quick = false;
                hurry(pace);
                invalidate();
            }
            return hand.onTouchEvent(e);
        }
    }
}
