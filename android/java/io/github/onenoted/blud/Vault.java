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
    private static final Map<String, Long> next = new HashMap<>();
    private static final SecureRandom dice = new SecureRandom();
    private static File home;
    private static SecretKey key;

    static void open(Context on) { home = on.getFilesDir(); }

    static File inside(String name) {
        if (name.contains("..") || name.startsWith("/")) throw new IllegalArgumentException(name);
        return new File(home, name);
    }

    private static SecretKey wrapper() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance(STORE);
        store.load(null);
        SecretKey old = (SecretKey)store.getKey(WRAP, null);
        if (old != null) return old;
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

    private static synchronized SecretKey key() throws GeneralSecurityException, IOException {
        if (key != null) return key;
        File kept = new File(home, "key");
        Cipher box = Cipher.getInstance(SEAL);
        if (kept.length() > NONCE) {
            byte[] raw = Files.readAllBytes(kept.toPath());
            try {
                return key = new SecretKeySpec(patient(() -> {
                    box.init(Cipher.DECRYPT_MODE, wrapper(), new GCMParameterSpec(TAG * 8, raw, 0, NONCE));
                    return box.doFinal(raw, NONCE, raw.length - NONCE);
                }), "AES");
            } catch (AEADBadTagException | KeyPermanentlyInvalidatedException lost) {
                Report.add("the key of the files is lost: " + lost);
                Files.move(kept.toPath(), new File(home, "key.lost").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
        byte[] fresh = new byte[32];
        dice.nextBytes(fresh);
        box.init(Cipher.ENCRYPT_MODE, wrapper());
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
        box.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(TAG * 8, nonce));
        box.updateAAD((name + " " + n).getBytes(StandardCharsets.UTF_8));
        byte[] shut = box.doFinal(bytes);
        return ByteBuffer.allocate(4 + NONCE + shut.length).putInt(shut.length).put(nonce).put(shut).array();
    }

    private static void sync(File dir) {
        try {
            FileDescriptor at = Os.open(dir.getPath(), OsConstants.O_RDONLY, 0);
            try { Os.fsync(at); } finally { Os.close(at); }
        } catch (ErrnoException odd) { Report.add("a folder was not synced: " + odd); }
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
        if (!to.getParentFile().isDirectory()) throw new IOException("no folder");
        write(to, MARK, seal(name, 0, bytes));
        next.put(name, 1L);
    }

    static synchronized void add(String name, List<byte[]> all) throws GeneralSecurityException, IOException {
        File to = inside(name);
        Long at = next.get(name);
        if (at == null || to.length() == 0) {
            put(name, get(name));
            at = next.get(name);
        }
        long end = to.length();
        try (RandomAccessFile out = new RandomAccessFile(to, "rw")) {
            out.seek(end);
            try {
                for (byte[] one : all) out.write(seal(name, at++, one));
                out.getFD().sync();
            } catch (IOException full) {
                out.setLength(end);
                throw full;
            }
        }
        next.put(name, at);
    }

    static synchronized byte[] get(String name) {
        File from = inside(name);
        try {
            if (!from.isFile()) return new byte[0];
            key();
            byte[] raw = Files.readAllBytes(from.toPath());
            if (raw.length < MARK.length || !Arrays.equals(Arrays.copyOf(raw, MARK.length), MARK)) return raw;
            ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length);
            int at = MARK.length;
            long n = 0;
            while (raw.length - at >= 4 + NONCE + TAG) {
                int size = ByteBuffer.wrap(raw, at, 4).getInt();
                if (size < TAG || size > raw.length - at - 4 - NONCE) break;
                Cipher box = Cipher.getInstance(SEAL);
                box.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG * 8, raw, at + 4, NONCE));
                box.updateAAD((name + " " + n).getBytes(StandardCharsets.UTF_8));
                try { out.write(box.doFinal(raw, at + 4 + NONCE, size)); } catch (GeneralSecurityException damaged) { break; }
                at += 4 + NONCE + size;
                n++;
            }
            if (at < raw.length) {
                Report.add("the end of " + from.getName() + " is damaged, " + (raw.length - at) + " bytes left out");
                Files.copy(from.toPath(), new File(from.getPath() + ".damaged").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                try (RandomAccessFile cut = new RandomAccessFile(from, "rw")) {
                    cut.setLength(at);
                    cut.getFD().sync();
                }
            }
            next.put(name, n);
            return out.toByteArray();
        } catch (GeneralSecurityException | IOException odd) {
            Report.add(from.getName() + " can not be read: " + odd);
            return new byte[0];
        }
    }

    static synchronized void wipe(String name) {
        File room = inside(name);
        File[] all = room.listFiles();
        if (all != null) for (File one : all) {
            next.remove(name + "/" + one.getName());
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
