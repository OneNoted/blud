package io.github.onenoted.blud;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

final class PreviewCheck {
    private static void check(boolean yes) {
        if (!yes) throw new AssertionError();
    }

    private static DataInputStream input(int... bytes) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        for (int b : bytes) buffer.write(b);
        return new DataInputStream(new ByteArrayInputStream(buffer.toByteArray()));
    }

    private static DataInputStream text(String data) {
        return new DataInputStream(new ByteArrayInputStream(data.getBytes(StandardCharsets.US_ASCII)));
    }

    private interface Step { void run() throws IOException; }

    private static void refused(Step step) {
        try {
            step.run();
            throw new AssertionError("accepted");
        } catch (IOException expected) { }
    }

    private static void status(String reply, boolean retry, String hint) throws IOException {
        try {
            PreviewSocket.headers(text("HTTP/1.1 " + reply + "\r\n\r\n"), "key");
            throw new AssertionError("accepted");
        } catch (PreviewSocket.Refusal denied) {
            check(denied.expired == retry && denied.getMessage().contains(hint));
        }
    }

    public static void main(String[] args) throws IOException {
        check(PreviewSocket.loopback("app.localhost.") && PreviewSocket.loopback("[::1]"));
        check(!PreviewSocket.loopback("localhost.example.com") && !PreviewSocket.loopback("192.168.1.1"));
        ByteArrayOutputStream response = new ByteArrayOutputStream();
        check(PreviewSocket.destination(input(1, 20, 53, 127, 0, 0, 1, 0), response, 4) == 5173);
        check(PreviewSocket.destination(input(1, 0, 5, 1, 0, 1, 127, 0, 0, 1, 1, 187), response, 5) == 443);
        check(PreviewSocket.destination(text("\1\0\5\1\0\3\rlab.localhost\0P"), response, 5) == 80);
        check(PreviewSocket.destination(input(1, 0, 5, 1, 0, 4, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 80), response, 5) == 80);
        refused(() -> PreviewSocket.destination(input(1, 0, 5, 1, 0, 1, 10, 0, 0, 1, 0, 80), response, 5));
        refused(() -> PreviewSocket.destination(input(1, 0, 5, 1, 0, 1, 127, 0, 0, 1, 0, 0), response, 5));
        refused(() -> PreviewSocket.destination(input(1, 0, 80, 10, 0, 0, 1, 0), response, 4));
        status("403 Forbidden\r\nX-T3-Tunnel-Disabled: 1", false, "preview tunnel");
        status("403 Forbidden\r\nX-T3-Tunnel-Port-Refused: 1", false, "choose a port");
        status("404 Not Found\r\nX-T3-Tunnel-Port-Refused: 1", false, "start the server");
        status("401 Unauthorized", true, "access");
        status("403 Forbidden", false, "access");
        status("404 Not Found", false, "update");
        String ok = "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: s3pPLMBiTxaQ9kYGzzhZRbK+xOo=\r\n\r\n";
        PreviewSocket.headers(text(ok), "dGhlIHNhbXBsZSBub25jZQ==");
        refused(() -> PreviewSocket.headers(text(ok), "wrong"));
        refused(() -> PreviewSocket.headers(text("\r\n\r\n"), "key"));
        ByteArrayOutputStream down = new ByteArrayOutputStream();
        response.reset();
        DataOutputStream up = new DataOutputStream(response);
        PreviewSocket.receive(input(2, 1, 0, 137, 1, 9, 128, 2, 128, 255, 136, 0), up, down);
        check(Arrays.equals(down.toByteArray(), new byte[]{0, -128, -1}));
        byte[] pong = response.toByteArray();
        check(pong[0] == -118 && pong[1] == -127 && (pong[2] ^ pong[6]) == 9);
        refused(() -> PreviewSocket.receive(input(129, 1, 1, 136, 0), up, down));
        refused(() -> PreviewSocket.receive(input(130, 127, 0, 0, 0, 0, 0, 16, 0, 1), up, down));
        for (int n : new int[]{0, 125, 126, 65535, 65536}) {
            response.reset();
            PreviewSocket.send(up, 2, new byte[n], n);
            byte[] frame = response.toByteArray();
            int header = n < 126 ? 2 : n < 65536 ? 4 : 10;
            check(frame.length == n + header + 4 && frame[0] == -126 && frame[1] < 0);
            for (int i = 0; i < n; i++) check(frame[header + 4 + i] == frame[header + (i & 3)]);
        }
        System.out.println("preview sockets ok");
    }
}
