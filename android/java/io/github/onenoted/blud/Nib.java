package io.github.onenoted.blud;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

final class Nib {
    private static float px(String tenths) { return Integer.parseInt(tenths) / 10f; }

    static String draw(File from, File to, String[] orders, long enough) throws IOException {
        String[] size = orders[0].split(" ");
        Bitmap all = ImageDecoder.decodeBitmap(ImageDecoder.createSource(from), (decoder, info, source) -> {
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setMutableRequired(true);
            decoder.setTargetSize(Integer.parseInt(size[0]), Integer.parseInt(size[1]));
        });
        Canvas on = new Canvas(all);
        Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeJoin(Paint.Join.ROUND);
        ink.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        for (int n = 1; n < orders.length; n++) order(on, ink, orders[n]);
        boolean lossless = Build.VERSION.SDK_INT >= 30;
        if (lossless) save(all, Bitmap.CompressFormat.WEBP_LOSSLESS, 60, to);
        if (!lossless || to.length() > enough) save(all, lossless ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.JPEG, 88, to);
        all.recycle();
        return lossless ? "image/webp" : "image/jpeg";
    }

    private static void save(Bitmap all, Bitmap.CompressFormat how, int quality, File to) throws IOException {
        try (OutputStream out = new FileOutputStream(to)) { all.compress(how, quality, out); }
    }

    private static void order(Canvas on, Paint ink, String said) {
        String[] w = said.split(" ", said.startsWith("W") ? 7 : 0);
        ink.setStyle(Paint.Style.FILL);
        if (w[0].equals("L")) {
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(px(w[1]));
            ink.setColor(Integer.parseInt(w[2]) | Integer.parseInt(w[3]) << 24);
            Path path = new Path();
            path.moveTo(px(w[4]), px(w[5]));
            for (int i = 6; i + 1 < w.length; i += 2) path.lineTo(px(w[i]), px(w[i + 1]));
            on.drawPath(path, ink);
            return;
        }
        float x = px(w[1]), y = px(w[2]), high = px(w[3]);
        if (w[0].equals("D")) {
            ink.setColor(Integer.parseInt(w[4]) | 0xff000000);
            on.drawCircle(x, y, high, ink);
            return;
        }
        boolean plate = !w[5].equals("-");
        ink.setTextSize(plate ? high * 0.56f : high);
        float wide = ink.measureText(w[6]), low = -ink.ascent() * 0.74f;
        if (plate) {
            ink.setColor(Integer.parseInt(w[5]) | 0xff000000);
            on.drawRoundRect(x, y, x + wide + high * 0.66f, y + high, high * 0.25f, high * 0.25f, ink);
        }
        ink.setColor(Integer.parseInt(w[4]) | 0xff000000);
        on.drawText(w[6], plate ? x + high * 0.33f : x - wide * 0.5f, plate ? y + (high + low) * 0.5f : y + low * 0.5f, ink);
    }
}
