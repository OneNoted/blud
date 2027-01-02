package io.github.onenoted.blud;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.net.Uri;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewConfiguration;
import android.webkit.WebMessage;
import android.webkit.WebMessagePort;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.util.HashMap;
import java.util.HashSet;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import org.json.JSONArray;

final class ToolPages {
    private static final String ORIGIN = "https://page.localhost";
    private final Blud on;
    private final HashMap<String, Panel> panels = new HashMap<>();
    private String placements = "";

    ToolPages(Blud activity) { on = activity; }

    static String isolated(String body) {
        return "<!doctype html><script>delete window.RTCPeerConnection;delete window.webkitRTCPeerConnection;delete window.WebTransport;</script>" + body;
    }

    private static final int LEFT = 1, RIGHT = 2, UP = 4, DOWN = 8, DRAGS = 16, PATIENCE = 120;

    static boolean keeps(int holds, float dx, float dy) {
        if (holds < 0) return false;
        if ((holds & DRAGS) != 0) return true;
        if (Math.abs(dx) > Math.abs(dy)) return (holds & (dx > 0 ? LEFT : RIGHT)) != 0;
        return (holds & (dy > 0 ? UP : DOWN)) != 0;
    }

    private abstract class Panel extends WebView {
        final String id;
        private final ArrayList<RectF> holes = new ArrayList<>();
        private final Path cut = new Path();
        private final int slop = ViewConfiguration.get(on).getScaledTouchSlop();
        volatile int holds = -1;
        private MotionEvent down;
        private boolean handed, kept;

        Panel(String id) {
            super(on);
            this.id = id;
            WebSettings options = getSettings();
            options.setAllowContentAccess(false);
            options.setAllowFileAccess(false);
            options.setBlockNetworkLoads(true);
            options.setGeolocationEnabled(false);
            options.setSupportMultipleWindows(false);
            options.setCacheMode(WebSettings.LOAD_NO_CACHE);
            options.setJavaScriptEnabled(true);
            setBackgroundColor(0);
            setVisibility(View.INVISIBLE);
        }

        void word(String value) {
            if (panels.get(id) == this) on.view.postEvent(121, Shell.bytes(id + "\n" + value));
        }

        private float tapX, tapY;
        private boolean tap;

        void taps(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) { tapX = event.getX(); tapY = event.getY(); tap = true; }
            else if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_CANCEL ||
                    Math.hypot(event.getX() - tapX, event.getY() - tapY) > ViewConfiguration.get(on).getScaledTouchSlop()) tap = false;
            if (action == MotionEvent.ACTION_UP && tap && event.getEventTime() - event.getDownTime() < ViewConfiguration.getLongPressTimeout()) word("tap");
        }

        void said(String value, int most) {
            if (panels.get(id) == this && value != null && value.length() <= most) on.view.postEvent(154, Shell.bytes(id + "\n" + value));
        }

        void send(String value) {}

        void wide(String value) {}

        void shut() { destroy(); }

        private boolean holed(float x, float y) {
            for (RectF hole : holes) if (hole.contains(x, y)) return true;
            return false;
        }

        void rested() {}

        private void pass(MotionEvent event) {
            MotionEvent moved = MotionEvent.obtain(event);
            moved.offsetLocation(getX(), getY());
            on.view.dispatchTouchEvent(moved);
            moved.recycle();
        }

        private void forget() {
            if (down != null) down.recycle();
            down = null;
            handed = false;
            kept = false;
        }

        @Override public boolean dispatchTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                forget();
                if (lets(event)) return false;
                holds = -1;
                boolean ours = super.dispatchTouchEvent(event);
                if (ours) { down = MotionEvent.obtain(event); taps(event); word("touch"); }
                return ours;
            }
            taps(event);
            if (handed) {
                pass(event);
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) forget();
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE && down != null && !kept) {
                float dx = event.getX() - down.getX(), dy = event.getY() - down.getY();
                if (event.getPointerCount() > 1) kept = true;
                else if (Math.hypot(dx, dy) > slop) {
                    if (keeps(holds, dx, dy)) kept = true;
                    else if (holds >= 0 || event.getEventTime() - event.getDownTime() > PATIENCE) {
                        MotionEvent cancel = MotionEvent.obtain(event);
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(cancel);
                        cancel.recycle();
                        handed = true;
                        lifts();
                        MotionEvent first = MotionEvent.obtain(down);
                        first.offsetLocation(getX(), getY());
                        on.restarts(first);
                        on.view.dispatchTouchEvent(first);
                        first.recycle();
                        pass(event);
                        return true;
                    }
                }
            }
            boolean ours = super.dispatchTouchEvent(event);
            if (action == MotionEvent.ACTION_UP) { word("touch"); rested(); }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) forget();
            return ours;
        }

        boolean lets(MotionEvent event) {
            Rect clip = getClipBounds();
            return getAlpha() == 0 || holed(event.getX(), event.getY()) || clip != null && !clip.contains((int)event.getX(), (int)event.getY());
        }

        @Override public void draw(Canvas canvas) {
            if (holes.isEmpty() || !canvas.isHardwareAccelerated()) { super.draw(canvas); return; }
            int saved = canvas.save();
            canvas.translate(getScrollX(), getScrollY());
            canvas.clipOutPath(cut);
            canvas.translate(-getScrollX(), -getScrollY());
            super.draw(canvas);
            canvas.restoreToCount(saved);
        }

        void place(String[] values) {
            float density = on.view.getResources().getDisplayMetrics().density;
            int[] box = new int[8];
            for (int i = 0; i < 8; i++) box[i] = Math.round(density * Float.parseFloat(values[i + 1]));
            int wide = Math.max(1, box[2]), high = Math.max(1, box[3]);
            if (!(getLayoutParams() instanceof FrameLayout.LayoutParams old) || old.width != wide || old.height != high)
                setLayoutParams(new FrameLayout.LayoutParams(wide, high, Gravity.TOP | Gravity.START));
            setTranslationX(box[0]);
            setTranslationY(box[1]);
            int x = box[4] - box[0], y = box[5] - box[1];
            setClipBounds(new Rect(x, y, x + Math.max(0, box[6]), y + Math.max(0, box[7])));
            boolean had = !holes.isEmpty();
            holes.clear();
            cut.rewind();
            for (int i = 9; i + 3 < values.length && !values[i].equals("~"); i += 4) {
                float left = density * Float.parseFloat(values[i]) - box[0], top = density * Float.parseFloat(values[i + 1]) - box[1];
                RectF hole = new RectF(left, top, left + density * Float.parseFloat(values[i + 2]), top + density * Float.parseFloat(values[i + 3]));
                holes.add(hole);
                cut.addRoundRect(hole, hole.height() / 2, hole.height() / 2, Path.Direction.CW);
            }
            if (had || !holes.isEmpty()) invalidate();
            if (getVisibility() != View.VISIBLE) { onResume(); setVisibility(View.VISIBLE); }
            pictured = values[values.length - 1].equals("~");
            if (getAlpha() != 1) { shows(); setAlpha(1); }
        }

        boolean pictured;

        void shows() {}

        void lift() {
            if (getVisibility() != View.VISIBLE || getAlpha() == 0) return;
            shows();
            setAlpha(0);
        }

        void away() {
            if (getVisibility() == View.INVISIBLE) return;
            setVisibility(View.INVISIBLE);
            onPause();
        }
    }

    private final class AppPanel extends Panel {
        final WebMessagePort port;
        AppPanel(String id, String frame, String body, String rules) {
            super(id);
            WebMessagePort[] pair = createWebMessageChannel();
            port = pair[0];
            port.setWebMessageCallback(new WebMessagePort.WebMessageCallback() {
                @Override public void onMessage(WebMessagePort endpoint, WebMessage message) {
                    String value = message.getData();
                    if (value != null && value.startsWith("{\"rolls\":") && value.length() < 13) holds = Integer.parseInt(value.replaceAll("[^0-9]", ""));
                    else said(value, 300000);
                }
            });
            setWebViewClient(new WebViewClient() {
                private boolean attached;
                @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest request) {
                    return request.isForMainFrame() || !app(request.getUrl());
                }
                @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                    if (request.isForMainFrame()) {
                        if ("data".equals(request.getUrl().getScheme())) return null;
                        if (!request.getUrl().toString().equals(ORIGIN + "/")) return denied();
                        return new WebResourceResponse("text/html", "utf-8", new ByteArrayInputStream(Shell.bytes(frame)));
                    }
                    if (!app(request.getUrl())) return resource(request, rules);
                    HashMap<String,String> headers = new HashMap<>();
                    headers.put("Content-Security-Policy", "sandbox allow-scripts allow-forms; default-src 'none'; frame-src 'none'; script-src 'unsafe-inline' 'unsafe-eval' blob: data: https: http:; style-src 'unsafe-inline' data: https: http:; img-src blob: data: https: http:; media-src blob: data: https: http:; font-src data: https: http:; connect-src https: http:; form-action 'none'");
                    headers.put("Referrer-Policy", "no-referrer");
                    headers.put("X-Content-Type-Options", "nosniff");
                    return new WebResourceResponse("text/html", "utf-8", 200, "OK", headers, new ByteArrayInputStream(Shell.bytes(isolated(body))));
                }
                @Override public void onPageFinished(WebView w, String url) {
                    if (attached || !url.equals(ORIGIN + "/")) return;
                    attached = true;
                    postWebMessage(new WebMessage("attach", new WebMessagePort[]{pair[1]}), Uri.parse(ORIGIN));
                }
                @Override public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                    word("{\"gone\":\"left\"}");
                    ToolPages.this.remove(id);
                    return true;
                }
            });
            loadDataWithBaseURL(ORIGIN + "/", frame, "text/html", "utf-8", null);
        }

        private boolean app(Uri uri) { return uri.buildUpon().clearQuery().build().toString().equals(ORIGIN + "/app"); }

        @Override void send(String value) { port.postMessage(new WebMessage(value)); }

        @Override void shut() { port.close(); destroy(); }
    }

    private final class PagePanel extends Panel {
        private int solid(String css) {
            String[] parts = css.replaceAll("[^0-9,]", "").split(",");
            return parts.length == 3 ? android.graphics.Color.rgb(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])) : 0;
        }

        private int solid(String css) {
            String[] parts = css.replaceAll("[^0-9,]", "").split(",");
            return parts.length == 3 ? android.graphics.Color.rgb(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])) : 0;
        }

        private final boolean large;
        private boolean painted;

        private String sight(String wide) {
            float scale = on.view.getResources().getDisplayMetrics().density / on.getResources().getDisplayMetrics().density;
            return "width=" + wide + ",initial-scale=" + scale + ",minimum-scale=" + scale + (large ? "" : ",maximum-scale=" + scale);
        }

        @Override void wide(String value) {
            evaluateJavascript("document.querySelectorAll('meta[name=viewport]').forEach(m=>m.content='" + sight(String.valueOf(Integer.parseInt(value))) + "')", null);
        }

        PagePanel(String id, String frame, String page, String mark, boolean large, String wide, String ground) {
            super(id);
            this.large = large;
            String sight = sight(wide);
            String body = "<!doctype html><meta name=\"viewport\" content=\"" + sight + "\">" + frame + page.replace("width=device-width, initial-scale=1", sight);
            WebSettings options = getSettings();
            options.setTextZoom(100);
            options.setSupportZoom(large);
            options.setBuiltInZoomControls(large);
            options.setDisplayZoomControls(false);
            options.setUseWideViewPort(true);
            setVerticalScrollBarEnabled(large);
            setHorizontalScrollBarEnabled(false);
            setOverScrollMode(View.OVER_SCROLL_NEVER);
            addJavascriptInterface(new Object() {
                @android.webkit.JavascriptInterface public void says(String value) {
                    if (value != null) post(() -> { said(value, 33554432); changed(); });
                }
                @android.webkit.JavascriptInterface public void holds(int value) { holds = value; }
            }, "bludPhone");
            setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest request) {
                    if (request.isForMainFrame() && request.hasGesture()) said("{\"jsonrpc\":\"2.0\",\"method\":\"ui/open-link\",\"params\":{\"url\":" + org.json.JSONObject.quote(request.getUrl().toString()) + "}}", 300000);
                    return true;
                }
                @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                    String wanted = request.getUrl().toString();
                    if (wanted.startsWith(ORIGIN + "/font/")) return face(wanted.substring(ORIGIN.length() + 6));
                    if (!request.isForMainFrame() || !request.getUrl().buildUpon().fragment(null).build().toString().equals(ORIGIN + "/page")) {
                        String scheme = request.getUrl().getScheme();
                        return "data".equals(scheme) || "blob".equals(scheme) ? null : denied();
                    }
                    HashMap<String, String> headers = new HashMap<>();
                    headers.put("Content-Security-Policy", "sandbox allow-scripts allow-forms; default-src 'none'; script-src 'unsafe-inline' 'unsafe-eval' blob: data:; style-src 'unsafe-inline' data:; font-src data: " + ORIGIN + "/font/; img-src data: blob:; media-src data: blob:; worker-src blob: data:");
                    headers.put("Referrer-Policy", "no-referrer");
                    headers.put("X-Content-Type-Options", "nosniff");
                    return new WebResourceResponse("text/html", "utf-8", 200, "OK", headers, new ByteArrayInputStream(Shell.bytes(body)));
                }
                @Override public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                    word("{\"gone\":\"left\"}");
                    ToolPages.this.remove(id);
                    return true;
                }
            });
            setPictureListener((view, picture) -> { if (!painted) { painted = true; setBackgroundColor(solid(ground)); } changed(); });
            loadUrl(ORIGIN + "/page" + mark);
        }

        private long quiet, still, pause = 200;
        private boolean owes;

        @Override void shows() { still = android.os.SystemClock.uptimeMillis() + 250; }

        private void changed() {
            long now = android.os.SystemClock.uptimeMillis();
            if (now < still) return;
            pause = now - quiet > 1200 ? 200 : pause;
            quiet = now;
            if (owes) return;
            owes = true;
            postDelayed(() -> { owes = false; pause = Math.min(2000, pause * 2); word("paints"); }, pause);
        }

        void tile(String print, int k, float top, float tall, float sharp) {
            float density = on.view.getResources().getDisplayMetrics().density, zoom = sharp / density;
            int w = Math.round(getWidth() * zoom), h = Math.round(tall * sharp);
           
            ByteBuffer out;
            if (w < 2 || h < 1 || w > 8000 || h > 8000) out = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
            else {
                Bitmap image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(image);
                canvas.scale(zoom, zoom);
                canvas.translate(-getScrollX(), -getScrollY() - top * density);
                super.draw(canvas);
                out = ByteBuffer.allocate(16 + image.getByteCount()).order(ByteOrder.LITTLE_ENDIAN);
                out.position(16);
                image.copyPixelsToBuffer(out);
                image.recycle();
                out.putShort(12, (short)w).putShort(14, (short)h);
            }
            out.putLong(0, Long.parseUnsignedLong(print)).putInt(8, k);
            on.view.postEvent(153, out.array());
        }

        @Override void rested() { postDelayed(this::changed, 300); }

        @Override public ActionMode startActionMode(ActionMode.Callback callback, int type) {
            return super.startActionMode(new ActionMode.Callback2() {
                @Override public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                    boolean shown = callback.onCreateActionMode(mode, menu);
                    menu.add(Menu.NONE, 7001, 0, "Quote");
                    return shown;
                }
                @Override public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                    boolean changed = callback.onPrepareActionMode(mode, menu);
                    if (menu.findItem(7001) == null) { menu.add(Menu.NONE, 7001, 0, "Quote"); return true; }
                    return changed;
                }
                @Override public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                    if (item.getItemId() != 7001) return callback.onActionItemClicked(mode, item);
                    word("quote");
                    mode.finish();
                    return true;
                }
                @Override public void onDestroyActionMode(ActionMode mode) { callback.onDestroyActionMode(mode); }
                @Override public void onGetContentRect(ActionMode mode, View view, Rect rect) {
                    if (callback instanceof ActionMode.Callback2 exact) exact.onGetContentRect(mode, view, rect);
                    else super.onGetContentRect(mode, view, rect);
                }
            }, type);
        }
    }

    private float fromX, fromY;
    private boolean early;

    void lifts() {
        early = true;
        for (Panel panel : panels.values()) if (panel.pictured) panel.lift();
    }

    void follows(MotionEvent event, int slop) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) { fromX = event.getX(); fromY = event.getY(); early = false; }
        else if (action == MotionEvent.ACTION_MOVE && !early && !contains(event) && Math.abs(event.getY() - fromY) > slop * .6f && Math.abs(event.getY() - fromY) > Math.abs(event.getX() - fromX)) lifts();
        else if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && early)
            on.view.postDelayed(() -> receive(124, "0", placements), 260);
    }

    private Rect seen(Panel panel) {
        Rect clip = new Rect(0, 0, panel.getWidth(), panel.getHeight());
        if (panel.getClipBounds() != null && !clip.intersect(panel.getClipBounds())) return null;
        int x = Math.round(panel.getX()), y = Math.round(panel.getY());
        Rect window = new Rect(0, 0, on.glass.getWidth(), on.glass.getHeight());
        clip.offset(x, y);
        return clip.intersect(window) && clip.width() > 0 && clip.height() > 0 ? clip : null;
    }

    interface Took { void took(Bitmap image); }

    private void picture(Panel panel, Rect at, Took answer) {
        int[] spot = new int[2];
        on.glass.getLocationInWindow(spot);
        Rect source = new Rect(at);
        source.offset(spot[0], spot[1]);
        Bitmap image = Bitmap.createBitmap(at.width(), at.height(), Bitmap.Config.ARGB_8888);
        try {
            PixelCopy.request(on.getWindow(), source, image, result -> answer.took(result == PixelCopy.SUCCESS && panels.get(panel.id) == panel ? image : null), new android.os.Handler(on.getMainLooper()));
        } catch (IllegalArgumentException gone) { answer.took(null); }
    }

    private void stills() {
        float density = on.view.getResources().getDisplayMetrics().density;
        for (Panel panel : panels.values()) {
            Rect at = panel.getVisibility() == View.VISIBLE && !panel.pictured ? seen(panel) : null;
            if (at == null) continue;
            float left = (at.left - panel.getX()) / density, top = (at.top - panel.getY()) / density;
            picture(panel, at, image -> {
                ByteBuffer out = ByteBuffer.allocate(28 + (image == null ? 0 : image.getByteCount())).order(ByteOrder.LITTLE_ENDIAN);
                out.putLong(Long.parseUnsignedLong(panel.id)).putFloat(left).putFloat(top).putFloat(at.width() / density)
                        .putShort((short)(image == null ? 0 : image.getWidth())).putShort((short)(image == null ? 0 : image.getHeight())).putFloat(density);
                if (image != null) { image.copyPixelsToBuffer(out); image.recycle(); }
                on.view.postEvent(152, out.array());
            });
        }
    }

    void take(String id, Took answer) {
        Panel panel = panels.get(id);
        Rect at = panel == null || panel.getVisibility() != View.VISIBLE ? null : seen(panel);
        if (at == null) answer.took(null); else picture(panel, at, answer);
    }

    private WebResourceResponse face(String name) {
        if (!name.matches("[A-Za-z0-9-]+\\.ttf")) return denied();
        java.io.InputStream font;
        try { font = on.getAssets().open("fonts/" + name); } catch (java.io.IOException missing) { return denied(); }
        HashMap<String, String> headers = new HashMap<>();
        headers.put("Access-Control-Allow-Origin", "*");
        return new WebResourceResponse("font/ttf", null, 200, "OK", headers, font);
    }

    private static WebResourceResponse denied() {
        return new WebResourceResponse("text/plain", "utf-8", 403, "Unavailable", new HashMap<>(), new ByteArrayInputStream(new byte[0]));
    }

    private static WebResourceResponse resource(WebResourceRequest request, String rules) {
        try {
            URI uri = new URI(request.getUrl().toString());
            if ("http".equals(uri.getScheme()) && !android.security.NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(uri.getHost())) return denied();
            ToolFile file = ToolFile.get(uri, request.getMethod(), (endpoint, address) ->
                    Shell.reach(Shell.bytes(endpoint + "\n" + rules + (address.isEmpty() ? "" : "\n" + address))));
            String mime = file.headers.getOrDefault("Content-Type", "application/octet-stream").split(";", 2)[0].trim();
            return new WebResourceResponse(mime, null, file.status, "OK", file.headers, new ByteArrayInputStream(file.bytes));
        } catch (Exception failed) { return denied(); }
    }

    static boolean inside(Rect bounds, Rect clip, int left, int top, MotionEvent event) {
        int x = (int)event.getX(), y = (int)event.getY();
        return bounds.contains(x, y) && (clip == null || clip.contains(x - left, y - top));
    }

    boolean contains(MotionEvent event) {
        Rect bounds = new Rect();
        for (Panel panel : panels.values()) {
            if (panel.isShown() && panel.getGlobalVisibleRect(bounds)
                    && inside(bounds, panel.getClipBounds(), Math.round(panel.getX()), Math.round(panel.getY()), event)
                    && !panel.holed(event.getX() - panel.getX(), event.getY() - panel.getY())) return true;
        }
        return false;
    }

    private void remove(String id) {
        Panel old = panels.remove(id);
        if (old == null) return;
        on.glass.removeView(old);
        old.shut();
    }

    void close() {
        for (String id : new HashSet<>(panels.keySet())) remove(id);
        placements = "";
    }

    void receive(int code, String id, String value) {
        if (code == 123) { remove(id); return; }
        if (code == 126) { stills(); return; }
        if (code == 128) {
            String[] parts = value.split(" ");
            if (panels.get(id) instanceof PagePanel page) page.post(() -> page.tile(parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]), Float.parseFloat(parts[4])));
            return;
        }
        if (code == 127) { if (panels.get(id) != null) panels.get(id).wide(value); return; }
        if (code == 122) {
            Panel panel = panels.get(id);
            if (panel != null) panel.send(value);
            return;
        }
        if (code == 121) {
            remove(id);
            try {
                JSONArray pair = new JSONArray(value);
                Panel panel = "page".equals(pair.optString(3)) ? new PagePanel(id, pair.getString(4), pair.getString(0), pair.getString(1), "large".equals(pair.optString(2)), pair.getString(5), pair.getString(6))
                        : new AppPanel(id, pair.getString(0), pair.getString(1), pair.optString(2, "[]"));
                panels.put(id, panel);
                on.glass.addView(panel, 1, 1);
            } catch (org.json.JSONException | RuntimeException missing) {
                on.view.postEvent(121, Shell.bytes(id + "\n{\"gone\":\"missing\"}"));
                return;
            }
        } else placements = value;
        HashSet<String> hidden = new HashSet<>(panels.keySet());
        for (String row : placements.split("\n")) {
            String[] parts = row.split(" ");
            if (parts.length >= 9 && hidden.remove(parts[0])) panels.get(parts[0]).place(parts);
            else if (parts.length == 2 && hidden.remove(parts[0])) panels.get(parts[0]).lift();
        }
        for (String key : hidden) panels.get(key).away();
    }
}
