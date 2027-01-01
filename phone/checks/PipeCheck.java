package io.github.onenoted.blud;

import android.net.Network;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

public class PipeCheck {
    private static final int UNKNOWN = 1, REFUSED = 2, UNTRUSTED = 4;

    private static void check(boolean fine, String what) {
        if (!fine) throw new AssertionError(what);
        System.out.println("ok " + what);
    }

    private static final class Stalled extends Network {
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);

        Stalled(InetAddress... all) { super(all); }

        @Override public void bindSocket(Socket one) throws IOException {
            if (bound.incrementAndGet() != 1) return;
            started.countDown();
            try { release.await(); } catch (InterruptedException stopped) { throw new IOException(stopped); }
            throw new ConnectException();
        }
    }

    private static int echo(ServerSocket on) {
        Thread host = new Thread(() -> {
            while (true) {
                Socket one;
                try { one = on.accept(); } catch (IOException over) { return; }
                Thread each = new Thread(() -> {
                    try (InputStream in = one.getInputStream(); OutputStream out = one.getOutputStream()) { in.transferTo(out); } catch (IOException gone) { }
                });
                each.setDaemon(true);
                each.start();
            }
        });
        host.setDaemon(true);
        host.start();
        return on.getLocalPort();
    }

    private static boolean ends(Core core, int kind) throws InterruptedException {
        Core.News last = core.wait(Core.CLOSED, 6000);
        return last != null && last.data()[0] == kind;
    }

    public static void main(String[] args) throws Exception {
        InetAddress here = InetAddress.getByName("127.0.0.1");
        int port = echo(new ServerSocket(0, 50, here));
        Core core = new Core();
        Pipe pipe = new Pipe(core, 1);
        pipe.open(null, "127.0.0.1", port, false);
        check(core.wait(Core.OPENED, 2000) != null, "opens");
        byte[] big = new byte[3_000_000];
        new Random(1).nextBytes(big);
        pipe.write(big);
        ByteArrayOutputStream back = new ByteArrayOutputStream();
        int moved = 0;
        for (Core.News one; back.size() < big.length && (one = core.wait(0, 5000)) != null; ) {
            if (one.kind() == Core.HEARD) back.write(one.data());
            if (one.kind() == Core.SENT) moved++;
        }
        check(Arrays.equals(back.toByteArray(), big) && moved > 1, "a long write comes back whole and tells how it moves");
        pipe.close();
        check(core.quiet(), "what we close ourselves is no loss");

        core = new Core();
        Stalled refused = new Stalled(here);
        refused.release.countDown();
        new Pipe(core, 2).open(refused, "closed", port, false);
        check(ends(core, REFUSED), "a closed door says so");
        core = new Core();
        new Pipe(core, 3).open(new Network(), "unknown", port, false);
        check(ends(core, UNKNOWN), "an unknown name says so");

        core = new Core();
        Stalled net = new Stalled(here, here);
        pipe = new Pipe(core, 4);
        pipe.open(net, "both", port, false);
        check(core.wait(Core.OPENED, 4000) != null && net.bound.get() == 2, "a second bound socket opens while the first is stalled");
        net.release.countDown();
        pipe.close();

        KeyStore mine = KeyStore.getInstance("PKCS12");
        try (InputStream in = new FileInputStream(args[0])) { mine.load(in, "changeit".toCharArray()); }
        KeyManagerFactory own = KeyManagerFactory.getInstance("SunX509");
        own.init(mine, "changeit".toCharArray());
        SSLContext serves = SSLContext.getInstance("TLS");
        serves.init(own.getKeyManagers(), null, null);
        int safe = echo(serves.getServerSocketFactory().createServerSocket(0, 50, here));
        core = new Core();
        new Pipe(core, 5).open(new Network(here), "localhost", safe, true);
        check(ends(core, UNTRUSTED), "a certificate nobody vouches for is refused before it opens");

        KeyStore known = KeyStore.getInstance("PKCS12");
        known.load(null, null);
        known.setCertificateEntry("a", mine.getCertificate(mine.aliases().nextElement()));
        TrustManagerFactory trusts = TrustManagerFactory.getInstance("PKIX");
        trusts.init(known);
        SSLContext asks = SSLContext.getInstance("TLS");
        asks.init(null, trusts.getTrustManagers(), null);
        SSLContext.setDefault(asks);
        core = new Core();
        pipe = new Pipe(core, 6);
        pipe.open(new Network(here), "localhost", safe, true);
        check(core.wait(Core.OPENED, 4000) != null, "a known one opens after its handshake");
        pipe.write(new byte[] { 1 });
        check(core.wait(Core.HEARD, 2000) != null, "and talks");
        pipe.close();
        core = new Core();
        new Pipe(core, 7).open(new Network(here), "other.example.com", safe, true);
        check(ends(core, UNTRUSTED), "the right certificate under another name is refused");

        core = new Core();
        pipe = new Pipe(core, 8);
        Stalled dial = new Stalled(here);
        pipe.open(dial, "far", port, false);
        check(dial.started.await(5, TimeUnit.SECONDS), "the dial is in progress");
        pipe.close();
        dial.release.countDown();
        check(core.quiet(), "a dial that is taken back stays silent");
        System.exit(0);
    }
}
