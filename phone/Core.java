package io.github.onenoted.blud;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

final class Core {
    static { System.loadLibrary("pocket"); }

    static final int OPENED = 1, CLOSED = 2, SENT = 3, HEARD = 4, KEPT = 5, UNKEPT = 6, SIGNED = 7, NETWORK = 8, PRESENCE = 9, STIR = 10, TICK = 11, PRESS = 12, STOP = 14, RINGS = 15, CLOCK = 16, RECEIPT = 17, VISIBLE = 18, UNSIGNED = 28;
    static final int FRONT = 0, BEHIND = 1, AWAY = 2;
    private static final long FULL = 8_388_608, LINGER = 8_000;
    private static final Map<Integer, Core> all = new ConcurrentHashMap<>();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ExecutorService keys = Executors.newSingleThreadExecutor();
    static final ScheduledExecutorService files = Executors.newSingleThreadScheduledExecutor();
    static final DeskWrites desks = new DeskWrites(files, Core::put,
            () -> Shell.send(Shell.STORAGE, "Cannot save changes on this phone. Retrying."));
    static Context on;
    static Core pending;
    String paired;
    volatile long joining;
    static volatile boolean seen;
    private static volatile boolean rings;
    static volatile String visible = "";
    private static int last;
    private static boolean watched;
    private static long shift;
    private static long road;
    private static int roadKind;
    private static final Map<Long, Network> roads = new ConcurrentHashMap<>();
    static final AtomicLong wakes = new AtomicLong();

    private record News(int kind, long n, byte[] data) { }

    private record Job(long ticket, String name, byte[] bytes, boolean adds) { }

    final int id;
    final String name;
    private long near;
    private int presence = -1;
    private volatile boolean over;
    private long born = SystemClock.elapsedRealtime();
    volatile int unsent;
    private volatile boolean holds, quit;
    private volatile long lingers;
    private final LinkedBlockingQueue<News> news = new LinkedBlockingQueue<>();
    private final AtomicLong heavy = new AtomicLong();
    private final Map<Long, Pipe> pipes = new ConcurrentHashMap<>();
    private final LinkedBlockingQueue<Job> jobs = new LinkedBlockingQueue<>();

    private static native long begin(int id, byte[] room);

    static native void run(long far);

    static native void end(long near);

    private Core(int id, String name) {
        this.id = id;
        this.name = name;
    }

    static synchronized void ready(Context any) {
        if (on != null) return;
        on = any.getApplicationContext();
        Vault.open(on);
        Bell.begin(on);
    }

    static synchronized long near(String name) {
        for (Core one : all.values()) if (one.name.equals(name)) return one.near;
        Core made = new Core(++last, name);
        all.put(made.id, made);
        watch();
        made.near = begin(made.id, name.getBytes(StandardCharsets.UTF_8));
        if (made.near == 0) {
            all.remove(made.id);
            return 0;
        }
        made.post(NETWORK, road, new byte[] { (byte)roadKind });
        made.listen();
        made.settle();
        return made.near;
    }

    static void forget(String name) {
        Core one = named(name);
        if (one == null) { drop(name); return; }
        one.post(25, 0, null);
        main.postDelayed(() -> one.forgotten(false), 4000);
    }

    void forgotten(boolean signedOut) {
        if (named(name) != this) return;
        drop(name);
        if (!signedOut) Shell.send(Shell.STORAGE, "Removed from this phone. Check the sign-in in T3 Code.");
    }

    static synchronized boolean beginPairing() {
        if (pending != null && pending.paired == null) drop(pending.name);
        return pending == null;
    }

    private static void stop(Core one) {
        if (pending == one) pending = null;
        all.remove(one.id);
        for (Pipe pipe : one.pipes.values()) pipe.close();
        one.over = true;
        one.post(STOP, 0, null);
        end(one.near);
    }

    static synchronized void retire() {
        for (Core one : all()) {
            stop(one);
            desks.forget(one.name);
            Bell.forget(on, one.name);
            Check.delivered(on, one.name);
        }
    }

    static synchronized void drop(String name) {
        for (Core one : all()) if (one.name.equals(name)) stop(one);
        Bell.forget(on, name);
        Check.delivered(on, name);
        desks.forget(name);
        files.execute(() -> Vault.wipe(name));
    }

    static boolean put(byte[] asked) {
        int at = cut(asked);
        return put(new String(asked, 0, at, StandardCharsets.UTF_8), Arrays.copyOfRange(asked, Math.min(at + 1, asked.length), asked.length));
    }

    private static boolean put(String name, byte[] bytes) {
        try {
            Vault.put(name, bytes);
            return true;
        } catch (IOException | RuntimeException bad) {
            Shell.fault("Vault.put", bad);
            return false;
        }
    }

    static Core byId(int id) { return all.get(id); }

    static Core named(String name) {
        for (Core one : all.values()) if (one.name.equals(name)) return one;
        return null;
    }

    static List<Core> all() { return new ArrayList<>(all.values()); }

    static void hold() { for (Core one : all.values()) one.settle(); }

    static void front(boolean now) {
        seen = now;
        rung(Bell.asked(on));
        if (now) Watch.ensure(on);
        if (!now) {
            for (Core one : all.values()) {
                if (one.presence != AWAY) one.linger();
                if (one.unsent > 0) Check.deliver(on, one.name, true);
            }
            main.postDelayed(Core::hold, LINGER + 50);
        }
        hold();
        if (now) Bell.refresh(); else Bell.soon(0);
        if (rings) Check.glance();
        focus();
    }

    static void rung(boolean enabled) {
        rings = enabled;
        for (Core one : all.values()) one.listen();
        hold();
    }

    void listen() { post(RINGS, Bell.since(on), null); }

    static void visible(String key) {
        visible = key;
        focus();
    }

    static boolean reading(String core, String session) {
        return seen && !session.isEmpty() && visible.equals(core + "\n" + session) && !Bell.shut(on);
    }

    static void focus() {
        String[] parts = visible.split("\n", 2);
        for (Core one : all.values()) {
            String id = parts.length == 2 && reading(one.name, parts[1]) ? parts[1] : "";
            one.post(VISIBLE, 0, id.getBytes(StandardCharsets.UTF_8));
        }
        Bell.soon(0);
    }

    private void linger() { lingers = SystemClock.elapsedRealtime() + LINGER; }

    void told(boolean holds, boolean quit) {
        this.holds = holds;
        this.quit = quit;
        settle();
    }

    void settle() {
        boolean stays = SystemClock.elapsedRealtime() < lingers || Check.holds(name) || Watch.runs || (seen && (rings || (!quit && holds)));
        settle(seen ? FRONT : stays ? BEHIND : AWAY);
    }

    private synchronized void settle(int next) {
        if (next == presence) return;
        presence = next;
        post(PRESENCE, next, null);
    }

    private volatile boolean starting = true;
    private boolean repaired, changed;
    private long interests;

    static byte[] invitation(int id) {
        Core one = byId(id);
        if (one == null) return null;
        News event = one.waitingInvite();
        return event == null ? new byte[0] : ByteBuffer.allocate(8 + event.data.length).order(ByteOrder.LITTLE_ENDIAN).putLong(event.n).put(event.data).array();
    }

    private News waitingInvite() {
        for (News event : news)
            if (event.kind == 19 && event.n != 0 && event.n == joining) return event;
        return null;
    }

    static long storageWait(int id, long delay, long interests, long rejected) {
        Core one = byId(id);
        if (one == null) return 0;
        synchronized (one) {
            long until = SystemClock.elapsedRealtime() + delay;
            one.interests = interests;
            try {
                while (!one.over) {
                    if (one.repaired && (interests & 1) != 0) {
                        one.repaired = false;
                        return -1;
                    }
                    News invitation = one.waitingInvite();
                    if (invitation != null && invitation.n != rejected) return invitation.n;
                    long left = until - SystemClock.elapsedRealtime();
                    if (one.changed || delay != 0 && left <= 0) return -1;
                    try { one.wait(delay == 0 ? 0 : left); }
                    catch (InterruptedException interrupted) { if (one.over) return 0; }
                }
                return 0;
            } finally {
                one.interests = 0;
                one.changed = false;
            }
        }
    }

    synchronized void retryStorage() {
        repaired = true;
        notifyAll();
    }

    void post(int kind, long n, byte[] data) {
        if (kind == STOP) synchronized (heavy) { heavy.notifyAll(); }
        if (data != null) heavy.addAndGet(data.length);
        news.add(new News(kind, n, data));
        if (starting) synchronized (this) {
            if ((interests & (1L << kind)) != 0) {
                changed = kind != 19 && kind != STOP;
                notifyAll();
            }
        }
    }

    void breathe() throws IOException {
        synchronized (heavy) {
            while (!over && heavy.get() > FULL) try { heavy.wait(); } catch (InterruptedException stop) { throw new IOException(stop); }
            if (over) throw new IOException("closed");
        }
    }

    void gone(long n) { pipes.remove(n); }

    private byte[] next(long until) {
        starting = false;
        News got = null;
        while (got == null) {
            long left = until == Long.MAX_VALUE ? Long.MAX_VALUE : until - SystemClock.elapsedRealtime();
            got = news.poll();
            if (got == null && left <= 0) got = new News(TICK, 0, null);
            try {
                if (got == null) {
                    got = left == Long.MAX_VALUE ? news.take() : news.poll(left, TimeUnit.MILLISECONDS);
                    wakes.incrementAndGet();
                }
            } catch (InterruptedException stop) { if (over) got = new News(STOP, 0, null); }
        }
        byte[] data = got.data == null ? new byte[0] : got.data;
        long before = heavy.getAndAdd(-data.length);
        if (before > FULL && before - data.length <= FULL) synchronized (heavy) { heavy.notifyAll(); }
        if (got.kind == 19 && (got.n == 0 || got.n != joining)) {
            got = new News(STIR, 0, null);
            data = new byte[0];
        }
        return ByteBuffer.allocate(25 + data.length).order(ByteOrder.LITTLE_ENDIAN).put((byte)got.kind).putLong(got.n)
                .putLong(SystemClock.elapsedRealtime()).putLong(System.currentTimeMillis()).put(data).array();
    }

    static byte[] next(int id, long until) {
        Core one = byId(id);
        if (one != null && one.born > 0) {
            Report.add("line " + one.id + " ready after " + (SystemClock.elapsedRealtime() - one.born) + " ms");
            one.born = 0;
        }
        return one == null || one.over ? new byte[] { STOP } : one.next(until);
    }

    static void spawn(long far) { new Thread(() -> run(far), "core").start(); }

    private static int cut(byte[] data) {
        int at = 0;
        while (at < data.length && data[at] != '\n') at++;
        return at;
    }

    void dial(long n, String asked) {
        String[] p = asked.split(" ");
        Network over = roads.get(Long.parseUnsignedLong(p[0]));
        Pipe made = new Pipe(this, n);
        pipes.put(n, made);
        made.open(over, p[1], Integer.parseInt(p[2]), p[3].equals("1"));
    }

    void write(long n, byte[] bytes) {
        Pipe one = pipes.get(n);
        if (one != null) one.write(bytes);
    }

    void close(long n) {
        Pipe one = pipes.remove(n);
        if (one != null) one.close();
    }

    void sign(long n, byte[] text) {
        keys.execute(() -> {
            try { post(SIGNED, n, Vault.sign(text)); }
            catch (java.security.GeneralSecurityException | IOException | RuntimeException error) {
                Shell.fault("Vault.sign", error);
                post(UNSIGNED, n, new byte[] { (byte)(Vault.gone(error) ? 1 : 0) });
            }
        });
    }

    void keep(long ticket, byte[] asked, boolean adds) {
        int at = cut(asked);
        jobs.add(new Job(ticket, name + "/" + new String(asked, 0, at, StandardCharsets.UTF_8), Arrays.copyOfRange(asked, Math.min(at + 1, asked.length), asked.length), adds));
        files.execute(this::save);
    }

    private void save() {
        Job first = jobs.poll();
        if (first == null || over) return;
        List<Job> done = new ArrayList<>();
        done.add(first);
        if (first.adds) for (Job more; (more = jobs.peek()) != null && more.adds && more.name.equals(first.name); ) done.add(jobs.poll());
        boolean fine = true;
        try {
            if (first.adds) {
                List<byte[]> parts = new ArrayList<>();
                for (Job one : done) parts.add(one.bytes);
                Vault.add(first.name, parts);
            } else Vault.put(first.name, first.bytes);
            if (first.name.contains("/s-")) Vault.thin(name, true);
        } catch (IOException | RuntimeException bad) {
            Shell.fault(first.adds ? "Vault.add" : "Vault.put", bad);
            fine = false;
        }
        for (Job one : done) if (one.ticket != 0) post(fine ? KEPT : UNKEPT, one.ticket, null);
    }

    private static void tell(Network now, NetworkCapabilities can) {
        boolean cable = can.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || can.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
        int kind = cable ? 0 : 1;
        long made = now.getNetworkHandle() * 8 + kind * 4 + (can.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ? shift % 4 : 0);
        synchronized (roads) {
            if (made == road) return;
            roads.put(made, now);
            road = made;
            roadKind = kind;
        }
        Report.add("network " + (kind == 0 ? "at home" : "mobile") + (can.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ? " with vpn" : ""));
        for (Core one : all.values()) one.post(NETWORK, made, new byte[] { (byte)kind });
        if (rings) Bell.soon(0);
    }

    private static void lost(Network gone) {
        synchronized (roads) {
            Network had = roads.get(road);
            if (had == null || !had.equals(gone)) return;
            road = 0;
        }
        for (Core one : all.values()) one.post(NETWORK, 0, new byte[1]);
    }

    static synchronized void watch() {
        ConnectivityManager net = on.getSystemService(ConnectivityManager.class);
        if (watched) return;
        watched = true;
        Network now = net.getActiveNetwork();
        NetworkCapabilities can = now == null ? null : net.getNetworkCapabilities(now);
        if (can != null) tell(now, can);
        net.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
            @Override public void onCapabilitiesChanged(Network at, NetworkCapabilities has) { tell(at, has); }
            @Override public void onLost(Network gone) { lost(gone); }
        });
        net.registerNetworkCallback(new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), new ConnectivityManager.NetworkCallback() {
            private void moved() {
                shift++;
                Network at = net.getActiveNetwork();
                NetworkCapabilities has = at == null ? null : net.getNetworkCapabilities(at);
                if (has != null && has.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) tell(at, has);
            }
            @Override public void onAvailable(Network fresh) { moved(); }
            @Override public void onLost(Network gone) { moved(); }
        });
    }

    private void owes(int now) {
        unsent = now;
        if (now > 0) Check.deliver(on, name, !seen);
        else Check.delivered(on, name);
    }

    static boolean road() { return road != 0; }

    static boolean tell(int code, long n, byte[] data) {
        int id = (int)(n >>> 48);
        long rest = n & 0xffffffffffffL;
        Core one = all.get(id);
        if (one == null) return false;
        switch (code) {
            case Shell.CORE_DIAL: one.dial(rest, new String(data, StandardCharsets.UTF_8)); break;
            case Shell.CORE_WRITE: one.write(rest, data); break;
            case Shell.CORE_CLOSE: one.close(rest); break;
            case Shell.CORE_KEEP: one.keep(rest, data, false); break;
            case Shell.CORE_ADD: one.keep(rest, data, true); break;
            case Shell.CORE_SIGN: one.sign(rest, data); break;
            case Shell.CORE_OWES: one.owes((int)rest); break;
            case Shell.CORE_STIR: one.post(STIR, 0, null); break;
        }
        return true;
    }
}
