package io.github.onenoted.blud;

import android.graphics.Rect;
import android.net.Uri;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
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

    private final class Panel extends WebView {
        final String id;
        final WebMessagePort port;
        Panel(String id, String frame, String body, String rules) {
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
            setVisibility(View.INVISIBLE);
            WebMessagePort[] pair = createWebMessageChannel();
            port = pair[0];
            port.setWebMessageCallback(new WebMessagePort.WebMessageCallback() {
                @Override public void onMessage(WebMessagePort endpoint, WebMessage message) {
                    String value = message.getData();
                    if (value != null && value.length() <= 300000) word(value);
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

        private void word(String value) {
            if (panels.get(id) == this) on.view.postEvent(121, Shell.bytes(id + "\n" + value));
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN || event.getActionMasked() == MotionEvent.ACTION_UP) word("touch");
            return super.onTouchEvent(event);
        }

        void place(String[] values) {
            float density = on.view.getResources().getDisplayMetrics().density;
            int[] box = new int[8];
            for (int i = 0; i < 8; i++) box[i] = Math.round(density * Float.parseFloat(values[i + 1]));
            FrameLayout.LayoutParams rect = new FrameLayout.LayoutParams(Math.max(1, box[2]), Math.max(1, box[3]), Gravity.TOP | Gravity.START);
            rect.leftMargin = box[0];
            rect.topMargin = box[1];
            setLayoutParams(rect);
            int x = box[4] - box[0], y = box[5] - box[1];
            setClipBounds(new Rect(x, y, x + box[6], y + box[7]));
            setVisibility(View.VISIBLE);
        }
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
                    && inside(bounds, panel.getClipBounds(), panel.getLeft(), panel.getTop(), event)) return true;
        }
        return false;
    }

    private void remove(String id) {
        Panel old = panels.remove(id);
        if (old == null) return;
        on.glass.removeView(old);
        old.port.close();
        old.destroy();
    }

    void close() {
        for (String id : new HashSet<>(panels.keySet())) remove(id);
        placements = "";
    }

    void receive(int code, String id, String value) {
        if (code == 123) { remove(id); return; }
        if (code == 122) {
            Panel panel = panels.get(id);
            if (panel != null) panel.port.postMessage(new WebMessage(value));
            return;
        }
        if (code == 121) {
            remove(id);
            try {
                JSONArray pair = new JSONArray(value);
                Panel panel = new Panel(id, pair.getString(0), pair.getString(1), pair.optString(2, "[]"));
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
            if (parts.length == 9 && hidden.remove(parts[0])) panels.get(parts[0]).place(parts);
        }
        for (String key : hidden) panels.get(key).setVisibility(View.INVISIBLE);
    }
}
