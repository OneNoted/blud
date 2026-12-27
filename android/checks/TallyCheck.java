package io.github.onenoted.blud;

import java.util.List;

public final class TallyCheck {
    private static int bad;

    private static void is(Object got, Object want) {
        if (String.valueOf(got).equals(String.valueOf(want))) return;
        bad++;
        System.out.println("said " + got + " instead of " + want);
    }

    private static Tally.One one(String core, boolean holds, String trouble, int working, int needs, int unsent) {
        return new Tally.One(core, core.equals("c-a") ? "acacia" : "bamboo", trouble.isEmpty(), true, holds, false, false, false, trouble, trouble.isEmpty() ? 0 : 50, working, needs, unsent, working > 0 ? "sleeper" : "");
    }

    private static Tally.Said quiet(Tally.One... all) { return Tally.quiet(List.of(all), at -> "14:0" + at / 10); }

    public static void main(String[] none) {
        is(quiet(one("c-a", true, "", 1, 0, 0)), new Tally.Said("1 working", "sleeper"));
        is(quiet(one("c-a", true, "", 1, 1, 1)), new Tally.Said("1 working, 1 needs you, 1 unsent", "sleeper"));
        is(quiet(one("c-a", true, "", 1, 0, 0), one("c-b", true, "", 0, 2, 0)), new Tally.Said("1 working, 2 need you", "sleeper"));
        is(quiet(one("c-a", true, "acacia does not answer", 1, 0, 0)), new Tally.Said("acacia does not answer", "1 was working at 14:05"));
        is(quiet(one("c-a", true, "acacia does not answer", 2, 0, 1)), new Tally.Said("acacia does not answer, 1 unsent", "2 were working at 14:05"));
        is(quiet(one("c-a", true, "acacia does not answer", 1, 0, 0), one("c-b", true, "", 1, 0, 0)), new Tally.Said("1 working", "acacia does not answer, 1 was working at 14:05, sleeper"));
        is(quiet(one("c-a", true, "no network", 1, 0, 0), one("c-b", true, "no network", 0, 1, 0)), new Tally.Said("no network", "acacia had 1 working at 14:05, bamboo had 1 waiting for you at 14:05"));
        is(quiet(one("c-a", false, "", 1, 0, 0), one("c-b", true, "", 0, 0, 2)), new Tally.Said("2 waiting to be sent", ""));
        is(quiet(new Tally.One("c-a", "acacia", false, true, true, false, false, true, "", 40, 1, 0, 0, "sleeper")), new Tally.Said("1 working", "as of 14:04, sleeper"));
        is(quiet(), new Tally.Said("looking after your agents", ""));

        Tally.One quit = new Tally.One("c-a", "acacia", false, true, false, true, false, false, "acacia does not answer", 50, 1, 0, 0, "sleeper");
        is(Tally.lost(quit, at -> "14:05"), new Tally.Said("acacia does not answer", "1 was working at 14:05. blud looks again now and then"));
        is(Tally.lost(one("c-a", true, "", 1, 0, 0), at -> ""), null);
        is(Tally.lost(new Tally.One("c-a", "acacia", false, true, false, true, true, false, "", 0, 0, 0, 0, ""), at -> ""), new Tally.Said("acacia no longer knows this phone", "connect it again with a new link to hear from your agents"));

        is(Tally.clear("event c-a needs s1 q1", false, false, false), false);
        is(Tally.clear("event c-a needs s1 q1", true, true, false), true);
        is(Tally.clear("event c-b finished s1", false, false, true), true);
        is(Tally.clear("lost c-a silent", true, false, false), false);
        is(Tally.clear("lost c-a silent", true, true, false), true);
        is(Tally.core("event c-a needs s1 q1"), "c-a");
        System.out.println(bad == 0 ? "the quiet line says what is known" : bad + " failed");
        System.exit(bad == 0 ? 0 : 1);
    }
}
