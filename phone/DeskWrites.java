package io.github.onenoted.blud;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BiPredicate;

final class DeskWrites {
    private final Map<String, byte[]> saved = new HashMap<>();
    private final Map<String, byte[]> pending = new HashMap<>();
    private final Map<String, List<Runnable>> waiting = new HashMap<>();
    private final ScheduledExecutorService files;
    private final BiPredicate<String, byte[]> put;
    private final Runnable failed;

    DeskWrites(ScheduledExecutorService files, BiPredicate<String, byte[]> put, Runnable failed) {
        this.files = files;
        this.put = put;
        this.failed = failed;
    }

    synchronized void write(String name, byte[] data) {
        if (java.util.Arrays.equals(pending.getOrDefault(name, saved.get(name)), data)) return;
        if (pending.put(name, data) == null) files.execute(() -> save(name, 0));
    }

    private void save(String name, int attempt) {
        byte[] latest = pending(name);
        if (latest == null) return;
        if (put.test(name, latest)) {
            List<Runnable> jobs;
            synchronized (this) {
                if (!pending.remove(name, latest)) {
                    files.execute(() -> save(name, 0));
                    return;
                }
                saved.put(name, latest);
                jobs = waiting.remove(name);
            }
            if (jobs != null) jobs.forEach(Runnable::run);
        } else {
            if (attempt == 0) failed.run();
            files.schedule(() -> save(name, attempt + 1), Math.min(30, 1 << Math.min(attempt, 5)), TimeUnit.SECONDS);
        }
    }

    synchronized void after(String name, Runnable job) {
        if (pending.containsKey(name)) waiting.computeIfAbsent(name, key -> new ArrayList<>()).add(job);
        else files.execute(job);
    }

    synchronized byte[] pending(String name) { return pending.get(name); }

    synchronized void forget(String room) {
        saved.remove(room + "/desk");
        saved.remove(room + "/sheets");
        waiting.remove(room + "/desk");
        pending.remove(room + "/desk");
        pending.remove(room + "/sheets");
    }
}
