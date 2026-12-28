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
import android.os.SystemClock;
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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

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

    private static final String ICON = "words\nicon\n", KEPT = "words\nkept\n";
    private static final long FRESH = 600_000;
    private static final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Integer> turns = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, HttpURLConnection> lines = new ConcurrentHashMap<>();
    private static final ExecutorService snips = Executors.newSingleThreadExecutor(), peeks = Executors.newSingleThreadExecutor();

    private static final class Halted extends IOException { }

    private static final class Watch {
        final String key;
        final int turn, w, h;
        final long began = SystemClock.uptimeMillis();
        final AtomicBoolean peeks = new AtomicBoolean();
        long told = began + 150, seen = began, shown;

        Watch(String key, int w, int h) {
            this.key = key;
            this.w = w;
            this.h = h;
            turn = turns.merge(key, 1, Integer::sum);
        }

        void stands() throws Halted { if (turns.getOrDefault(key, 0) != turn) throw new Halted(); }

        void got(File part, long all, long total) throws Halted {
            stands();
            long now = SystemClock.uptimeMillis();
            if (total <= 0 || now - told < 250) return;
            told = now;
            Shell.send(Shell.FIGURE_GOT, key + "\n" + all + "\n" + total);
            if (now - seen < 700 || all - shown < Math.max(total / 8, 49_152) || total - all < total / 12 || !peeks.compareAndSet(false, true)) return;
            seen = now;
            shown = all;
            Figures.peeks.execute(() -> {
                try { if (turns.getOrDefault(key, 0) == turn) Media.peek(part, "fig:" + key, w, h); } catch (IOException | RuntimeException | OutOfMemoryError unread) { shown = Long.MAX_VALUE / 2; } finally { peeks.set(false); }
            });
        }
    }

    static void halt(String key) {
        turns.merge(key, 1, Integer::sum);
        HttpURLConnection line = lines.remove(key);
        if (line != null) snips.execute(line::disconnect);
    }

    static File place(Context on, String room, String from) { return new File(Attic.room(on), "seen-" + mark(from.startsWith("https://") || from.startsWith("http://") ? from : room + from)); }

    static void fetch(Context on, int w, int h, String asked) {
        String[] parts = asked.split("\n", 5);
        if (on == null || parts.length < 5) return;
        boolean big = parts[0].charAt(0) == '1', quiet = parts[0].charAt(1) == '1';
        String room = parts[0].substring(2), key = parts[1], from = key.replace('\u0001', '\n'), at = parts[4], mark = at.isEmpty() ? "" : parts[3], was = at.isEmpty() ? parts[3] : "";
        boolean words = from.startsWith("words\n"), take = from.startsWith("take\n"), own = at.startsWith("/");
        String url = own ? parts[2] + at : at;
        if (from.startsWith(ICON) || from.startsWith(KEPT)) {
            Media.looks.execute(() -> icon(on, room, key, from.replace(KEPT, ICON), at, url));
            return;
        }
        Watch watch = big || quiet || words || take ? null : new Watch(key, w, h);
        long began = System.currentTimeMillis();
        (words || take ? Media.hands : Media.looks).execute(() -> {
            try {
                if (watch != null) watch.stands();
                File here = place(on, room, strip(from)), mine = was.isEmpty() ? null : place(on, room, was);
                if (mine != null && here.length() == 0 && mine.length() > 0) Files.move(mine.toPath(), here.toPath(), StandardCopyOption.REPLACE_EXISTING);
                boolean kept = here.length() > 0, same = kept && (mark.isEmpty() ? !strip(from).startsWith("file\n") : mark.equals(said(marked(here))));
                if (at.isEmpty() && !kept) {
                    lost(key, big, false, false, "");
                    return;
                }
                if (!at.isEmpty() && (words || !same)) load(url, own, own && (!mark.isEmpty() || !strip(from).startsWith("file\n")), here, mark, began, watch);
                else {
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
            } catch (Halted stopped) { return; } catch (OutOfMemoryError full) {
                Report.add("no memory for a picture, " + w + " by " + h);
                lost(key, big, false, true, "this phone is short of memory");
            } catch (Bad bad) { lost(key, big, bad.odd, bad.passing, bad.getMessage()); } catch (IOException | RuntimeException bad) {
                if (watch != null && turns.getOrDefault(key, 0) != watch.turn) return;
                Report.add("picture not loaded, " + (at.isEmpty() ? "from this phone" : own ? "from the computer" : "from the web") + ": " + bad.getClass().getSimpleName() + " " + String.valueOf(bad.getMessage()).replaceAll("https?://\\S+", "address"));
                lost(key, big, false, true, at.isEmpty() || own ? "t3 code did not send it" : "the web address did not answer");
            }
        });
    }

    private static File marked(File here) { return new File(here.getPath() + ".mark"); }

    private static void icon(Context on, String room, String key, String from, String at, String url) {
        File here = new File(Attic.room(on), "icon-" + mark(room + from));
        byte[] had = null;
        try {
            if (here.length() > 0) {
                had = Files.readAllBytes(here.toPath());
                told(key, had);
                if (System.currentTimeMillis() < here.lastModified() + FRESH) return;
            }
            if (at.isEmpty()) return;
            File fresh = new File(here.getPath() + ".new");
            load(url, at.startsWith("/"), false, fresh, "", System.currentTimeMillis(), null);
            byte[] all = Files.readAllBytes(fresh.toPath());
            Files.move(fresh.toPath(), here.toPath(), StandardCopyOption.REPLACE_EXISTING);
            if (had == null || !java.util.Arrays.equals(had, all)) told(key, all);
        } catch (Bad bad) { if (had == null) lost(key, true, false, bad.passing, bad.getMessage()); } catch (IOException | RuntimeException bad) { if (had == null) lost(key, true, false, true, "t3 code did not send it"); }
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

    static void load(String at, boolean own, boolean keeps, File to, String mark, long began, Watch watch) throws IOException {
        synchronized (locks.computeIfAbsent(to.getPath(), path -> new Object())) {
            if (to.length() > 0 && to.lastModified() >= began && mark.equals(said(marked(to)))) return;
            if (at.startsWith("data:")) unpack(at, to);
            else if (!own && !at.startsWith("https://") && !at.startsWith("http://")) throw new Bad("there is nothing at its address", false);
            else pull(at, own, keeps, to, mark, watch);
            if (!mark.isEmpty()) Files.write(marked(to).toPath(), mark.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void unpack(String at, File to) throws IOException {
        int comma = at.indexOf(',');
        if (comma < 0) throw new Bad("this picture is damaged", false);
        if (!at.substring(0, comma).contains("base64")) throw new Bad("blud can't read this kind of picture", true);
        try { Files.write(to.toPath(), Base64.decode(at.substring(comma + 1), Base64.DEFAULT)); } catch (IllegalArgumentException bad) { throw new Bad("this picture is damaged", false); }
    }

    private static void pull(String at, boolean own, boolean keeps, File to, String mark, Watch watch) throws IOException {
        if (!own && !Web.outside(Uri.parse(at))) throw new Bad("blud does not open addresses inside your network for an agent", false);
        File part = new File(to.getPath() + "." + (keeps ? mark(mark).substring(0, 8) : "once") + ".part");
        long had = keeps ? part.length() : 0;
        HttpURLConnection c = (HttpURLConnection)new URL(at).openConnection();
        c.setConnectTimeout(PATIENCE);
        c.setReadTimeout(PATIENCE);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept-Encoding", "identity");
        if (had > 0) c.setRequestProperty("Range", "bytes=" + had + "-");
        if (watch != null) lines.put(watch.key, c);
        try {
            int status = c.getResponseCode();
            if (watch != null) watch.stands();
            if (status == 404 || status == 410) throw new Bad(own ? "the file is not there" : "there is nothing at its address", false);
            if (status == 416) {
                part.delete();
                throw new Bad("t3 code did not send it", false, true);
            }
            if (status != 200 && status != 206) throw new Bad(status / 100 == 3 ? "its address leads somewhere else" : "it was refused (" + status + ")", false, status == 401 || status == 403 || status == 408 || status == 429 || status >= 500);
            boolean on = status == 206 && String.valueOf(c.getHeaderField("Content-Range")).startsWith("bytes " + had + "-");
            if (!on) had = 0;
            long all = had, total = c.getContentLengthLong() < 0 ? -1 : had + c.getContentLengthLong();
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part, on)) {
                byte[] some = new byte[65_536];
                for (int n; (n = in.read(some)) >= 0; ) {
                    if ((all += n) > RAW) throw new Bad("the file is too large", false);
                    out.write(some, 0, n);
                    if (watch != null) watch.got(part, all, total);
                }
            }
            if (total >= 0 && all != total) throw new IOException("cut short");
            Files.move(part.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException bad) {
            c.disconnect();
            if (!keeps || (bad instanceof Bad && !((Bad)bad).passing)) part.delete();
            if (watch != null) watch.stands();
            throw bad;
        } finally {
            if (watch != null) lines.remove(watch.key, c);
        }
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
                Media.tell(plain, "web:" + parts[0], 0, w, h);
            } catch (RuntimeException unread) {
                Report.add("no poster: " + unread.getClass().getSimpleName());
            } finally { try { film.release(); } catch (IOException | RuntimeException ignored) { } }
        });
    }

    private static long number(MediaMetadataRetriever film, int what) {
        try { return Long.parseLong(film.extractMetadata(what)); } catch (NumberFormatException none) { return 0; }
    }
}
