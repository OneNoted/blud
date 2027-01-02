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
import java.util.Locale;

final class Downloads {
    static Uri create(String name) throws IOException {
        if (android.os.Build.VERSION.SDK_INT <= 28 && Core.on.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Shell.ui(107, 0, "");
            return null;
        }
        ContentResolver resolver = Core.on.getContentResolver();
        ContentValues meta = new ContentValues();
        meta.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        String suffix = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(suffix);
        meta.put(MediaStore.MediaColumns.MIME_TYPE, type == null ? "application/octet-stream" : type);
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            meta.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/blud");
            meta.put(MediaStore.MediaColumns.IS_PENDING, 1);
            return resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, meta);
        } else {
            java.io.File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!dir.exists() && !dir.mkdirs()) throw new IOException();
            java.io.File made = Shares.fresh(dir, new java.io.File(name).getName());
            meta.put(MediaStore.MediaColumns.DATA, made.getPath());
            return resolver.insert(MediaStore.Files.getContentUri("external"), meta);
        }
    }

    static OutputStream open(Uri uri) throws IOException {
        return Core.on.getContentResolver().openOutputStream(uri, "w");
    }

    static void discard(Uri uri) {
        Core.on.getContentResolver().delete(uri, null, null);
    }

    static String publish(Uri uri) throws IOException {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            ContentValues meta = new ContentValues();
            meta.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (Core.on.getContentResolver().update(uri, meta, null, null) != 1) throw new IOException();
        }
        return uri.toString();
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
