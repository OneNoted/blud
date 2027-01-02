package io.github.onenoted.blud;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.UUID;

public final class SharedFiles extends ContentProvider {
    private static volatile Clip latest, document;
    private static final String SHOTS = "shots";

    private static final class Clip {
        final Uri uri;
        final byte[] data;
        final ParcelFileDescriptor file;
        final String type, name;

        Clip(Blud on, byte[] data, ParcelFileDescriptor file, String type, String name) {
            uri = Uri.parse("content://" + on.getPackageName() + ".pictures/" + UUID.randomUUID());
            this.data = data;
            this.file = file;
            this.type = type;
            this.name = name;
        }
    }

    private static Clip find(Uri uri) {
        Clip a = latest, b = document;
        if (a != null && a.uri.equals(uri)) return a;
        return b != null && b.uri.equals(uri) ? b : null;
    }

    private static void release(Clip old) {
        if (old == null || document != old) return;
        document = null;
        if (old.file == null) return;
        try { old.file.close(); } catch (IOException ignored) {}
    }

    static void open(Blud on, String key) {
        Shell.art.execute(() -> {
            File tmp = null;
            try {
                tmp = on.media.copy(key);
                ParcelFileDescriptor file = ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY);
                Clip next = new Clip(on, null, file, "application/pdf", "Document.pdf");
                on.runOnUiThread(() -> view(on, next));
            } catch (IOException failed) { Shell.send(Shell.STORAGE, "Cannot open this document"); }
            finally { if (tmp != null) tmp.delete(); }
        });
    }

    static void picture(Blud on, byte[] png) {
        if (png == null || png.length == 0) { on.note("Could not open this picture"); return; }
        view(on, new Clip(on, png, null, "image/png", "Picture.png"));
    }

    private static void view(Blud on, Clip next) {
        release(document);
        document = next;
        if (on.isDestroyed() || on.isFinishing()) { release(next); return; }
        try {
            on.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(next.uri, next.type)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            on.view.postDelayed(() -> release(next), 120000);
        } catch (RuntimeException unavailable) {
            release(next);
            on.note("No app could open this file");
        }
    }

    static Uri shot(Blud on) {
        File dir = new File(on.getCacheDir(), SHOTS);
        File[] old = dir.listFiles();
        if (old != null) for (File file : old) if (System.currentTimeMillis() - file.lastModified() > 3600000) file.delete();
        String name = UUID.randomUUID().toString();
        try { if (!dir.isDirectory() && !dir.mkdirs() || !new File(dir, name).createNewFile()) return null; }
        catch (IOException full) { return null; }
        return Uri.parse("content://" + on.getPackageName() + ".pictures/" + SHOTS + "/" + name);
    }

    private File shot(Uri uri) {
        java.util.List<String> path = uri.getPathSegments();
        if (path.size() != 2 || !SHOTS.equals(path.get(0))) return null;
        try { return new File(new File(getContext().getCacheDir(), SHOTS), UUID.fromString(path.get(1)).toString()); }
        catch (IllegalArgumentException other) { return null; }
    }

    static boolean copy(Blud on, byte[] png) {
        if (png == null || png.length == 0 || png.length > 32*1024*1024) return false;
        Clip next = new Clip(on, png, null, "image/png", "Picture.png");
        try {
            latest = next;
            on.getSystemService(ClipboardManager.class).setPrimaryClip(new ClipData("Picture", new String[]{next.type}, new ClipData.Item(next.uri)));
            Uri uri = next.uri;
            on.view.postDelayed(() -> {
                if (latest != null && latest.uri.equals(uri)) latest = null;
            }, 600000);
            return true;
        } catch (RuntimeException failed) { latest = null; return false; }
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) {
        if (shot(uri) != null) return "image/jpeg";
        Clip clip = find(uri); return clip == null ? null : clip.type;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File photo = shot(uri);
        if (photo != null) return ParcelFileDescriptor.open(photo, ParcelFileDescriptor.parseMode(mode));
        Clip clip = find(uri);
        if (!"r".equals(mode) || clip == null) throw new FileNotFoundException();
        if (clip.file != null) {
            try { return clip.file.dup(); }
            catch (IOException failed) { throw new FileNotFoundException(); }
        }
        return openPipeHelper(uri, clip.type, null, clip.data, (file, source, type, options, bytes) -> {
            try (var out = new ParcelFileDescriptor.AutoCloseOutputStream(file)) { out.write(bytes); }
            catch (IOException ignored) {}
        });
    }

    @Override public Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) {
        File photo = shot(uri);
        Clip clip = find(uri);
        if (clip == null && photo == null) return null;
        if (columns == null) columns = new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor out = new MatrixCursor(columns);
        MatrixCursor.RowBuilder row = out.newRow();
        for (String column : columns) {
            if (OpenableColumns.DISPLAY_NAME.equals(column)) row.add(photo != null ? "Photo.jpg" : clip.name);
            else if (OpenableColumns.SIZE.equals(column)) row.add(photo != null ? photo.length() : clip.file == null ? clip.data.length : clip.file.getStatSize());
            else row.add(null);
        }
        return out;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
}
