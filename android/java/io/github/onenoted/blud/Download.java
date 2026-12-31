package io.github.onenoted.blud;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Base64InputStream;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Download {
    private static final ConcurrentHashMap<String, Download> active = new ConcurrentHashMap<>();
    private static final Pattern range = Pattern.compile("bytes ([0-9]+)-([0-9]+)/([0-9]+)");
    private final String key, name, url;
    private final boolean browser;
    private volatile boolean stopped;
    private volatile HttpURLConnection line;
    private long got, total, told;
    private String validator;
    private String why = "cannot write to downloads";

    private Download(String key, String name, String url, boolean browser) {
        this.key = key;
        this.name = name;
        this.url = url;
        this.browser = browser;
    }

    static boolean busy() { return !active.isEmpty(); }

    static void stop(String id) {
        Download job = active.get(id);
        if (job == null) return;
        job.stopped = true;
        HttpURLConnection c = job.line;
        if (c != null) Media.ups.execute(c::disconnect);
    }

    static void start(Context on, String key, String name, String url, File source, boolean own, String mark) {
        boolean browser = key.isEmpty();
        String id = browser ? "browser " + System.nanoTime() : "save " + key.split("\u0001", 3)[1];
        Download job = new Download(key, name, url, browser);
        active.put(id, job);
        Media.hands.execute(() -> {
            try {
                if (job.stopped) return;
                if (source != null && !source.isFile() && url.isEmpty()) {
                    Shell.send(Shell.FIGURE_LOST, "100\n" + key + "\n");
                    return;
                }
                if (!own && !url.startsWith("data:") && !url.startsWith("text:") && !Web.outside(Uri.parse(url))) {
                    job.why = "this address is inside your network";
                    throw new IOException();
                }
                long began = SystemClock.elapsedRealtime();
                Uri uri = job.write(on, source != null && Figures.current(source, mark) ? source : null);
                if (browser) Shell.send(Shell.KEPT, name + " in downloads\n");
                else job.progress(uri.toString());
                if (!Core.seen && SystemClock.elapsedRealtime() - began > 5000) job.notifyDone(on, uri);
            } catch (IOException | RuntimeException error) {
                if (!job.stopped) Shell.send(browser ? Shell.KEPT : Shell.FIGURE_LOST, (browser ? name : "100\n" + key) + "\n" + job.why);
            } finally {
                active.remove(id, job);
                Core.afterDownload();
            }
        });
    }

    private static String numbered(String name, int n) {
        if (n == 1) return name;
        int dot = name.lastIndexOf('.');
        return dot <= 0 ? name + "-" + n : name.substring(0, dot) + "-" + n + name.substring(dot);
    }

    private synchronized static Uri reserve(ContentResolver r, String name) throws IOException {
        Uri downloads = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
        String display = MediaStore.Downloads.DISPLAY_NAME;
        ContentValues v = new ContentValues();
        v.put(MediaStore.Downloads.IS_PENDING, 1);
        v.put(MediaStore.Downloads.MIME_TYPE, Figures.kind(name));
        for (int n = 1; ; n++) {
            String candidate = numbered(name, n);
            try (Cursor had = r.query(downloads, new String[]{display}, display + "=?", new String[]{candidate}, null)) {
                if (had != null && had.moveToFirst()) continue;
            }
            v.put(display, candidate);
            Uri uri = r.insert(downloads, v);
            if (uri == null) throw new IOException();
            return uri;
        }
    }

    private Uri write(Context on, File source) throws IOException {
        if (Build.VERSION.SDK_INT < 29) {
            File dir = on.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            File part = File.createTempFile("blud-", ".part", dir);
            try {
                try (FileOutputStream out = new FileOutputStream(part)) { stream(out, source); }
                for (int n = 1; ; n++) {
                    File dest = new File(dir, numbered(name, n));
                    try {
                        Files.move(part.toPath(), dest.toPath());
                        return Attic.download(dest);
                    } catch (java.nio.file.FileAlreadyExistsException exists) { }
                }
            } finally { part.delete(); }
        }
        ContentResolver r = on.getContentResolver();
        Uri uri = reserve(r, name);
        try {
            ParcelFileDescriptor fd = r.openFileDescriptor(uri, "rw");
            if (fd == null) throw new IOException();
            try (FileOutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(fd)) { stream(out, source); }
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.Downloads.IS_PENDING, 0);
            if (stopped || r.update(uri, ready, null, null) != 1) throw new IOException();
            return uri;
        } catch (IOException | RuntimeException bad) {
            r.delete(uri, null, null);
            throw bad;
        }
    }

    private void stream(FileOutputStream out, File source) throws IOException {
        if (source != null && source.isFile()) {
            total = source.length();
            try (InputStream in = new FileInputStream(source)) { pour(in, out); }
        } else if (url.startsWith("text:")) {
            out.write(url.substring(5).getBytes(StandardCharsets.UTF_8));
            got = total = out.getChannel().position();
        } else if (url.startsWith("data:")) {
            int comma = url.indexOf(',');
            if (comma < 0) throw new IOException();
            if (!url.substring(0, comma).contains(";base64")) {
                out.write(Uri.decode(url.substring(comma + 1)).getBytes(StandardCharsets.UTF_8));
                got = total = out.getChannel().position();
                return;
            }
            InputStream data = new InputStream() {
                int at = comma + 1;
                public int read() { return at == url.length() ? -1 : url.charAt(at++); }
                public int read(byte[] b, int off, int len) {
                    if (at == url.length()) return -1;
                    int count = Math.min(len, url.length() - at);
                    for (int i = 0; i < count; i++) b[off + i] = (byte)url.charAt(at++);
                    return count;
                }
            };
            try (InputStream in = new Base64InputStream(data, Base64.DEFAULT)) { pour(in, out); }
        } else {
            for (int attempt = 0; ; attempt++) {
                if (stopped) throw new IOException();
                why = "the connection broke";
                try { pull(out); break; }
                catch (IOException lost) {
                    if (attempt == 3 || stopped || !why.equals("the connection broke")) throw lost;
                    SystemClock.sleep(250L << attempt);
                } finally {
                    if (line != null) line.disconnect();
                    line = null;
                }
            }
        }
        if (stopped || total > 0 && got != total) throw new IOException();
        why = "cannot write to downloads";
    }

    private void pull(FileOutputStream out) throws IOException {
        HttpURLConnection c = browser ? Media.reach("GET", url) : (HttpURLConnection)new URL(url).openConnection();
        line = c;
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept-Encoding", "identity");
        if (got > 0) {
            c.setRequestProperty("Range", "bytes=" + got + "-");
            if (validator != null) c.setRequestProperty("If-Range", validator);
        }
        int status = c.getResponseCode();
        if (status == 206) {
            Matcher m = range.matcher(String.valueOf(c.getHeaderField("Content-Range")));
            if (!m.matches() || Long.parseLong(m.group(1)) != got || total > 0 && total != Long.parseLong(m.group(3))) throw new IOException();
            total = Long.parseLong(m.group(3));
            long end = Long.parseLong(m.group(2));
            if (end < got || end >= total) throw new IOException();
        } else if (status == 200) {
            if (got > 0) out.getChannel().truncate(0).position(0);
            got = 0;
            total = Math.max(0, c.getContentLengthLong());
            validator = c.getHeaderField("ETag");
            if (validator == null || validator.startsWith("W/")) validator = c.getHeaderField("Last-Modified");
        } else {
            if (status < 500 && status != 408) why = "the server refused it (" + status + ")";
            throw new IOException();
        }
        try (InputStream in = c.getInputStream()) { pour(in, out); }
        if (total > 0 && got != total) throw new IOException();
    }

    private void pour(InputStream in, FileOutputStream out) throws IOException {
        byte[] buffer = new byte[131072];
        for (int n; !stopped && (n = in.read(buffer)) != -1; ) {
            try { out.write(buffer, 0, n); }
            catch (IOException full) { why = "cannot write to downloads"; throw full; }
            got += n;
            if (total > 0 && got > total) throw new IOException();
            long now = SystemClock.elapsedRealtime();
            if (!browser && now - told >= 32) { told = now; progress(""); }
        }
    }

    private void progress(String uri) { Shell.send(Shell.FIGURE_GOT, key + "\n" + got + "\n" + total + "\n" + uri); }

    private static Intent view(Context on, Uri uri) {
        return new Intent(Intent.ACTION_VIEW).setDataAndType(uri, on.getContentResolver().getType(uri))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    static void open(Context on, String uri) {
        try { on.startActivity(view(on, Uri.parse(uri))); }
        catch (android.content.ActivityNotFoundException none) { Shell.send(Shell.KEPT, "\nno app can open this file"); }
    }

    private void notifyDone(Context on, Uri uri) {
        try {
            NotificationManager m = on.getSystemService(NotificationManager.class);
            m.createNotificationChannel(new NotificationChannel("saved", "Downloads", NotificationManager.IMPORTANCE_LOW));
            PendingIntent tap = PendingIntent.getActivity(on, 0, view(on, uri), PendingIntent.FLAG_IMMUTABLE);
            m.notify(uri.hashCode(), new Notification.Builder(on, "saved").setSmallIcon(R.drawable.bell)
                .setContentTitle(name).setContentText("Saved in Downloads").setContentIntent(tap).setAutoCancel(true).build());
        } catch (RuntimeException ignored) { }
    }
}
