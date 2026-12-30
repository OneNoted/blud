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
            if (Files.readAllBytes(a.toPath())[0] != 1 || !Shares.label(b.getName()).equals(name)) throw new AssertionError(name);
        }
        File one = Shares.picture(room, "c-a", "one");
        File two = Shares.picture(room, "c-a", "two");
        File other = Shares.picture(room, "c-b", "one");
        if (one == null || one.equals(two) || one.equals(other)) throw new AssertionError("picture changed after a second decode");
        Files.write(one.toPath(), new byte[] { 1 });
        Files.write(two.toPath(), new byte[] { 2 });
        if (Files.readAllBytes(Shares.picture(room, "c-a", "one").toPath())[0] != 1) throw new AssertionError();
        System.out.println("shares: ok");
    }
}
