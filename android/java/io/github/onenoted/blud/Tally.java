package io.github.onenoted.blud;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.LongFunction;

final class Tally {
    record One(String core, String name, boolean live, boolean fresh, boolean holds, boolean quit, boolean gone, boolean sleeps, String trouble, long since, int working, int needs, int unsent, String titles) { }

    record Said(String head, String text) { }

    private Tally() { }

    private static String was(One one, boolean named, LongFunction<String> clock) {
        String at = one.since > 0 ? " at " + clock.apply(one.since) : "";
        if (named) return one.name + " had " + (one.working > 0 ? one.working + " working" : one.needs + " waiting for you") + at;
        if (one.working > 0) return one.working + (one.working == 1 ? " was" : " were") + " working" + at;
        if (one.needs > 0) return one.needs + " needed you" + at;
        return one.unsent > 0 ? one.unsent + " unsent" : "";
    }

    static Said quiet(Collection<One> all, LongFunction<String> clock) {
        int working = 0, needs = 0, unsent = 0;
        long since = Long.MAX_VALUE;
        List<String> titles = new ArrayList<>(), silent = new ArrayList<>(), before = new ArrayList<>(), head = new ArrayList<>(), text = new ArrayList<>();
        long mute = all.stream().filter(one -> one.holds && !one.trouble.isEmpty() && one.working + one.needs > 0).count();
        for (One one : all) {
            if (!one.holds) continue;
            unsent += one.unsent;
            if (!one.trouble.isEmpty()) {
                if (!silent.contains(one.trouble)) silent.add(one.trouble);
                if (one.working + one.needs > 0) before.add(was(one, mute > 1, clock));
                continue;
            }
            working += one.working;
            needs += one.needs;
            if (!one.titles.isEmpty()) titles.add(one.titles);
            if (one.sleeps && one.since > 0) since = Math.min(since, one.since);
        }
        if (working > 0) head.add(working + " working");
        if (needs > 0) head.add(needs == 1 ? "1 needs you" : needs + " need you");
        if (head.isEmpty()) {
            head.addAll(silent);
            silent.clear();
        }
        if (head.isEmpty()) head.add(unsent > 0 ? unsent + " waiting to be sent" : "looking after your agents");
        else if (unsent > 0) head.add(unsent + " unsent");
        text.addAll(silent);
        text.addAll(before);
        if (since < Long.MAX_VALUE) text.add("as of " + clock.apply(since));
        text.addAll(titles);
        return new Said(String.join(", ", head), String.join(", ", text));
    }

    static Said lost(One one, LongFunction<String> clock) {
        if (one.gone) return new Said(one.name + " no longer knows this phone", "connect it again with a new link to hear from your agents");
        if (!one.quit || one.working + one.needs == 0) return null;
        return new Said(one.trouble, was(one, false, clock) + ". blud looks again now and then");
    }

    static boolean over(String tag, One one, boolean looked, Set<String> keep, Set<String> posted) {
        String[] parts = tag.split(" ", 3);
        if (parts.length < 3) return true;
        if (keep.contains(tag)) return false;
        if (looked) return true;
        if (parts[0].equals("lost")) return one != null && one.live;
        if (one == null || !one.fresh) return false;
        return parts[0].equals("need") || posted.contains(tag);
    }

    static String core(String tag) {
        String[] parts = tag.split(" ", 3);
        return parts.length < 3 ? "" : parts[1];
    }
}
