package io.github.onenoted.blud;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;

final class PreviewSocket {
    static final String OFF = "this computer does not let other devices open its pages. in t3 code there, open settings, sharing & access and switch on the preview tunnel";
    static final String AWAY = "check the connection to the computer and reload";
    static final String DENIED = "check terminal access in t3 code and reconnect";
    private static final SecureRandom random = new SecureRandom();

    static final class Refusal extends IOException {
        final boolean expired;
        Refusal(String message, boolean expired) { super(message); this.expired = expired; }
    }

    static boolean loopback(String raw) {
        String host = raw.toLowerCase(Locale.ROOT);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        if (host.equals("localhost") || host.endsWith(".localhost")) return true;
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
        if (!host.matches("[0-9.]+|[0-9a-f.]*:[0-9a-f.:]+")) return false;
        try {
            InetAddress ip = InetAddress.getByName(host);
            return ip.isLoopbackAddress() || ip.isAnyLocalAddress();
        } catch (IOException bad) { return false; }
    }

    private static String word(DataInputStream in) throws IOException {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 256; i++) {
            int b = in.readUnsignedByte();
            if (b == 0) return text.toString();
            text.append((char)b);
        }
        throw new IOException();
    }

    static void reply(OutputStream out, int version, boolean ok) throws IOException {
        out.write(version == 5 ? new byte[]{5, (byte)(ok ? 0 : 2), 0, 1, 0, 0, 0, 0, 0, 0}
                               : new byte[]{0, (byte)(ok ? 90 : 91), 0, 0, 0, 0, 0, 0});
    }

    static int destination(DataInputStream in, OutputStream out, int version) throws IOException {
        int port;
        boolean allowed;
        if (version == 5) {
            int count = in.readUnsignedByte();
            boolean plain = false;
            for (int i = 0; i < count; i++) if (in.readUnsignedByte() == 0) plain = true;
            out.write(new byte[]{5, (byte)(plain ? 0 : 255)});
            if (!plain || in.readUnsignedByte() != 5 || in.readUnsignedByte() != 1 || in.readUnsignedByte() != 0) throw new IOException();
            int type = in.readUnsignedByte();
            if (type != 1 && type != 3 && type != 4) throw new IOException();
            byte[] to = new byte[type == 1 ? 4 : type == 4 ? 16 : in.readUnsignedByte()];
            in.readFully(to);
            allowed = type == 3 ? loopback(new String(to, StandardCharsets.US_ASCII)) : InetAddress.getByAddress(to).isLoopbackAddress();
            port = in.readUnsignedShort();
        } else if (version == 4 && in.readUnsignedByte() == 1) {
            port = in.readUnsignedShort();
            byte[] ip = new byte[4];
            in.readFully(ip);
            word(in);
            allowed = ip[0] == 127 || (ip[0] == 0 && ip[1] == 0 && ip[2] == 0 && ip[3] != 0 && loopback(word(in)));
        } else throw new IOException();
        if (!allowed || port == 0) {
            reply(out, version, false);
            throw new IOException();
        }
        return port;
    }

    static String accept(String key) throws IOException {
        try {
            byte[] raw = (key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII);
            return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest(raw));
        } catch (NoSuchAlgorithmException unavailable) { throw new IOException(unavailable); }
    }

    static void upgrade(DataInputStream in, OutputStream out, String authority, int port, String ticket) throws IOException {
        byte[] nonce = new byte[16];
        random.nextBytes(nonce);
        String key = Base64.getEncoder().encodeToString(nonce);
        String target = "/api/preview/tunnel?port=" + port + "&wsTicket=" + URLEncoder.encode(ticket, "UTF-8");
        String request = "GET " + target + " HTTP/1.1\r\nHost: " + authority + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                + "Sec-WebSocket-Version: 13\r\nSec-WebSocket-Key: " + key + "\r\n\r\n";
        out.write(request.getBytes(StandardCharsets.US_ASCII));
        headers(in, key);
    }

    static void headers(DataInputStream in, String key) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int tail = 0;
        while (tail != 0x0d0a0d0a) {
            if (bytes.size() >= 32768) throw new IOException();
            int b = in.readUnsignedByte();
            bytes.write(b);
            tail = (tail << 8) | b;
        }
        String[] lines = bytes.toString("US-ASCII").split("\r\n");
        if (lines.length == 0) throw new IOException();
        String[] first = lines[0].split(" ");
        if (first.length < 2 || !first[0].startsWith("HTTP/1.")) throw new IOException();
        String status = first[1];
        boolean accepted = false, websocket = false, upgrade = false;
        for (int i = 1; i < lines.length; i++) {
            String[] parts = lines[i].split(":", 2);
            if (parts.length != 2) throw new IOException();
            String value = parts[1].trim();
            switch (parts[0].toLowerCase(Locale.ROOT)) {
                case "x-t3-tunnel-disabled": throw new Refusal(OFF, false);
                case "x-t3-tunnel-port-refused": throw new Refusal(status.equals("403") ? "choose a port that t3 code does not use" : "start the server on this port and reload", false);
                case "connection":
                    for (String token : value.split(",")) if ("upgrade".equalsIgnoreCase(token.trim())) upgrade = true;
                    break;
                case "sec-websocket-accept": accepted = value.equals(accept(key)); break;
                case "upgrade": websocket = value.equalsIgnoreCase("websocket"); break;
                case "sec-websocket-extensions": case "sec-websocket-protocol": throw new IOException();
            }
        }
        if (status.equals("401") || status.equals("403")) throw new Refusal(DENIED, status.equals("401"));
        if (status.equals("404") || status.startsWith("2")) throw new Refusal("update t3 code on the computer to open localhost pages", false);
        if (!status.equals("101") || !accepted || !websocket || !upgrade) throw new IOException();
    }

    static void send(DataOutputStream out, int kind, byte[] bytes, int n) throws IOException {
        byte[] mask = new byte[4];
        random.nextBytes(mask);
        synchronized (out) {
            out.writeByte(128 | kind);
            if (n < 126) out.writeByte(128 | n);
            else if (n <= 65535) { out.writeByte(254); out.writeShort(n); }
            else { out.writeByte(255); out.writeLong(n); }
            out.write(mask);
            for (int i = 0; i < n; i++) bytes[i] ^= mask[i & 3];
            out.write(bytes, 0, n);
            out.flush();
        }
    }

    static void receive(DataInputStream in, DataOutputStream out, OutputStream browser) throws IOException {
        byte[] bytes = new byte[65536];
        boolean more = false;
        while (true) {
            int a = in.readUnsignedByte(), b = in.readUnsignedByte();
            int kind = a & 15;
            long left = b == 126 ? in.readUnsignedShort() : b == 127 ? in.readLong() : b;
            if ((a & 112) != 0 || b >= 128 || left < 0 || left > 1048576) throw new IOException();
            if (kind >= 8) {
                if ((a & 128) == 0 || left > 125 || kind > 10) throw new IOException();
                in.readFully(bytes, 0, (int)left);
                if (kind == 8) return;
                if (kind == 9) send(out, 10, bytes, (int)left);
                continue;
            }
            if (kind != (more ? 0 : 2)) throw new IOException();
            more = (a & 128) == 0;
            while (left > 0) {
                int n = (int)Math.min(bytes.length, left);
                in.readFully(bytes, 0, n);
                browser.write(bytes, 0, n);
                left -= n;
            }
        }
    }
}
