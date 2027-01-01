package io.github.onenoted.blud;

import com.google.zxing.Binarizer;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import java.util.Map;

final class Reading {
    static final int WAYS = 6;
    private static final Map<DecodeHintType, Object> hard = Map.of(DecodeHintType.TRY_HARDER, Boolean.TRUE);
    private final QRCodeReader reader = new QRCodeReader();
    private byte[] small = new byte[0];
    private int way;

    String read(byte[] light, int stride, int wide, int tall) {
        int side = Math.min(wide, tall) & ~1, left = (wide - side) / 2, top = (tall - side) / 2;
        int now = way;
        LuminanceSource from = now < 4
            ? new PlanarYUVLuminanceSource(light, stride, tall, 0, 0, wide, tall, false)
            : half(light, stride, left, top, side / 2);
        if ((now & 1) != 0) from = from.invert();
        String found = look(now == 2 || now == 3 ? new GlobalHistogramBinarizer(from) : new HybridBinarizer(from));
        way = found == null ? (now + 1) % WAYS : now;
        return found;
    }

    private LuminanceSource half(byte[] light, int stride, int left, int top, int side) {
        if (small.length != side * side) small = new byte[side * side];
        for (int y = 0; y < side; y++) {
            int at = (top + y * 2) * stride + left;
            for (int x = 0; x < side; x++, at += 2) small[y * side + x] = (byte)(((light[at] & 255) + (light[at + 1] & 255) + (light[at + stride] & 255) + (light[at + stride + 1] & 255) + 2) >> 2);
        }
        return new PlanarYUVLuminanceSource(small, side, side, 0, 0, side, side, false);
    }

    void wipe() { java.util.Arrays.fill(small, (byte)0); }

    private String look(Binarizer from) {
        try { return reader.decode(new BinaryBitmap(from), hard).getText(); }
        catch (ReaderException | RuntimeException none) { return null; }
        finally { reader.reset(); }
    }
}
