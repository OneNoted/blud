package io.github.onenoted.blud;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.function.BiPredicate;

final class ToolFile {
    private static final int LIMIT = 25 * 1024 * 1024;
    final HashMap<String, String> headers = new HashMap<>();
    final byte[] bytes;
    final int status;

    static ToolFile get(URI uri, String method, BiPredicate<String, String> allowed) throws IOException {
        boolean tls = "https".equals(uri.getScheme());
        int port = uri.getPort() < 0 ? (tls ? 443 : 80) : uri.getPort();
        String host = uri.getHost();
        if (host == null || uri.getRawUserInfo() != null || port < 1 || port > 65535 ||
                !(tls || "http".equals(uri.getScheme())) || !("GET".equals(method) || "HEAD".equals(method))) throw new IOException();
        String endpoint = uri.getScheme() + "://" + host + ":" + port;
        if (!allowed.test(endpoint, "")) throw new IOException();
        InetAddress[] addresses = InetAddress.getAllByName(host);
        if (addresses.length == 0) throw new IOException();
        for (InetAddress one : addresses) if (!allowed.test(endpoint, one.getHostAddress())) throw new IOException();
        String path = uri.getRawPath();
        if (path == null || path.isEmpty()) path = "/";
        if (uri.getRawQuery() != null) path += "?" + uri.getRawQuery();
        try (Socket plain = Pipe.reach(null, addresses, port);
             Socket socket = tls ? Pipe.secure(plain, host, port) : plain) {
            socket.setSoTimeout(15000);
            String request = method + " " + path + " HTTP/1.0\r\nHost: " + uri.getRawAuthority() +
                    "\r\nOrigin: null\r\nAccept-Encoding: identity\r\nConnection: close\r\n\r\n";
            socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            return new ToolFile(new BufferedInputStream(socket.getInputStream()), method.equals("HEAD"));
        }
    }

    private static String line(InputStream in) throws IOException {
        StringBuilder text = new StringBuilder();
        while (text.length() <= 8192) {
            int b = in.read();
            if (b == '\r' && in.read() == '\n') return text.toString();
            if (b < 32 && b != '\t') throw new IOException();
            text.append((char)b);
        }
        throw new IOException();
    }

    ToolFile(InputStream in, boolean head) throws IOException {
        String[] parts = line(in).split(" ", 3);
        if (parts.length < 2 || !parts[0].startsWith("HTTP/1.") || !parts[1].matches("2[0-9][0-9]")) throw new IOException();
        status = Integer.parseInt(parts[1]);
        int size = -1;
        for (int count = 0;; count++) {
            String text = line(in);
            if (text.isEmpty()) break;
            int at = text.indexOf(':');
            if (at < 1 || count >= 128) throw new IOException();
            String key = text.substring(0, at), value = text.substring(at + 1).trim();
            if ("Transfer-Encoding".equalsIgnoreCase(key) ||
                    ("Content-Encoding".equalsIgnoreCase(key) && !"identity".equalsIgnoreCase(value))) throw new IOException();
            if ("Content-Length".equalsIgnoreCase(key)) {
                if (size >= 0 || !value.matches("[0-9]{1,9}")) throw new IOException();
                size = Integer.parseInt(value);
            }
            for (String name : new String[]{"Access-Control-Allow-Origin", "Content-Type", "Content-Security-Policy", "X-Content-Type-Options"}) {
                if (name.equalsIgnoreCase(key)) headers.put(name, value);
            }
        }
        if (head || status == 204) { bytes = new byte[0]; return; }
        if (size > LIMIT) throw new IOException();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[32768];
        while (size < 0 || out.size() < size) {
            int n = in.read(buffer, 0, size < 0 ? buffer.length : Math.min(size - out.size(), buffer.length));
            if (n < 0) {
                if (size >= 0) throw new IOException();
                break;
            }
            if (out.size() + n > LIMIT) throw new IOException();
            out.write(buffer, 0, n);
        }
        bytes = out.toByteArray();
    }
}
