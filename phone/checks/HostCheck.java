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
                Shell.ui(69, (long)core.id << 48, "Live\nBlue hill");
            });
            waitForIdleSync();
            if (Core.pending != core || !"Blue hill".equals(core.paired)) throw new AssertionError("lost pairing between activities");
            if (!read.await(6, TimeUnit.SECONDS)) throw new AssertionError("no first read");
            Core.named(room).post(Core.PRESS, 0, Shell.bytes("{\"key\":\"finished lake before\",\"session\":\"lake\",\"act\":\"reply\",\"text\":\"Check the map\"}"));
            Vault.put(room + "/computer", new byte[0]);
            if (!kept.await(8, TimeUnit.SECONDS) || !Shell.text(Vault.get(room + "/replies")).contains("Check the map"))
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
        Vault.putFile(path, "Bay.png", new byte[]{3});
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
                if (kind == CLOSE_WRITE && "replies.part".equals(file)) attempted.countDown();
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
            String words = Shell.text(Vault.get(core.name + "/replies"));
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
        int[] replies = {0};
        phone.choices.confirm("Drafts", "", "Set aside", null, () -> {
            replies[0]++;
            phone.choices.confirm("Outbox", "", "Set aside", () -> replies[0]++, null);
        });
        phone.choices.answer("1\nno");
        phone.choices.answer("3\nyes\n[]");
        if (replies[0] != 2) throw new AssertionError("lost second repair question");
    }

    private void pages(Context context) throws Exception {
        Rect bounds = new Rect(50, 25, 300, 225), clip = new Rect(20, 10, 250, 150);
        MotionEvent down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 472, 236, 0);
        down.offsetLocation(-400, -200);
        if (!ToolPages.inside(bounds, clip, 50, 25, down)) throw new AssertionError("tool swipe in offset window");
        down.offsetLocation(-21, -10);
        if (ToolPages.inside(bounds, clip, 50, 25, down)) throw new AssertionError("tool swipe outside the visible panel");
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
