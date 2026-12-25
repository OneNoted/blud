package io.github.onenoted.blud;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Size;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

final class Media {
    static final int CAMERA = 1;
    private static final int PHOTOS = 2, FILES = 3, PAGE = 4, EDGE = 2000, PATIENCE = 20_000, FRESH = 20_000;
    private static final long LARGEST = 10_485_760, RAW = 134_217_728, PARCEL = 104_857_600, SAVED = 1_073_741_824, SEEN = 268_435_456;
    private static final List<String> KEPT = Arrays.asList("image/png", "image/jpeg", "image/webp", "image/gif");
    static final ThreadPoolExecutor hands = pool(3, new LinkedBlockingQueue<>());
    static final ThreadPoolExecutor looks = pool(5, new LinkedBlockingDeque<Runnable>() {
        @Override public boolean offer(Runnable next) { return offerFirst(next); }
    });
    private static final ArrayDeque<Uri> picked = new ArrayDeque<>();
    private static final Map<Long, String> kinds = new ConcurrentHashMap<>();
    private static Uri film;
    private static String[] asks;
    static volatile File last;

    private static ThreadPoolExecutor pool(int most, BlockingQueue<Runnable> waits) {
        ThreadPoolExecutor made = new ThreadPoolExecutor(most, most, 20, TimeUnit.SECONDS, waits);
        made.allowCoreThreadTimeOut(true);
        return made;
    }

    static void shoot(MainActivity on, boolean may) {
        if (may) choose(on, 0);
        else Shell.send(Shell.CHOSEN, "0");
    }

    static void choose(MainActivity on, int what) {
        try {
            if (what == 0 && on.checkSelfPermission(android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                on.requestPermissions(new String[] { android.Manifest.permission.CAMERA }, CAMERA);
            } else if (what == 0) {
                film = Attic.uri(new File(Attic.room(on), "photo-" + System.nanoTime() + ".jpg"));
                Intent shoot = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, film);
                shoot.setClipData(ClipData.newRawUri(null, film));
                shoot.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                on.startActivityForResult(shoot, CAMERA);
            } else if (what == 1 && Build.VERSION.SDK_INT >= 33) {
                on.startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*").putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 10), PHOTOS);
            } else {
                on.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(what == 1 ? "image/*" : "*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), what == 1 ? PHOTOS : FILES);
            }
        } catch (android.content.ActivityNotFoundException none) {
            Shell.send(Shell.CHOSEN, "0");
        }
    }

    static void give(MainActivity on, int many, String asked) {
        asks = asked.split("\n", 2);
        if (many == 0) {
            send(on, asks, new ArrayDeque<>());
            return;
        }
        try {
            on.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, many > 1), PAGE);
        } catch (android.content.ActivityNotFoundException none) { Shell.send(Shell.GIVEN, asks[0] + "\nnone"); }
    }

    private static HttpURLConnection reach(String method, String url) throws IOException {
        String[] signed = Core.pass(method, url);
        HttpURLConnection c = (HttpURLConnection)new URL(url).openConnection();
        c.setConnectTimeout(PATIENCE);
        c.setReadTimeout(PATIENCE * 3);
        c.setInstanceFollowRedirects(false);
        for (String line : signed) c.setRequestProperty(line.substring(0, line.indexOf(": ")), line.substring(line.indexOf(": ") + 2));
        c.setRequestMethod(method);
        return c;
    }

    private static void send(Context on, String[] to, ArrayDeque<Uri> files) {
        hands.execute(() -> {
            String why = "the file could not be sent";
            try {
                String edge = "blud" + Long.toHexString(System.nanoTime());
                HttpURLConnection c = reach("POST", to[1]);
                c.setDoOutput(true);
                c.setChunkedStreamingMode(0);
                c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + edge);
                try (OutputStream out = c.getOutputStream()) {
                    for (Uri from : files) {
                        String kind = on.getContentResolver().getType(from), name = name(on, from).replaceAll("[\\r\\n\"\\\\]", "_");
                        out.write(("--" + edge + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + name + "\"\r\nContent-Type: " + (kind == null ? "application/octet-stream" : kind) + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                        try (InputStream in = on.getContentResolver().openInputStream(from)) { pour(in, out, PARCEL); }
                        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
                    }
                    out.write(("--" + edge + "--\r\n").getBytes(StandardCharsets.UTF_8));
                }
                int status = c.getResponseCode();
                c.disconnect();
                why = status / 100 == 2 ? "" : status == 409 ? "the page is no longer asking for a file" : "t3 code did not take the file (" + status + ")";
            } catch (IOException | RuntimeException bad) { why = why(bad, why); }
            Shell.send(Shell.GIVEN, to[0] + "\n" + why);
        });
    }

    private static void pour(InputStream in, OutputStream out, long most) throws IOException {
        if (in == null) throw new IOException("that file could not be opened");
        byte[] some = new byte[65_536];
        long all = 0;
        for (int n; (n = in.read(some)) >= 0; ) {
            if ((all += n) > most) throw new IOException("that file is too large");
            out.write(some, 0, n);
        }
    }

    static void keep(Context on, String asked) {
        String[] parts = asked.split("\n", 2);
        if (on == null) return;
        hands.execute(() -> {
            String why = parts[0] + " could not be saved";
            Uri to = null;
            try {
                HttpURLConnection c = reach("GET", parts[1]);
                if (c.getResponseCode() != 200) throw new IOException("that file is no longer there");
                try (InputStream in = c.getInputStream()) {
                    if (Build.VERSION.SDK_INT >= 29) {
                        ContentValues said = new ContentValues();
                        said.put(MediaStore.Downloads.DISPLAY_NAME, parts[0]);
                        to = on.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, said);
                        if (to == null) throw new IOException("that file could not be saved");
                        try (OutputStream out = on.getContentResolver().openOutputStream(to)) { pour(in, out, SAVED); }
                    } else {
                        File room = on.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS);
                        try (OutputStream out = new FileOutputStream(new File(room, parts[0]))) { pour(in, out, SAVED); }
                    }
                }
                c.disconnect();
                why = "";
            } catch (IOException | RuntimeException bad) {
                why = why(bad, why);
                if (to != null) on.getContentResolver().delete(to, null, null);
            }
            Shell.send(Shell.KEPT, (why.isEmpty() ? parts[0] + " in downloads" : parts[0]) + "\n" + why);
        });
    }

    static void chosen(Activity on, int code, int how, Intent data) {
        if (code == PAGE) {
            ArrayDeque<Uri> all = new ArrayDeque<>();
            if (how == Activity.RESULT_OK && data != null) {
                if (data.getClipData() != null) for (int i = 0; i < Math.min(data.getClipData().getItemCount(), 20); i++) all.add(data.getClipData().getItemAt(i).getUri());
                else if (data.getData() != null) all.add(data.getData());
            }
            if (asks == null) return;
            if (all.isEmpty()) Shell.send(Shell.GIVEN, asks[0] + "\nnone");
            else send(on.getApplicationContext(), asks, all);
            return;
        }
        if (how != Activity.RESULT_OK) return;
        int n = 0;
        synchronized (picked) {
            if (code == CAMERA && film != null) {
                picked.add(film);
                n = 1;
            } else if (data != null && data.getClipData() != null) {
                for (n = 0; n < Math.min(data.getClipData().getItemCount(), 20); n++) picked.add(data.getClipData().getItemAt(n).getUri());
            } else if (data != null && data.getData() != null) {
                picked.add(data.getData());
                n = 1;
            }
        }
        if (n > 0) Shell.send(Shell.CHOSEN, String.valueOf(n));
    }

    static void take(Uri from) {
        if (!"content".equals(from.getScheme()) || Attic.name(Core.on).equals(from.getAuthority())) return;
        synchronized (picked) { picked.add(from); }
        Shell.send(Shell.CHOSEN, "1");
    }

    private static File shot(Context on, long id) { return new File(Attic.room(on), "shot-" + id); }

    static void read(Context on, long id, String fit) {
        Uri from;
        synchronized (picked) { from = picked.poll(); }
        if (on == null || from == null) {
            Shell.send(Shell.READY, id + "\n0\nthat file could not be opened\n");
            return;
        }
        hands.execute(() -> {
            try {
                String name = name(on, from), kind = String.valueOf(on.getContentResolver().getType(from));
                File to = shot(on, id);
                if (kind.startsWith("image/")) {
                    boolean plain = kind.equals("image/png") || kind.equals("image/gif") || kind.equals("image/webp");
                    if (plain) copy(on, from, to);
                    if (!plain || to.length() > LARGEST) {
                        kind = "image/jpeg";
                        shrink(on, from, to);
                        name = name.replaceAll("\\.[A-Za-z0-9]{1,5}$", "") + ".jpg";
                    }
                    pixels(ImageDecoder.createSource(to), "shot:" + id, false, Integer.parseInt(fit.split(" ")[0]), Integer.parseInt(fit.split(" ")[1]));
                } else copy(on, from, to);
                if (to.length() == 0 || to.length() > LARGEST) throw new IOException(to.length() == 0 ? "that file is empty" : "that file is over 10 MB");
                kinds.put(id, kind);
                Shell.send(Shell.READY, id + "\n" + to.length() + "\n" + kind + "\n" + name.replace('\n', ' '));
            } catch (IOException | RuntimeException bad) {
                Shell.send(Shell.READY, id + "\n0\n" + why(bad, "that file could not be read") + "\n");
            }
        });
    }

    private static String why(Throwable bad, String otherwise) {
        String said = bad.getMessage();
        return bad instanceof IOException && said != null && said.startsWith("that file") ? said : otherwise;
    }

    private static String name(Context on, Uri from) {
        try (Cursor c = on.getContentResolver().query(from, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0);
        } catch (RuntimeException ignored) { }
        String end = from.getLastPathSegment();
        return end == null ? "file" : end;
    }

    private static void copy(Context on, Uri from, File to) throws IOException {
        try (InputStream in = on.getContentResolver().openInputStream(from); OutputStream out = new FileOutputStream(to)) { pour(in, out, RAW); }
    }

    private static void shrink(Context on, Uri from, File to) throws IOException {
        Bitmap all = ImageDecoder.decodeBitmap(ImageDecoder.createSource(on.getContentResolver(), from), (decoder, info, source) -> {
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            Size size = info.getSize();
            float k = Math.min(1f, EDGE / (float)Math.max(size.getWidth(), size.getHeight()));
            decoder.setTargetSize(Math.max(1, Math.round(size.getWidth() * k)), Math.max(1, Math.round(size.getHeight() * k)));
        });
        try (OutputStream out = new FileOutputStream(to)) { all.compress(Bitmap.CompressFormat.JPEG, 88, out); }
        all.recycle();
    }

    static void pixels(ImageDecoder.Source from, String key, boolean big, int w, int h) throws IOException {
        int[] whole = new int[2];
        Bitmap seen = ImageDecoder.decodeBitmap(from, (decoder, info, source) -> {
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setUnpremultipliedRequired(true);
            Size size = info.getSize();
            whole[0] = size.getWidth();
            whole[1] = size.getHeight();
            float k = Math.min(1f, Math.min(w / (float)whole[0], h / (float)whole[1]));
            decoder.setTargetSize(Math.max(1, Math.round(whole[0] * k)), Math.max(1, Math.round(whole[1] * k)));
        });
        tell(seen, key, big, whole[0], whole[1]);
        seen.recycle();
    }

    static void tell(Bitmap seen, String key, boolean big, int fullWidth, int fullHeight) {
        byte[] name = key.getBytes(StandardCharsets.UTF_8);
        int w = seen.getWidth(), h = seen.getHeight();
        ByteBuffer out = ByteBuffer.allocate(21 + name.length + w * h * 4).order(ByteOrder.LITTLE_ENDIAN);
        out.put((byte)(big ? 1 : 0)).putInt(w).putInt(h).putInt(fullWidth).putInt(fullHeight).putInt(name.length).put(name);
        seen.copyPixelsToBuffer(ByteBuffer.wrap(out.array(), 21 + name.length, w * h * 4));
        Shell.send(Shell.PIXELS, out.array());
    }

    private static void lost(String key, boolean big) {
        byte[] name = key.getBytes(StandardCharsets.UTF_8);
        Shell.send(Shell.PIXELS, ByteBuffer.allocate(21 + name.length).order(ByteOrder.LITTLE_ENDIAN)
                .put((byte)(big ? 1 : 0)).putInt(0).putInt(0).putInt(0).putInt(0).putInt(name.length).put(name).array());
    }

    static void picture(Context on, int w, int h, String asked) {
        String[] parts = asked.split("\n", 3);
        if (on == null || parts.length < 3) return;
        boolean big = parts[0].startsWith("1");
        String room = parts[0].substring(1);
        looks.execute(() -> {
            try {
                File here;
                if (parts[2].startsWith("shot:")) here = shot(on, Long.parseLong(parts[2].substring(5)));
                else {
                    here = new File(Attic.room(on), "seen-" + Figures.mark(room + parts[1]));
                    boolean kept = here.length() > 0, stale = parts[1].startsWith("file\u0001") && System.currentTimeMillis() > here.lastModified() + FRESH;
                    if (!kept || stale) try { load(parts[2], here); } catch (IOException none) { if (!kept) throw none; }
                }
                if (big) last = here;
                pixels(ImageDecoder.createSource(here), parts[1], big, w, h);
            } catch (OutOfMemoryError full) {
                Report.add("no memory for a picture, " + w + " by " + h);
                lost(parts[1], big);
            } catch (IOException | RuntimeException bad) { lost(parts[1], big); }
        });
    }

    private static void load(String asks, File to) throws IOException {
        String url = asks.startsWith("web:") ? asks.substring(4) : asks;
        if (url.startsWith("data:")) {
            int comma = url.indexOf(',');
            if (comma < 0 || !url.substring(0, comma).contains("base64")) throw new IOException("not a picture");
            try { Files.write(to.toPath(), android.util.Base64.decode(url.substring(comma + 1), android.util.Base64.DEFAULT)); } catch (IllegalArgumentException bad) { throw new IOException("damaged"); }
            return;
        }
        if (!url.equals(asks) && !Web.outside(Uri.parse(url))) throw new IOException("inside the network");
        HttpURLConnection c = (HttpURLConnection)new URL(url).openConnection();
        c.setConnectTimeout(PATIENCE);
        c.setReadTimeout(PATIENCE);
        c.setInstanceFollowRedirects(false);
        File part = new File(to.getPath() + ".part");
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part)) {
            if (c.getResponseCode() != 200) throw new IOException("status " + c.getResponseCode());
            byte[] some = new byte[65_536];
            long all = 0;
            for (int n; (n = in.read(some)) >= 0; ) {
                if ((all += n) > RAW) throw new IOException("too large");
                out.write(some, 0, n);
            }
        } catch (IOException bad) {
            c.disconnect();
            throw bad;
        }
        Files.move(part.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    static void upload(Context on, long id, String url) {
        if (on == null) return;
        hands.execute(() -> {
            String why = "t3 code could not be reached to upload it";
            try {
                File from = shot(on, id);
                HttpURLConnection c = (HttpURLConnection)new URL(url).openConnection();
                c.setConnectTimeout(PATIENCE);
                c.setReadTimeout(PATIENCE * 3);
                c.setInstanceFollowRedirects(false);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(from.length());
                c.setRequestProperty("Content-Type", kinds.getOrDefault(id, "application/octet-stream"));
                try (OutputStream out = c.getOutputStream()) { Files.copy(from.toPath(), out); }
                int status = c.getResponseCode();
                c.disconnect();
                why = status / 100 == 2 ? "" : "t3 code would not take it (" + status + ")";
            } catch (IOException | RuntimeException ignored) { }
            Shell.send(Shell.PUT, id + "\n" + why);
        });
    }

    static void forget(Context on, long id) {
        kinds.remove(id);
        if (on != null) hands.execute(() -> shot(on, id).delete());
    }

    static void write(byte[] asked) {
        Core.write(() -> {
            int cut = 0;
            while (cut < asked.length && asked[cut] != '\n') cut++;
            try {
                Vault.put(new String(asked, 0, cut, StandardCharsets.UTF_8), Arrays.copyOfRange(asked, Math.min(cut + 1, asked.length), asked.length));
            } catch (java.security.GeneralSecurityException | IOException full) { Report.add("not written: " + full); }
        });
    }

    private static long size(File at) {
        File[] all = at.listFiles();
        if (all == null) return at.length();
        long n = 0;
        for (File one : all) n += size(one);
        return n;
    }

    private static void trim(Context on) {
        File[] all = Attic.room(on).listFiles((room, name) -> name.startsWith("seen-") || name.startsWith("plate-"));
        if (all == null) return;
        long sum = 0;
        for (File one : all) sum += one.length();
        Arrays.sort(all, java.util.Comparator.comparingLong(File::lastModified));
        for (File one : all) {
            if (sum <= SEEN) return;
            sum -= one.length();
            one.delete();
        }
    }

    static void count(Context on, boolean clear) {
        if (on == null) return;
        hands.execute(() -> {
            File[] all = clear ? Attic.room(on).listFiles((room, name) -> name.startsWith("seen-") || name.startsWith("plate-") || name.equals("copied.png") || name.startsWith("file-") || name.equals("picture.png")) : null;
            if (all != null) for (File one : all) one.delete();
            if (!clear) trim(on);
            Shell.send(Shell.STORED, String.valueOf(size(Attic.room(on))));
        });
    }

    static void shareFile(MainActivity on, String asked) {
        int cut = asked.indexOf('\n');
        String name = new File(asked.substring(0, cut)).getName();
        hands.execute(() -> {
            try {
                File to = new File(Attic.room(on), "file-" + name);
                Files.write(to.toPath(), asked.substring(cut + 1).getBytes(StandardCharsets.UTF_8));
                hand(on, Attic.uri(to), Figures.kind(name));
            } catch (IOException ignored) { }
        });
    }

    static void hand(MainActivity on, Uri uri, String kind) {
        Intent send = new Intent(Intent.ACTION_SEND).setType(kind).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(null, uri));
        on.runOnUiThread(() -> Shell.offer(on, send));
    }

    static void share(MainActivity on) {
        File from = last;
        if (from == null) return;
        hands.execute(() -> {
            try {
                File to = new File(Attic.room(on), "picture.png");
                Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
                hand(on, Attic.uri(to), "image/*");
            } catch (IOException ignored) { }
        });
    }
}
