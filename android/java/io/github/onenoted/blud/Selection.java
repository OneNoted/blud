package io.github.onenoted.blud;

import android.graphics.Rect;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Magnifier;

import org.bloodlang.ui.BloodView;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class Selection extends ActionMode.Callback2 {
    private final BloodView view;
    private final Rect bounds = new Rect();
    private ActionMode bar;
    private Magnifier lens;
    private int actions;
    private float lastX, lastY;

    Selection(BloodView view) { this.view = view; }

    void close() {
        if (lens != null) {
            lens.dismiss();
            lens = null;
        }
        if (bar != null) {
            ActionMode old = bar;
            bar = null;
            old.finish();
        }
    }

    void update(int flags, byte[] data) {
        view.interceptTouches(flags != 0);
        ByteBuffer box = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        float x = box.getFloat(), y = box.getFloat();
        if (flags == 2 && view.surfaceView().getHolder().getSurface().isValid()) {
            if (lens == null) {
                close();
                lens = new Magnifier(view.surfaceView());
            } else if (x == lastX && y == lastY) {
                lens.update();
                return;
            }
            lens.show(x, y);
            lastX = x;
            lastY = y;
            return;
        }
        if (flags < 4) {
            close();
            return;
        }
        bounds.set((int)x, (int)y, (int)Math.ceil(box.getFloat()), (int)Math.ceil(box.getFloat()));
        if (bar == null || actions != flags >> 2) {
            close();
            actions = flags >> 2;
            bar = view.startActionMode(this, ActionMode.TYPE_FLOATING);
        } else bar.invalidateContentRect();
    }

    @Override public void onGetContentRect(ActionMode mode, View v, Rect rect) { rect.set(bounds); }

    @Override public boolean onCreateActionMode(ActionMode mode, Menu menu) {
        String[] names = {view.getContext().getString(android.R.string.copy),
                "Share", "Quote", "Ask aside",
                "More", "", "Open", "Whole block", view.getContext().getString(android.R.string.selectAll)};
        for (int id : new int[]{0, 1, 8, 2, 6, 7, 3, 4}) {
            if ((actions & (1 << id)) != 0) menu.add(0, id, menu.size(), names[id])
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        }
        return true;
    }

    @Override public boolean onPrepareActionMode(ActionMode mode, Menu menu) { return false; }

    @Override public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
        Shell.send(Shell.VERB, new byte[]{(byte)item.getItemId()});
        return true;
    }

    @Override public void onDestroyActionMode(ActionMode mode) {
        if (bar != mode) return;
        bar = null;
        Shell.send(Shell.VERB, new byte[]{9});
    }
}
