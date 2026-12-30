package io.github.onenoted.blud;

final class PicksCheck {
    public static void main(String[] args) {
        var files = new Picks<String>();
        String a = files.add("first");
        files.add("over the limit");
        if (!"first".equals(files.take(a))) throw new AssertionError();
        String b = files.add("second");
        if (!"second".equals(files.take(b))) throw new AssertionError("file from another session");
        if (files.take(b) != null) throw new AssertionError("used twice");
        System.out.println("picks: ok");
    }
}
