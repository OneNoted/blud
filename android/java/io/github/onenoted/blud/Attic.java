package io.github.onenoted.blud;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

public final class Attic extends ContentProvider {
    static String name(Context on) { return on.getPackageName() + ".attic"; }

    static File room(Context on) {
        File room = new File(on.getCacheDir(), "attic");
        room.mkdirs();
        return room;
    }

    static Uri uri(File file) { return new Uri.Builder().scheme("content").authority(name(Core.on)).appendPath(file.getName()).build(); }

    static Uri download(File file) { return uri(file).buildUpon().appendQueryParameter("download", "1").build(); }

    private File find(Uri uri) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (uri.getPathSegments().size() != 1 || name == null || name.contains("/") || name.startsWith(".")) throw new FileNotFoundException();
        if ("1".equals(uri.getQueryParameter("download"))) return new File(getContext().getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), name);
        return new File(room(getContext()), name);
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(find(uri), ParcelFileDescriptor.parseMode(mode));
    }

    @Override public Cursor query(Uri uri, String[] want, String where, String[] with, String order) {
        MatrixCursor out = new MatrixCursor(new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE });
        try { out.addRow(new Object[] { Shares.label(String.valueOf(uri.getLastPathSegment())), find(uri).length() }); } catch (FileNotFoundException ignored) { }
        return out;
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { 
        String name = String.valueOf(uri.getLastPathSegment());
        return uri.getQueryParameter("download") != null || name.startsWith("file-") ? Figures.kind(name) : name.endsWith(".png") ? "image/png" : "image/jpeg";
    }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String where, String[] with) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String where, String[] with) { return 0; }
}
