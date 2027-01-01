package io.github.onenoted.blud;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class PhoneLog {
    private static final ArrayDeque<String> notes = new ArrayDeque<>();
    private static final ExecutorService requests = Executors.newFixedThreadPool(2);
    private static String before, version;

    static synchronized String read(Context context, long field) {
        if (before == null) {
            before = context.getSharedPreferences("history", 0).getString("steps", "");
            try { version = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName; }
            catch (Exception missing) { version = ""; }
        }
        return field == 1 ? version : field == 2 ? before : String.join("\n", notes);
    }

    static synchronized void add(Context context, String note) {
        if (!note.startsWith("did ") || note.length() > 80 || note.contains("\n")) return;
        read(context, 1);
        notes.addLast(note);
        while (notes.size() > 48) notes.removeFirst();
        context.getSharedPreferences("history", 0).edit().putString("steps", String.join("\n", notes)).apply();
    }

    static byte[] readBytes(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] block = new byte[32768];
        for (int n; (n = in.read(block)) >= 0;) {
            if (out.size() + n > max) throw new IOException();
            out.write(block, 0, n);
        }
        return out.toByteArray();
    }

    static void request(Blud on, int code, long id, byte[] input) {
        String room = on.room;
        requests.execute(() -> {
            boolean report = code == 119;
            String[] parts = Shell.text(input).split("\n", 2);
            byte[] data = new byte[0];
            int status = 0;
            HttpURLConnection conn = null;
            try {
                URL url = new URL(parts[0]);
                if (!"https".equals(url.getProtocol()) && (report || !"http".equals(url.getProtocol()))) throw new IOException();
                conn = (HttpURLConnection)url.openConnection();
                conn.setInstanceFollowRedirects(!report);
                conn.setUseCaches(false);
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(15000);
                if (report) {
                    conn.setDoOutput(true);
                    conn.setRequestMethod("POST");
                    conn.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
                    try (java.io.OutputStream out = conn.getOutputStream()) { out.write(Shell.bytes(parts[1])); }
                } else conn.setRequestProperty("Accept", "image/*");
                status = conn.getResponseCode();
                if (status == (report ? 201 : 200)) {
                    try (InputStream in = conn.getInputStream()) { data = readBytes(in, report ? 256 : 16 * 1024 * 1024); }
                    if (report) {
                        String receipt = Shell.text(data).trim();
                        data = receipt.matches("[A-Za-z0-9]{3}-[A-Za-z0-9]{3}") ? Shell.bytes(receipt) : new byte[0];
                    }
                }
            } catch (Exception failed) { status = 0; data = new byte[0]; }
            finally { if (conn != null) conn.disconnect(); }
            byte[] result = report ? data : ByteBuffer.allocate(data.length + 12).order(ByteOrder.LITTLE_ENDIAN).putLong(id).putInt(status).put(data).array();
            on.runOnUiThread(() -> { if (!on.isDestroyed() && room.equals(on.room)) on.view.postEvent(code, result); });
        });
    }
}
