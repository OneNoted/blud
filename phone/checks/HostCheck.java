package io.github.onenoted.blud;

import android.app.Instrumentation;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.FileObserver;
import android.view.MotionEvent;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class HostCheck extends Instrumentation {
    @Override public void onCreate(Bundle args) { start(); }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context context = getTargetContext();
            if (!context.getPackageName().endsWith(".next")) throw new AssertionError("test package only");
            System.loadLibrary("pocket");
            java.io.File lab = java.nio.file.Files.createTempDirectory(context.getCacheDir().toPath(), "vault").toFile();
            try { VaultCheck.main(new String[] { lab.getAbsolutePath() }); }
            finally {
                java.io.File[] files = lab.listFiles();
                if (files != null) for (java.io.File file : files) {
                    if (file.isDirectory()) for (java.io.File child : file.listFiles()) child.delete();
                    file.delete();
                }
                lab.delete();
            }
            Core.ready(context);
            android.net.Uri first = android.net.Uri.parse("content://lake/one"), second = android.net.Uri.parse("content://lake/two");
            android.content.ClipData items = android.content.ClipData.newRawUri("Lake", first);
            items.addItem(new android.content.ClipData.Item(second));
            android.content.Intent pick = new android.content.Intent();
            pick.setClipData(items);
            if (!Blud.selection(pick).equals(java.util.List.of(first, second))) throw new AssertionError("file selection split");
            storage();
            runOnMainSync(() -> dialogs(context));
            pages(context);
            finish(-1, result);
        } catch (Throwable problem) {
            result.putString("failure", problem.toString());
            finish(0, result);
        }
    }

    private void storage() throws Exception {
        byte[] mine = Vault.halves(true);
        if (mine.length != 64) throw new AssertionError("test sign-in");
        byte[] request = java.util.Arrays.copyOf(mine, 65);
        if (Vault.sign(request).length == 0) throw new AssertionError("no signature");
        request[0] ^= 1;
        try {
            Vault.sign(request);
            throw new AssertionError("signed for a different key");
        } catch (java.security.GeneralSecurityException gone) {
            if (!Vault.gone(gone)) throw gone;
        }
        String room = "c-" + UUID.randomUUID();
        if (!Vault.inside(room).mkdir()) throw new AssertionError("test storage");
        Vault.put(room + "/computer", new byte[]{1, 2, 3});
        CountDownLatch read = new CountDownLatch(1), kept = new CountDownLatch(1);
        FileObserver events = new FileObserver(Vault.inside(room).getPath(), FileObserver.CLOSE_NOWRITE | FileObserver.MOVED_TO) {
            @Override public void onEvent(int kind, String file) {
                if (kind == CLOSE_NOWRITE && "computer".equals(file)) read.countDown();
                if (kind == MOVED_TO && "replies".equals(file)) kept.countDown();
            }
        };
        events.startWatching();
        try {
            pickedFile(room);
            Core.near(room);
            Core core = Core.named(room);
            runOnMainSync(() -> {
                Core.pending = core;
                core.joining = 1;
                Shell.ui(137, (long)core.id << 48, "1\nBlue hill");
            });
            waitForIdleSync();
            if (Core.pending != core || !"Blue hill".equals(core.paired)) throw new AssertionError("lost pairing between activities");
            if (!read.await(6, TimeUnit.SECONDS)) throw new AssertionError("no first read");
            Core.named(room).post(Core.PRESS, 0, Shell.bytes("{\"key\":\"finished lake before\",\"session\":\"lake\",\"act\":\"reply\",\"text\":\"Check the map\"}"));
            Vault.protect(room + "/computer");
            if (!Vault.aside(room + "/computer")) throw new AssertionError("no repaired copy");
            core.retryStorage();
            if (!kept.await(8, TimeUnit.SECONDS) || !Shell.text(Vault.cached(room + "/replies")).contains("Check the map"))
                throw new AssertionError("the worker never recovered the pending reply");
            retryReply(core);
            runOnMainSync(() -> {
                if (Core.beginPairing() || Core.pending != core) throw new AssertionError("replaced a completed pairing");
                core.paired = null;
                if (!Core.beginPairing() || Core.named(room) != null) throw new AssertionError("unanswered pairing blocks a replacement");
            });
        } finally {
            events.stopWatching();
            Core.drop(room);
        }
    }

    private void pickedFile(String room) throws Exception {
        String key = "file-map@" + room;
        String path = room + "/" + key;
        if (!Vault.putFile(path, "Bay.png", new java.io.ByteArrayInputStream(new byte[]{3}))) throw new AssertionError("attachment");
        String old = "{}\n{\"goes\":[{\"title\":\"file\",\"left\":{\"start\":{},\"text\":\"\",\"files\":[{\"path\":\"" + key + "/file\",\"name\":\"file\"}]}}]}";
        String saved = Blud.namedFiles(old);
        org.json.JSONObject launch = new org.json.JSONObject(saved.substring(3)).getJSONArray("goes").getJSONObject(0);
        org.json.JSONObject file = launch.getJSONObject("left").getJSONArray("files").getJSONObject(0);
        if (!"Bay.png".equals(launch.getString("title")) || !"Bay.png".equals(file.getString("name"))
                || !(key + "/Bay.png").equals(file.getString("path"))) throw new AssertionError("lost filename before the desk was saved");
    }

    private void retryReply(Core core) throws Exception {
        java.io.File journal = Vault.inside(core.name + "/replies");
        java.io.File old = Vault.inside(core.name + "/previous");
        if (!journal.renameTo(old) || !journal.mkdir()) throw new AssertionError("journal setup");
        CountDownLatch attempted = new CountDownLatch(1), saved = new CountDownLatch(1);
        FileObserver events = new FileObserver(journal.getParent(), FileObserver.CLOSE_WRITE | FileObserver.MOVED_TO) {
            @Override public void onEvent(int kind, String file) {
                if (kind == CLOSE_WRITE && file != null && !file.equals("replies")) attempted.countDown();
                if (kind == MOVED_TO && "replies".equals(file)) saved.countDown();
            }
        };
        events.startWatching();
        try {
            core.post(Core.PRESS, 0, Shell.bytes("{\"key\":\"finished lake later\",\"session\":\"lake\",\"act\":\"reply\",\"text\":\"The north shore\"}"));
            if (!attempted.await(5, TimeUnit.SECONDS)) throw new AssertionError("no journal attempt");
            synchronized (Vault.class) {
                if (!journal.delete()) throw new AssertionError("journal restore");
                java.nio.file.Files.copy(old.toPath(), journal.toPath());
            }
            if (!saved.await(9, TimeUnit.SECONDS)) throw new AssertionError("no retry after the failed journal write");
            String words = Shell.text(Vault.cached(core.name + "/replies"));
            if (!words.contains("The north shore") || !words.contains("Check the map")) throw new AssertionError("incomplete journal");
        } finally { events.stopWatching(); }
    }

    private void dialogs(Context context) {
        Configuration base = new Configuration(context.getResources().getConfiguration());
        Configuration next = new Configuration(base);
        next.screenWidthDp++;
        if (Blud.sizeChanged(base, next)) throw new AssertionError("ordinary resize restarted the view");
        next.fontScale += 0.1f;
        if (!Blud.sizeChanged(base, next)) throw new AssertionError("font size ignored");
        next.fontScale = base.fontScale;
        next.densityDpi++;
        if (!Blud.sizeChanged(base, next)) throw new AssertionError("display size ignored");
        Blud phone = new Blud();
        phone.view = new org.bloodlang.ui.BloodView(context);
        phone.glass = new android.widget.FrameLayout(context);
        if (android.os.Build.VERSION.SDK_INT >= 30) scanner(phone);
        int[] replies = {0};
        phone.choices.confirm("Drafts", "", "Set aside", null, () -> {
            replies[0]++;
            phone.choices.confirm("Outbox", "", "Set aside", () -> replies[0]++, null);
        });
        phone.choices.answer("1\nno");
        phone.choices.answer("3\nyes\n[]");
        if (replies[0] != 2) throw new AssertionError("lost second repair question");
    }

    private void scanner(Blud phone) {
        Scan scan = new Scan(phone, "Scan the pairing code\nType instead\nBack\nLight on\nLight off\nWrong code\n0\n1\n2\nInter");
        float scale = scan.getResources().getDisplayMetrics().density;
        for (int[] size : new int[][] {{411,914,0,31,0,48}, {914,411,32,24,48,0}, {853,946,0,32,0,47}, {946,853,48,26,18,24}}) {
            int w = Math.round(size[0] * scale), h = Math.round(size[1] * scale);
            var bars = android.graphics.Insets.of(Math.round(size[2] * scale), Math.round(size[3] * scale),
                Math.round(size[4] * scale), Math.round(size[5] * scale));
            scan.dispatchApplyWindowInsets(new android.view.WindowInsets.Builder().setInsets(android.view.WindowInsets.Type.systemBars(), bars).build());
            scan.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY));
            scan.layout(0, 0, w, h);
            var title = scan.getChildAt(0);
            var camera = scan.getChildAt(1);
            var buttons = (android.widget.LinearLayout)scan.getChildAt(2);
            if (title.getTop() < bars.top || title.getBottom() > camera.getTop() || camera.getHeight() < 150 * scale ||
                    buttons.getTop() < camera.getBottom() || buttons.getBottom() > h - bars.bottom ||
                    buttons.getLeft() < bars.left || buttons.getRight() > w - bars.right) throw new AssertionError("scanner overlaps bars at " + w + "x" + h);
            for (int i = 0; i < 3; i++) {
                var button = (android.widget.TextView)buttons.getChildAt(i);
                if (button.getHeight() < Math.round(48 * scale) || button.getRight() > buttons.getWidth() || button.getLayout().getEllipsisCount(0) != 0)
                    throw new AssertionError("scanner button clipped at " + w + "x" + h);
            }
        }
    }

    private void pages(Context context) throws Exception {
        Rect bounds = new Rect(50, 25, 300, 225), clip = new Rect(20, 10, 250, 150);
        MotionEvent down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 472, 236, 0);
        down.offsetLocation(-400, -200);
        if (!ToolPages.inside(bounds, clip, 50, 25, down)) throw new AssertionError("tool swipe in offset window");
        down.offsetLocation(-21, -10);
        if (ToolPages.inside(bounds, clip, 50, 25, down)) throw new AssertionError("tool swipe outside the visible panel");
        if (ToolPages.keeps(-1, 30, 0) || ToolPages.keeps(0, 0, 30)) throw new AssertionError("a page that cannot scroll kept a swipe");
        if (!ToolPages.keeps(16, 0, 30) || !ToolPages.keeps(2, -30, 4) || !ToolPages.keeps(8, 0, -30)) throw new AssertionError("a page lost the swipe it scrolls with");
        if (ToolPages.keeps(2, 30, 4) || ToolPages.keeps(3, 2, 30)) throw new AssertionError("a page kept a swipe in a direction where it ends");
        down.recycle();
        CompletableFuture<Bitmap> card = new CompletableFuture<>();
        CompletableFuture<String> first = new CompletableFuture<>();
        WebView[] views = new WebView[1];
        runOnMainSync(() -> {
            Media media = new Blud().media;
            media.close();
            views[0] = media.paper(context, "<script>document.title='ready '+[typeof RTCPeerConnection,typeof webkitRTCPeerConnection,typeof WebTransport].join(' ')</script>", card);
            views[0].setWebChromeClient(new WebChromeClient() {
                @Override public void onReceivedTitle(WebView web, String title) { if (title.startsWith("ready ")) first.complete(title); }
            });
        });
        String title = first.get(10, TimeUnit.SECONDS);
        if (!title.equals("ready undefined undefined undefined")) throw new AssertionError("page network constructors");
        runOnMainSync(() -> {
            WebView web = views[0];
            if (!web.getWebViewClient().onRenderProcessGone(web, null)) card.completeExceptionally(new AssertionError("lost renderer"));
            web.destroy();
        });
        if (card.get(2, TimeUnit.SECONDS) != null) throw new AssertionError("lost card");
    }
}
