package io.github.onenoted.blud;

import android.app.Activity;
import android.graphics.Rect;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.function.Consumer;

final class Fold {
    private static final int HALF = 2;

    static void watch(Activity on) {
        try {
            Object all = Class.forName("androidx.window.extensions.WindowExtensionsProvider").getMethod("getWindowExtensions").invoke(null);
            Class<?> shape = Class.forName("androidx.window.extensions.WindowExtensions");
            Object layout = shape.getMethod("getWindowLayoutComponent").invoke(all);
            Class<?> listens = Class.forName("androidx.window.extensions.layout.WindowLayoutComponent");
            Consumer<Object> hear = info -> on.runOnUiThread(() -> tell(info));
            try {
                listens.getMethod("addWindowLayoutInfoListener", Activity.class, Consumer.class).invoke(layout, on, hear);
            } catch (NoSuchMethodException newer) {
                Class<?> asks = Class.forName("androidx.window.extensions.core.util.function.Consumer");
                Object hears = Proxy.newProxyInstance(asks.getClassLoader(), new Class<?>[] { asks }, (self, called, with) -> {
                    switch (called.getName()) {
                        case "accept": hear.accept(with[0]); return null;
                        case "hashCode": return System.identityHashCode(self);
                        case "equals": return self == with[0];
                        default: return "fold";
                    }
                });
                listens.getMethod("addWindowLayoutInfoListener", android.content.Context.class, asks).invoke(layout, on, hears);
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException none) { }
    }

    private static void tell(Object info) {
        String said = "";
        try {
            for (Object one : (List<?>)info.getClass().getMethod("getDisplayFeatures").invoke(info)) {
                if (!one.getClass().getSimpleName().equals("FoldingFeature") || (int)one.getClass().getMethod("getState").invoke(one) != HALF) continue;
                Rect at = (Rect)one.getClass().getMethod("getBounds").invoke(one);
                said = at.height() > at.width() ? "upright " + at.centerX() : "flat " + at.centerY();
            }
        } catch (ReflectiveOperationException | RuntimeException none) { }
        Shell.send(Shell.FOLD, said);
    }
}
