package io.github.onenoted.blud;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.security.keystore.KeyPermanentlyInvalidatedException;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.ProviderException;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.List;
import java.util.Map;
import java.util.Arrays;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class Vault {
    private static final String STORE = "AndroidKeyStore", WRAP = "blud files", SIGN = "blud sign-in", SEAL = "AES/GCM/NoPadding";
    private static final int NONCE = 12, TAG = 16;
    private static long cabinet;
    private static long current() { return cabinet; }
    private static native long create(String home);
    private static native byte[] read(long cabinet, String name, boolean status);
    private static native boolean replace(long cabinet, String name, byte[] bytes);
    private static native boolean append(long cabinet, String name, List<byte[]> parts);
    private static native void guard(long cabinet, String name, boolean on);
    private static native boolean repair(long cabinet, String name);
    private static native boolean store(String path, byte[] bytes);
    private static native void prune(long cabinet, String desks, long before);
    private static native void drop(long cabinet, String room);
    private static native void trim(long cabinet, String room, boolean sessions);
    private static final SecureRandom dice = new SecureRandom();
    private static File home;
    private static SecretKey key;
    private static boolean lost;
    private static native boolean restart(long cabinet);
    private static native int records(String home);

    static void open(Context on) { open(on.getFilesDir()); }

    static synchronized void open(File dir) {
        home = dir;
        key = null;
        lost = false;
        cabinet = create(dir.getAbsolutePath());
        if (cabinet == 0) throw new IllegalStateException("storage unavailable");
    }

    static File inside(String name) {
        if (name.contains("..") || name.startsWith("/")) throw new IllegalArgumentException(name);
        return new File(home, name);
    }

    private static SecretKey wrapper(String alias, boolean create) throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance(STORE);
        store.load(null);
        SecretKey old = (SecretKey)store.getKey(alias, null);
        if (old == null) {
            store.load(null);
            old = (SecretKey)store.getKey(alias, null);
        }
        if (old != null) return old;
        if (!create) throw new MissingKey();
        KeyGenerator maker = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE);
        maker.init(new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return maker.generateKey();
    }

    private static SecretKey loadKey(boolean create) throws GeneralSecurityException, IOException {
        byte[] raw;
        try { raw = Files.readAllBytes(new File(home, "key").toPath()); }
        catch (NoSuchFileException absent) {
            if (!create) throw new MissingKey();
            int found = records(home.getAbsolutePath());
            if (found < 0) throw new IOException("cannot check saved files");
            if (found > 0) throw new MissingKey();
            return makeKey(home, WRAP);
        }
        if (raw.length != NONCE + 32 + TAG) throw new MissingKey();
        String alias;
        try { alias = new String(Files.readAllBytes(new File(home, "wrap").toPath()), StandardCharsets.UTF_8); }
        catch (NoSuchFileException legacy) { alias = WRAP; }
        if (!alias.equals(WRAP) && !alias.startsWith(WRAP + " ")) throw new MissingKey();
        Cipher box = Cipher.getInstance(SEAL);
        box.init(Cipher.DECRYPT_MODE, wrapper(alias, false), new GCMParameterSpec(TAG * 8, raw, 0, NONCE));
        return new SecretKeySpec(box.doFinal(raw, NONCE, raw.length - NONCE), "AES");
    }

    private static SecretKey makeKey(File dir, String alias) throws GeneralSecurityException, IOException {
        byte[] fresh = new byte[32];
        dice.nextBytes(fresh);
        Cipher box = Cipher.getInstance(SEAL);
        box.init(Cipher.ENCRYPT_MODE, wrapper(alias, true));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(box.getIV());
        out.write(box.doFinal(fresh));
        if (!store(new File(dir, "key").getPath(), out.toByteArray())) throw new IOException("key not saved");
        return new SecretKeySpec(fresh, "AES");
    }

    private static synchronized int openKey(boolean create) {
        if (key != null) return 1;
        if (!lost) {
            try { key = loadKey(create); return 1; }
            catch (GeneralSecurityException | IOException | RuntimeException error) {
                Shell.fault("Vault.openKey", error);
                lost = gone(error) || error instanceof AEADBadTagException;
            }
        }
        if (lost && create) Shell.ui(146, 0, "");
        return lost ? 2 : 0;
    }

    private static boolean freshKey(String path) throws GeneralSecurityException, IOException {
        File dir = new File(path);
        String alias = WRAP + " " + java.util.UUID.randomUUID();
        if (!store(new File(dir, "wrap").getPath(), alias.getBytes(StandardCharsets.UTF_8))) return false;
        makeKey(dir, alias);
        return true;
    }

    static synchronized boolean startOver() {
        if (!lost || !restart(cabinet)) return false;
        key = null;
        lost = false;
        return true;
    }

    private static byte[] seal(byte[] identity, byte[] bytes) throws GeneralSecurityException, IOException {
        byte[] nonce = new byte[NONCE];
        dice.nextBytes(nonce);
        Cipher box = Cipher.getInstance(SEAL);
        box.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG * 8, nonce));
        box.updateAAD(identity);
        return ByteBuffer.allocate(NONCE + bytes.length + TAG).put(nonce).put(box.doFinal(bytes)).array();
    }

    private static byte[] unseal(byte[] identity, byte[] raw) throws GeneralSecurityException, IOException {
        Cipher box = Cipher.getInstance(SEAL);
        box.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG * 8, raw, 0, NONCE));
        box.updateAAD(identity);
        try { return box.doFinal(raw, NONCE, raw.length - NONCE); } catch (AEADBadTagException bad) { return null; }
    }

    static synchronized void put(String name, byte[] bytes) throws IOException {
        if (!replace(cabinet, name, bytes)) throw new IOException("save failed");
    }

    static synchronized void putFile(String path, String name, byte[] bytes) throws IOException {
        put(path + ".name", name.getBytes(StandardCharsets.UTF_8));
        put(path, bytes);
    }

    static synchronized void add(String name, List<byte[]> all) throws IOException {
        if (!append(cabinet, name, all)) throw new IOException("append failed");
    }

    enum State { MISSING, CONTENT, DAMAGED }
    record Opened(State state, byte[] bytes) {}
    static class Unavailable extends Exception {}
    static final class LostKey extends Unavailable {}
    static final class LaterVersion extends Unavailable {}

    static synchronized Opened opened(String name) throws Unavailable {
        byte[] raw = read(cabinet, name, true);
        if (raw == null) throw new Unavailable();
        if (raw.length == 0) return new Opened(State.DAMAGED, raw);
        if (raw[0] == 1) return new Opened(State.MISSING, new byte[0]);
        if (raw[0] == 3) throw new LostKey();
        if (raw[0] == 4) throw new LaterVersion();
        return new Opened(State.CONTENT, Arrays.copyOfRange(raw, 1, raw.length));
    }

    static synchronized byte[] cached(String name) {
        byte[] data = read(cabinet, name, false);
        return data == null ? new byte[0] : data;
    }

    interface Read { void run() throws Unavailable; }
    private static native long retryAfter(long attempt);

    static void whenReady(ScheduledExecutorService worker, BooleanSupplier current, Read read) {
        whenReady(worker, current, event -> {}, read);
    }

    static void whenReady(ScheduledExecutorService worker, BooleanSupplier current, java.util.function.Consumer<String> status, Read read) {
        worker.execute(new Runnable() {
            long attempt;
            @Override public void run() {
                if (!current.getAsBoolean()) return;
                try { read.run(); }
                catch (LostKey gone) { status.accept("lost"); }
                catch (LaterVersion newer) { status.accept("newer"); }
                catch (Unavailable later) {
                    if (attempt == 0) status.accept("away");
                    worker.schedule(this, retryAfter(attempt++), TimeUnit.MILLISECONDS);
                }
            }
        });
    }

    private static void recovered(boolean answers) {
        android.util.Log.w("Pocket", answers ? "Damaged notification replies set aside" : "Damaged local cache set aside");
        if (answers && Core.on != null) {
            Bell.prefs(Core.on).edit().putBoolean("check-answers", true).apply();
            Shell.ui(147, 0, "");
        }
    }

    static synchronized void protect(String name) { guard(cabinet, name, true); }
    static synchronized void allow(String name) { guard(cabinet, name, false); }
    static synchronized boolean aside(String name) { return repair(cabinet, name); }
    static synchronized void clean(Map<String, String> desks, long before) { prune(cabinet, new org.json.JSONObject(desks).toString(), before); }
    static synchronized void wipe(String name) { drop(cabinet, name); }
    static synchronized void thin(String room, boolean sessions) { trim(cabinet, room, sessions); }

    private static final class MissingKey extends GeneralSecurityException {}

    static boolean gone(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause())
            if (cause instanceof KeyPermanentlyInvalidatedException || cause instanceof MissingKey) return true;
        return false;
    }

    private static synchronized KeyStore.PrivateKeyEntry pair() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance(STORE);
        store.load(null);
        KeyStore.PrivateKeyEntry entry = (KeyStore.PrivateKeyEntry)store.getEntry(SIGN, null);
        if (entry == null) {
            store.load(null);
            entry = (KeyStore.PrivateKeyEntry)store.getEntry(SIGN, null);
        }
        if (entry == null) throw new MissingKey();
        return entry;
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

    private static byte[] point(KeyStore.PrivateKeyEntry entry) {
        ECPublicKey open = (ECPublicKey)entry.getCertificate().getPublicKey();
        return ByteBuffer.allocate(64).put(half(open.getW().getAffineX())).put(half(open.getW().getAffineY())).array();
    }

    private static boolean invalidated;

    static synchronized byte[] halves(boolean create) throws GeneralSecurityException, IOException {
        try {
            if (invalidated) throw new MissingKey();
            KeyStore.PrivateKeyEntry entry = pair();
            if (create) Signature.getInstance("SHA256withECDSA").initSign(entry.getPrivateKey());
            return point(entry);
        } catch (GeneralSecurityException | IOException | RuntimeException error) {
            if (!gone(error)) throw error;
            if (!create) return new byte[0];
            if (!store(inside("new-sign-in").getPath(), new byte[]{'1'})) throw new IOException("cannot mark previous sign-ins");
            try { make(true); } catch (ProviderException none) { make(false); }
            invalidated = false;
            return point(pair());
        }
    }

    private static boolean timed;

    static synchronized byte[] sign(byte[] request) throws GeneralSecurityException, IOException {
        long began = android.os.SystemClock.elapsedRealtime();
        KeyStore.PrivateKeyEntry entry = pair();
        if (request.length <= 64 || !Arrays.equals(point(entry), Arrays.copyOf(request, 64))) throw new MissingKey();
        byte[] out;
        try {
            Signature pen = Signature.getInstance("SHA256withECDSA");
            pen.initSign(entry.getPrivateKey());
            pen.update(request, 64, request.length - 64);
            out = pen.sign();
        } catch (GeneralSecurityException | RuntimeException error) {
            if (gone(error)) invalidated = true;
            throw error;
        }
        long took = android.os.SystemClock.elapsedRealtime() - began;
        if (!timed || took > 400) Report.add("signed in " + took + " ms");
        timed = true;
        return out;
    }
}
