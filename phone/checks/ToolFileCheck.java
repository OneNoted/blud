package io.github.onenoted.blud;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

final class ToolFileCheck {
    private static InputStream reply(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.US_ASCII));
    }

    private static void refused(String text) {
        try {
            new ToolFile(reply(text), false);
            throw new AssertionError();
        } catch (IOException expected) {}
    }

    public static void main(String[] args) throws Exception {
        String good = "HTTP/1.0 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 4\r\nSet-Cookie: field=sample\r\n\r\n";
        refused("HTTP/1.0 302 Found\r\nLocation: https://example.invalid\r\n\r\n");
        refused("HTTP/1.0 200 OK\r\nContent-Length: 40000000\r\n\r\n");
        refused("HTTP/1.0 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n");
        refused(good + "no");
        if (new ToolFile(reply(good), true).bytes.length != 0) throw new AssertionError();
        try (ServerSocket host = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            int port = host.getLocalPort();
            String endpoint = "http://127.0.0.1:" + port;
            URI uri = new URI(endpoint + "/bay?open=yes");
            try {
                ToolFile.get(uri, "GET", (url, ip) -> ip.isEmpty());
                throw new AssertionError();
            } catch (IOException expected) {}
            FutureTask<String> serve = new FutureTask<>(() -> {
                try (Socket one = host.accept()) {
                    one.setSoTimeout(2000);
                    StringBuilder heard = new StringBuilder();
                    while (!heard.toString().endsWith("\r\n\r\n")) {
                        int b = one.getInputStream().read();
                        if (b < 0 || heard.length() > 1024) throw new AssertionError();
                        heard.append((char)b);
                    }
                    one.getOutputStream().write((good + "lake").getBytes(StandardCharsets.US_ASCII));
                    return heard.toString();
                }
            });
            new Thread(serve).start();
            ToolFile file = ToolFile.get(uri, "GET", (url, ip) -> url.equals(endpoint) && (ip.isEmpty() || ip.equals("127.0.0.1")));
            if (!serve.get(3, TimeUnit.SECONDS).startsWith("GET /bay?open=yes HTTP/1.0\r\nHost: 127.0.0.1:" + port + "\r\n")) throw new AssertionError();
            if (file.headers.size() != 1 || !new String(file.bytes, StandardCharsets.US_ASCII).equals("lake")) throw new AssertionError();
            System.out.println("ok a tool file comes only from the approved address");
        }
    }
}
