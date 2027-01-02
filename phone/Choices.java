package io.github.onenoted.blud;

import java.util.ArrayList;
import java.util.function.Consumer;
import org.json.JSONArray;

final class Choices {
    private final Blud on;
    private final ArrayList<Runnable> actions = new ArrayList<>();
    private Consumer<String> submit;
    private Runnable cancel, pressed;
    private int turn, notice;

    Choices(Blud on) { this.on = on; }

    private void reset() {
        Runnable abandon = cancel;
        submit = null;
        cancel = null;
        actions.clear();
        turn++;
        if (abandon != null) abandon.run();
    }

    void ways(java.util.LinkedHashMap<String, Runnable> all) {
        reset();
        actions.addAll(all.values());
        on.view.postEvent(110, Shell.bytes(turn + " " + String.join(" ", all.keySet())));
    }

    void form(String title, String detail, String mode, String value, String yes, Consumer<String> save, Runnable abandon) {
        reset();
        submit = save;
        cancel = abandon;
        JSONArray prompt = new JSONArray().put(title).put(detail).put(mode).put(value).put(yes);
        on.view.postEvent(111, Shell.bytes(turn + "\n" + prompt));
    }

    void confirm(String title, String detail, String yes, Runnable action, Runnable abandon) {
        form(title, detail, "", "", yes, value -> action.run(), abandon);
    }

    void answer(String result) {
        String[] parts = result.split("\n", 3);
        if (parts.length < 2 || !Integer.toString(turn).equals(parts[0])) return;
        Runnable action = null;
        if ("yes".equals(parts[1]) && submit != null && parts.length == 3) {
            Consumer<String> save = submit;
            action = () -> save.accept(parts[2]);
        } else if ("row".equals(parts[1]) && parts.length == 3) {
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
