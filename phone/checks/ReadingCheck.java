package io.github.onenoted.blud;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

final class ReadingCheck {
    private static final int WIDE = 1280, TALL = 960, STRIDE = 1344;
    private static final double[] grain = grain();

    private static double[] grain() {
        Random dice = new Random(7);
        double[] samples = new double[WIDE * TALL];
        for (int i = 0; i < samples.length; i++) samples[i] = dice.nextGaussian();
        return samples;
    }

    private static byte[] seen(List<String> rows, double side, double turn, double lean, double blur, boolean dark, int noise) {
        int n = rows.size();
        double cos = Math.cos(turn), sin = Math.sin(turn), unit = side / n;
        float[] sharp = new float[WIDE * TALL];
        for (int y = 0; y < TALL; y++) for (int x = 0; x < WIDE; x++) {
            double dx = x - WIDE / 2.0, dy = y - TALL / 2.0, far = 1 + lean * dx / WIDE;
            double u = (dx * cos + dy * sin) / far / unit + n / 2.0, v = (dy * cos - dx * sin) / far / unit + n / 2.0;
            boolean paper = u >= -4 && v >= -4 && u < n + 4 && v < n + 4;
            boolean ink = u >= 0 && v >= 0 && u < n && v < n && rows.get((int)v).charAt((int)u) == '#';
            sharp[y * WIDE + x] = !paper ? 60 : ink != dark ? 38 : 215;
        }
        int reach = (int)Math.round(blur);
        byte[] out = new byte[STRIDE * TALL];
        for (int y = 0; y < TALL; y++) {
            float sum = 0;
            for (int x = -reach; x < WIDE; x++) {
                if (x + reach < WIDE) sum += sharp[y * WIDE + x + reach];
                if (x - reach - 1 >= 0) sum -= sharp[y * WIDE + x - reach - 1];
                if (x >= 0) out[y * STRIDE + x] = (byte)Math.max(0, Math.min(255, sum / (2 * reach + 1) + grain[y * WIDE + x] * noise));
            }
        }
        return out;
    }

    private static void sees(String what, String text, byte[] light) {
        Reading reading = new Reading();
        String got = null;
        for (int n = 0; n < Reading.WAYS && got == null; n++) got = reading.read(light, STRIDE, WIDE, TALL);
        if (!text.equals(got)) throw new AssertionError(what + ": read " + (got == null ? "nothing" : "something else"));
    }

    private static void generated() throws Exception {
        String link = "blud://pair?id=tree&name=Tree&to=https%3A%2F%2Ftree.example#token=sample";
        var matrix = com.google.zxing.qrcode.encoder.Encoder.encode(link, com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M).getMatrix();
        List<String> rows = new java.util.ArrayList<>();
        for (int y = 0; y < matrix.getHeight(); y++) {
            StringBuilder row = new StringBuilder();
            for (int x = 0; x < matrix.getWidth(); x++) row.append(matrix.get(x, y) == 1 ? '#' : '.');
            rows.add(row.toString());
        }
        for (boolean inverted : new boolean[] {false, true}) {
            sees("distant", link, seen(rows, 120, 0.13, 0, 0, inverted, 3));
            sees("tilted", link, seen(rows, 390, 1.1, 0.5, 1, inverted, 5));
            sees("blurred", link, seen(rows, 510, 0.6, -0.15, 2, inverted, 10));
            byte[] bright = seen(rows, 320, -0.1, 0.2, 1, inverted, 5);
            for (int i = 0; i < bright.length; i++) bright[i] = (byte)(162 + (bright[i] & 255) / 3);
            sees("bright display", link, bright);
            byte[] small = seen(rows, 144, 0, 0, 0, inverted, 0);
            for (int y = 0; y < TALL; y++) {
                System.arraycopy(small, y * STRIDE + 482, small, y * STRIDE, WIDE - 482);
                java.util.Arrays.fill(small, y * STRIDE + WIDE - 482, y * STRIDE + WIDE, (byte)60);
            }
            sees("off centre", link, small);
        }
    }

    public static void main(String[] args) throws Exception {
        generated();
        int seen = 0;
        try (java.util.stream.Stream<Path> all = Files.list(Path.of(args[0]))) {
            for (Path one : all.sorted().toList()) {
                List<String> lines = Files.readAllLines(one), rows = lines.subList(1, lines.size());
                String text = lines.get(0), name = one.getFileName().toString();
                for (double side : new double[] { 300, 480, 640 }) sees(name + " " + side, text, seen(rows, side, 0, 0, 0, false, 0));
                for (int turn = 15; turn < 360; turn += 75) sees(name + " turned " + turn, text, seen(rows, 460, Math.toRadians(turn), 0, 1, false, 8));
                for (double lean : new double[] { -0.2, 0.2 }) sees(name + " leaning " + lean, text, seen(rows, 520, 0.1, lean, 1, false, 8));
                sees(name + " blurred", text, seen(rows, 520, 0.2, 0, 2, false, 14));
                sees(name + " light on dark", text, seen(rows, 480, 0.2, 0, 1, true, 8));
                seen++;
            }
        }
        Reading none = new Reading();
        if (seen < 3) throw new AssertionError("no codes to read");
        if (none.read(new byte[STRIDE * TALL], STRIDE, WIDE, TALL) != null) throw new AssertionError("read a black picture");
        System.out.println("reading: " + seen + " codes, straight, turned, leaning, blurred and light on dark");
    }
}
