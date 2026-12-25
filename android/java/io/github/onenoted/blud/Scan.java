package io.github.onenoted.blud;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.nio.ByteBuffer;
import java.util.Arrays;

final class Scan extends FrameLayout implements TextureView.SurfaceTextureListener {
    static final int ASKED = 10;
    private static final int WIDE = 1280, TALL = 960;
    private static String words = "";
    private static boolean wanted;
    private static Scan shown;

    private final MainActivity on;
    private final TextureView sight;
    private final TextView line, leave;
    private final Reading reading = new Reading();
    private static Handler hand;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader frames;
    private Size size = new Size(WIDE, TALL);
    private int sensor = 90;
    private byte[] light = new byte[0];
    private volatile String last = "";
    private volatile int round;
    private boolean runs;

    static void open(MainActivity on, String says) {
        words = says;
        wanted = true;
        if (on.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) begin(on);
        else on.requestPermissions(new String[] { Manifest.permission.CAMERA }, ASKED);
    }

    static void answered(MainActivity on, boolean may) {
        if (!wanted) return;
        if (may) begin(on);
        else fails("refused");
    }

    private static void fails(String why) {
        wanted = false;
        shut();
        Shell.send(Shell.SCANNED, "-" + why);
    }

    private static void begin(MainActivity on) {
        if (shown != null) return;
        if (!on.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
            fails("none");
            return;
        }
        shown = new Scan(on);
        on.glass.addView(shown, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    static void close() {
        wanted = false;
        shut();
    }

    private static void shut() {
        Scan had = shown;
        shown = null;
        if (had == null) return;
        had.stop();
        ((FrameLayout)had.getParent()).removeView(had);
    }

    static void rest(boolean away) {
        if (shown == null) return;
        if (away) shown.stop();
        else shown.start();
    }

    static void say(String what) { if (shown != null) shown.line.setText(what); }

    private Scan(MainActivity on) {
        super(on);
        this.on = on;
        setBackgroundColor(Color.BLACK);
        setClickable(true);
        sight = new TextureView(on);
        sight.setSurfaceTextureListener(this);
        addView(sight, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(new Frame(on), new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        String[] said = words.split("\n");
        Typeface face = face(on);
        float unit = getResources().getDisplayMetrics().density;
        line = text(said[0], face, 17);
        addView(line, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP));
        TextView back = text(said.length > 1 ? said[1] : "cancel", face, 17);
        back.setMinHeight(Math.round(56 * unit));
        back.setClickable(true);
        back.setOnClickListener(pressed -> Shell.send(Shell.SCANNED, "-left"));
        addView(back, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        leave = back;
        clear();
    }

    @SuppressWarnings("deprecation")
    private void clear() {
        WindowInsets all = on.getWindow().getDecorView().getRootWindowInsets();
        float unit = getResources().getDisplayMetrics().density;
        int top = all == null ? 0 : all.getSystemWindowInsetTop(), low = all == null ? 0 : all.getSystemWindowInsetBottom(), side = Math.round(24 * unit);
        line.setPadding(side, top + Math.round(28 * unit), side, 0);
        leave.setPadding(Math.round(32 * unit), 0, Math.round(32 * unit), low + Math.round(20 * unit));
    }

    @Override protected void onSizeChanged(int wide, int tall, int before, int then) {
        super.onSizeChanged(wide, tall, before, then);
        post(this::clear);
    }

    private static Typeface face(Context on) {
        try { return Typeface.createFromAsset(on.getAssets(), "fonts/OpenMonoKinky-Regular.ttf"); }
        catch (RuntimeException none) { return Typeface.MONOSPACE; }
    }

    private TextView text(String what, Typeface face, float size) {
        TextView made = new TextView(on);
        made.setText(what);
        made.setTypeface(face);
        made.setTextSize(size);
        made.setTextColor(Color.WHITE);
        made.setGravity(Gravity.CENTER);
        return made;
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture made, int wide, int tall) { start(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture made, int wide, int tall) { fit(); }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture made) { }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture made) {
        stop();
        return true;
    }

    private void fit() {
        float wide = sight.getWidth(), tall = sight.getHeight();
        if (wide == 0 || tall == 0) return;
        int turn = on.getWindowManager().getDefaultDisplay().getRotation() * 90;
        boolean side = sensor % 180 != 0, lies = turn % 180 != 0;
        float w = side ? size.getHeight() : size.getWidth(), h = side ? size.getWidth() : size.getHeight();
        float scale = lies ? Math.max(wide / h, tall / w) : Math.max(wide / w, tall / h);
        Matrix to = new Matrix();
        to.setScale(w * scale / wide, h * scale / tall, wide / 2, tall / 2);
        to.postRotate(-turn, wide / 2, tall / 2);
        sight.setTransform(to);
    }

    private void start() {
        if (runs || !sight.isAvailable()) return;
        runs = true;
        last = "";
        int mine = ++round;
        CameraManager all = on.getSystemService(CameraManager.class);
        try {
            String id = pick(all);
            if (id == null) {
                fails("none");
                return;
            }
            if (hand == null) {
                HandlerThread made = new HandlerThread("scan");
                made.start();
                hand = new Handler(made.getLooper());
            }
            fit();
            all.openCamera(id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice opened) {
                    if (mine != round) {
                        opened.close();
                        return;
                    }
                    camera = opened;
                    look(mine);
                }
                @Override public void onDisconnected(CameraDevice gone) { gone.close(); }
                @Override public void onError(CameraDevice gone, int why) {
                    gone.close();
                    broke(mine, "error " + why);
                }
            }, hand);
        } catch (CameraAccessException | SecurityException | IllegalArgumentException bad) { broke(mine, bad.toString()); }
    }

    private void broke(int mine, String why) {
        if (mine != round) return;
        Report.add("camera: " + why);
        post(() -> { if (shown == this) fails("broken"); });
    }

    private String pick(CameraManager all) throws CameraAccessException {
        String best = null;
        for (String id : all.getCameraIdList()) {
            CameraCharacteristics can = all.getCameraCharacteristics(id);
            Integer faces = can.get(CameraCharacteristics.LENS_FACING);
            boolean behind = faces != null && faces == CameraCharacteristics.LENS_FACING_BACK;
            if (best != null && !behind) continue;
            StreamConfigurationMap map = can.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size[] sizes = map == null ? null : map.getOutputSizes(ImageFormat.YUV_420_888);
            if (sizes == null || sizes.length == 0) continue;
            best = id;
            size = nearest(sizes);
            Integer turned = can.get(CameraCharacteristics.SENSOR_ORIENTATION);
            sensor = turned == null ? 90 : turned;
            if (behind) break;
        }
        return best;
    }

    private static Size nearest(Size[] sizes) {
        Size best = sizes[0];
        for (Size one : sizes) if (far(one) < far(best)) best = one;
        return best;
    }

    private static long far(Size one) { return Math.abs((long)one.getWidth() * one.getHeight() - (long)WIDE * TALL); }

    @SuppressWarnings("deprecation")
    private void look(int mine) {
        try {
            SurfaceTexture made = sight.getSurfaceTexture();
            if (made == null) return;
            made.setDefaultBufferSize(size.getWidth(), size.getHeight());
            Surface seen = new Surface(made);
            frames = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.YUV_420_888, 2);
            frames.setOnImageAvailableListener(from -> read(mine, from), hand);
            CaptureRequest.Builder asks = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            asks.addTarget(seen);
            asks.addTarget(frames.getSurface());
            asks.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            camera.createCaptureSession(Arrays.asList(seen, frames.getSurface()), new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession ready) {
                    if (mine != round) return;
                    session = ready;
                    try { ready.setRepeatingRequest(asks.build(), null, hand); }
                    catch (CameraAccessException | IllegalStateException bad) { broke(mine, bad.toString()); }
                }
                @Override public void onConfigureFailed(CameraCaptureSession none) { broke(mine, "no session"); }
            }, hand);
        } catch (CameraAccessException | IllegalStateException | IllegalArgumentException bad) { broke(mine, bad.toString()); }
    }

    private void read(int mine, ImageReader from) {
        try (Image one = from.acquireLatestImage()) {
            if (one == null || mine != round) return;
            Image.Plane plane = one.getPlanes()[0];
            ByteBuffer raw = plane.getBuffer();
            int stride = plane.getRowStride(), tall = one.getHeight(), need = stride * tall;
            if (light.length < need) light = new byte[need];
            raw.get(light, 0, Math.min(raw.remaining(), need));
            String found = reading.read(light, stride, one.getWidth(), tall);
            if (found == null || found.isEmpty() || found.equals(last)) return;
            last = found;
            Shell.send(Shell.SCANNED, "=" + found);
        } catch (IllegalStateException closed) { }
    }

    private void stop() {
        round++;
        runs = false;
        if (hand == null) return;
        hand.post(() -> {
            if (session != null) session.close();
            if (camera != null) camera.close();
            if (frames != null) frames.close();
            session = null;
            camera = null;
            frames = null;
            Arrays.fill(light, (byte)0);
            reading.wipe();
        });
    }

    private static final class Frame extends android.view.View {
        private final Paint shade = new Paint(), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path corner = new Path();

        Frame(Context on) {
            super(on);
            shade.setColor(0x8c000000);
            edge.setColor(Color.WHITE);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(3 * getResources().getDisplayMetrics().density);
            edge.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override protected void onDraw(Canvas to) {
            float wide = getWidth(), tall = getHeight(), unit = getResources().getDisplayMetrics().density;
            float side = Math.min(Math.min(wide, tall) * 0.74f, 340 * unit), x = (wide - side) / 2, y = (tall - side) / 2, long_ = 30 * unit;
            to.drawRect(0, 0, wide, y, shade);
            to.drawRect(0, y + side, wide, tall, shade);
            to.drawRect(0, y, x, y + side, shade);
            to.drawRect(x + side, y, wide, y + side, shade);
            for (int n = 0; n < 4; n++) {
                float cx = n % 2 == 0 ? x : x + side, cy = n < 2 ? y : y + side, dx = n % 2 == 0 ? long_ : -long_, dy = n < 2 ? long_ : -long_;
                corner.rewind();
                corner.moveTo(cx + dx, cy);
                corner.lineTo(cx, cy);
                corner.lineTo(cx, cy + dy);
                to.drawPath(corner, edge);
            }
        }
    }
}
