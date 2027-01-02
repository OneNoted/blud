package io.github.onenoted.blud;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.media.MediaMetadataRetriever;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

final class Media {
    private final Blud on;
    private MediaPlayer player;
    private SurfaceView movie;
    private static final int PREPARED = 1, SHOWN = 2, HIDDEN = 3, TICK = 4, BACKGROUND = 5, SIZE = 6, FINISHED = 7, FAILED = 8, FOCUS = 9;
    private long playback;

    final ToolPages apps;
    Media(Blud on) { this.on = on; apps = new ToolPages(on); }

    private WebView paper(android.content.Context context, String html, CompletableFuture<Bitmap> answer) {
        WebView web = new WebView(context);
        WebSettings settings = web.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        settings.setGeolocationEnabled(false);
        settings.setSupportMultipleWindows(false);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        settings.setJavaScriptEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest request) { return true; }
            @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView w, WebResourceRequest req) {
                if (!req.isForMainFrame() || !"https://paper.invalid/".equals(req.getUrl().toString())) return null;
                String policy = "sandbox allow-scripts; default-src 'none'; script-src 'unsafe-inline' data:; style-src 'unsafe-inline' data:; font-src data:; img-src data: blob:; media-src data: blob:; form-action 'none'; base-uri 'none'";
                return new android.webkit.WebResourceResponse("text/html", "utf-8", 200, "OK", java.util.Map.of("Content-Security-Policy", policy),
                        new java.io.ByteArrayInputStream(Shell.bytes(ToolPages.isolated(html))));
            }
            @Override public void onPageFinished(WebView w, String url) {
                w.postVisualStateCallback(0, new WebView.VisualStateCallback() {
                    @Override public void onComplete(long request) { if (!answer.isDone()) answer.complete(draw(w)); }
                });
            }
            @Override public boolean onRenderProcessGone(WebView w, android.webkit.RenderProcessGoneDetail detail) {
                answer.complete(null);
                return true;
            }
        });
        web.loadUrl("https://paper.invalid/");
        return web;
    }

    private static Bitmap draw(WebView web) {
        if (web == null || web.getWidth() < 1 || web.getHeight() < 1) return null;
        Bitmap frame = Bitmap.createBitmap(web.getWidth(), web.getHeight(), Bitmap.Config.ARGB_8888);
        web.draw(new Canvas(frame));
        return frame;
    }

    private Bitmap card(String data) throws Exception {
        CompletableFuture<Bitmap> answer = new CompletableFuture<>();
        on.runOnUiThread(() -> {
            if (on.isDestroyed()) { answer.complete(null); return; }
            String[] parts = data.split("\n", 2);
            String[] sizes = parts[0].split(" ");
            float scale = Float.parseFloat(sizes[2]);
            int w = Math.min(4096, Math.max(1, Math.round(Integer.parseInt(sizes[0]) * scale)));
            int h = Math.min(4096, Math.max(1, Math.round(Integer.parseInt(sizes[1]) * scale)));
            float zoom = scale / on.getResources().getDisplayMetrics().density;
            WebView web = paper(on, "<meta name=\"viewport\" content=\"width=" + sizes[0] + ",initial-scale=" + zoom + ",minimum-scale=" + zoom + "\">" + parts[1], answer);
            web.getSettings().setUseWideViewPort(true);
            web.setBackgroundColor(0);
            web.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
            web.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            web.layout(0, 0, w, h);
            on.glass.addView(web, 0, new FrameLayout.LayoutParams(w, h));
            answer.whenComplete((image, problem) -> on.view.post(() -> { on.glass.removeView(web); web.destroy(); }));
        });
        try { return answer.get(6, TimeUnit.SECONDS); } finally { answer.complete(null); }
    }

    private Bitmap taken(long id) throws Exception {
        CompletableFuture<Bitmap> answer = new CompletableFuture<>();
        on.runOnUiThread(() -> { if (on.isDestroyed()) answer.complete(null); else apps.take(Long.toUnsignedString(id), answer::complete); });
        return answer.get(3, TimeUnit.SECONDS);
    }

    private static Bitmap opened(byte[] raw, int most) throws IOException {
        java.nio.ByteBuffer bytes = java.nio.ByteBuffer.wrap(raw, 1, raw.length - 1).slice();
        return android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(bytes), (decoder, info, source) -> {
            decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
            double k = Math.min(1, Math.min((double)most / Math.max(w, h), Math.sqrt(3145728.0 / ((double)w * h))));
            decoder.setTargetSize(Math.max(1, (int)(w * k)), Math.max(1, (int)(h * k)));
        });
    }

    File copy(String key) throws IOException {
        byte[] source = Vault.cached(key);
        if (source.length == 0) throw new IOException();
        File file = File.createTempFile("playing-", ".bin", on.getCacheDir());
        try { Files.write(file.toPath(), source); return file; }
        catch (IOException problem) { file.delete(); throw problem; }
    }

    private static byte[] encode(Bitmap frame, boolean facts, long ms, boolean sound, int pages) {
        int w = frame == null ? 0 : frame.getWidth(), h = frame == null ? 0 : frame.getHeight();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (facts) {
            String meta = (frame == null ? "0" : "1") + " 0 1 " + w + " " + h + " " + ms + " " + (sound ? 1 : 0) + " " + pages + " x\n";
            byte[] head = Shell.bytes(meta);
            out.write(head, 0, head.length);
        }
        if (frame != null) {
            frame.compress(Bitmap.CompressFormat.PNG, 100, out);
            frame.recycle();
        }
        return out.toByteArray();
    }

    byte[] read(int code, long n, byte[] raw) {
        File temporary = null;
        try {
            if (code == 7) return encode(card(Shell.text(raw)), true, 0, false, 0);
            if (code == 8) return encode(taken(n), false, 0, false, 0);
            if (code == 9 && raw.length > 0 && raw[0] == 0) return encode(opened(raw, (int)n), true, 0, false, 0);
            String[] parts = Shell.text(raw).split("\n", 2);
            temporary = copy(parts[1]);
            try (ParcelFileDescriptor file = ParcelFileDescriptor.open(temporary, ParcelFileDescriptor.MODE_READ_ONLY)) {
                temporary.delete();
                if (parts[0].endsWith("Paper")) {
                    try (PdfRenderer pdf = new PdfRenderer(file); PdfRenderer.Page page = pdf.openPage(code == 9 ? (int)n : 0)) {
                        Bitmap sheet = render(page, code == 6 ? 512 : 1800);
                        return encode(sheet, code == 6, 0, false, pdf.getPageCount());
                    }
                }
                MediaMetadataRetriever info = new MediaMetadataRetriever();
                try {
                    info.setDataSource(file.getFileDescriptor());
                    long ms = Long.parseLong(info.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                    boolean sound = "yes".equals(info.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO));
                    Bitmap frame = null;
                    if (!parts[0].endsWith("Sound")) frame = info.getScaledFrameAtTime(code == 9 ? n * 1000 : 0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 1600, 1600);
                    return encode(frame, code == 6, ms, sound, 0);
                } finally { info.release(); }
            }
        } catch (Exception problem) { return null; }
        finally { if (temporary != null) temporary.delete(); }
    }

    private PdfRenderer reading;
    private String document = "";
    private final Runnable finish = () -> Shell.art.execute(this::forget);

    private void forget() {
        if (reading != null) reading.close();
        reading = null;
        document = "";
    }

    private static void line(StringBuilder out, String text, java.util.List<android.graphics.RectF> bounds) {
        if (bounds.isEmpty() || text.isEmpty()) return;
        android.graphics.RectF box = new android.graphics.RectF();
        for (var b : bounds) box.union(b);
        out.append("<word x=\"").append(box.left).append("\" y=\"").append(box.top)
                .append("\" right=\"").append(box.right).append("\" bottom=\"").append(box.bottom)
                .append("\">").append(android.text.TextUtils.htmlEncode(text.replace('\n', ' '))).append("</word>\n</line>\n");
    }

    private static void words(StringBuilder out, PdfRenderer.Page page) {
        if (android.os.Build.VERSION.SDK_INT < 35) return;
        out.append("<page >\n");
        int seen = 0;
        var found = new java.util.HashMap<String, Integer>();
        for (var item : page.getTextContents()) {
            if (out.length() > 4000000) break;
            if (!item.getBounds().isEmpty()) {
                line(out, item.getText(), item.getBounds());
                continue;
            }
            for (String part : item.getText().split("[\\r\\n]+")) {
                String text = part.trim();
                if (text.isEmpty()) continue;
                if (++seen > 128 || out.length() > 4000000) return;
                int index = found.getOrDefault(text, 0);
                var matches = page.searchText(text);
                if (index < matches.size()) {
                    line(out, text, matches.get(index).getBounds());
                    found.put(text, index + 1);
                }
            }
        }
    }

    byte[] folio(String request) {
        try {
            String[] parts = request.split("\n", 2);
            if (!document.equals(parts[1])) {
                forget();
                File temporary = copy(parts[1]);
                try {
                    ParcelFileDescriptor fd = ParcelFileDescriptor.open(temporary, ParcelFileDescriptor.MODE_READ_ONLY);
                    try { reading = new PdfRenderer(fd); }
                    catch (Exception problem) { fd.close(); throw problem; }
                    document = parts[1];
                } finally { temporary.delete(); }
            }
            if (parts[0].equals("sizes") || parts[0].equals("words")) {
                StringBuilder out = new StringBuilder();
                boolean text = parts[0].equals("words");
                if (reading.getPageCount() > 4096 || text && android.os.Build.VERSION.SDK_INT < 35) return null;
                for (int i = 0; i < reading.getPageCount() && out.length() <= 4000000; i++) {
                    try (PdfRenderer.Page page = reading.openPage(i)) {
                        if (text) words(out, page);
                        else out.append("Page ").append(i + 1).append(" size: ").append(page.getWidth()).append(" x ").append(page.getHeight()).append('\n');
                    }
                }
                return Shell.bytes(out.toString());
            }
            String[] cut = parts[0].split(" ");
            int w = Integer.parseInt(cut[4]), h = Integer.parseInt(cut[5]);
            if (w < 1 || h < 1 || (long)w * h > 4000000) return null;
            try (PdfRenderer.Page page = reading.openPage(Integer.parseInt(cut[0]))) {
                float scale = Float.parseFloat(cut[1]) / page.getWidth();
                android.graphics.Matrix transform = new android.graphics.Matrix();
                transform.setScale(scale, scale);
                transform.postTranslate(-Float.parseFloat(cut[2]), -Float.parseFloat(cut[3]));
                Bitmap piece = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                piece.eraseColor(Color.WHITE);
                page.render(piece, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                java.nio.ByteBuffer pixels = java.nio.ByteBuffer.allocate(piece.getByteCount());
                piece.copyPixelsToBuffer(pixels);
                piece.recycle();
                return pixels.array();
            }
        } catch (Exception problem) { return null; }
        finally {
            on.view.removeCallbacks(finish);
            on.view.postDelayed(finish, 10000);
        }
    }

    private static Bitmap render(PdfRenderer.Page page, int edge) {
        float scale = (float)edge / Math.max(page.getWidth(), page.getHeight());
        Bitmap sheet = Bitmap.createBitmap(Math.max(1, Math.round(page.getWidth() * scale)), Math.max(1, Math.round(page.getHeight() * scale)), Bitmap.Config.ARGB_8888);
        sheet.eraseColor(Color.WHITE);
        page.render(sheet, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        return sheet;
    }

    private static native long createPlayer();
    private static native void closePlayer(long handle);
    private native void update(long handle, int code, long id, String input, MediaPlayer active, float density, int width, int height);

    private final Runnable clock = () -> event(TICK, 0, null);

    void event(int code, long id, String input) {
        if (playback == 0) playback = createPlayer();
        update(playback, code, id, input, player, on.view.getResources().getDisplayMetrics().density, 0, 0);
    }

    private void changed(MediaPlayer active, int code, int w, int h) {
        if (player == active) update(playback, code, 0, null, active, 1, w, h);
    }

    private void note(int code, long delay, byte[] input) {
        on.view.removeCallbacks(clock);
        on.view.postEvent(code, input);
        if (delay > 0) on.view.postDelayed(clock, delay);
    }

    void pause() { if (player != null) event(BACKGROUND, 0, null); }

    private Focus focus;

    private final class Focus extends BroadcastReceiver implements AudioManager.OnAudioFocusChangeListener {
        final AudioManager manager = on.getSystemService(AudioManager.class);
        final AudioFocusRequest request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setWillPauseWhenDucked(true).setOnAudioFocusChangeListener(this).build();

        @Override public void onAudioFocusChange(int change) {
            if (focus == this) event(FOCUS, change, null);
        }

        @Override public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS);
        }
    }

    private boolean listen() {
        Focus next = new Focus();
        IntentFilter filter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if (android.os.Build.VERSION.SDK_INT >= 33) on.registerReceiver(next, filter, Context.RECEIVER_NOT_EXPORTED);
        else on.registerReceiver(next, filter);
        focus = next;
        return next.manager.requestAudioFocus(next.request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }

    private void quiet() {
        Focus current = focus;
        if (current == null) return;
        focus = null;
        try { current.manager.abandonAudioFocusRequest(current.request); }
        finally { on.unregisterReceiver(current); }
    }

    private void release() {
        quiet();
        on.view.removeCallbacks(clock);
        MediaPlayer old = player;
        player = null;
        if (old != null) old.release();
        if (movie != null) { on.glass.removeView(movie); movie = null; }
    }

    void close() {
        if (on.view == null) return;
        apps.close();
        release();
        closePlayer(playback);
        playback = 0;
        on.view.removeCallbacks(finish);
        finish.run();
    }

    private void place(float x, float y, float w, float h) {
        if (movie == null) return;
        FrameLayout.LayoutParams rect = new FrameLayout.LayoutParams((int)w, (int)h, Gravity.TOP | Gravity.START);
        rect.leftMargin = (int)x;
        rect.topMargin = (int)y;
        if (movie.getParent() == null) on.glass.addView(movie, rect);
        else movie.setLayoutParams(rect);
    }

    private void film(MediaPlayer active) {
        movie = new SurfaceView(on);
        movie.setZOrderMediaOverlay(true);
        movie.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder holder) {
                if (active != player) return;
                active.setDisplay(holder);
                event(SHOWN, 0, null);
            }
            @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}
            @Override public void surfaceDestroyed(SurfaceHolder holder) {
                if (active != player) return;
                event(HIDDEN, 0, null);
                if (active == player) active.setDisplay(null);
            }
        });
        event(SIZE, 0, null);
    }

    private void load(String path, boolean video) {
        MediaPlayer active = new MediaPlayer();
        player = active;
        Shell.art.execute(() -> {
            try {
                File file = copy(path);
                on.runOnUiThread(() -> {
                    try {
                        if (player != active || on.isDestroyed()) return;
                        if (!Core.seen) { event(FINISHED, 0, null); return; }
                        active.setDataSource(file.getPath());
                        if (video) film(active);
                        active.setOnPreparedListener(p -> {
                            if (p == player) changed(p, PREPARED, p.getVideoWidth(), p.getVideoHeight());
                        });
                        active.setOnSeekCompleteListener(p -> changed(p, TICK, 0, 0));
                        active.setOnVideoSizeChangedListener((p, w, h) -> changed(p, SIZE, w, h));
                        active.setOnCompletionListener(p -> changed(p, FINISHED, 0, 0));
                        active.setOnErrorListener((p, a, b) -> { changed(p, FAILED, 0, 0); return true; });
                        active.prepareAsync();
                    } catch (IOException | RuntimeException failed) { changed(active, FAILED, 0, 0); }
                    finally { file.delete(); }
                });
            } catch (IOException | RuntimeException problem) { on.runOnUiThread(() -> changed(active, FAILED, 0, 0)); }
        });
    }
}
