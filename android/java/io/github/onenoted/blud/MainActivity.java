package io.github.onenoted.blud;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.view.ActionMode;
import android.view.WindowManager;
import android.widget.FrameLayout;

import org.bloodlang.ui.BloodView;

import java.nio.charset.StandardCharsets;

public final class MainActivity extends Activity {
    private static final boolean loaded = load();

    private static boolean load() {
        try {
            System.loadLibrary("blud");
            return true;
        } catch (UnsatisfiedLinkError bad) { return false; }
    }

    private boolean whole;

    private static final float UNIT = 1f;
    private static final float NARROWEST = 262;
    BloodView view;
    Selection selection;
    FrameLayout glass;
    private int size = 1000;
    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { saver(); }
    };

    void under(android.view.View page, int wide, int tall) { ((FrameLayout)glass.getParent()).addView(page, 0, new FrameLayout.LayoutParams(wide, tall)); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Report.begin(getApplicationContext());
        edges();
        Report.add(Report.screen(this));
        boolean loops = Report.loops();
        if (!loaded || loops) {
            Report.add(loaded ? "stopped twice while starting, so drawing was not tried" : "the library did not load");
            Report.flush();
            Plain.trouble(this, "blud can not start", loaded ? "it stopped twice in a row while starting. a report helps to find out why. it is shown to you before you share it." : "its main part does not run on this phone. a report helps to find out why. it is shown to you before you share it.", () -> {
                Report.stands();
                if (loaded) recreate();
                else finish();
            });
            return;
        }
        Core.ready(this);
        Core.early();
        size = getPreferences(0).getInt("size", 1000);
        view = new BloodView(this, BloodView.Blending.SRGB);
        selection = new Selection(view);
        view.setId(R.id.blood);
        view.setZoom(zoom());
        glass = new FrameLayout(this);
        FrameLayout both = new FrameLayout(this);
        both.addView(view, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        both.addView(glass, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        setContentView(both);
        Shell.show(this, view);
        view.setWindowListener(works -> {
            if (works) {
                if (unseen) Plain.hide(this);
                unseen = false;
            } else blind();
        });
        hold(both);
        pale(getResources().getConfiguration());
        view.post(() -> Shell.send(Shell.HERE, getFilesDir().getPath()));
        Core.watch();
        view.post(() -> Shell.send(Shell.ROAD, Core.road() ? "1" : ""));
        if (Report.fell()) view.post(() -> Shell.send(Shell.FELL, ""));
        Fold.watch(this);
        boolean fresh = fresh(getIntent());
        if (state == null && fresh && (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) open(getIntent());
    }

    private boolean updated() {
        try {
            android.content.pm.PackageInfo own = getPackageManager().getPackageInfo(getPackageName(), 0);
            return own.firstInstallTime != own.lastUpdateTime;
        } catch (android.content.pm.PackageManager.NameNotFoundException never) { return false; }
    }

    private boolean fresh(Intent asked) {
        if (Bell.OPEN.equals(asked.getAction())) return true;
        android.content.SharedPreferences kept = getPreferences(0);
        int mark = (asked.getAction() + "\n" + asked.getDataString() + "\n" + asked.getStringExtra(Intent.EXTRA_TEXT) + "\n" + (asked.getExtras() == null ? "" : asked.getExtras().get(Intent.EXTRA_STREAM))).hashCode();
        boolean before = kept.contains("asked") ? kept.getInt("asked", 0) == mark : updated();
        kept.edit().putInt("asked", mark).apply();
        return !before;
    }

    private boolean unseen;

    private void blind() {
        if (unseen || isFinishing()) return;
        unseen = true;
        Report.add("vulkan could not be started");
        Report.stands();
        Plain.trouble(this, "nothing can be drawn", "blud draws with Vulkan 1.1, and this phone did not offer it just now. trying again can help, or restarting the phone.", this::recreate);
    }

    private void hold(android.view.View all) {
        if (Build.VERSION.SDK_INT < 31) return;
        long until = android.os.SystemClock.uptimeMillis() + 4000;
        all.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                if (!whole && android.os.SystemClock.uptimeMillis() < until) return false;
                all.getViewTreeObserver().removeOnPreDrawListener(this);
                return true;
            }
        });
    }

    void shown() {
        if (whole) return;
        whole = true;
        getWindow().getDecorView().invalidate();
    }

    boolean isLight() { return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_NO; }

    void rings(int how) {
        boolean wants = (how & 1) != 0, names = (how & 2) != 0, asks = (how & 4) != 0;
        if (wants && asks && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Bell.prefs(this).edit().putBoolean("names", names).apply();
            requestPermissions(new String[] { android.Manifest.permission.POST_NOTIFICATIONS }, 9);
            return;
        }
        Bell.choose(getApplicationContext(), wants, names);
        if (asks) rung();
    }

    void rung() { Shell.send(Shell.RUNG, Tones.status(this)); }

    @Override public void onRequestPermissionsResult(int code, String[] what, int[] how) {
        super.onRequestPermissionsResult(code, what, how);
        boolean may = how.length > 0 && how[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
        if (code == Scan.ASKED) Scan.answered(this, may);
        if (code == Media.CAMERA) Media.shoot(this, may);
        if (code != 9) return;
        Bell.choose(getApplicationContext(), true, Bell.prefs(this).getBoolean("names", true));
        rung();
    }

    private void open(Intent asked) {
        if (Bell.OPEN.equals(asked.getAction())) {
            String session = asked.getStringExtra("session"), core = asked.getStringExtra("core");
            if (session != null && core != null) view.post(() -> Shell.send(Shell.AT, core + "\n" + session));
            return;
        }
        boolean several = Intent.ACTION_SEND_MULTIPLE.equals(asked.getAction());
        if (several || Intent.ACTION_SEND.equals(asked.getAction())) {
            String words = asked.getStringExtra(Intent.EXTRA_TEXT);
            java.util.List<Uri> files = several ? asked.getParcelableArrayListExtra(Intent.EXTRA_STREAM) : java.util.Collections.singletonList(asked.getParcelableExtra(Intent.EXTRA_STREAM));
            java.util.List<Uri> all = new java.util.ArrayList<>();
            if (files != null) for (Uri one : files) if (one != null) all.add(one);
            String issue = Shares.issue(all.size(), words);
            if (!issue.isEmpty()) view.post(() -> Shell.send(Shell.STORAGE, issue));
            else view.post(() -> Shell.send(Shell.SHARED, Media.hold(all) + "\n" + (words == null ? "" : words)));
            return;
        }
        Uri to = asked.getData();
        if (to == null) return;
        if ("pair".equals(to.getHost())) {
            view.post(() -> Shell.send(Shell.LINKED, to.toString()));
            return;
        }
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0) return;
        if ("report".equals(to.getHost())) view.post(() -> Shell.send(Shell.REPORT, ""));
        if ("fall".equals(to.getHost())) throw new IllegalStateException("asked to at " + to);
        if ("trap".equals(to.getHost())) try { android.system.Os.kill(android.system.Os.getpid(), android.system.OsConstants.SIGSEGV); } catch (android.system.ErrnoException none) { }
        if ("blind".equals(to.getHost())) blind();
        if ("plain".equals(to.getHost())) Shell.unguard(this);
        if ("sample".equals(to.getHost())) view.post(() -> Shell.send(Shell.SAMPLE, String.valueOf(to.getPath())));
    }

    @Override protected void onNewIntent(Intent asked) {
        super.onNewIntent(asked);
        if (view != null) open(asked);
    }

    private void edges() {
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
        WindowManager.LayoutParams at = getWindow().getAttributes();
        at.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        getWindow().setAttributes(at);
    }

    float zoom() {
        Configuration now = getResources().getConfiguration();
        float wanted = UNIT * Math.max(now.fontScale, 0.7f) * size / 1000f;
        float room = Math.min(now.screenWidthDp, now.screenHeightDp);
        return Math.max(Math.min(wanted, room / NARROWEST), 0.75f);
    }

    void resize(int next) {
        size = next;
        getPreferences(0).edit().putInt("size", next).apply();
        view.setZoom(zoom());
    }

    private void pale(Configuration now) {
        boolean light = (now.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_NO;
        view.post(() -> Shell.send(Shell.THEME, new byte[] { (byte)(light ? 1 : 0) }));
    }

    void dye(boolean light) {
        view.setDarkStatusBarIcons(light);
        view.setBackgroundColor(light ? 0xfff6f5f1 : 0xff0a0a0a);
        if (Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) {
            int bars = android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(light ? bars : 0, bars);
        }
    }

    private void saver() {
        boolean on = getSystemService(PowerManager.class).isPowerSaveMode();
        Shell.send(Shell.SAVER, new byte[] { (byte)(on ? 1 : 0) });
    }

    @Override public void onConfigurationChanged(Configuration now) {
        super.onConfigurationChanged(now);
        Report.add(Report.screen(this));
        if (view == null) return;
        view.setZoom(zoom());
        pale(now);
    }

    @Override protected void onStart() {
        super.onStart();
        if (view == null) return;
        Report.add("in front");
        registerReceiver(power, new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));
        view.post(this::saver);
        view.post(() -> Shell.send(Shell.FRONT, new byte[] { 1 }));
        Core.front(true);
        view.post(this::rung);
        Newer.back(this);
        view.postDelayed(() -> Newer.look(getApplicationContext(), false), 2500);
        Web.rest(false);
        Scan.rest(false);
    }

    @Override protected void onStop() {
        if (view != null) {
            Report.add("in the background, " + Pipe.in.get() + " bytes in and " + Pipe.out.get() + " out since the start");
            Report.flush();
            unregisterReceiver(power);
            Shell.send(Shell.FRONT, new byte[] { 0 });
            Core.front(false);
            Web.rest(true);
            Scan.rest(true);
        }
        super.onStop();
    }

    @Override protected void onActivityResult(int code, int how, Intent data) {
        super.onActivityResult(code, how, data);
        Media.chosen(this, code, how, data);
    }

    @Override public void onActionModeStarted(ActionMode mode) {
        super.onActionModeStarted(mode);
        Web.quote(mode);
    }

    @Override protected void onDestroy() {
        if (view != null) {
            selection.close();
            Web.shut(this);
            Sheets.clear();
        }
        Scan.close();
        Plain.forget();
        Shell.hide(this);
        super.onDestroy();
    }
}
