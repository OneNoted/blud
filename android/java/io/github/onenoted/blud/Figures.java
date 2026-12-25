package io.github.onenoted.blud;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Base64;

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
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;

final class Figures {
    private static final int PATIENCE = 20_000, WORDS_MOST = 1_000_000;
    private static final long RAW = 67_108_864;

    private static final class Bad extends IOException {
        final boolean odd, passing;
        Bad(String why, boolean odd) { this(why, odd, false); }
        Bad(String why, boolean odd, boolean passing) {
            super(why);
            this.odd = odd;
            this.passing = passing;
        }
    }

    static String mark(String words) {
        try {
            StringBuilder out = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(words.getBytes(StandardCharsets.UTF_8))) out.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
            return out.substring(0, 40);
        } catch (NoSuchAlgorithmException never) { throw new IllegalStateException(never); }
    }

    static void fetch(Context on, int w, int h, String asked) {
        String[] parts = asked.split("\n", 5);
        if (on == null || parts.length < 5) return;
        boolean big = parts[0].charAt(0) == '1', quiet = parts[0].charAt(1) == '1';
        String room = parts[0].substring(2), key = parts[1], from = key.replace('\u0001', '\n'), mark = parts[3], at = parts[4];
        boolean words = from.startsWith("words\n"), take = from.startsWith("take\n");
        (words || take ? Media.hands : Media.looks).execute(() -> {
            try {
                boolean own = at.startsWith("/") || at.isEmpty();
                File here = new File(Attic.room(on), "seen-" + mark(own ? room + strip(from) : at)), known = new File(here.getPath() + ".mark");
                boolean kept = here.length() > 0, same = kept && (mark.isEmpty() ? !strip(from).startsWith("file\n") : mark.equals(said(known)));
                if (at.isEmpty() && !kept) {
                    lost(key, big, false, false, "");
                    return;
                }
                if (!at.isEmpty() && !(same && !words)) {
                    load(own ? parts[2] + at : at, own, here);
                    if (own && !words && !mark.isEmpty()) Files.write(known.toPath(), mark.getBytes(StandardCharsets.UTF_8));
                } else {
                    here.setLastModified(System.currentTimeMillis());
                    if (quiet) return;
                }
                if (words) {
                    if (here.length() > WORDS_MOST) throw new Bad("it is too long to read here", false);
                    byte[] all = Files.readAllBytes(here.toPath());
                    here.delete();
                    told(key, all);
                } else if (take) {
                    String[] said = from.split("\n", 4);
                    if (said[1].equals("keep")) save(on, said[2], here); else if (said[1].equals("share")) share(on, said[2], here); else copy(on, here);
                    told(key, new byte[0]);
                } else {
                    if (big) Media.last = here;
                    try { Media.pixels(ImageDecoder.createSource(here), "fig:" + key, big, w, h); } catch (ImageDecoder.DecodeException odd) {
                        here.delete();
                        throw new Bad("blud can't read this kind of picture", true);
                    }
                }
            } catch (OutOfMemoryError full) {
                Report.add("no memory for a picture, " + w + " by " + h);
                lost(key, big, false, true, "this phone is short of memory");
            } catch (Bad bad) { lost(key, big, bad.odd, bad.passing, bad.getMessage()); } catch (IOException | RuntimeException bad) { lost(key, big, false, true, at.startsWith("/") ? "t3 code did not send it" : "the web address did not answer"); }
        });
    }

    private static String said(File from) {
        try { return new String(Files.readAllBytes(from.toPath()), StandardCharsets.UTF_8); } catch (IOException none) { return ""; }
    }

    private static String strip(String key) {
        String[] parts = key.split("\n", 4);
        return key.startsWith("take\n") && parts.length == 4 ? parts[3].substring(parts[3].indexOf('\n') + 1) : key;
    }

    private static void lost(String key, boolean big, boolean odd, boolean passing, String why) { Shell.send(Shell.FIGURE_LOST, (big ? "1" : "0") + (odd ? "1" : "0") + (passing ? "1" : "0") + "\n" + key + "\n" + why); }

    private static void told(String key, byte[] all) {
        byte[] name = key.getBytes(StandardCharsets.UTF_8);
        Shell.send(Shell.FIGURE_BYTES, ByteBuffer.allocate(4 + name.length + all.length).order(ByteOrder.LITTLE_ENDIAN).putInt(name.length).put(name).put(all).array());
    }

    private static void load(String at, boolean own, File to) throws IOException {
        if (at.startsWith("data:")) {
            int comma = at.indexOf(',');
            if (comma < 0) throw new Bad("this picture is damaged", false);
            if (!at.substring(0, comma).contains("base64")) throw new Bad("blud can't read this kind of picture", true);
            try { Files.write(to.toPath(), Base64.decode(at.substring(comma + 1), Base64.DEFAULT)); } catch (IllegalArgumentException bad) { throw new Bad("this picture is damaged", false); }
            return;
        }
        if (!own && !Web.outside(Uri.parse(at))) throw new Bad("blud does not open addresses inside your network for an agent", false);
        HttpURLConnection c = (HttpURLConnection)new URL(at).openConnection();
        c.setConnectTimeout(PATIENCE);
        c.setReadTimeout(PATIENCE);
        c.setInstanceFollowRedirects(false);
        File part = new File(to.getPath() + "." + Thread.currentThread().getId() + ".part");
        try {
            int status = c.getResponseCode();
            if (status == 404 || status == 410) throw new Bad(own ? "the file is not there" : "there is nothing at its address", false);
            if (status != 200) throw new Bad(status / 100 == 3 ? "its address leads somewhere else" : "it was refused (" + status + ")", false, status == 401 || status == 403 || status == 408 || status == 429 || status >= 500);
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                byte[] some = new byte[65_536];
                long all = 0;
                for (int n; (n = in.read(some)) >= 0; ) {
                    if ((all += n) > RAW) throw new Bad("the file is too large", false);
                    out.write(some, 0, n);
                }
            }
            Files.move(part.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException bad) {
            c.disconnect();
            throw bad;
        } finally { part.delete(); }
    }

    static String named(String name, File what) {
        String safe = name.replaceAll("[/\\\\\\p{Cntrl}]", "_");
        android.graphics.BitmapFactory.Options seen = new android.graphics.BitmapFactory.Options();
        seen.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(what.getPath(), seen);
        String end = seen.outMimeType == null ? null : android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(seen.outMimeType);
        return end == null || kind(safe).equals(seen.outMimeType) ? safe : safe + "." + end;
    }

    static String kind(String name) {
        int dot = name.lastIndexOf('.');
        String known = dot < 0 ? null : android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT));
        return known == null ? "text/plain" : known;
    }

    private static void share(Context on, String name, File from) throws IOException {
        String safe = named(name, from);
        File to = new File(Attic.room(on), "file-" + safe);
        Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        if (on instanceof MainActivity) Media.hand((MainActivity)on, Attic.uri(to), kind(safe));
    }

    private static void copy(Context on, File from) throws IOException {
        Bitmap seen = ImageDecoder.decodeBitmap(ImageDecoder.createSource(from), (decoder, info, source) -> decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE));
        copy(on, seen);
        seen.recycle();
    }

    static void copy(Context on, Bitmap seen) throws IOException {
        File to = new File(Attic.room(on), "copied.png");
        try (OutputStream out = new FileOutputStream(to)) { seen.compress(Bitmap.CompressFormat.PNG, 100, out); }
        on.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newUri(on.getContentResolver(), "picture", Attic.uri(to)));
    }

    static void save(Context on, String name, File from) throws IOException {
        String safe = named(name, from);
        if (Build.VERSION.SDK_INT < 29) {
            Files.copy(from.toPath(), new File(on.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), safe).toPath(), StandardCopyOption.REPLACE_EXISTING);
            return;
        }
        ContentValues said = new ContentValues();
        said.put(MediaStore.Downloads.DISPLAY_NAME, safe);
        said.put(MediaStore.Downloads.MIME_TYPE, kind(safe));
        Uri to = on.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, said);
        if (to == null) throw new Bad("it could not be saved on this phone", false);
        try (OutputStream out = on.getContentResolver().openOutputStream(to)) { Files.copy(from.toPath(), out); } catch (IOException full) {
            on.getContentResolver().delete(to, null, null);
            throw new Bad("it could not be saved on this phone", false);
        }
    }

    static void poster(Context on, int wide, String asked) {
        String[] parts = asked.split("\n", 2);
        if (on == null || parts.length < 2) return;
        Media.hands.execute(() -> {
            MediaMetadataRetriever film = new MediaMetadataRetriever();
            try {
                film.setDataSource(parts[1], new HashMap<>());
                long length = number(film, MediaMetadataRetriever.METADATA_KEY_DURATION);
                int w = (int)number(film, MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH), h = (int)number(film, MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
                if (number(film, MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0) {
                    int turned = w;
                    w = h;
                    h = turned;
                }
                Shell.send(Shell.FIGURE_SAYS, parts[0] + "\n{\"blud\":\"loaded\",\"ratio\":" + (w > 0 ? h / (double)w : 0) + ",\"w\":" + w + ",\"h\":" + h + ",\"long\":" + length / 1000.0 + "}");
                if (w <= 0 || h <= 0) return;
                int tall = Math.max(1, Math.round(wide * (h / (float)w)));
                Bitmap first = Build.VERSION.SDK_INT >= 27 ? film.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, wide, tall) : film.getFrameAtTime(0);
                if (first == null) return;
                Bitmap plain = first.getConfig() == Bitmap.Config.ARGB_8888 ? first : first.copy(Bitmap.Config.ARGB_8888, false);
                Media.tell(plain, "web:" + parts[0], false, w, h);
            } catch (RuntimeException unread) {
                Report.add("no poster: " + unread.getClass().getSimpleName());
            } finally { try { film.release(); } catch (IOException | RuntimeException ignored) { } }
        });
    }

    private static long number(MediaMetadataRetriever film, int what) {
        try { return Long.parseLong(film.extractMetadata(what)); } catch (NumberFormatException none) { return 0; }
    }
}
