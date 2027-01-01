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
        byte[] head = Files.readAllBytes(torn);
        Vault.add("torn", List.of(new byte[] { 6, 7 }));
        byte[] whole = Files.readAllBytes(torn);
        for (int cut = head.length + 1; cut <= whole.length; cut++) {
            byte[] damaged = Arrays.copyOf(whole, cut);
            if (cut == whole.length) damaged[cut - 1] ^= 1;
            Files.write(torn, damaged);
            if (!Arrays.equals(Vault.get("torn"), new byte[] { 5 })) throw new AssertionError("lost head at " + cut);
            if (!Arrays.equals(Files.readAllBytes(torn), head)) throw new AssertionError("left a torn tail");
            if (!Arrays.equals(Files.readAllBytes(Vault.inside("torn.interrupted-" + (cut - head.length)).toPath()), damaged)) throw new AssertionError("lost original");
            Vault.add("torn", List.of(new byte[] { 7 }));
            if (!Arrays.equals(Vault.get("torn"), new byte[] { 5, 7 })) throw new AssertionError();
        }
        Files.write(torn, whole);
        Vault.get("torn");
        Vault.add("torn", List.of(new byte[] { 9 }));
        byte[] middle = Files.readAllBytes(torn);
        middle[whole.length - 1] ^= 1;
        Files.write(torn, middle);
        if (Vault.load("torn", true).length != 0) throw new AssertionError("dropped what stood after the damage");
        refuses("torn");
        if (!Arrays.equals(Files.readAllBytes(torn), middle)) throw new AssertionError("changed a damaged file");
        byte[] damaged = whole.clone();
        damaged[head.length - 1] ^= 1;
        Files.write(torn, damaged);
        if (Vault.load("torn", true).length != 0) throw new AssertionError();
        refuses("torn");
        try {
            Vault.put("torn", new byte[0]);
            throw new AssertionError("wrote over a damaged file");
        } catch (IOException expected) { }
        if (!Arrays.equals(Files.readAllBytes(torn), damaged)) throw new AssertionError("a read truncated the file");
        Vault.protect("torn");
        refuses("torn");
        if (!Arrays.equals(Files.readAllBytes(torn), damaged)) throw new AssertionError("wrote over a protected file");
        if (!Arrays.equals(Vault.load("missing", true), new byte[] { 1 })) throw new AssertionError();
        Vault.put("empty", new byte[0]);
        if (!Arrays.equals(Vault.load("empty", true), new byte[] { 2 })) throw new AssertionError();
        if (!Vault.aside("torn") || !Arrays.equals(Files.readAllBytes(home.toPath().resolve("torn.interrupted-" + (whole.length - head.length + 1))), damaged)) throw new AssertionError("missing damaged copy");
        Vault.put("torn", new byte[]{8});
        new File(home, "room").mkdir();
        for (String fileKey : List.of("file-held", "file-sending", "file-gone", "outbox")) Vault.put("room/" + fileKey, "file-sending".getBytes());
        new File(home, "c-hill").mkdir();
        Vault.putFile("room/file-blue@room", "Lake.png", new byte[]{9});
        Vault.putFile("room/file-gone", "Hill.png", new byte[]{8});
        Vault.clean(java.util.Map.of("room", "file-held/map.png", "c-hill", "file-blue@room/blue.png"), Long.MAX_VALUE);
        if (Vault.inside("room/file-gone.name").exists() || !Vault.inside("room/file-blue@room.name").exists()) throw new AssertionError("name and file cleaned separately");
        if (!Vault.inside("room/file-blue@room").exists()) throw new AssertionError("file belongs to the draft on another computer");
        if (Vault.inside("room/file-gone").exists() || !Vault.inside("room/file-held").exists() || !Vault.inside("room/file-sending").exists()) throw new AssertionError("attachment ownership");
        Vault.protect("unavailable");
        try {
            Vault.put("unavailable", new byte[0]);
            throw new AssertionError("saved a protected file");
        } catch (IOException expected) { }
        Vault.put("locked", new byte[] { 10 });
        Vault.protect("locked");
        Vault.protect("locked");
        Vault.get("locked");
        refuses("locked");
        if (!Arrays.equals(Vault.get("locked"), new byte[] { 10 })) throw new AssertionError();
        var wrong = new byte[32];
        wrong[0] = 7;
        set("key", new SecretKeySpec(wrong, "AES"));
        if (Vault.load("queue", true).length != 0) throw new AssertionError("decrypted with a different key");
        refuses("queue");
        if (!Arrays.equals(raw, Files.readAllBytes(file.toPath()))) throw new AssertionError();
        set("key", null);
        refuses("queue");
        if (new File(home, "key").exists()) throw new AssertionError("replaced a missing key");
        System.out.println("vault: ok");
    }
}
