package io.github.onenoted.blud;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.webkit.MimeTypeMap;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Locale;

final class Downloads {
    private static final HashMap<Long, Downloads> open = new HashMap<>();
    private final ContentResolver resolver = Core.on.getContentResolver();
    private final Uri uri;
    private OutputStream out;
    private long size;

    private Downloads(String name) throws IOException {
        ContentValues meta = new ContentValues();
        meta.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        String suffix = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(suffix);
        meta.put(MediaStore.MediaColumns.MIME_TYPE, type == null ? "application/octet-stream" : type);
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            meta.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/blud");
            meta.put(MediaStore.MediaColumns.IS_PENDING, 1);
            uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, meta);
        } else {
            java.io.File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!dir.exists() && !dir.mkdirs()) throw new IOException();
            java.io.File made = Shares.fresh(dir, new java.io.File(name).getName());
            meta.put(MediaStore.MediaColumns.DATA, made.getPath());
            uri = resolver.insert(MediaStore.Files.getContentUri("external"), meta);
        }
        if (uri == null) throw new IOException();
    }

    private static void drop(long id) {
        Downloads file = open.remove(id);
        if (file == null) return;
        try { if (file.out != null) file.out.close(); } catch (IOException ignored) {}
        try { file.resolver.delete(file.uri, null, null); } catch (RuntimeException ignored) {}
    }

    static byte[] write(int code, long id, byte[] bytes) {
        try {
            if (code == 23) { drop(id); return null; }
            if (code == 20) {
                drop(id);
                if (android.os.Build.VERSION.SDK_INT <= 28 && Core.on.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    Shell.ui(107, 0, "");
                    return null;
                }
                Downloads file = new Downloads(Shell.text(bytes));
                open.put(id, file);
                file.out = file.resolver.openOutputStream(file.uri, "w");
                if (file.out == null) throw new IOException();
                return new byte[]{1};
            }
            Downloads file = open.get(id);
            if (file == null) return null;
            if (code == 21) {
                file.out.write(bytes);
                file.size += bytes.length;
                return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(file.size).array();
            }
            file.out.close();
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                ContentValues meta = new ContentValues();
                meta.put(MediaStore.MediaColumns.IS_PENDING, 0);
                if (file.resolver.update(file.uri, meta, null, null) != 1) throw new IOException();
            }
            open.remove(id);
            Shell.ui(105, 0, file.uri.toString());
            return Shell.bytes(file.uri.toString());
        } catch (RuntimeException | IOException error) {
            drop(id);
            return null;
        }
    }

    static void show(Blud on, String path) {
        Uri uri = Uri.parse(path);
        if (!"content".equals(uri.getScheme()) || !"media".equals(uri.getAuthority())) return;
        try {
            Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, on.getContentResolver().getType(uri))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            on.startActivity(Intent.createChooser(view, "Open saved file"));
        } catch (RuntimeException missing) { Shell.send(Shell.STORAGE, "Cannot open the saved file"); }
    }
}
