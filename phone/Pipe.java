package io.github.onenoted.blud;

import android.net.Network;
import android.os.SystemClock;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

final class Pipe {
    private static final int PATIENCE = 15_000, STAGGER = 250;
    private static final byte[] END = new byte[0];
    private static final ExecutorService broom = Executors.newCachedThreadPool(job -> {
        Thread made = new Thread(job, "sockets");
        made.setDaemon(true);
        return made;
    });
    static final AtomicLong in = new AtomicLong(), out = new AtomicLong(), dials = new AtomicLong();

    private final Core core;
    private final long n;
    private final LinkedBlockingQueue<byte[]> waiting = new LinkedBlockingQueue<>();
    private volatile Socket plain, line;
    private volatile boolean over;

    Pipe(Core core, long n) {
        this.core = core;
        this.n = n;
    }

    void open(Network on, String host, int port, boolean tls) {
        dials.incrementAndGet();
        new Thread(() -> run(on, host, port, tls), "pipe " + n).start();
    }

    void write(byte[] bytes) { waiting.add(bytes); }

    void close() {
        over = true;
        waiting.add(END);
        broom.execute(() -> {
            shut(line);
            shut(plain);
        });
    }

    private void run(Network on, String host, int port, boolean tls) {
        long asked = SystemClock.elapsedRealtime();
        int kind = 0;
        try {
            plain = reach(on, host, port);
            if (over) throw new IOException("no longer wanted");
            long reached = SystemClock.elapsedRealtime();
            line = tls ? secure(plain, host, port) : plain;
            Report.note(2, n, reached - asked, SystemClock.elapsedRealtime() - reached, 0, tls ? ((SSLSocket)line).getSession().getProtocol() : "plain");
            Thread pen = new Thread(this::send, "pipe out " + n);
            pen.start();
            core.post(Core.OPENED, n, null);
            InputStream from = line.getInputStream();
            byte[] some = new byte[65_536];
            for (int got; !over && (got = from.read(some)) >= 0; ) {
                in.addAndGet(got);
                core.post(Core.HEARD, n, Arrays.copyOf(some, got));
                core.breathe();
            }
        } catch (IOException | RuntimeException bad) {
            kind = Wire.kind(bad);
            if (!over) Report.note(3, n, SystemClock.elapsedRealtime() - asked, kind, 0, bad.getClass().getName());
        }
        boolean told = over;
        over = true;
        waiting.add(END);
        shut(line);
        shut(plain);
        core.gone(n);
        if (!told) core.post(Core.CLOSED, n, new byte[] { (byte)kind });
    }

    private void send() {
        try {
            OutputStream to = line.getOutputStream();
            while (true) {
                byte[] some = waiting.take();
                if (some == END) return;
                for (int at = 0; at < some.length; at += 16_384) {
                    int size = Math.min(16_384, some.length - at);
                    to.write(some, at, size);
                    out.addAndGet(size);
                    if (some.length > 16_384) core.post(Core.SENT, n, null);
                }
                to.flush();
                core.post(Core.SENT, n, null);
            }
        } catch (IOException | InterruptedException bad) { shut(plain); }
    }

    private static final class Race {
        private Socket won;
        private IOException last = new IOException("no address");
        private int left;

        synchronized void end(Socket one, IOException why) {
            left--;
            if (one != null && won == null) won = one;
            else if (one != null) shut(one);
            if (why != null) last = why;
            notifyAll();
        }
    }

    static Socket picture(String host, int port, boolean tls, byte[] addresses) throws IOException {
        if (!tls && !android.security.NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(host)) throw new IOException("Cleartext disabled");
        java.nio.ByteBuffer pins = java.nio.ByteBuffer.wrap(addresses);
        java.util.ArrayList<InetAddress> all = new java.util.ArrayList<>();
        while (pins.hasRemaining()) {
            byte[] raw = new byte[pins.get()];
            pins.get(raw);
            all.add(InetAddress.getByAddress(raw));
        }
        Socket socket = reach(null, all.toArray(new InetAddress[0]), port);
        try {
            if (tls) socket = secure(socket, host, port);
            socket.setSoTimeout(PATIENCE);
            return socket;
        } catch (IOException | RuntimeException failure) {
            shut(socket);
            throw failure;
        }
    }

    static Socket reach(Network on, String host, int port) throws IOException {
        String name = host.startsWith("[") && host.endsWith("]") ? host.substring(1, host.length() - 1) : host;
        return reach(on, on == null ? InetAddress.getAllByName(name) : on.getAllByName(name), port);
    }

    static Socket reach(Network on, InetAddress[] all, int port) throws IOException {
        Race race = new Race();
        race.left = all.length;
        long until = System.nanoTime() + PATIENCE * 1_000_000L;
        for (int i = 0; i < all.length; i++) {
            InetAddress at = all[i];
            broom.execute(() -> {
                Socket one = new Socket();
                try {
                    if (on != null) on.bindSocket(one);
                    one.setTcpNoDelay(true);
                    one.connect(new InetSocketAddress(at, port), PATIENCE);
                    race.end(one, null);
                } catch (IOException | RuntimeException bad) {
                    shut(one);
                    race.end(null, bad instanceof IOException ? (IOException)bad : new IOException(bad));
                }
            });
            if (i + 1 < all.length) synchronized (race) {
                int before = race.left;
                long next = System.nanoTime() + STAGGER * 1_000_000L;
                while (race.won == null && race.left == before && System.nanoTime() < next) nap(race, next);
                if (race.won != null) {
                    race.left -= all.length - 1 - i;
                    return race.won;
                }
            }
        }
        synchronized (race) {
            while (race.won == null && race.left > 0 && System.nanoTime() < until) nap(race, until);
            if (race.won != null) return race.won;
            race.won = new Socket();
            throw race.last;
        }
    }

    private static void nap(Race race, long until) throws IOException {
        try { TimeUnit.NANOSECONDS.timedWait(race, Math.max(until - System.nanoTime(), 1_000_000)); } catch (InterruptedException stop) { throw new IOException(stop); }
    }

    static Socket secure(Socket plain, String host, int port) throws IOException {
        SSLSocket line = (SSLSocket)((SSLSocketFactory)SSLSocketFactory.getDefault()).createSocket(plain, host, port, true);
        SSLParameters want = line.getSSLParameters();
        want.setEndpointIdentificationAlgorithm("HTTPS");
        if (android.os.Build.VERSION.SDK_INT >= 29) want.setApplicationProtocols(new String[] { "http/1.1" });
        line.setSSLParameters(want);
        line.setSoTimeout(PATIENCE);
        line.startHandshake();
        line.setSoTimeout(0);
        return line;
    }

    static void shut(Socket one) {
        if (one == null) return;
        try { one.close(); } catch (IOException | RuntimeException ignored) { }
    }
}
