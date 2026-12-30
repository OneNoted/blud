package io.github.onenoted.blud;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;

final class VaultCheck {
    private static void set(String name, Object value) throws Exception {
        var field = Vault.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }

    private static void refuses(String name) throws Exception {
        try {
            Vault.add(name, List.of(new byte[] { 4 }));
            throw new AssertionError("appended after a failed read of " + name);
        } catch (IOException | GeneralSecurityException expected) { }
    }

    public static void main(String[] args) throws Exception {
        File home = new File(args[0]);
        set("home", home);
        set("key", new SecretKeySpec(new byte[32], "AES"));
        File file = new File(home, "queue");
        Files.write(file.toPath(), new byte[] { 8, 2, 3 });
        if (!file.setReadable(false)) throw new AssertionError();
        try { refuses("queue"); } finally { file.setReadable(true); }
        if (!Arrays.equals(Files.readAllBytes(file.toPath()), new byte[] { 8, 2, 3 })) throw new AssertionError();
        Vault.add("queue", List.of(new byte[] { 4 }));
        if (!Arrays.equals(Vault.get("queue"), new byte[] { 8, 2, 3, 4 })) throw new AssertionError();
        byte[] raw = Files.readAllBytes(file.toPath());
        Files.write(new File(home, "wrong-key").toPath(), raw);
        refuses("wrong-key");
        var torn = new File(home, "torn").toPath();
        Vault.put("torn", new byte[] { 5 });
        Files.write(torn, new byte[] { 6 }, java.nio.file.StandardOpenOption.APPEND);
        byte[] damaged = Files.readAllBytes(torn);
        if (Vault.load("torn", true).length != 0) throw new AssertionError();
        refuses("torn");
        try {
            Vault.put("torn", new byte[0]);
            throw new AssertionError("wrote over a damaged file");
        } catch (IOException expected) { }
        if (!Arrays.equals(Vault.load("missing", true), new byte[] { 1 })) throw new AssertionError();
        Vault.put("empty", new byte[0]);
        if (!Arrays.equals(Vault.load("empty", true), new byte[] { 2 })) throw new AssertionError();
        set("key", null);
        refuses("queue");
        if (new File(home, "key").exists()) throw new AssertionError("replaced a missing key");
        if (!Arrays.equals(Files.readAllBytes(torn), damaged)) throw new AssertionError("a read truncated the file");
        System.out.println("vault: ok");
    }
}
