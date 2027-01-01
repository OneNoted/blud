package io.github.onenoted.blud;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

final class Core {
    static final int OPENED = 1, CLOSED = 2, SENT = 3, HEARD = 4;

    record News(int kind, byte[] data) { }

    private final LinkedBlockingQueue<Thread> finished = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<News> news = new LinkedBlockingQueue<>();

    void post(int kind, long n, byte[] data) { news.add(new News(kind, data)); }

    void breathe() { }

    void gone(long n) { finished.add(Thread.currentThread()); }

    boolean quiet() throws InterruptedException {
        Thread pipe = finished.poll(5, TimeUnit.SECONDS);
        if (pipe == null) return false;
        pipe.join();
        return finished.isEmpty() && news.stream().allMatch(one -> one.kind() == SENT);
    }

    static boolean road() { return true; }

    News wait(int kind, int ms) throws InterruptedException {
        long until = System.nanoTime() + ms * 1_000_000L;
        for (News one; (one = news.poll(Math.max(until - System.nanoTime(), 1), TimeUnit.NANOSECONDS)) != null; ) if (kind == 0 || one.kind() == kind) return one;
        return null;
    }
}
