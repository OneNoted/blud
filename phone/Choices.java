package io.github.onenoted.blud;

import java.util.ArrayList;
import java.util.function.BiConsumer;
import org.json.JSONArray;

final class Choices {
    private final Blud on;
    private final ArrayList<Runnable> actions = new ArrayList<>();
    private BiConsumer<String, String> submit;
    private Runnable alternate, cancel, pressed;
    private int turn, notice;

    Choices(Blud on) { this.on = on; }

    private void reset() {
        Runnable abandon = cancel;
        submit = null;
        alternate = cancel = null;
        actions.clear();
        turn++;
        if (abandon != null) abandon.run();
    }

    final class Menu {
        private final JSONArray rows = new JSONArray();
        private final boolean right;

        Menu(boolean right) {
            reset();
            this.right = right;
        }

        void row(String icon, String name, Runnable action) {
            row(icon, name, "", false, action);
        }

        void row(String icon, String name, String hint, boolean checked, Runnable action) {
            rows.put(new JSONArray().put(icon).put(name).put(hint).put(checked ? "on" : ""));
            actions.add(action);
        }

        void show() {
            on.view.postEvent(110, Shell.bytes(turn + "\n" + (right ? "right" : "left") + "\n" + rows));
        }
    }

    void form(String title, String detail, String mode, String value, String yes, BiConsumer<String, String> save, Runnable scan, Runnable abandon) {
        reset();
        submit = save;
        alternate = scan;
        cancel = abandon;
        JSONArray prompt = new JSONArray().put(title).put(detail).put(mode).put(value).put(yes);
        on.view.postEvent(111, Shell.bytes(turn + "\n" + prompt));
    }

    void confirm(String title, String detail, String yes, Runnable action, Runnable abandon) {
        form(title, detail, "", "", yes, (a, b) -> action.run(), null, abandon);
    }

    void answer(String result) {
        String[] parts = result.split("\n", 3);
        if (parts.length < 2 || !Integer.toString(turn).equals(parts[0])) return;
        Runnable action = null;
        if ("yes".equals(parts[1]) && submit != null && parts.length == 3) {
            JSONArray values;
            try { values = new JSONArray(parts[2]); } catch (org.json.JSONException bad) { return; }
            BiConsumer<String, String> save = submit;
            action = () -> save.accept(values.optString(0), values.optString(1));
        } else if ("scan".equals(parts[1])) action = alternate;
        else if ("row".equals(parts[1]) && parts.length == 3) {
            int index = Integer.parseInt(parts[2]);
            if (index >= 0 && index < actions.size()) action = actions.get(index);
        }
        if (action != null) cancel = null;
        reset();
        if (action != null) action.run();
    }

    void note(String text, String button, Runnable action) {
        pressed = action;
        int now = ++notice;
        on.view.postEvent(113, Shell.bytes(button + "\n" + text));
        on.view.postDelayed(() -> {
            if (now == notice && !on.isDestroyed()) dismiss(false);
        }, 5000);
    }

    void dismiss(boolean act) {
        notice++;
        Runnable action = pressed;
        pressed = null;
        on.view.postEvent(113, null);
        if (act && action != null) action.run();
    }
}
