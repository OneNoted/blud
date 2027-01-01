package android.net;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.UnknownHostException;
import java.util.concurrent.atomic.AtomicInteger;

public class Network {
    public final AtomicInteger bound = new AtomicInteger();
    private final InetAddress[] all;

    public Network(InetAddress... all) { this.all = all; }

    public InetAddress[] getAllByName(String host) throws UnknownHostException {
        if (all.length == 0) throw new UnknownHostException(host);
        return all;
    }

    public void bindSocket(Socket one) throws IOException { bound.incrementAndGet(); }
}
