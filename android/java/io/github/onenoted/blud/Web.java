package io.github.onenoted.blud;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.view.View;
import android.view.MotionEvent;
import android.webkit.CookieManager;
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

import java.io.ByteArrayInputStream;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Collections;

final class Web {
    private static final String LINE = "<script>const blud=(()=>{const waits=[];let line=null;"
            + "addEventListener('message',(e)=>{if(line||e.source!==null||e.data!=='blud'||e.ports.length!==1)return;line=e.ports[0];for(const m of waits.splice(0))line.postMessage(m)});"
            + "return(m)=>{if(line)line.postMessage(m);else waits.push(m)}})();</script>";
    private static WebView page;
    private static Preview preview;
    private static String key = "", own = "", home = "";
    private static boolean drawn, glimpse, plate, routed, sized;
    private static String target;

    @SuppressLint("SetJavaScriptEnabled")
    static void open(MainActivity on, String asked, int wide, int tall) {
        shut(on);
        String[] parts = asked.split("\n", 4);
        if (parts.length < 4) return;
        key = parts[0];
        boolean far = parts[1].startsWith("web ");
        String address = far ? parts[1].substring(4) : parts[1];
        if (parts[3].contains("<video id=\"f\"") && wide == 0) {
            Film.open(on, address, far, parts[3].contains("<body class=\"sound\""), (int)Long.parseLong(parts[2], 16));
            return;
        }
        own = far ? "" : String.valueOf(Uri.parse(address).getAuthority());
        home = Uri.parse(address).getScheme() + "://blud.invalid";
        drawn = false;
        plate = Plates.HOME.equals(own);
        CookieManager.getInstance().setAcceptCookie(false);
        page = new WebView(on);
        page.setBackgroundColor((int)Long.parseLong(parts[2], 16));
        WebSettings with = page.getSettings();
        with.setJavaScriptEnabled(true);
        with.setAllowFileAccess(false);
        with.setAllowContentAccess(false);
        with.setGeolocationEnabled(false);
        with.setSaveFormData(false);
        with.setCacheMode(WebSettings.LOAD_NO_CACHE);
        with.setMediaPlaybackRequiresUserGesture(false);
        with.setJavaScriptCanOpenWindowsAutomatically(false);
        with.setSupportMultipleWindows(false);
        with.setBlockNetworkLoads(plate);
        with.setOffscreenPreRaster(true);
        with.setBuiltInZoomControls(true);
        with.setDisplayZoomControls(false);
        page.setWebChromeClient(new WebChromeClient() {
            @Override public Bitmap getDefaultVideoPoster() { return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888); }
            @Override public void onPermissionRequest(PermissionRequest wish) { wish.deny(); }
            @Override public void onGeolocationPermissionsShowPrompt(String from, GeolocationPermissions.Callback answer) { answer.invoke(from, false, false); }
        });
        page.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest to) {
                if (to.hasGesture()) Shell.browse(on, to.getUrl());
                return true;
            }

            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest to) { return plate ? Plates.asked(to) : allowed(to.getUrl()) ? null : refused(); }

            @Override public void onPageFinished(WebView view, String url) {
                if (view != page) return;
                if (!drawn && !plate) join(view);
                drawn = true;
                if (glimpse) view.postDelayed(() -> look(on, view, 0), 900);
                Shell.send(Shell.WEB_SAYS, "ready");
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest to, WebResourceError why) {
                if (to.isForMainFrame() || own.equals(to.getUrl().getAuthority())) Shell.send(Shell.WEB_SAYS, "why the page could not be loaded");
            }

            @Override public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                shut(on);
                Shell.send(Shell.WEB_SAYS, "why the page stopped");
                return true;
            }
        });
        page.setOnTouchListener((touched, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) Shell.send(Shell.WEB_SAYS, "touched");
            return false;
        });
        page.setVisibility(View.INVISIBLE);
        if (wide > 0) {
            page.setVisibility(View.VISIBLE);
            page.setFocusable(false);
            page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        if (wide > 0) on.under(page, wide, Math.max(tall, 1));
        else on.glass.addView(page, 1, 1);
        glimpse = wide > 0;
        page.loadDataWithBaseURL(plate ? "http://" + own + "/" : home + "/", plate ? Plates.whole(on, parts[3], Plates.SAID) : parts[3].replaceFirst("(<!doctype html>)", "$1" + java.util.regex.Matcher.quoteReplacement(LINE)), "text/html", "utf-8", null);
    }

    @SuppressLint("SetJavaScriptEnabled")
    static void local(MainActivity on, String asked) {
        shut(on);
        String[] parts = asked.split("\n", 2);
        if (parts.length != 2) return;
        Uri address = Uri.parse(parts[1]);
        if (address.getHost() == null || !PreviewSocket.loopback(address.getHost()) ||
                (!"https".equals(address.getScheme()) && !"http".equals(address.getScheme()))) {
            Shell.send(Shell.WEB_SAYS, "why check the localhost address and port");
            return;
        }
        Core computer = Core.named(parts[0]);
        if (computer == null) {
            Shell.send(Shell.WEB_SAYS, "why " + PreviewSocket.AWAY);
            return;
        }
        try {
            WebView web = new WebView(on);
            page = web;
            drawn = false;
            glimpse = false;
            plate = false;
            preview = new Preview(computer);
            routed = false;
            sized = false;
            target = parts[1];
            preview.route(web, parts[0], () -> {
                if (page != web) return;
                routed = true;
                start(web);
            });
            WebSettings settings = web.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setDomStorageEnabled(true);
            settings.setGeolocationEnabled(false);
            settings.setSupportMultipleWindows(false);
            settings.setUseWideViewPort(true);
            settings.setLoadWithOverviewMode(true);
            settings.setBuiltInZoomControls(true);
            settings.setDisplayZoomControls(false);
            web.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    Uri uri = request.getUrl();
                    if (!"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme())) return true;
                    if (uri.getHost() != null && PreviewSocket.loopback(uri.getHost())) return false;
                    if (request.hasGesture() && request.isForMainFrame()) Shell.browse(on, uri);
                    return true;
                }

                @Override public void doUpdateVisitedHistory(WebView view, String url, boolean refresh) {
                    if (page == view) Shell.send(Shell.WEB_SAYS, "where " + (view.canGoBack() ? "1 " : "0 ") + url);
                }

                @Override public void onPageFinished(WebView view, String url) {
                    if (page == view) Shell.send(Shell.WEB_SAYS, "ready");
                }

                @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError why) {
                    if (page == view && request.isForMainFrame() && preview != null) {
                        String words = why.getErrorCode() == ERROR_FAILED_SSL_HANDSHAKE ? "check the certificate on the computer and reload" : preview.problem();
                        Shell.send(Shell.WEB_SAYS, "why " + words);
                    }
                }

                @Override public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                    if (page == view) {
                        shut(on);
                        Shell.send(Shell.WEB_SAYS, "why the page stopped. reload to try again");
                    }
                    return true;
                }
            });
            on.glass.addView(web, 1, 1);
            web.postDelayed(() -> {
                if (web == page && web.getUrl() == null) Shell.send(Shell.WEB_SAYS, "why update android system webview and try again");
            }, 20000);
        } catch (java.io.IOException | RuntimeException unavailable) {
            shut(on);
            Shell.send(Shell.WEB_SAYS, "why update android system webview and try again");
        }
    }

    private static void start(WebView web) {
        String to = target;
        if (web != page || preview == null || to == null || !routed || !sized) return;
        target = null;
        web.loadUrl(to);
    }

    static void navigate(long command) {
        if (page == null || preview == null) return;
        if (command == 1 && page.canGoBack()) page.goBack();
        if (command == 2) page.reload();
    }

    private static void join(WebView view) {
        WebMessagePort[] ends = view.createWebMessageChannel();
        ends[0].setWebMessageCallback(new WebMessagePort.WebMessageCallback() {
            @Override public void onMessage(WebMessagePort port, WebMessage said) {
                if (view == page && said.getData() != null) Shell.send(Shell.WEB_SAYS, "says " + said.getData());
            }
        });
        view.postWebMessage(new WebMessage("blud", new WebMessagePort[] { ends[1] }), Uri.parse(home));
    }

    static void post(String script) { if (page != null && preview == null) page.evaluateJavascript(script, null); }

    private static WebResourceResponse refused() {
        return new WebResourceResponse("text/plain", "utf-8", 403, "Refused", Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }

    private static boolean allowed(Uri to) {
        String scheme = String.valueOf(to.getScheme());
        if (scheme.equals("data") || scheme.equals("blob") || scheme.equals("about")) return true;
        if (!scheme.equals("https") && !scheme.equals("http")) return false;
        return own.equals(to.getAuthority()) || outside(to);
    }

    static boolean outside(Uri to) {
        String scheme = String.valueOf(to.getScheme());
        if (!scheme.equals("https") && !scheme.equals("http") || to.getHost() == null) return false;
        try {
            for (InetAddress at : InetAddress.getAllByName(to.getHost())) {
                byte[] raw = at.getAddress();
                boolean shared = raw.length == 4 && (raw[0] & 255) == 100 && (raw[1] & 192) == 64;
                boolean local = raw.length == 16 && (raw[0] & 254) == 252;
                if (at.isAnyLocalAddress() || at.isLoopbackAddress() || at.isLinkLocalAddress() || at.isSiteLocalAddress() || at.isMulticastAddress() || shared || local) return false;
            }
            return true;
        } catch (UnknownHostException none) { return false; }
    }

    static void rest(boolean away) {
        if (away) Film.rest();
        if (page == null) return;
        if (away) page.onPause();
        else page.onResume();
    }

    static void place(String asked) {
        String[] n = asked.split(" ");
        if (Film.place(Integer.parseInt(n[0]), Integer.parseInt(n[1]), Integer.parseInt(n[2]), Integer.parseInt(n[3])) || page == null) return;
        FrameLayout.LayoutParams at = (FrameLayout.LayoutParams)page.getLayoutParams();
        at.leftMargin = Integer.parseInt(n[0]);
        at.topMargin = Integer.parseInt(n[1]);
        at.width = Integer.parseInt(n[2]);
        at.height = Integer.parseInt(n[3]);
        page.setLayoutParams(at);
        page.setVisibility(View.VISIBLE);
        if (preview == null || sized || at.width < 2) return;
        WebView web = page;
        web.post(() -> {
            sized = true;
            start(web);
        });
    }

    static void shut(MainActivity on) {
        Film.shut();
        if (preview != null) { preview.close(); preview = null; }
        WebView old = page;
        page = null;
        if (old == null) return;
        if (drawn && old.getWidth() > 1 && !plate) snap(old);
        if (old.getParent() != null) ((android.view.ViewGroup)old.getParent()).removeView(old);
        old.stopLoading();
        old.loadUrl("about:blank");
        old.clearCache(true);
        old.destroy();
    }

    static void copy(MainActivity on) {
        WebView from = page;
        if (from == null || !drawn || from.getWidth() < 2) return;
        Bitmap seen = Bitmap.createBitmap(from.getWidth(), from.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas to = new Canvas(seen);
        to.translate(-from.getScrollX(), -from.getScrollY());
        from.draw(to);
        Media.hands.execute(() -> {
            boolean fine = true;
            try { Figures.copy(on, seen); } catch (java.io.IOException full) { fine = false; }
            seen.recycle();
            Shell.send(Shell.WEB_SAYS, fine ? "copied" : "not copied");
        });
    }

    private static void look(MainActivity on, WebView view, int tries) {
        if (view != page || !glimpse) return;
        view.postVisualStateCallback(tries, new WebView.VisualStateCallback() {
            @Override public void onComplete(long id) { view.postDelayed(() -> {
                if (view != page || !glimpse) return;
                if (tries < 4 && blank(view)) look(on, view, tries + 1);
                else shut(on);
            }, tries == 0 ? 60 : 500); }
        });
    }

    private static boolean blank(WebView view) {
        Bitmap small = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        Canvas on = new Canvas(small);
        on.scale(48f / view.getWidth(), 48f / view.getHeight());
        view.draw(on);
        int first = small.getPixel(1, 1);
        boolean same = true;
        for (int n = 0; n < 48 * 48 && same; n++) same = small.getPixel(n % 48, n / 48) == first;
        small.recycle();
        return same;
    }

    private static void snap(WebView old) {
        float k = Math.min(1f, 1440f / old.getWidth());
        int w = Math.round(old.getWidth() * k), h = Math.min(Math.round(old.getHeight() * k), 2600);
        Bitmap seen = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas on = new Canvas(seen);
        on.scale(k, k);
        on.translate(-old.getScrollX(), -old.getScrollY());
        old.draw(on);
        Media.tell(seen, "web:" + key, false, w, h);
        seen.recycle();
        if (glimpse) Shell.send(Shell.WEB_SAYS, "seen");
    }
}
