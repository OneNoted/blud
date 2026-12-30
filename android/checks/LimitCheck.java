package io.github.onenoted.blud;

final class LimitCheck {
    public static void main(String[] args) {
        if (Shares.issue(21, null).isEmpty()) throw new AssertionError("accepted a partial share");
        if (Shares.issue(1, "x".repeat(100001)).isEmpty()) throw new AssertionError("accepted partial text");
        if (!Shares.issue(20, "x".repeat(100000)).isEmpty()) throw new AssertionError();
        System.out.println("share limits: ok");
    }
}
