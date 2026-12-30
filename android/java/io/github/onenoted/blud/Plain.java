package io.github.onenoted.blud;

import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.nio.charset.StandardCharsets;

final class Plain {
    private static View page;
    private static android.window.OnBackInvokedCallback back;

    private Plain() { }

    static boolean up() { return page != null; }

    static void report(MainActivity on, String address) {
        Report.told();
        String text = Report.text(on);
        String words = address.isEmpty() ? "this is everything in it. read it first, then share it if you want to."
                : "read this first. if you send it to blud’s makers, they keep it for 30 days.";
        show(on, "a report", words, text, "share", () -> send(on, text), "close", () -> hide(on), address);
    }

    static void send(MainActivity on, String text) { Media.shareFile(on, "blud-report.txt\n" + text); }

    static void trouble(MainActivity on, String title, String words, Runnable again) {
        show(on, title, words, "", "try again", again, "look at a report", () -> report(on, ""), "");
    }

    private static void show(MainActivity on, String title, String words, String text, String yes, Runnable does, String no, Runnable other, String address) {
        hide(on);
        boolean light = on.isLight();
        int ground = light ? 0xfff6f5f1 : 0xff0a0a0a, ink = light ? 0xff0a0a0a : 0xffffffff, soft = light ? 0xff57534c : 0xffa8a5a0;
        float d = on.getResources().getDisplayMetrics().density;
        Typeface face = Typeface.MONOSPACE;
        try { face = Typeface.createFromAsset(on.getAssets(), "fonts/OpenMonoKinky-SemiCondensed.ttf"); } catch (RuntimeException none) { }
        LinearLayout all = new LinearLayout(on);
        all.setOrientation(LinearLayout.VERTICAL);
        all.setBackgroundColor(ground);
        all.setClickable(true);
        int side = Math.round(20 * d);
        all.setPadding(side, Math.round(44 * d), side, side);
        all.addView(line(on, title, face, 20, ink));
        TextView said = line(on, words, face, 14, soft);
        said.setPadding(0, Math.round(10 * d), 0, Math.round(16 * d));
        all.addView(said);
        ScrollView roll = new ScrollView(on);
        TextView body = line(on, text, face, 11, soft);
        body.setTextIsSelectable(!text.isEmpty());
        roll.addView(body);
        all.addView(roll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        if (!address.isEmpty()) {
            TextView send = key(on, "send to blud’s makers", face, light ? 0xffe4e1da : 0xff1e1d1b, ink, v -> {
                TextView button = (TextView)v;
                button.setEnabled(false);
                button.setText("sending…");
                new Thread(() -> {
                    String result = Report.send(address, text);
                    on.runOnUiThread(() -> {
                        if (page != all) return;
                        button.setText(result);
                        button.setOnClickListener(null);
                        button.setEnabled(true);
                        button.setTextIsSelectable(true);
                    });
                }, "send report").start();
            }, d);
            all.addView(send, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(48 * d)));
        }
        LinearLayout keys = new LinearLayout(on);
        keys.setPadding(0, Math.round(14 * d), 0, 0);
        keys.addView(key(on, no, face, light ? 0xffe4e1da : 0xff1e1d1b, ink, v -> other.run(), d), new LinearLayout.LayoutParams(0, Math.round(48 * d), 1));
        LinearLayout.LayoutParams last = new LinearLayout.LayoutParams(0, Math.round(48 * d), 1);
        last.leftMargin = Math.round(10 * d);
        keys.addView(key(on, yes, face, light ? 0xff0a0a0a : 0xfff1eee7, light ? 0xffffffff : 0xff0a0a0a, v -> does.run(), d), last);
        all.addView(keys);
        all.setOnApplyWindowInsetsListener((view, now) -> {
            int left = now.getSystemWindowInsetLeft(), top = now.getSystemWindowInsetTop(), right = now.getSystemWindowInsetRight(), low = now.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= 30) {
                Insets safe = now.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = safe.left;
                top = safe.top;
                right = safe.right;
                low = safe.bottom;
            }
            view.setPadding(side + left, side + top, side + right, side + low);
            return now;
        });
        page = all;
        on.addContentView(all, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        all.requestApplyInsets();
        if (Build.VERSION.SDK_INT >= 33) {
            back = () -> hide(on);
            if (!text.isEmpty()) on.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, back);
            else back = null;
        }
        on.shown();
    }

    private static TextView line(MainActivity on, String words, Typeface face, float size, int ink) {
        TextView out = new TextView(on);
        out.setText(words);
        out.setTypeface(face);
        out.setTextSize(size);
        out.setTextColor(ink);
        out.setLineSpacing(0, 1.25f);
        return out;
    }

    private static TextView key(MainActivity on, String words, Typeface face, int ground, int ink, View.OnClickListener does, float d) {
        TextView out = line(on, words, face, 14, ink);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(ground);
        shape.setCornerRadius(4 * d);
        out.setBackground(shape);
        out.setGravity(Gravity.CENTER);
        out.setClickable(true);
        out.setFocusable(true);
        out.setOnClickListener(does);
        return out;
    }

    static void hide(MainActivity on) {
        if (page == null) return;
        ((ViewGroup)page.getParent()).removeView(page);
        page = null;
        if (Build.VERSION.SDK_INT >= 33 && back != null) on.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);
        back = null;
    }

    static void forget() {
        page = null;
        back = null;
    }
}
