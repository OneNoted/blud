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
    private static final int PHOTOS = 2, FILES = 3, PAGE = 4, EDGE = 2000, PATIENCE = 20_000, REACH = 6_000;
    private static final long LARGEST = 10_485_760, BIGGEST = 52_428_800, ENOUGH = 1_048_576, RAW = 134_217_728, PARCEL = 104_857_600, SEEN = 268_435_456;
    private static final List<String> KEPT = Arrays.asList("image/png", "image/jpeg", "image/webp", "image/gif");
    static final ThreadPoolExecutor hands = pool(3, new LinkedBlockingQueue<>()), nibs = pool(1, new LinkedBlockingQueue<>()), ups = pool(3, new LinkedBlockingQueue<>());
    static final ThreadPoolExecutor looks = pool(8, new LinkedBlockingDeque<Runnable>() {
        @Override public boolean offer(Runnable next) { return offerFirst(next); }
    });
    private static final Picks<Uri> picked = new Picks<>();
    private static String destination = "";
    private static final Map<Long, String> kinds = new ConcurrentHashMap<>();
    private static Uri film;
    private static String[] asks;

    private static ThreadPoolExecutor pool(int most, BlockingQueue<Runnable> waits) {
        ThreadPoolExecutor made = new ThreadPoolExecutor(most, most, 20, TimeUnit.SECONDS, waits);
        made.allowCoreThreadTimeOut(true);
        return made;
    }

    static void shoot(MainActivity on, boolean may) {
        if (may) choose(on, 0, destination);
        else Shell.send(Shell.CHOSEN, "0");
    }

    static void choose(MainActivity on, int what, String owner) {
        destination = owner;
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

    static HttpURLConnection reach(String method, String url) throws IOException {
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

    static void chosen(Activity on, int code, int how, Intent data) {
        if (how == Activity.RESULT_OK && data != null && data.getClipData() != null) {
            String issue = Shares.issue(data.getClipData().getItemCount(), null);
            if (!issue.isEmpty()) {
                Shell.send(Shell.STORAGE, issue);
                if (code == PAGE && asks != null) Shell.send(Shell.GIVEN, asks[0] + "\nnone");
                return;
            }
        }
        if (code == PAGE) {
            ArrayDeque<Uri> all = new ArrayDeque<>();
            if (how == Activity.RESULT_OK && data != null) {
                if (data.getClipData() != null) for (int i = 0; i < data.getClipData().getItemCount(); i++) all.add(data.getClipData().getItemAt(i).getUri());
                else if (data.getData() != null) all.add(data.getData());
            }
            if (asks == null) return;
            if (all.isEmpty()) Shell.send(Shell.GIVEN, asks[0] + "\nnone");
            else send(on.getApplicationContext(), asks, all);
            return;
        }
        if (how != Activity.RESULT_OK) return;
        List<String> ids = new java.util.ArrayList<>();
        if (code == CAMERA && film != null) ids.add(picked.add(film));
        else if (data != null && data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) ids.add(picked.add(data.getClipData().getItemAt(i).getUri()));
        } else if (data != null && data.getData() != null) ids.add(picked.add(data.getData()));
        if (!ids.isEmpty()) Shell.send(Shell.CHOSEN, String.join(" ", ids) + "\n" + destination);
    }

    static String hold(List<Uri> all) {
        List<String> ids = new java.util.ArrayList<>();
        for (Uri one : all) if ("content".equals(one.getScheme()) && !Attic.name(Core.on).equals(one.getAuthority())) ids.add(picked.add(one));
        return String.join(" ", ids);
    }

    static void add(Uri from, String owner) { Shell.send(Shell.CHOSEN, picked.add(from) + "\n" + owner); }

    static File shot(Context on, long id) { return new File(Attic.room(on), "shot-" + id); }

    static void read(Context on, long id, String fit) {
        String[] parts = fit.split(" ", 3);
        Uri from = parts.length == 3 ? picked.take(parts[2]) : null;
        if (on == null || from == null) {
            Shell.send(Shell.READY, id + "\n0\nthat file could not be opened\n");
            return;
        }
        hands.execute(() -> {
            try {
                String name = name(on, from), kind = on.getContentResolver().getType(from);
                if (kind == null) kind = "application/octet-stream";
                File to = shot(on, id);
                if (kind.startsWith("image/") && !kind.startsWith("image/svg")) {
                    if (KEPT.contains(kind)) copy(on, from, to);
                    if (!KEPT.contains(kind) || !fine(to, kind)) {
                        kind = shrink(on, from, to);
                        name = name.replaceAll("\\.[A-Za-z0-9]{1,5}$", "") + "." + kind.substring(6).replace("jpeg", "jpg");
                    }
                    pixels(ImageDecoder.createSource(to), "shot:" + id, false, Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
                } else copy(on, from, to);
                long most = kind.startsWith("image/") ? LARGEST : BIGGEST;
                if (to.length() == 0 || to.length() > most) throw new IOException(to.length() == 0 ? "that file is empty" : "that file is over " + most / 1_048_576 + " MB");
                kinds.put(id, kind);
                Shell.send(Shell.READY, id + "\n" + to.length() + "\n" + kind + "\n" + name.replace('\n', ' '));
            } catch (IOException | RuntimeException bad) {
                Shell.send(Shell.READY, id + "\n0\n" + why(bad, "that file could not be read") + "\n");
            }
        });
    }

    static void burn(Context on, long id, String asked) {
        String[] said = asked.split("\n", 7);
        if (on == null || said.length < 7) return;
        File own = said[2].startsWith("shot:") ? new File(Attic.room(on), "nib-" + id) : null;
        if (own != null) shot(on, Long.parseLong(said[2].substring(5))).renameTo(own);
        nibs.execute(() -> {
            try {
                String[] fit = said[0].split(" ");
                File first = own != null ? own : Figures.place(on, said[1], said[2].replace('\u0001', '\n')), from = first.length() > 0 ? first : Figures.place(on, said[1], said[5]), to = shot(on, id);
                if (from.length() == 0) throw new IOException("that file is no longer here");
                if (!said[3].isEmpty() && !said[3].equals(said[2])) Files.copy(from.toPath(), Figures.place(on, said[1], said[3]).toPath(), StandardCopyOption.REPLACE_EXISTING);
                android.graphics.BitmapFactory.Options seen = new android.graphics.BitmapFactory.Options();
                seen.inJustDecodeBounds = true;
                android.graphics.BitmapFactory.decodeFile(from.getPath(), seen);
                String kind = seen.outMimeType == null ? "" : seen.outMimeType;
                if (!said[6].isEmpty()) kind = Nib.draw(from, to, said[6].split("\n"), ENOUGH);
                else {
                    if (KEPT.contains(kind)) Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    if (!KEPT.contains(kind) || !fine(to, kind)) kind = shrink(on, Uri.fromFile(from), to);
                }
                if (to.length() > LARGEST) throw new IOException("that file is over " + LARGEST / 1_048_576 + " MB");
                pixels(ImageDecoder.createSource(to), "shot:" + id, false, Integer.parseInt(fit[0]), Integer.parseInt(fit[1]));
                kinds.put(id, kind);
                Shell.send(Shell.READY, id + "\n" + to.length() + "\n" + kind + "\n" + said[4]);
            } catch (IOException | RuntimeException bad) {
                Shell.send(Shell.READY, id + "\n0\n" + why(bad, "that file could not be read") + "\n");
            } finally { if (own != null) own.delete(); }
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

    private static boolean fine(File here, String kind) {
        boolean moves = kind.equals("image/gif") || kind.equals("image/webp");
        if (here.length() > (moves ? LARGEST : ENOUGH)) return false;
        android.graphics.BitmapFactory.Options said = new android.graphics.BitmapFactory.Options();
        said.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(here.getPath(), said);
        return moves || Math.max(said.outWidth, said.outHeight) <= EDGE;
    }

    private static String shrink(Context on, Uri from, File to) throws IOException {
        Bitmap all = ImageDecoder.decodeBitmap(ImageDecoder.createSource(on.getContentResolver(), from), (decoder, info, source) -> {
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            Size size = info.getSize();
            float k = Math.min(1f, EDGE / (float)Math.max(size.getWidth(), size.getHeight()));
            decoder.setTargetSize(Math.max(1, Math.round(size.getWidth() * k)), Math.max(1, Math.round(size.getHeight() * k)));
        });
        boolean webp = Build.VERSION.SDK_INT >= 30;
        try (OutputStream out = new FileOutputStream(to)) { all.compress(webp ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.JPEG, 88, out); }
        all.recycle();
        return webp ? "image/webp" : "image/jpeg";
    }

    private static Bitmap scaled(ImageDecoder.Source from, int[] whole, int w, int h, boolean partly) throws IOException {
        Bitmap seen = ImageDecoder.decodeBitmap(from, (decoder, info, source) -> {
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setTargetColorSpace(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB));
            if (partly) decoder.setOnPartialImageListener(cut -> true);
            Size size = info.getSize();
            whole[0] = size.getWidth();
            whole[1] = size.getHeight();
            float k = Math.min(1f, Math.min(w / (float)whole[0], h / (float)whole[1]));
            decoder.setTargetSize(Math.max(1, Math.round(whole[0] * k)), Math.max(1, Math.round(whole[1] * k)));
        });
        if (seen.getConfig() == Bitmap.Config.ARGB_8888) return seen;
        Bitmap plain = seen.copy(Bitmap.Config.ARGB_8888, false);
        seen.recycle();
        if (plain == null) throw new IOException("no plain colours");
        return plain;
    }

    static void pixels(ImageDecoder.Source from, String key, boolean big, int w, int h) throws IOException {
        int[] whole = new int[2];
        Bitmap seen = scaled(from, whole, w, h, false);
        tell(seen, key, big ? 1 : 0, whole[0], whole[1]);
        seen.recycle();
    }

    static void peek(File part, String key, int w, int h) throws IOException {
        int[] whole = new int[2];
        Bitmap seen = scaled(ImageDecoder.createSource(part), whole, w, h, true);
        tell(seen, key, 2, whole[0], whole[1]);
        seen.recycle();
    }

    static void tell(Bitmap seen, String key, int kind, int fullWidth, int fullHeight) {
        byte[] name = key.getBytes(StandardCharsets.UTF_8);
        int w = seen.getWidth(), h = seen.getHeight();
        ByteBuffer out = ByteBuffer.allocate(21 + name.length + w * h * 4).order(ByteOrder.LITTLE_ENDIAN);
        out.put((byte)kind).putInt(w).putInt(h).putInt(fullWidth).putInt(fullHeight).putInt(name.length).put(name);
        seen.copyPixelsToBuffer(ByteBuffer.wrap(out.array(), 21 + name.length, w * h * 4));
        if (seen.hasAlpha() && seen.isPremultiplied()) straight(out.array(), 21 + name.length);
        Shell.send(Shell.PIXELS, out.array());
    }

    static void straight(byte[] px, int from) {
        for (int i = from; i + 3 < px.length; i += 4) {
            int a = px[i + 3] & 255;
            if (a == 0 || a == 255) continue;
            for (int c = 0; c < 3; c++) px[i + c] = (byte)Math.min(255, ((px[i + c] & 255) * 255 + a / 2) / a);
        }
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
        String room = parts[0].substring(1), url = parts[2].startsWith("web:") ? parts[2].substring(4) : parts[2];
        long began = System.currentTimeMillis();
        looks.execute(() -> {
            try {
                File here;
                if (url.startsWith("shot:")) here = shot(on, Long.parseLong(url.substring(5)));
                else {
                    here = Figures.place(on, room, parts[1].replace('\u0001', '\n'));
                    if (here.length() > 0) here.setLastModified(began);
                    else if (url.isEmpty()) throw new IOException("not here");
                    else Figures.load(url, !parts[2].startsWith("web:"), false, here, "", began, null, RAW);
                }
                pixels(ImageDecoder.createSource(here), parts[1], big, w, h);
            } catch (OutOfMemoryError full) {
                Report.add("no memory for a picture, " + w + " by " + h);
                lost(parts[1], big);
            } catch (IOException | RuntimeException bad) { lost(parts[1], big); }
        });
    }

    static void upload(Context on, long id, String asked) {
        if (on == null) return;
        String[] said = asked.split("\n", 3);
        ups.execute(() -> {
            String why = "t3 code could not be reached to upload it";
            boolean passing = true;
            try {
                File from = shot(on, id);
                HttpURLConnection c = (HttpURLConnection)new URL(said[0]).openConnection();
                c.setConnectTimeout(REACH);
                c.setReadTimeout(PATIENCE);
                c.setInstanceFollowRedirects(false);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(from.length());
                c.setRequestProperty("Content-Type", kinds.getOrDefault(id, "application/octet-stream"));
                try (OutputStream out = c.getOutputStream()) { Files.copy(from.toPath(), out); }
                int status = c.getResponseCode();
                InputStream rest = status < 400 ? c.getInputStream() : c.getErrorStream();
                if (rest != null) rest.close();
                why = status / 100 == 2 ? "" : "t3 code would not take it (" + status + ")";
                passing = status == 404 || status == 408 || status == 429 || status >= 500;
                if (why.isEmpty() && KEPT.contains(kinds.getOrDefault(id, ""))) Files.copy(from.toPath(), Figures.place(on, said[1], said[2]).toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException | RuntimeException bad) { Report.add("picture not uploaded: " + bad.getClass().getSimpleName()); }
            Shell.send(Shell.PUT, id + "\n" + why + "\n" + (passing ? "1" : "0"));
        });
    }

    static void forget(Context on, long id, String ids) {
        if (id == 0) {
            for (String token : ids.split(" ")) picked.take(token);
            return;
        }
        kinds.remove(id);
        if (on != null) hands.execute(() -> shot(on, id).delete());
    }

    private static long size(File at) {
        File[] all = at.listFiles();
        if (all == null) return at.length();
        long n = 0;
        for (File one : all) n += size(one);
        return n;
    }

    private static void trim(Context on) {
        File[] all = Attic.room(on).listFiles((room, name) -> name.startsWith("seen-") || name.startsWith("plate-") || name.startsWith("sheet-"));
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
            File[] all = clear ? Attic.room(on).listFiles((room, name) -> name.startsWith("seen-") || name.startsWith("icon-") || name.startsWith("plate-") || name.startsWith("sheet-") || name.equals("copied.png") || name.startsWith("file-") || name.equals("picture.png")) : null;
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
                File to = Shares.fresh(Attic.room(on), name);
                Files.write(to.toPath(), asked.substring(cut + 1).getBytes(StandardCharsets.UTF_8));
                hand(on, Attic.uri(to), Figures.kind(name));
            } catch (IOException failed) { Shell.send(Shell.KEPT, "\nthat file couldn’t be shared"); }
        });
    }

    static void hand(MainActivity on, Uri uri, String kind) {
        Intent send = new Intent(Intent.ACTION_SEND).setType(kind).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(null, uri));
        on.runOnUiThread(() -> Shell.offer(on, send));
    }

    static void share(MainActivity on, String asked) {
        String[] parts = asked.split("\n", 2);
        if (parts.length != 2) return;
        File from = Shares.picture(Attic.room(on), parts[0], parts[1]);
        hands.execute(() -> {
            try {
                File to = Shares.fresh(Attic.room(on), "picture.png");
                Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
                hand(on, Attic.uri(to), "image/*");
            } catch (IOException failed) { Shell.send(Shell.KEPT, "\nthat picture couldn’t be shared"); }
        });
    }
}
