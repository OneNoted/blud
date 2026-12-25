package io.github.onenoted.blud;

import android.os.ParcelFileDescriptor;
import android.system.ErrnoException;
import android.system.Os;
import android.webkit.WebView;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

final class Preview implements AutoCloseable {
    private static final String UPDATE = "update android system webview and try again";
    private final ServerSocket server;
    private final Set<Socket> clients = new HashSet<>(), links = new HashSet<>();
    private final Core computer;
    private Object controller;
    private volatile String problem = PreviewSocket.AWAY;

    Preview(Core computer) throws IOException {
        this.computer = computer;
        server = new ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"));
    }

    private static Object boundary(String name, Object handler) throws ReflectiveOperationException {
        ClassLoader loader = WebView.getWebViewClassLoader();
        Class<?> api = loader.loadClass("org.chromium.support_lib_boundary." + name + "BoundaryInterface");
        return Proxy.newProxyInstance(loader, new Class<?>[]{api}, (InvocationHandler)handler);
    }

    private static Object call(Object on, String name, Class<?>[] types, Object... args) throws ReflectiveOperationException {
        return on.getClass().getMethod(name, types).invoke(on, args);
    }

    void route(WebView view, String name, Runnable ready) throws IOException {
        try {
            Class<?> glue = WebView.getWebViewClassLoader().loadClass("org.chromium.support_lib_glue.SupportLibReflectionUtil");
            Object factory = boundary("WebViewProviderFactory", glue.getMethod("createWebViewProviderFactory").invoke(null));
            Object profiles = boundary("ProfileStore", call(factory, "getProfileStore", new Class<?>[0]));
            String profile = "blud-preview-" + name;
            call(profiles, "getOrCreateProfile", new Class<?>[]{String.class}, profile);
            Object provider = boundary("WebViewProvider", call(factory, "createWebView", new Class<?>[]{WebView.class}, view));
            call(provider, "setProfile", new Class<?>[]{String.class}, profile);
            controller = boundary("ProxyController", call(factory, "getProxyController", new Class<?>[0]));
            for (String scheme : new String[]{"socks5", "socks"}) {
                try {
                    String[][] rules = {{"*", scheme + "://127.0.0.1:" + server.getLocalPort()}};
                    call(controller, "setProxyOverride", new Class<?>[]{String[][].class, String[].class, Runnable.class, Executor.class},
                            rules, new String[]{"*", "<-loopback>"}, ready, (Executor)view::post);
                    new Thread(this::listen, "preview listener").start();
                    return;
                } catch (ReflectiveOperationException | RuntimeException unsupported) { }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unsupported) { }
        throw new IOException(UPDATE);
    }

    String problem() { return problem; }

    private static boolean ours(Socket peer) {
        File[] files = new File("/proc/self/fd").listFiles();
        if (files == null) return false;
        for (File file : files) {
            try {
                if (!Os.readlink(file.getPath()).startsWith("socket:[")) continue;
                try (ParcelFileDescriptor copy = ParcelFileDescriptor.fromFd(Integer.parseInt(file.getName()))) {
                    if (peer.getRemoteSocketAddress().equals(Os.getsockname(copy.getFileDescriptor())) &&
                            peer.getLocalSocketAddress().equals(Os.getpeername(copy.getFileDescriptor()))) return true;
                }
            } catch (IOException | ErrnoException | RuntimeException gone) { }
        }
        return false;
    }

    private void listen() {
        while (!server.isClosed()) {
            try {
                Socket page = server.accept();
                synchronized (this) {
                    if (clients.size() >= 48 || server.isClosed()) { Pipe.shut(page); continue; }
                    clients.add(page);
                }
                new Thread(() -> serve(page), "preview connection").start();
            } catch (IOException closed) { return; }
        }
    }

    @Override public synchronized void close() {
        try { server.close(); } catch (IOException ignored) { }
        for (Socket page : clients) Pipe.shut(page);
        for (Socket link : links) Pipe.shut(link);
        if (controller != null) {
            try {
                call(controller, "clearProxyOverride", new Class<?>[]{Runnable.class, Executor.class}, (Runnable)() -> {}, (Executor)Runnable::run);
            } catch (ReflectiveOperationException | RuntimeException ignored) { }
            controller = null;
        }
    }

    private String ticket(String base) throws IOException {
        for (String path : new String[]{"/api/auth/websocket-ticket/media", "/api/auth/websocket-ticket"}) {
            if (server.isClosed() || !base.equals(computer.way)) throw new IOException();
            String url = base + path;
            String[] headers = computer.door("POST", url);
            HttpURLConnection req = (HttpURLConnection)new URL(url).openConnection();
            try {
                req.setInstanceFollowRedirects(false);
                req.setConnectTimeout(8000);
                req.setReadTimeout(8000);
                req.setRequestMethod("POST");
                for (String line : headers) {
                    int at = line.indexOf(": ");
                    if (at <= 0) throw new IOException();
                    req.setRequestProperty(line.substring(0, at), line.substring(at + 2));
                }
                int status = req.getResponseCode();
                if (status == 404) continue;
                if (status == 401 || status == 403) throw new PreviewSocket.Refusal(PreviewSocket.DENIED, false);
                if (status != 200) throw new IOException();
                try (InputStream input = req.getInputStream()) {
                    ByteArrayOutputStream body = new ByteArrayOutputStream();
                    byte[] some = new byte[2048];
                    for (int n; (n = input.read(some)) >= 0; ) {
                        if (body.size() + n > 32768) throw new IOException();
                        body.write(some, 0, n);
                    }
                    String value = new JSONObject(body.toString("UTF-8")).getString("ticket");
                    if (value.isEmpty()) throw new IOException();
                    return value;
                } catch (JSONException invalid) { throw new IOException(invalid); }
            } finally { req.disconnect(); }
        }
        throw new PreviewSocket.Refusal("update t3 code on the computer and try again", false);
    }

    private void serve(Socket page) {
        try {
            if (!ours(page)) { problem = UPDATE; return; }
            page.setSoTimeout(10000);
            DataInputStream input = new DataInputStream(new BufferedInputStream(page.getInputStream()));
            OutputStream output = page.getOutputStream();
            int version = input.readUnsignedByte();
            int port = PreviewSocket.destination(input, output, version);
            for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    String base = computer.way;
                    URL address = new URL(base);
                    String value = ticket(base);
                    if (server.isClosed() || !base.equals(computer.way)) throw new IOException();
                    carry(page, input, output, version, address, port, value);
                    return;
                } catch (PreviewSocket.Refusal why) {
                    if (why.expired && attempt == 0) continue;
                    problem = why.getMessage();
                    PreviewSocket.reply(output, version, false);
                    return;
                }
            }
        } catch (IOException | RuntimeException gone) {
            problem = PreviewSocket.AWAY;
        } finally {
            Pipe.shut(page);
            synchronized (this) { clients.remove(page); }
        }
    }

    private void carry(Socket page, DataInputStream input, OutputStream output, int version, URL address, int port, String ticket) throws IOException {
        int endpoint = address.getPort() < 0 ? address.getDefaultPort() : address.getPort();
        String host = address.getHost().replace("[", "").replace("]", "");
        Socket plain = Pipe.reach(null, host, endpoint);
        try {
            synchronized (this) {
                if (server.isClosed()) return;
                links.add(plain);
            }
            Socket link = address.getProtocol().equals("https") ? Pipe.secure(plain, host, endpoint) : plain;
            link.setSoTimeout(12000);
            DataInputStream in = new DataInputStream(new BufferedInputStream(link.getInputStream()));
            PreviewSocket.upgrade(in, link.getOutputStream(), address.getAuthority(), port, ticket);
            PreviewSocket.reply(output, version, true);
            link.setSoTimeout(0);
            page.setSoTimeout(0);
            problem = PreviewSocket.AWAY;
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(link.getOutputStream()));
            CountDownLatch finished = new CountDownLatch(1);
            new Thread(() -> {
                byte[] bytes = new byte[65536];
                try {
                    for (int n; (n = input.read(bytes)) >= 0; ) PreviewSocket.send(out, 2, bytes, n);
                    finished.await(10, TimeUnit.SECONDS);
                } catch (IOException | InterruptedException gone) { }
                Pipe.shut(plain);
            }, "preview upload").start();
            try {
                PreviewSocket.receive(in, out, output);
                page.shutdownOutput();
            } finally { finished.countDown(); }
        } finally {
            Pipe.shut(plain);
            synchronized (this) { links.remove(plain); }
        }
    }
}
