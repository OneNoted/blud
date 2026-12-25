package io.github.onenoted.blud;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.Collections;

final class Plates {
    static final String HOME = "plates.blud.invalid";
    static final String SAID = "<script>const said=[];const blud=(m)=>{said.push(m)};</script>";
    private static final int BEAT = 40, PATIENCE = 12_000, REST = 15_000, TALLEST = 4000;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ArrayDeque<Job> waits = new ArrayDeque<>();
    private static WebView page;
    private static Job now;
    private static String script, font;

    private static final class Job {
        String key, html, mark;
        int wide, scale, ground;
        long since;
    }

    static String whole(MainActivity on, String html, String start) {
        if (script == null) {
            script = "<script>" + new String(read(on, "plates/plates.js"), StandardCharsets.UTF_8).replace("</script", "<\\/script") + "</script>";
            font = "url(data:font/ttf;base64," + Base64.encodeToString(read(on, "fonts/OpenMonoKinky-Regular.ttf"), Base64.NO_WRAP) + ")";
        }
        String at = "http://" + HOME + "/";
        return html.replace("<script src=\"" + at + "plates.js\"></script>", script).replace("url(" + at + "font.ttf)", font).replaceFirst("(<!doctype html>)", "$1" + java.util.regex.Matcher.quoteReplacement(start));
    }

    private static byte[] read(MainActivity on, String name) {
        try (InputStream in = on.getAssets().open(name)) {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] some = new byte[65_536];
            for (int n; (n = in.read(some)) >= 0; ) all.write(some, 0, n);
            return all.toByteArray();
        } catch (IOException gone) {
            Report.add("no " + name);
            return new byte[0];
        }
    }

    static WebResourceResponse asked(WebResourceRequest to) {
        if (to.isForMainFrame() && "data".equals(to.getUrl().getScheme())) return null;
        return new WebResourceResponse("text/plain", "utf-8", 403, "Refused", Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }

    static void draw(MainActivity on, int wide, int scale, String asked) {
        String[] parts = asked.split("\n", 3);
        if (parts.length < 3 || wide < 1) return;
        Job j = new Job();
        j.key = parts[0];
        j.ground = (int)Long.parseLong(parts[1], 16);
        j.html = parts[2];
        j.wide = wide;
        j.scale = scale;
        j.mark = "plate-" + Figures.mark(wide + " " + scale + " " + j.html);
        waits.removeIf(o -> o.key.equals(j.key));
        waits.add(j);
        next(on);
    }

    private static void next(MainActivity on) {
        if (now != null) return;
        main.removeCallbacks(rest);
        Job j = waits.poll();
        if (j == null) {
            main.postDelayed(rest, REST);
            return;
        }
        now = j;
        Media.hands.execute(() -> {
            File kept = new File(Attic.room(on), j.mark + ".png"), says = new File(Attic.room(on), j.mark + ".json");
            Bitmap seen = kept.length() > 0 && says.length() > 0 ? BitmapFactory.decodeFile(kept.getPath()) : null;
            if (seen != null) try {
                tell(j, new String(Files.readAllBytes(says.toPath()), StandardCharsets.UTF_8), seen);
                kept.setLastModified(System.currentTimeMillis());
                main.post(() -> done(on, j));
                return;
            } catch (IOException gone) { Report.add("a kept drawing is gone"); }
            main.post(() -> { try { open(on, j); } catch (RuntimeException none) { fail(on, j, "this phone has nothing to draw it with"); } });
        });
    }

    private static final Runnable rest = () -> shut();

    private static void shut() {
        WebView old = page;
        page = null;
        if (old == null) return;
        if (old.getParent() != null) ((android.view.ViewGroup)old.getParent()).removeView(old);
        old.destroy();
    }

    private static void done(MainActivity on, Job j) {
        if (now != j) return;
        now = null;
        next(on);
    }

    private static void fail(MainActivity on, Job j, String why) {
        Shell.send(Shell.FIGURE_SAYS, j.key + "\n{\"blud\":\"broken\",\"why\":" + JSONObject.quote(why) + "}");
        done(on, j);
    }

    private static void tell(Job j, String says, Bitmap seen) {
        Shell.send(Shell.FIGURE_SAYS, j.key + "\n" + says);
        Media.tell(seen, "web:" + j.key, false, seen.getWidth(), seen.getHeight());
        seen.recycle();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private static void open(MainActivity on, Job j) {
        shut();
        WebView v = new WebView(on);
        page = v;
        WebSettings with = v.getSettings();
        with.setJavaScriptEnabled(true);
        with.setAllowFileAccess(false);
        with.setAllowContentAccess(false);
        with.setGeolocationEnabled(false);
        with.setBlockNetworkLoads(true);
        with.setCacheMode(WebSettings.LOAD_NO_CACHE);
        with.setTextZoom(100);
        v.setInitialScale(j.scale);
        v.setBackgroundColor(j.ground);
        v.setFocusable(false);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        v.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest to) { return true; }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest to) { return asked(to); }
            @Override public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                shut();
                if (now == j) fail(on, j, "the drawing stopped");
                return true;
            }
        });
        with.setOffscreenPreRaster(true);
        on.under(v, j.wide, Math.max(1, j.wide));
        j.since = System.currentTimeMillis();
        v.loadDataWithBaseURL("http://" + HOME + "/", whole(on, j.html, SAID), "text/html", "utf-8", null);
        main.postDelayed(() -> ask(on, j, v), BEAT);
    }

    private static void ask(MainActivity on, Job j, WebView v) {
        if (now != j || page != v) return;
        if (System.currentTimeMillis() > j.since + PATIENCE) {
            fail(on, j, "it took too long to draw");
            return;
        }
        v.evaluateJavascript("typeof said==='undefined'?'[]':JSON.stringify(said.splice(0))", got -> {
            if (now != j || page != v) return;
            try {
                JSONArray all = new JSONArray(String.valueOf(new JSONTokener(got).nextValue()));
                for (int n = 0; n < all.length(); n++) {
                    JSONObject one = new JSONObject(all.getString(n));
                    if (one.optString("blud").equals("broken")) {
                        fail(on, j, one.optString("why", "this could not be drawn"));
                        return;
                    }
                    if (one.optString("blud").equals("loaded")) {
                        settle(on, j, v, one);
                        return;
                    }
                }
            } catch (JSONException | ClassCastException ignored) { }
            main.postDelayed(() -> ask(on, j, v), BEAT);
        });
    }

    private static void settle(MainActivity on, Job j, WebView v, JSONObject says) {
        float k = j.scale / 100f;
        int w = Math.min(j.wide, Math.max(1, (int)Math.ceil(says.optDouble("w", 1) * k))), h = Math.min(TALLEST, Math.max(1, (int)Math.ceil(says.optDouble("h", 1) * k)));
        android.view.ViewGroup.LayoutParams at = v.getLayoutParams();
        at.height = h;
        v.setLayoutParams(at);
        v.post(() -> v.postVisualStateCallback(1, new WebView.VisualStateCallback() {
            @Override public void onComplete(long id) { v.postDelayed(() -> {
                if (now != j || page != v) return;
                Bitmap seen = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(seen);
                c.drawColor(j.ground);
                v.draw(c);
                Media.hands.execute(() -> {
                    try (FileOutputStream out = new FileOutputStream(new File(Attic.room(on), j.mark + ".png"))) {
                        seen.compress(Bitmap.CompressFormat.PNG, 100, out);
                        Files.write(new File(Attic.room(on), j.mark + ".json").toPath(), says.toString().getBytes(StandardCharsets.UTF_8));
                    } catch (IOException full) { Report.add("a drawing was not kept"); }
                    tell(j, says.toString(), seen);
                    main.post(() -> done(on, j));
                });
            }, 34); }
        }));
    }
}
