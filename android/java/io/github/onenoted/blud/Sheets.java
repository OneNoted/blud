package io.github.onenoted.blud;

import android.annotation.SuppressLint;
import android.app.Presentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebMessage;
import android.webkit.WebMessagePort;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.CRC32;

final class Sheets {
    private static final int BAND = 1800, MOST = 10_000_000, TOGETHER = 2, TAKES = 4, STRIP = 4;
    private static final long BEAT = 30, STILL = 90, ENOUGH = 700, LATER = 1200, PATIENCE = 20_000;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ArrayDeque<Sheet> waits = new ArrayDeque<>();
    private static final Map<String, Sheet> open = new LinkedHashMap<>();

    static void draw(MainActivity on, int wide, int tall, String asked) {
        String[] parts = asked.split("\n", 6);
        if (parts.length < 6 || wide < 2) return;
        Sheet had = open.get(parts[0]);
        if (had != null && had.wide == wide && had.name.equals(parts[1])) {
            had.resize(Math.max(tall, 1));
            return;
        }
        if (had != null) had.close(false);
        waits.removeIf(o -> o.key.equals(parts[0]));
        Sheet s = new Sheet(on, parts, wide, Math.max(tall, 1));
        if (s.mark.isEmpty()) {
            waits.add(s);
            next();
            return;
        }
        Media.hands.execute(() -> {
            boolean kept = s.recall();
            main.post(() -> {
                if (kept || on.isDestroyed() || open.containsKey(s.key)) return;
                waits.removeIf(o -> o.key.equals(s.key));
                waits.add(s);
                next();
            });
        });
    }

    static void say(String asked) {
        int cut = asked.indexOf('\n');
        Sheet s = cut < 0 ? null : open.get(asked.substring(0, cut));
        if (s != null && s.page != null) s.page.evaluateJavascript(asked.substring(cut + 1), null);
    }

    static void shut(String key) {
        waits.removeIf(o -> o.key.equals(key));
        Sheet s = open.get(key);
        if (s != null) s.close(true);
    }

    static void clear() {
        waits.clear();
        for (Sheet s : new ArrayList<>(open.values())) s.close(false);
    }

    private static void next() {
        while (open.size() < TOGETHER) {
            Sheet s = waits.poll();
            if (s == null) return;
            open.put(s.key, s);
            try { s.open(); } catch (RuntimeException none) {
                Report.add("a page could not be opened: " + none.getClass().getSimpleName());
                s.fail("this phone has nothing to show it with");
            }
        }
    }

    private static final class Sheet {
        final MainActivity on;
        final String key, name, mark, address, own, html;
        final int wide, ground;
        final boolean far, had;
        final Map<String, String> told = new LinkedHashMap<>();
        final Map<Integer, Long> sent = new HashMap<>();
        int tall, turn, takes, frames;
        long changed, asked;
        boolean ready, closed;
        VirtualDisplay display;
        ImageReader reader;
        Presentation stage;
        FrameLayout room;
        WebView page;
        Image last;

        Sheet(MainActivity on, String[] parts, int wide, int tall) {
            this.on = on;
            this.wide = wide;
            this.tall = tall;
            key = parts[0];
            name = parts[1];
            mark = name.isEmpty() ? "" : "sheet-" + Figures.mark(name + " " + wide);
            far = parts[2].startsWith("web ");
            address = far ? parts[2].substring(4) : parts[2];
            own = far ? "" : String.valueOf(Uri.parse(address).getAuthority());
            ground = (int)Long.parseLong(parts[3], 16);
            had = parts[4].equals("1");
            html = parts[5];
        }

        @SuppressLint("SetJavaScriptEnabled")
        void open() {
            reader = ImageReader.newInstance(wide, BAND, PixelFormat.RGBA_8888, 3);
            reader.setOnImageAvailableListener(from -> {
                if (closed) return;
                Image seen = from.acquireLatestImage();
                if (seen == null) return;
                if (last != null) last.close();
                last = seen;
                changed = SystemClock.uptimeMillis();
                frames++;
            }, main);
            DisplayManager screens = (DisplayManager)on.getSystemService(Context.DISPLAY_SERVICE);
            display = screens.createVirtualDisplay("blud page", wide, BAND, on.getResources().getDisplayMetrics().densityDpi, reader.getSurface(), DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY);
            stage = new Presentation(on, display.getDisplay());
            Window window = stage.getWindow();
            window.requestFeature(Window.FEATURE_NO_TITLE);
            window.setBackgroundDrawable(new ColorDrawable(ground));
            window.setFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            room = new FrameLayout(stage.getContext());
            room.setClipChildren(false);
            page = new WebView(stage.getContext());
            page.setBackgroundColor(ground);
            page.setVerticalScrollBarEnabled(false);
            page.setHorizontalScrollBarEnabled(false);
            WebSettings with = page.getSettings();
            with.setJavaScriptEnabled(true);
            with.setAllowFileAccess(false);
            with.setAllowContentAccess(false);
            with.setGeolocationEnabled(false);
            with.setCacheMode(WebSettings.LOAD_NO_CACHE);
            with.setMediaPlaybackRequiresUserGesture(true);
            with.setJavaScriptCanOpenWindowsAutomatically(false);
            with.setSupportMultipleWindows(false);
            page.setWebChromeClient(new WebChromeClient() {
                @Override public Bitmap getDefaultVideoPoster() { return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888); }
                @Override public void onPermissionRequest(PermissionRequest wish) { wish.deny(); }
                @Override public void onGeolocationPermissionsShowPrompt(String from, GeolocationPermissions.Callback answer) { answer.invoke(from, false, false); }
            });
            page.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest to) { return true; }
                @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest to) { return Web.allowed(own, to.getUrl()) ? null : Web.refused(); }

                @Override public void onPageFinished(WebView view, String url) {
                    if (closed || ready) return;
                    ready = true;
                    join();
                    later(had ? 1000 : 150);
                }

                @Override public void onReceivedError(WebView view, WebResourceRequest to, WebResourceError why) { if (to.isForMainFrame() || mine(to)) fail("the page could not be loaded"); }
                @Override public void onReceivedHttpError(WebView view, WebResourceRequest to, WebResourceResponse why) { if (mine(to)) fail(why.getStatusCode() == 404 || why.getStatusCode() == 410 ? "the page is not there any more" : "the page could not be loaded, t3 code answered " + why.getStatusCode()); }

                @Override public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                    fail("the page stopped");
                    return true;
                }
            });
            room.addView(page, wide, tall);
            stage.setContentView(room, new FrameLayout.LayoutParams(wide, BAND));
            stage.show();
            window.setLayout(wide, BAND);
            String home = Uri.parse(address).getScheme() + "://blud.invalid";
            page.loadDataWithBaseURL(home + "/", Web.lined(html), "text/html", "utf-8", null);
            main.postDelayed(() -> {
                if (closed || ready) return;
                if (frames == 0) { fail("it took too long to load"); return; }
                ready = true;
                later(0);
            }, PATIENCE);
        }

        boolean mine(WebResourceRequest to) {
            String asked = to.getUrl().toString();
            int cut = address.indexOf('#');
            return asked.equals(address) || asked.equals(cut < 0 ? address : address.substring(0, cut));
        }

        void join() {
            WebMessagePort[] ends = page.createWebMessageChannel();
            ends[0].setWebMessageCallback(new WebMessagePort.WebMessageCallback() {
                @Override public void onMessage(WebMessagePort port, WebMessage said) {
                    if (closed || said.getData() == null) return;
                    String body = said.getData();
                    if (body.contains("\"loaded\"")) told.put("loaded", body);
                    if (body.contains("size-changed")) told.put("size", body);
                    Shell.send(Shell.FIGURE_SAYS, key + "\n" + body);
                }
            });
            page.postWebMessage(new WebMessage("blud", new WebMessagePort[] { ends[1] }), Uri.parse(Uri.parse(address).getScheme() + "://blud.invalid"));
        }

        void resize(int now) {
            if (Math.abs(now - tall) > 2) {
                tall = now;
                FrameLayout.LayoutParams at = (FrameLayout.LayoutParams)page.getLayoutParams();
                at.height = tall;
                page.setLayoutParams(at);
            }
            sent.clear();
            takes = 0;
            if (ready) later(80);
        }

        void later(long wait) {
            int n = ++turn;
            main.postDelayed(() -> { if (!closed && n == turn) aim(0, n); }, wait);
        }

        void aim(int band, int n) {
            page.setTranslationY(-band * BAND);
            room.invalidate();
            asked = SystemClock.uptimeMillis();
            changed = 0;
            page.postVisualStateCallback(n, new WebView.VisualStateCallback() { @Override public void onComplete(long id) { room.invalidate(); } });
            main.postDelayed(() -> watch(band, n), BEAT);
        }

        void watch(int band, int n) {
            if (closed || n != turn) return;
            long now = SystemClock.uptimeMillis();
            boolean still = changed > 0 && now - changed >= STILL && now - asked >= STILL * 2;
            if (last == null || !(still || now - asked >= ENOUGH)) {
                if (now - asked < PATIENCE) main.postDelayed(() -> watch(band, n), BEAT);
                else fail("it could not be drawn");
                return;
            }
            take(band);
            if ((band + 1) * BAND < tall) aim(band + 1, n);
            else rest(n);
        }

        void take(int band) {
            Image.Plane from = last.getPlanes()[0];
            ByteBuffer raw = from.getBuffer();
            raw.rewind();
            CRC32 sum = new CRC32();
            sum.update(raw.duplicate());
            long now = sum.getValue();
            if (sent.get(band) != null && sent.get(band) == now) return;
            if (takes == 0 && plain(raw, from.getRowStride(), Math.min(BAND, tall - band * BAND))) return;
            sent.put(band, now);
            Bitmap whole = Bitmap.createBitmap(from.getRowStride() / from.getPixelStride(), BAND, Bitmap.Config.ARGB_8888);
            whole.copyPixelsFromBuffer(raw);
            int full = tall, rows = Math.min(BAND, full - band * BAND);
            Media.hands.execute(() -> {
                float least = Math.min(1f, (float)Math.sqrt(MOST / ((double)wide * full)));
                int step = Math.max(1, Math.round(BAND * least));
                float k = step / (float)BAND;
                int w = Math.max(1, Math.round(wide * k)), h = Math.max(1, (int)Math.ceil(rows * k));
                Bitmap seen = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                android.graphics.Canvas to = new android.graphics.Canvas(seen);
                to.drawColor(ground | 0xff000000);
                to.drawBitmap(whole, new Rect(0, 0, wide, rows), new Rect(0, 0, w, h), new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
                whole.recycle();
                Media.tell(seen, "web:" + key, STRIP, band * step, Math.max(1, (int)Math.ceil(full * k)));
                if (!mark.isEmpty()) keep(seen, band);
                seen.recycle();
            });
        }

        boolean plain(ByteBuffer raw, int stride, int rows) {
            int first = raw.getInt(0);
            for (int y = 0; y < 60; y++) for (int x = 0; x < 40; x++) if (raw.getInt((rows - 1) * y / 59 * stride + (wide - 1) * x / 39 * 4) != first) return false;
            return true;
        }

        void rest(int n) {
            takes++;
            int seen = frames;
            main.postDelayed(() -> {
                if (closed || n != turn) return;
                if ((frames != seen || sent.isEmpty()) && takes < TAKES) { later(0); return; }
                if (!mark.isEmpty()) note();
                close(true);
            }, LATER);
        }

        void keep(Bitmap seen, int band) {
            try (FileOutputStream out = new FileOutputStream(new File(Attic.room(on), mark + "-" + band + ".jpg"))) { seen.compress(Bitmap.CompressFormat.JPEG, 95, out); }
            catch (IOException full) { Report.add("a page was not kept"); }
        }

        void note() {
            int full = tall;
            JSONObject says = new JSONObject();
            try {
                float least = Math.min(1f, (float)Math.sqrt(MOST / ((double)wide * full)));
                int step = Math.max(1, Math.round(BAND * least));
                says.put("step", step).put("bands", (full + BAND - 1) / BAND).put("whole", Math.max(1, (int)Math.ceil(full * (step / (float)BAND)))).put("told", new JSONArray(told.values()));
            } catch (JSONException never) { return; }
            Media.hands.execute(() -> {
                try { Files.write(new File(Attic.room(on), mark + ".json").toPath(), says.toString().getBytes(StandardCharsets.UTF_8)); } catch (IOException full2) { Report.add("a page was not kept"); }
            });
        }

        boolean recall() {
            File says = new File(Attic.room(on), mark + ".json");
            if (says.length() == 0) return false;
            try {
                JSONObject all = new JSONObject(new String(Files.readAllBytes(says.toPath()), StandardCharsets.UTF_8));
                int bands = all.getInt("bands"), step = all.getInt("step"), whole = all.getInt("whole");
                for (int n = 0; n < bands; n++) if (new File(Attic.room(on), mark + "-" + n + ".jpg").length() == 0) return false;
                JSONArray told = all.getJSONArray("told");
                for (int n = 0; n < told.length(); n++) Shell.send(Shell.FIGURE_SAYS, key + "\n" + told.getString(n));
                for (int n = 0; n < bands; n++) {
                    File one = new File(Attic.room(on), mark + "-" + n + ".jpg");
                    Bitmap seen = BitmapFactory.decodeFile(one.getPath());
                    if (seen == null) return false;
                    one.setLastModified(System.currentTimeMillis());
                    Media.tell(seen, "web:" + key, STRIP, n * step, whole);
                    seen.recycle();
                }
                says.setLastModified(System.currentTimeMillis());
                return true;
            } catch (IOException | JSONException broken) { return false; }
        }

        void fail(String why) {
            if (closed) return;
            Shell.send(Shell.FIGURE_SAYS, key + "\n{\"blud\":\"broken\",\"why\":" + JSONObject.quote(why) + "}");
            close(true);
        }

        void close(boolean more) {
            if (closed) return;
            closed = true;
            if (open.get(key) == this) open.remove(key);
            if (last != null) { last.close(); last = null; }
            if (room != null) room.removeAllViews();
            if (page != null) {
                page.stopLoading();
                page.destroy();
            }
            if (stage != null) try { stage.dismiss(); } catch (RuntimeException gone) { }
            if (display != null) display.release();
            if (reader != null) reader.close();
            if (more) main.post(Sheets::next);
        }
    }
}
