package io.github.onenoted.blud;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

final class DeskWritesCheck {
    public static void main(String[] args) throws Exception {
        var files = Executors.newSingleThreadScheduledExecutor();
        try {
            var failed = new CountDownLatch(1);
            var done = new CountDownLatch(1);
            var saved = new AtomicReference<byte[]>();
            var calls = new AtomicInteger();
            var desk = new DeskWrites(files, (name, data) -> {
                if (calls.incrementAndGet() == 1) return false;
                saved.set(data);
                return true;
            }, failed::countDown);
            String key = "a/desk";
            byte[] last = {3};
            desk.write(key, new byte[]{1});
            if (!failed.await(5, TimeUnit.SECONDS)) throw new AssertionError("no error");
            desk.after(key, () -> { if (saved.get() == last) done.countDown(); });
            desk.write(key, new byte[]{2});
            desk.write(key, last);
            if (desk.pending(key) != last) throw new AssertionError("reopened stale draft");
            if (!done.await(5, TimeUnit.SECONDS)) throw new AssertionError("dropped before storage");
            desk.write(key, last.clone());
            files.submit(() -> {}).get(5, TimeUnit.SECONDS);
            if (calls.get() != 2 || desk.pending(key) != null) throw new AssertionError("duplicate or unacknowledged write");
        } finally { files.shutdownNow(); }
    }
}
