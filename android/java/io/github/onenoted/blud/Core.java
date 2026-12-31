package io.github.onenoted.blud;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

final class Core {
    static { System.loadLibrary("blud"); }

    static final int OPENED = 1, CLOSED = 2, SENT = 3, HEARD = 4, KEPT = 5, UNKEPT = 6, SIGNED = 7, NETWORK = 8, PRESENCE = 9, STIR = 10, TICK = 11, PRESS = 12, DOOR = 13, STOP = 14, RINGS = 15, CLOCK = 16, RECEIPT = 17, VISIBLE = 18;
    private static final int NEXT = 1, LOAD = 2, KEY = 3;
    static final int FRONT = 0, BEHIND = 1, AWAY = 2;
    private static final long FULL = 8_388_608, LINGER = 8_000;
    private static final int WINDOWS = 40;
    private static final Map<Integer, Core> all = new ConcurrentHashMap<>();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ExecutorService keys = Executors.newSingleThreadExecutor(), files = Executors.newSingleThreadExecutor();
    static Context on;
    static volatile boolean seen;
    static volatile String composer = "";
    private static volatile boolean wide;
    private static volatile boolean rings;
    private static volatile String current = "", visible = "";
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
    volatile String way = "";
    volatile int unsent;
    private volatile boolean holds, quit;
    private volatile long lingers;
    private final LinkedBlockingQueue<News> news = new LinkedBlockingQueue<>();
    private final AtomicLong heavy = new AtomicLong();
    private final Map<Long, Pipe> pipes = new ConcurrentHashMap<>();
    private final Map<Long, CompletableFuture<String>> doors = new ConcurrentHashMap<>();
    private final LinkedBlockingQueue<Job> jobs = new LinkedBlockingQueue<>();
    private static final AtomicLong tickets = new AtomicLong();

    private static native long begin(int id, byte[] room);

    static native void run(long far, int id, byte[] room);

    static native void end(long near);

    private Core(int id, String name) {
        this.id = id;
        this.name = name;
    }

    static synchronized void ready(Context any) {
        if (on != null) return;
        on = any.getApplicationContext();
        Report.begin(on);
        Vault.open(on);
        Bell.begin(on);
    }

    static void early() {
        new Thread(() -> {
            String name = Check.place();
            if (!name.isEmpty() && Vault.inside(name).isDirectory()) near(name);
        }, "early").start();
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

    static synchronized void drop(String name) {
        for (Core one : new ArrayList<>(all.values())) if (one.name.equals(name)) {
            all.remove(one.id);
            for (Pipe pipe : one.pipes.values()) pipe.close();
            one.over = true;
            one.post(STOP, 0, null);
            end(one.near);
        }
        Bell.forget(on, name);
        Check.delivered(on, name);
        files.execute(() -> Vault.wipe(name));
    }

    static boolean put(byte[] asked) {
        int at = cut(asked);
        try {
            Vault.put(new String(asked, 0, at, StandardCharsets.UTF_8), Arrays.copyOfRange(asked, Math.min(at + 1, asked.length), asked.length));
            return true;
        } catch (GeneralSecurityException | IOException | RuntimeException bad) {
            Report.add("not saved: " + bad);
            return false;
        }
    }

    static Core named(String name) {
        for (Core one : all.values()) if (one.name.equals(name)) return one;
        return null;
    }

    static Core current() { return named(current); }

    static List<Core> all() { return new ArrayList<>(all.values()); }

    static void afterDownload() { main.post(Core::hold); }

    static void hold() { for (Core one : all.values()) one.settle(); }

    static boolean looked(String name) { return seen && (wide || name.equals(current)); }

    static void look(boolean all) {
        if (wide == all) return;
        for (Core one : all()) if (one.presence == FRONT && !one.name.equals(current)) one.linger();
        wide = all;
        hold();
        main.postDelayed(Core::hold, LINGER + 50);
    }

    static void turn(String name) {
        for (Core one : all.values()) if (one.presence == FRONT && !one.name.equals(name)) one.linger();
        current = name;
        hold();
        main.postDelayed(Core::hold, LINGER + 50);
    }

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
        Bell.soon(0);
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
        boolean stays = Download.busy() || SystemClock.elapsedRealtime() < lingers || Check.holds(name) || Watch.runs || (seen && (rings || (!quit && holds)));
        settle(looked(name) ? FRONT : stays ? BEHIND : AWAY);
    }

    private synchronized void settle(int next) {
        if (next == presence) return;
        presence = next;
        post(PRESENCE, next, null);
    }

    void post(int kind, long n, byte[] data) {
        if (data != null) heavy.addAndGet(data.length);
        news.add(new News(kind, n, data));
    }

    void breathe() throws IOException {
        while (heavy.get() > FULL) try { Thread.sleep(5); } catch (InterruptedException stop) { throw new IOException(stop); }
    }

    void gone(long n) { pipes.remove(n); }

    private byte[] next(long until) {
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
            } catch (InterruptedException stop) { got = new News(STOP, 0, null); }
        }
        byte[] data = got.data == null ? new byte[0] : got.data;
        heavy.addAndGet(-data.length);
        return ByteBuffer.allocate(25 + data.length).order(ByteOrder.LITTLE_ENDIAN).put((byte)got.kind).putLong(got.n)
                .putLong(SystemClock.elapsedRealtime()).putLong(System.currentTimeMillis()).put(data).array();
    }

    static byte[] ask(int code, long n, byte[] data) {
        switch (code) {
            case NEXT: {
                Core one = all.get((int)n);
                if (one != null && one.born > 0) {
                    Report.add("line " + one.id + " ready after " + (SystemClock.elapsedRealtime() - one.born) + " ms");
                    one.born = 0;
                }
                return one == null || one.over ? new byte[] { STOP } : one.next(ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).getLong());
            }
            case LOAD: return Vault.load(new String(data, StandardCharsets.UTF_8), n != 0);
            case KEY: return n == 0 ? Vault.halves() : Vault.sign(data);
            default: return new byte[0];
        }
    }

    static void spawn(long far, byte[] asked) {
        String[] parts = new String(asked, StandardCharsets.UTF_8).split("\n", 2);
        int id = Integer.parseInt(parts[0]);
        new Thread(() -> run(far, id, parts[1].getBytes(StandardCharsets.UTF_8)), "core " + id).start();
    }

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

    void sign(long n, byte[] text) { keys.execute(() -> post(SIGNED, n, Vault.sign(text))); }

    void keep(long ticket, byte[] asked, boolean adds) {
        int at = cut(asked);
        jobs.add(new Job(ticket, name + "/" + new String(asked, 0, at, StandardCharsets.UTF_8), Arrays.copyOfRange(asked, Math.min(at + 1, asked.length), asked.length), adds));
        files.execute(this::save);
    }

    private void save() {
        Job first = jobs.poll();
        if (first == null) return;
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
            if (first.name.contains("/s-")) Vault.thin(name, WINDOWS);
        } catch (GeneralSecurityException | IOException | RuntimeException bad) {
            Report.add("not saved: " + bad);
            fine = false;
        }
        for (Job one : done) if (one.ticket != 0) post(fine ? KEPT : UNKEPT, one.ticket, null);
    }

    String[] door(String method, String url) throws IOException {
        long n = tickets.incrementAndGet();
        CompletableFuture<String> said = new CompletableFuture<>();
        doors.put(n, said);
        post(DOOR, n, (method + " " + url).getBytes(StandardCharsets.UTF_8));
        try { return said.get(10, TimeUnit.SECONDS).split("\n"); } catch (Exception late) { throw new IOException("nothing was signed", late); } finally { doors.remove(n); }
    }

    static Core at(String url) {
        for (Core one : all.values()) if (!one.way.isEmpty() && url.startsWith(one.way + "/")) return one;
        return null;
    }

    static String[] pass(String method, String url) throws IOException {
        Core one = at(url);
        if (one == null) throw new IOException("no computer answers there now");
        return one.door(method, url);
    }

    void opened(long n, String headers) {
        CompletableFuture<String> said = doors.get(n);
        if (said != null) said.complete(headers);
    }

    static long reach(String room) {
        Core one = named(room);
        if (one == null || one.way.isEmpty()) return 0;
        Uri to = Uri.parse(one.way);
        boolean tls = "https".equals(to.getScheme());
        return Wire.open(to.getHost(), to.getPort() > 0 ? to.getPort() : tls ? 443 : 80, tls);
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
        Shell.send(Shell.ROAD, "1");
        if (rings) Bell.soon(0);
    }

    private static void lost(Network gone) {
        synchronized (roads) {
            Network had = roads.get(road);
            if (had == null || !had.equals(gone)) return;
            road = 0;
        }
        for (Core one : all.values()) one.post(NETWORK, 0, new byte[1]);
        Shell.send(Shell.ROAD, "");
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

    static boolean flush(byte[] asked) {
        try {
            return files.submit(() -> put(asked)).get();
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return false;
        } catch (java.util.concurrent.ExecutionException failed) { return false; }
    }

    static void write(byte[] asked) {
        files.execute(() -> {
            if (!put(asked)) Shell.send(Shell.STORAGE, "couldn’t save changes on this phone. check the available storage");
        });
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
            case Shell.CORE_DOOR: one.opened(rest, new String(data, StandardCharsets.UTF_8)); break;
            case Shell.CORE_WAY: one.way = new String(data, StandardCharsets.UTF_8); break;
            case Shell.CORE_OWES: one.owes((int)rest); break;
            case Shell.CORE_STIR: one.post(STIR, 0, null); break;
            case Shell.CORE_BELL: Bell.ring(one, new String(data, StandardCharsets.UTF_8)); break;
        }
        return true;
    }
}
