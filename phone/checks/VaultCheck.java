package io.github.onenoted.blud;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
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
        } catch (IOException expected) { }
    }

    public static void main(String[] args) throws Exception {
        File home = new File(args[0]);
        Vault.open(home);
        if (Vault.gone(new java.security.ProviderException())) throw new AssertionError("a busy provider lost the key");
        if (!Vault.gone(new java.security.ProviderException(new android.security.keystore.KeyPermanentlyInvalidatedException()))) throw new AssertionError("invalid key was retried");
        set("key", new SecretKeySpec(new byte[32], "AES"));
        File file = new File(home, "queue");
        Files.write(file.toPath(), new byte[] { 8, 2, 3 });
        if (!file.setReadable(false)) throw new AssertionError();
        try { refuses("queue"); } finally { file.setReadable(true); }
        if (!Arrays.equals(Files.readAllBytes(file.toPath()), new byte[] { 8, 2, 3 })) throw new AssertionError();
        Vault.add("queue", List.of(new byte[] { 4 }));
        if (!Arrays.equals(Vault.cached("queue"), new byte[] { 8, 2, 3, 4 })) throw new AssertionError();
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
            if (!Arrays.equals(Vault.cached("torn"), new byte[] { 5 })) throw new AssertionError("lost head at " + cut);
            if (!Arrays.equals(Files.readAllBytes(torn), head)) throw new AssertionError("left a torn tail");
            if (!Arrays.equals(Files.readAllBytes(Vault.inside("torn.interrupted-" + (cut - head.length)).toPath()), damaged)) throw new AssertionError("lost original");
            Vault.add("torn", List.of(new byte[] { 7 }));
            if (!Arrays.equals(Vault.cached("torn"), new byte[] { 5, 7 })) throw new AssertionError();
        }
        Files.write(torn, whole);
        Vault.cached("torn");
        Vault.add("torn", List.of(new byte[] { 9 }));
        byte[] middle = Files.readAllBytes(torn);
        middle[whole.length - 1] ^= 1;
        Files.write(torn, middle);
        if (Vault.opened("torn").state() != Vault.State.DAMAGED) throw new AssertionError("dropped what stood after the damage");
        refuses("torn");
        if (!Arrays.equals(Files.readAllBytes(torn), middle)) throw new AssertionError("changed a damaged file");
        byte[] damaged = whole.clone();
        damaged[head.length - 1] ^= 1;
        Files.write(torn, damaged);
        if (Vault.opened("torn").state() != Vault.State.DAMAGED) throw new AssertionError();
        refuses("torn");
        try {
            Vault.put("torn", new byte[0]);
            throw new AssertionError("wrote over a damaged file");
        } catch (IOException expected) { }
        if (!Arrays.equals(Files.readAllBytes(torn), damaged)) throw new AssertionError("a read truncated the file");
        Vault.protect("torn");
        refuses("torn");
        if (!Arrays.equals(Files.readAllBytes(torn), damaged)) throw new AssertionError("wrote over a protected file");
        if (Vault.opened("missing").state() != Vault.State.MISSING) throw new AssertionError();
        Vault.put("empty", new byte[0]);
        if (Vault.opened("empty").state() != Vault.State.CONTENT) throw new AssertionError();
        if (!Vault.aside("torn") || !Arrays.equals(Files.readAllBytes(home.toPath().resolve("torn.interrupted-" + (whole.length - head.length + 1))), damaged)) throw new AssertionError("missing damaged copy");
        Vault.put("torn", new byte[]{8});
        new File(home, "room").mkdir();
        for (String fileKey : List.of("file-held", "file-sending", "file-gone")) Vault.put("room/" + fileKey, "file-sending".getBytes());
        new File(home, "c-hill").mkdir();
        if (!Vault.putFile("room/file-blue@room", "Lake.png", new java.io.ByteArrayInputStream(new byte[]{9}))) throw new AssertionError("attachment");
        if (!Vault.putFile("room/file-gone", "Hill.png", new java.io.ByteArrayInputStream(new byte[]{8}))) throw new AssertionError("attachment");
        var desks = java.util.Map.of("room", "{}\n{\"files\":[\"file-held/map.png\",\"file-sending/map.png\"]}", "c-hill", "{}\n{\"files\":[\"file-blue@room/blue.png\"]}");
        Vault.put("room/outbox", new byte[] {1, 2, 3});
        Vault.clean(desks, Long.MAX_VALUE);
        if (!Vault.inside("room/file-gone").exists()) throw new AssertionError("pruned with a damaged outbox");
        Vault.put("room/outbox", new byte[0]);
        Vault.clean(desks, Long.MAX_VALUE);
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
        Vault.cached("locked");
        refuses("locked");
        if (!Arrays.equals(Vault.cached("locked"), new byte[] { 10 })) throw new AssertionError();
        var wrong = new byte[32];
        wrong[0] = 7;
        set("key", new SecretKeySpec(wrong, "AES"));
        if (Vault.opened("queue").state() != Vault.State.DAMAGED) throw new AssertionError("decrypted with a different key");
        refuses("queue");
        if (!Arrays.equals(raw, Files.readAllBytes(file.toPath()))) throw new AssertionError();
        set("key", null);
        refuses("queue");
        if (new File(home, "key").exists()) throw new AssertionError("replaced a missing key");
        try { Vault.opened("queue"); throw new AssertionError("missing key counted as damaged data"); }
        catch (Vault.LostKey expected) {}
        if (!Vault.startOver()) throw new AssertionError("failed to start over");
        File saved = new File(home.getPath() + ".unreadable-1");
        if (!Arrays.equals(raw, Files.readAllBytes(new File(saved, "queue").toPath()))) throw new AssertionError("lost old records");
        Vault.put("fresh", new byte[] { 9 });
        set("key", null);
        if (!Arrays.equals(Vault.opened("fresh").bytes(), new byte[] { 9 })) throw new AssertionError("new key unreadable");
        if (Vault.startOver()) throw new AssertionError("started over with a working key");
        var wrapping = new File(home, "key").toPath();
        byte[] protectedKey = Files.readAllBytes(wrapping);
        protectedKey[protectedKey.length - 1] ^= 1;
        Files.write(wrapping, protectedKey);
        Vault.open(home);
        try { Vault.opened("fresh"); throw new AssertionError("bad wrapped key counted as a record fault"); }
        catch (Vault.LostKey expected) {}
        Files.write(wrapping, new byte[] { 1 });
        Vault.open(home);
        try { Vault.opened("fresh"); throw new AssertionError("short wrapped key counted as a record fault"); }
        catch (Vault.LostKey expected) {}
    }
}
