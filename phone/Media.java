package io.github.onenoted.blud;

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
    private WebView live;
    private MediaPlayer player;
    private SurfaceView movie;
    private boolean ready, paused, showing;
    private int generation, position;
    private String ticket = "";
    private int[] screen;

    final ToolPages apps;
    Media(Blud on) { this.on = on; apps = new ToolPages(on); }

    WebView paper(android.content.Context context, String html, CompletableFuture<Bitmap> answer) {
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
                if (answer != null) w.postOnAnimation(() -> { if (!answer.isDone()) answer.complete(draw(w)); });
            }
            @Override public boolean onRenderProcessGone(WebView w, android.webkit.RenderProcessGoneDetail detail) {
                if (w == live) hide();
                if (answer != null) answer.complete(null);
                return true;
            }
        });
        web.loadUrl("https://paper.invalid/");
        return web;
    }

    private void hide() {
        if (live == null) return;
        on.glass.removeView(live);
        live.destroy();
        live = null;
    }

    void page(String data) {
        if (data.isEmpty()) { hide(); return; }
        String[] parts = data.split("\n", 2);
        String[] sizes = parts[0].split(" ");
        int[] box = new int[4];
        float ratio = on.view.getResources().getDisplayMetrics().density;
        for (int i = 0; i < 4; i++) box[i] = Math.round(ratio * Float.parseFloat(sizes[i]));
        FrameLayout.LayoutParams rect = new FrameLayout.LayoutParams(Math.max(1, box[2]), Math.max(1, box[3]), Gravity.TOP | Gravity.START);
        rect.leftMargin = box[0];
        rect.topMargin = box[1];
        if (!parts[1].isEmpty()) hide();
        if (live == null) {
            live = paper(on, parts[1], null);
            on.glass.addView(live, rect);
        } else live.setLayoutParams(rect);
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
            if (data == null) { answer.complete(draw(live)); return; }
            if (on.isDestroyed()) { answer.complete(null); return; }
            String[] parts = data.split("\n", 2);
            String[] sizes = parts[0].split(" ");
            int w = Math.min(1400, Math.max(1, Integer.parseInt(sizes[0]) * 2));
            int h = Math.min(2048, Math.max(1, Integer.parseInt(sizes[1]) * 2));
            WebView web = paper(on, parts[1], answer);
            web.setInitialScale(200);
            web.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
            web.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            web.layout(0, 0, w, h);
            answer.whenComplete((image, problem) -> on.view.post(web::destroy));
        });
        try { return answer.get(6, TimeUnit.SECONDS); } finally { answer.complete(null); }
    }

    File copy(String key) throws IOException {
        byte[] source = Vault.load(key, false);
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
            if (code == 7 || code == 8) return encode(card(code == 7 ? Shell.text(raw) : null), code == 7, 0, false, 0);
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

    private final Runnable clock = this::tick;

    private void tick() {
        on.view.removeCallbacks(clock);
        if (!ready) return;
        on.view.postEvent(114, Shell.bytes(ticket + " " + player.getCurrentPosition() + " " + paused));
        if (!paused && showing) on.view.postDelayed(clock, 250);
    }

    void pause() {
        paused = true;
        if (!ready) return;
        if (player.isPlaying()) player.pause();
        tick();
        if (movie == null) on.view.postEvent(115, Shell.bytes(ticket));
    }

    private void start() {
        if (!ready || !showing || paused) return;
        player.start();
        tick();
    }

    void control(long id, String what) {
        if (!Long.toString(id).equals(ticket)) return;
        if (what.equals("toggle")) {
            if (paused) { paused = false; start(); }
            else pause();
        } else if (what.startsWith("at-")) {
            position = (int)Math.min(Integer.MAX_VALUE, Long.parseLong(what.substring(3)));
            if (ready) player.seekTo(position, MediaPlayer.SEEK_CLOSEST);
        }
    }

    void stop() {
        generation++;
        on.view.removeCallbacks(clock);
        ready = showing = paused = false;
        ticket = "";
        if (player != null) { player.release(); player = null; }
        if (movie != null) {
            SurfaceView old = movie;
            movie = null;
            on.glass.removeView(old);
        }
    }

    void close() {
        if (on.view == null) return;
        apps.close();
        stop();
        hide();
        on.view.removeCallbacks(finish);
        finish.run();
    }

    void screen(String where) {
        if (where.isEmpty()) { screen = null; if (movie != null) stop(); return; }
        String[] parts = where.split(" ");
        float ratio = on.view.getResources().getDisplayMetrics().density;
        screen = new int[4];
        for (int i = 0; i < 4; i++) screen[i] = Math.round(ratio * Float.parseFloat(parts[i]));
        place();
    }

    private void place() {
        if (movie == null || screen == null) return;
        int w = screen[2], h = screen[3];
        if (ready && player.getVideoWidth() > 0 && player.getVideoHeight() > 0) {
            float scale = Math.min((float)w / player.getVideoWidth(), (float)h / player.getVideoHeight());
            w = Math.round(scale * player.getVideoWidth());
            h = Math.round(scale * player.getVideoHeight());
        }
        FrameLayout.LayoutParams rect = new FrameLayout.LayoutParams(Math.max(1, w), Math.max(1, h), Gravity.TOP | Gravity.START);
        rect.leftMargin = screen[0] + (screen[2] - w) / 2;
        rect.topMargin = screen[1] + (screen[3] - h) / 2;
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
                showing = true;
                start();
            }
            @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}
            @Override public void surfaceDestroyed(SurfaceHolder holder) {
                if (active != player) return;
                showing = false;
                if (ready && active.isPlaying()) active.pause();
                active.setDisplay(null);
            }
        });
        place();
    }

    private void ended(int run, boolean failed) {
        if (generation != run) return;
        on.view.postEvent(91, Shell.bytes(ticket));
        stop();
        if (failed) on.note("Cannot play this file");
    }

    void play(String data) {
        stop();
        int run = generation;
        String[] parts = data.split("\n", 4);
        ticket = parts[0];
        position = (int)Math.min(Integer.MAX_VALUE, Long.parseLong(parts[1]));
        Shell.art.execute(() -> {
            try {
                File file = copy(parts[3]);
                on.runOnUiThread(() -> {
                    try {
                        if (run != generation || on.isDestroyed()) return;
                        if (!Core.seen) { ended(run, false); return; }
                        MediaPlayer active = new MediaPlayer();
                        player = active;
                        active.setDataSource(file.getPath());
                        if ("true".equals(parts[2])) film(active); else showing = true;
                        active.setOnPreparedListener(p -> {
                            if (p != player) return;
                            ready = true;
                            place();
                            if (position != 0) p.seekTo(position, MediaPlayer.SEEK_CLOSEST);
                            if (paused) tick(); else start();
                        });
                        active.setOnSeekCompleteListener(p -> { if (p == player) tick(); });
                        active.setOnVideoSizeChangedListener((p, w, h) -> { if (p == player) place(); });
                        active.setOnCompletionListener(p -> ended(run, false));
                        active.setOnErrorListener((p, a, b) -> { ended(run, true); return true; });
                        active.prepareAsync();
                    } catch (IOException | RuntimeException failed) { ended(run, true); }
                    finally { file.delete(); }
                });
            } catch (IOException problem) { on.runOnUiThread(() -> ended(run, true)); }
        });
    }
}
