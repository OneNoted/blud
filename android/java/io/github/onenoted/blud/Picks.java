package io.github.onenoted.blud;

import java.util.LinkedHashMap;

final class Picks<T> {
    private final LinkedHashMap<String, T> picked = new LinkedHashMap<>();
    private long next;

    synchronized String add(T item) {
        if (picked.size() >= 100) picked.remove(picked.keySet().iterator().next());
        String id = Long.toString(++next);
        picked.put(id, item);
        return id;
    }

    synchronized T take(String id) { return picked.remove(id); }
}
