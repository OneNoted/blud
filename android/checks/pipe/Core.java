package io.github.onenoted.blud;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

final class Core {
    static final int OPENED = 1, CLOSED = 2, SENT = 3, HEARD = 4;

    record News(int kind, byte[] data) { }

    final AtomicInteger gone = new AtomicInteger();
    private final LinkedBlockingQueue<News> news = new LinkedBlockingQueue<>();

    void post(int kind, long n, byte[] data) { news.add(new News(kind, data)); }

    void breathe() { }

    void gone(long n) { gone.incrementAndGet(); }

    static boolean road() { return true; }

    News wait(int kind, int ms) throws InterruptedException {
        long until = System.nanoTime() + ms * 1_000_000L;
        for (News one; (one = news.poll(Math.max(until - System.nanoTime(), 1), TimeUnit.NANOSECONDS)) != null; ) if (kind == 0 || one.kind() == kind) return one;
        return null;
    }
}
