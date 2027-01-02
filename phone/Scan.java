package io.github.onenoted.blud;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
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
import android.widget.LinearLayout;

import java.nio.ByteBuffer;
import java.util.Arrays;

final class Scan extends LinearLayout implements TextureView.SurfaceTextureListener {
    static final int ASKED = 10;
    private static native long create();
    private static native void release(long handle);
    private static native boolean consider(long handle, String camera, boolean rear, boolean flash, int rotation, int modes,
                                           java.util.List<Size> sizes, java.util.List<Size> surfaces);
    private native String chosen(long handle);
    private static native String decode(long handle, Reading reader, byte[] light, int stride, int width, int height);
    private static String words = "";
    private static boolean wanted;
    private static Scan shown;

    private final Blud on;
    private final int previousAccess;
    private final TextureView sight;
    private final TextView line, torch;
    private final String[] said;
    private final int ground, strong, accent;
    private Runnable unregister;
    private Surface preview;
    private CaptureRequest.Builder request;
    private boolean flash;
    private int focus;
    private volatile boolean lit;
    private final Reading reading = new Reading();
    private static Handler hand;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader frames;
    private Size size;
    private int sensor = 90;
    private byte[] light = new byte[0];
    private long scanner;
    private volatile int round;
    private boolean runs;
    private volatile boolean received;

    static void open(Blud on, String says) {
        words = says;
        wanted = true;
        if (on.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) begin(on);
        else on.requestPermissions(new String[] { Manifest.permission.CAMERA }, ASKED);
    }

    static void answered(Blud on, boolean may) {
        if (!wanted) return;
        if (may) begin(on);
        else fails("refused");
    }

    private static void fails(String why) {
        wanted = false;
        shut();
        Shell.send(Shell.SCANNED, "-" + why);
    }

    private static void begin(Blud on) {
        if (shown != null) return;
        if (!on.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
            fails("none");
            return;
        }
        shown = new Scan(on, words, on.family(false));
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            var dispatcher = on.getOnBackInvokedDispatcher();
            android.window.OnBackInvokedCallback callback = Scan::cancel;
            dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback);
            shown.unregister = () -> dispatcher.unregisterOnBackInvokedCallback(callback);
        }
        on.view.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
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
        if (had.unregister != null) had.unregister.run();
        had.stop();
        had.on.view.setImportantForAccessibility(had.previousAccess);
        ((FrameLayout)had.getParent()).removeView(had);
    }

    static void rest(boolean away) {
        if (shown == null) return;
        if (away) shown.stop();
        else shown.start();
    }

    Scan(Blud on, String words, String family) {
        super(on.glass.getContext());
        this.on = on;
        previousAccess = on.view.getImportantForAccessibility();
        said = words.split("\n");
        ground = 0xff000000 | Integer.parseInt(said[6]);
        strong = 0xff000000 | Integer.parseInt(said[7]);
        accent = 0xff000000 | Integer.parseInt(said[8]);
        setBackgroundColor(ground);
        setClickable(true);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setOnApplyWindowInsetsListener((v, bars) -> {
            fitBars(bars);
            return bars;
        });
        fitBars(on.glass.getRootWindowInsets());
        sight = new TextureView(getContext());
        sight.setSurfaceTextureListener(this);
        Typeface face;
        try { face = Typeface.createFromAsset(getContext().getAssets(), "fonts/" + family + "-Regular.ttf"); }
        catch (RuntimeException none) { face = Typeface.DEFAULT; }
        line = text(said[0], face, 17);
        line.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        line.setPadding(dp(18), dp(12), dp(18), dp(12));
        addView(line, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        var window = new FrameLayout(getContext());
        window.addView(sight);
        window.addView(new Frame(getContext(), ground, accent));
        addView(window, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        var buttons = new LinearLayout(getContext());
        buttons.setGravity(Gravity.CENTER);
        TextView back = text(said[2], face, 15);
        back.setOnClickListener(v -> cancel());
        torch = text(said[3], face, 15);
        torch.setVisibility(INVISIBLE);
        torch.setOnClickListener(v -> {
            lit = !lit;
            torch.setText(lit ? said[4] : said[3]);
            torch.setTextColor(lit ? accent : strong);
            int mine = round;
            hand.post(() -> repeat(mine));
        });
        TextView type = text(said[1], face, 15);
        type.setOnClickListener(v -> fails("type"));
        for (TextView button : new TextView[] {back, torch, type}) {
            var box = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
            box.setMargins(dp(4), 0, dp(4), 0);
            buttons.addView(button, box);
        }
        buttons.setPadding(dp(10), dp(8), dp(10), dp(8));
        addView(buttons, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        requestApplyInsets();
    }

    private void fitBars(WindowInsets bars) {
        if (bars == null) return;
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            var safe = bars.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            setPadding(safe.left, safe.top, safe.right, safe.bottom);
        } else {
            setPadding(bars.getSystemWindowInsetLeft(), bars.getSystemWindowInsetTop(),
                bars.getSystemWindowInsetRight(), bars.getSystemWindowInsetBottom());
        }
    }

    static void cancel() { if (shown != null) fails("left"); }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private TextView text(String what, Typeface face, float size) {
        TextView made = new TextView(getContext()) {
            @Override public CharSequence getAccessibilityClassName() {
                return isClickable() ? android.widget.Button.class.getName() : super.getAccessibilityClassName();
            }
        };
        made.setText(what);
        made.setTypeface(face);
        made.setTextSize(size);
        made.setTextColor(strong);
        made.setGravity(Gravity.CENTER);
        made.setMinHeight(dp(48));
        GradientDrawable surface = new GradientDrawable();
        surface.setCornerRadius(dp(14));
        surface.setColor(ground);
        made.setBackground(surface);
        return made;
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture made, int wide, int tall) { start(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture made, int wide, int tall) { fit(); }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture made) { }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture made) {
        stop();
        return true;
    }

    private static native boolean transform(Matrix matrix, int wide, int tall, int width, int height, int sensor, int rotation);
    private static native boolean outline(Canvas to, Paint shade, Paint edge, Path corner, int width, int height, float unit);

    private void fit() {
        if (size == null) return;
        Matrix matrix = new Matrix();
        int rotation = on.getWindowManager().getDefaultDisplay().getRotation();
        if (transform(matrix, sight.getWidth(), sight.getHeight(), size.getWidth(), size.getHeight(), sensor, rotation)) sight.setTransform(matrix);
    }

    private void start() {
        if (runs || !sight.isAvailable()) return;
        runs = true;
        received = false;
        int mine = ++round;
        if (hand == null) {
            HandlerThread made = new HandlerThread("scan");
            made.start();
            hand = new Handler(made.getLooper());
        }
        hand.post(() -> openCamera(mine));
        postDelayed(() -> {
            if (mine == round && shown == this && !received) fails("broken");
        }, 8_000);
    }

    private void openCamera(int mine) {
        if (mine != round) return;
        CameraManager all = on.getSystemService(CameraManager.class);
        try {
            scanner = create();
            if (scanner == 0) { broke(mine); return; }
            String id = pick(all);
            if (mine != round) return;
            if (id == null) { broke(mine); return; }
            post(() -> {
                if (mine != round) return;
                fit();
                torch.setVisibility(flash ? VISIBLE : INVISIBLE);
            });
            all.openCamera(id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice opened) {
                    if (mine != round) {
                        opened.close();
                        return;
                    }
                    camera = opened;
                    look(mine);
                }
                @Override public void onDisconnected(CameraDevice gone) { gone.close(); broke(mine); }
                @Override public void onError(CameraDevice gone, int why) {
                    gone.close();
                    broke(mine);
                }
            }, hand);
        } catch (CameraAccessException | SecurityException | IllegalArgumentException bad) { broke(mine); }
    }

    private void broke(int mine) {
        if (mine != round) return;
        post(() -> { if (shown == this && round == mine) fails("broken"); });
    }

    private void configure(int width, int height, int mode, int degrees, boolean light) {
        size = new Size(width, height);
        sensor = degrees;
        focus = mode;
        flash = light;
    }

    private String pick(CameraManager all) throws CameraAccessException {
        for (String id : all.getCameraIdList()) {
            CameraCharacteristics can = all.getCameraCharacteristics(id);
            StreamConfigurationMap map = can.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) continue;
            Size[] sizes = map.getOutputSizes(ImageFormat.YUV_420_888), textures = map.getOutputSizes(SurfaceTexture.class);
            if (sizes == null || textures == null) continue;
            Integer faces = can.get(CameraCharacteristics.LENS_FACING), rotation = can.get(CameraCharacteristics.SENSOR_ORIENTATION);
            boolean rear = faces != null && faces == CameraCharacteristics.LENS_FACING_BACK;
            int[] modes = can.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
            int flags = 0;
            if (modes != null) for (int mode : modes) if (mode >= 0 && mode < 32) flags |= 1 << mode;
            if (consider(scanner, id, rear, Boolean.TRUE.equals(can.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)),
                    rotation == null ? 90 : rotation, flags, Arrays.asList(sizes), Arrays.asList(textures))) break;
        }
        return chosen(scanner);
    }

    @SuppressWarnings("deprecation")
    private void look(int mine) {
        try {
            SurfaceTexture made = sight.getSurfaceTexture();
            if (made == null) return;
            made.setDefaultBufferSize(size.getWidth(), size.getHeight());
            preview = new Surface(made);
            frames = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.YUV_420_888, 2);
            frames.setOnImageAvailableListener(from -> read(mine, from), hand);
            request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            request.addTarget(preview);
            request.addTarget(frames.getSurface());
            request.set(CaptureRequest.CONTROL_AF_MODE, focus);
            camera.createCaptureSession(Arrays.asList(preview, frames.getSurface()), new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession ready) {
                    if (mine != round) { ready.close(); return; }
                    session = ready;
                    repeat(mine);
                }
                @Override public void onConfigureFailed(CameraCaptureSession none) { broke(mine); }
            }, hand);
        } catch (CameraAccessException | IllegalStateException | IllegalArgumentException bad) { broke(mine); }
    }

    private void repeat(int mine) {
        if (mine != round || session == null) return;
        try {
            if (flash) request.set(CaptureRequest.FLASH_MODE, lit ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
            session.setRepeatingRequest(request.build(), null, hand);
        } catch (CameraAccessException | IllegalStateException | IllegalArgumentException bad) { broke(mine); }
    }

    private void read(int mine, ImageReader from) {
        try (Image one = from.acquireLatestImage()) {
            if (one == null || mine != round) return;
            received = true;
            Image.Plane plane = one.getPlanes()[0];
            ByteBuffer raw = plane.getBuffer();
            int stride = plane.getRowStride(), width = one.getWidth(), height = one.getHeight();
            if (height <= 0 || stride < width || stride > Integer.MAX_VALUE / height) return;
            int need = stride * height;
            if (raw.remaining() < need - stride + width) return;
            if (light.length != need) light = new byte[need];
            raw.get(light, 0, Math.min(raw.remaining(), need));
            String found = decode(scanner, reading, light, stride, width, height);
            if (found != null) post(() -> {
                if (shown != this || mine != round) return;
                if (found.isEmpty()) line.setText(said[5]);
                else on.scanned(found);
            });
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
            if (preview != null) preview.release();
            preview = null;
            request = null;
            session = null;
            camera = null;
            frames = null;
            Arrays.fill(light, (byte)0);
            reading.wipe();
            release(scanner);
            scanner = 0;
        });
    }

    private static final class Frame extends android.view.View {
        private final Paint shade = new Paint(), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path corner = new Path();

        Frame(Context on, int ground, int accent) {
            super(on);
            shade.setColor(ground);
            shade.setAlpha(186);
            edge.setColor(accent);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(2 * getResources().getDisplayMetrics().density);
            edge.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override protected void onDraw(Canvas to) {
            outline(to, shade, edge, corner, getWidth(), getHeight(), getResources().getDisplayMetrics().density);
        }
    }
}
