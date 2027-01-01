package io.github.onenoted.blud;

import java.io.File;
import java.nio.file.Files;

final class SharesCheck {
    public static void main(String[] args) throws Exception {
        File room = new File(args[0]);
        for (String name : new String[] { "picture.png", "blud-report.txt" }) {
            File a = Shares.fresh(room, name);
            Files.write(a.toPath(), new byte[] { 1 });
            File b = Shares.fresh(room, name);
            Files.write(b.toPath(), new byte[] { 2 });
            if (Files.readAllBytes(a.toPath())[0] != 1 || a.equals(b) || !b.getName().endsWith(name)) throw new AssertionError(name);
        }
        if (!Shares.issue(20, "a".repeat(100_000)).isEmpty()) throw new AssertionError();
        if (Shares.issue(21, null).isEmpty() || Shares.issue(0, "a".repeat(100_001)).isEmpty()) throw new AssertionError();
        System.out.println("shares: ok");
    }
}
