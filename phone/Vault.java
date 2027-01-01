package io.github.onenoted.blud;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.KeyProperties;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.ProviderException;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class Vault {
    private static final String STORE = "AndroidKeyStore", WRAP = "blud files", SIGN = "blud sign-in", SEAL = "AES/GCM/NoPadding";
    private static final byte[] MARK = { 1, 'b', 'l', 'u', 'd', 1, 0, 0 };
    private static final int NONCE = 12, TAG = 16;
    private record End(long index, long length) { }
    private static final Map<String, End> next = new HashMap<>();
    private static final HashSet<String> blocked = new HashSet<>();
    private static final HashSet<String> protectedFiles = new HashSet<>();
    private static final SecureRandom dice = new SecureRandom();
    private static File home;
    private static SecretKey key;

    static void open(Context on) { home = on.getFilesDir(); }

    static File inside(String name) {
        if (name.contains("..") || name.startsWith("/")) throw new IllegalArgumentException(name);
        return new File(home, name);
    }

    private static SecretKey wrapper(boolean create) throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance(STORE);
        store.load(null);
        SecretKey old = (SecretKey)store.getKey(WRAP, null);
        if (old != null) return old;
        if (!create) throw new GeneralSecurityException("no wrapping key");
        KeyGenerator maker = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE);
        maker.init(new KeyGenParameterSpec.Builder(WRAP, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return maker.generateKey();
    }

    private interface Try<T> { T run() throws GeneralSecurityException, IOException; }

    private static <T> T patient(Try<T> what) throws GeneralSecurityException, IOException {
        for (int i = 1; ; i++) {
            try { return what.run(); } catch (AEADBadTagException | KeyPermanentlyInvalidatedException sure) { throw sure; } catch (GeneralSecurityException | RuntimeException odd) {
                if (i == 5) throw odd instanceof GeneralSecurityException ? (GeneralSecurityException)odd : new GeneralSecurityException(odd);
                try { Thread.sleep(40L << i); } catch (InterruptedException stop) { throw new IOException(stop); }
            }
        }
    }

    private static synchronized SecretKey key(boolean create) throws GeneralSecurityException, IOException {
        if (key != null) return key;
        File kept = new File(home, "key");
        Cipher box = Cipher.getInstance(SEAL);
        try {
            byte[] raw = Files.readAllBytes(kept.toPath());
            if (raw.length != NONCE + 32 + TAG) throw new IOException("incomplete file key");
            return key = new SecretKeySpec(patient(() -> {
                box.init(Cipher.DECRYPT_MODE, wrapper(false), new GCMParameterSpec(TAG * 8, raw, 0, NONCE));
                return box.doFinal(raw, NONCE, raw.length - NONCE);
            }), "AES");
        } catch (NoSuchFileException absent) {
            if (!create) throw absent;
        }
        byte[] fresh = new byte[32];
        dice.nextBytes(fresh);
        box.init(Cipher.ENCRYPT_MODE, wrapper(true));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(box.getIV());
        out.write(box.doFinal(fresh));
        write(kept, out.toByteArray());
        return key = new SecretKeySpec(fresh, "AES");
    }

    private static byte[] seal(String name, long n, byte[] bytes) throws GeneralSecurityException, IOException {
        byte[] nonce = new byte[NONCE];
        dice.nextBytes(nonce);
        Cipher box = Cipher.getInstance(SEAL);
        box.init(Cipher.ENCRYPT_MODE, key(true), new GCMParameterSpec(TAG * 8, nonce));
        box.updateAAD((name + " " + n).getBytes(StandardCharsets.UTF_8));
        byte[] shut = box.doFinal(bytes);
        return ByteBuffer.allocate(4 + NONCE + shut.length).putInt(shut.length).put(nonce).put(shut).array();
    }

    private static void sync(File dir) throws IOException {
        try {
            FileDescriptor at = Os.open(dir.getPath(), OsConstants.O_RDONLY, 0);
            try { Os.fsync(at); } finally { Os.close(at); }
        } catch (ErrnoException odd) { throw new IOException("a folder was not synced", odd); }
    }

    private static void write(File to, byte[]... parts) throws IOException {
        File part = new File(to.getPath() + ".part");
        try (FileOutputStream out = new FileOutputStream(part)) {
            for (byte[] one : parts) out.write(one);
            out.getFD().sync();
        }
        if (!part.renameTo(to)) throw new IOException("not renamed");
        sync(to.getParentFile());
    }

    static synchronized void put(String name, byte[] bytes) throws GeneralSecurityException, IOException {
        File to = inside(name);
        if (blocked.contains(name) || protectedFiles.contains(name)) throw new IOException("unreadable " + to.getName());
        if (!to.getParentFile().isDirectory()) throw new IOException("no folder");
        byte[] sealed = seal(name, 0, bytes);
        next.remove(name);
        write(to, MARK, sealed);
        next.put(name, new End(1, MARK.length + sealed.length));
    }

    static synchronized void putFile(String path, String name, byte[] bytes) throws GeneralSecurityException, IOException {
        put(path + ".name", name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        put(path, bytes);
    }

    static synchronized void add(String name, List<byte[]> all) throws GeneralSecurityException, IOException {
        File to = inside(name);
        if (protectedFiles.contains(name)) throw new IOException("unreadable " + to.getName());
        End end = next.get(name);
        if (end == null || to.length() != end.length) {
            byte[] old = get(name);
            if (!next.containsKey(name)) put(name, old == null ? new byte[0] : old);
            end = next.get(name);
        }
        long at = end.index;
        next.remove(name);
        try (RandomAccessFile out = new RandomAccessFile(to, "rw")) {
            if (out.length() != end.length) throw new IOException("file changed");
            out.seek(end.length);
            try {
                for (byte[] one : all) out.write(seal(name, at++, one));
                out.getFD().sync();
            } catch (IOException | GeneralSecurityException failed) {
                out.setLength(end.length);
                throw failed;
            }
            next.put(name, new End(at, out.length()));
        }
    }

    private static byte[] record(String name, byte[] raw, int at, long n) throws GeneralSecurityException, IOException {
        int size = size(raw, at);
        if (size < 0) return null;
        Cipher box = Cipher.getInstance(SEAL);
        box.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(TAG * 8, raw, at + 4, NONCE));
        box.updateAAD((name + " " + n).getBytes(StandardCharsets.UTF_8));
        try { return box.doFinal(raw, at + 4 + NONCE, size); } catch (AEADBadTagException bad) { return null; }
    }

    private static int size(byte[] raw, int at) {
        int size = raw.length - at < 4 ? -1 : ByteBuffer.wrap(raw, at, 4).getInt();
        return size < TAG || size > raw.length - at - 4 - NONCE ? -1 : size;
    }

    static synchronized byte[] get(String name) throws GeneralSecurityException, IOException {
        File from = inside(name);
        next.remove(name);
        blocked.add(name);
        byte[] raw;
        try {
            raw = Files.readAllBytes(from.toPath());
        } catch (NoSuchFileException absent) {
            blocked.remove(name);
            return null;
        }
        if (raw.length == 0 || raw[0] != MARK[0]) {
            if (raw.length >= MARK.length && Arrays.equals(raw, 1, MARK.length, MARK, 1, MARK.length)) throw new IOException("damaged header");
            blocked.remove(name);
            return raw;
        }
        if (raw.length <= MARK.length || !Arrays.equals(Arrays.copyOf(raw, MARK.length), MARK)) throw new IOException("damaged header");
        ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length);
        int at = MARK.length;
        long n = 0;
        while (at < raw.length) {
            byte[] one = record(name, raw, at, n);
            int size = size(raw, at);
            if (one != null) {
                out.write(one);
                at += 4 + NONCE + size;
                n++;
                continue;
            }
            if (n == 0) throw new IOException("damaged first record");
            if (size >= 0 && record(name, raw, at + 4 + NONCE + size, n + 1) != null) throw new IOException("damaged between records");
            preserve(from);
            write(from, Arrays.copyOf(raw, at));
            Report.add("kept a copy after an interrupted save of " + from.getName());
            break;
        }
        next.put(name, new End(n, at));
        blocked.remove(name);
        return out.toByteArray();
    }

    static byte[] load(String name, boolean status) {
        try {
            byte[] bytes = get(name);
            if (bytes == null) return status ? new byte[] { 1 } : new byte[0];
            return status ? ByteBuffer.allocate(1 + bytes.length).put((byte)2).put(bytes).array() : bytes;
        } catch (GeneralSecurityException | IOException | RuntimeException bad) {
            Report.add(new File(name).getName() + " can not be read: " + bad);
            return new byte[0];
        }
    }

    private static void preserve(File from) throws IOException {
        for (int n = 1; ; n++) {
            File to = new File(from.getPath() + ".interrupted-" + n);
            try {
                Files.copy(from.toPath(), to.toPath());
                try (RandomAccessFile copy = new RandomAccessFile(to, "rw")) { copy.getFD().sync(); }
                sync(from.getParentFile());
                return;
            } catch (java.nio.file.FileAlreadyExistsException taken) { }
        }
    }

    static synchronized void protect(String name) {
        next.remove(name);
        protectedFiles.add(name);
    }

    static synchronized void allow(String name) { protectedFiles.remove(name); }

    static synchronized boolean aside(String name) {
        if (!protectedFiles.contains(name)) return false;
        File from = inside(name);
        try {
            preserve(from);
            Files.delete(from.toPath());
            sync(from.getParentFile());
            blocked.remove(name);
            protectedFiles.remove(name);
            return true;
        } catch (IOException failed) {
            Report.add("cannot set aside " + from.getName() + ": " + failed);
            return false;
        }
    }

    static synchronized void clean(Map<String, String> desks, long before) {
        for (String room : desks.keySet()) {
            if (protectedFiles.contains(room + "/desk") || protectedFiles.contains(room + "/outbox")) return;
        }
        List<File> unused = new java.util.ArrayList<>();
        for (String room : desks.keySet()) {
            File[] files = inside(room).listFiles((dir, name) -> name.startsWith("file-"));
            if (files == null) continue;
            for (File file : files) if (file.lastModified() < before) unused.add(file);
        }
        for (String desk : desks.values()) unused.removeIf(file -> desk.contains(file.getName().replace(".name", "")));
        for (String room : desks.keySet()) {
            if (unused.isEmpty()) return;
            byte[] raw = load(room + "/outbox", true);
            if (raw.length == 0) return;
            String waiting = new String(raw, java.nio.charset.StandardCharsets.ISO_8859_1);
            unused.removeIf(file -> waiting.contains(file.getName().replace(".name", "")));
        }
        for (File file : unused) if (file.delete()) next.remove(file.getParentFile().getName() + "/" + file.getName());
    }

    static synchronized void wipe(String name) {
        File room = inside(name);
        File[] all = room.listFiles();
        if (all != null) for (File one : all) {
            next.remove(name + "/" + one.getName());
            blocked.remove(name + "/" + one.getName());
            protectedFiles.remove(name + "/" + one.getName());
            one.delete();
        }
        room.delete();
    }

    static void thin(String room, int most) {
        File[] all = inside(room).listFiles((dir, name) -> name.startsWith("s-"));
        if (all == null || all.length <= most) return;
        Arrays.sort(all, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (int i = most; i < all.length; i++) all[i].delete();
    }

    private static KeyStore.PrivateKeyEntry pair() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance(STORE);
        store.load(null);
        if (!store.containsAlias(SIGN)) {
            boolean strong = true;
            try { make(true); } catch (ProviderException none) {
                strong = false;
                make(false);
            }
            Report.add("made a key " + (strong ? "in the secure chip" : "in the secure part of the processor"));
        }
        return (KeyStore.PrivateKeyEntry)store.getEntry(SIGN, null);
    }

    private static void make(boolean strong) throws GeneralSecurityException {
        KeyPairGenerator maker = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE);
        maker.initialize(new KeyGenParameterSpec.Builder(SIGN, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_SHA256).setIsStrongBoxBacked(strong).build());
        maker.generateKeyPair();
    }

    private static byte[] half(BigInteger n) {
        byte[] raw = n.toByteArray(), out = new byte[32];
        int size = Math.min(raw.length, 32);
        System.arraycopy(raw, raw.length - size, out, 32 - size, size);
        return out;
    }

    static byte[] halves() {
        try {
            ECPublicKey open = (ECPublicKey)patient(Vault::pair).getCertificate().getPublicKey();
            return ByteBuffer.allocate(64).put(half(open.getW().getAffineX())).put(half(open.getW().getAffineY())).array();
        } catch (GeneralSecurityException | IOException | RuntimeException odd) {
            Report.add("there is no key: " + odd);
            return new byte[0];
        }
    }

    private static boolean timed;

    static byte[] sign(byte[] text) {
        long began = android.os.SystemClock.elapsedRealtime();
        byte[] out = signed(text);
        long took = android.os.SystemClock.elapsedRealtime() - began;
        if (!timed || took > 400) Report.add("signed in " + took + " ms");
        timed = true;
        return out;
    }

    private static byte[] signed(byte[] text) {
        try {
            return patient(() -> {
                PrivateKey mine = pair().getPrivateKey();
                Signature pen = Signature.getInstance("SHA256withECDSA");
                pen.initSign(mine);
                pen.update(text);
                return pen.sign();
            });
        } catch (GeneralSecurityException | IOException | RuntimeException odd) {
            Report.add("nothing was signed: " + odd);
            return new byte[0];
        }
    }
}
