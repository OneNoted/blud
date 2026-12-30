package io.github.onenoted.blud;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

final class Shares {
    static final int MAX_FILES = 20;

    static String issue(int count, String words) {
        if (count > MAX_FILES) return "choose up to " + MAX_FILES + " files at a time";
        if (words != null && words.length() > 100_000) return "share up to 100,000 characters at a time";
        return "";
    }
    static String mark(String words) {
        try {
            StringBuilder out = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(words.getBytes(StandardCharsets.UTF_8))) out.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
            return out.substring(0, 40);
        } catch (NoSuchAlgorithmException never) { throw new IllegalStateException(never); }
    }

    static File picture(File folder, String room, String key) {
        return new File(folder, "seen-" + mark(key.startsWith("https://") || key.startsWith("http://") ? key : room + key));
    }

    static File fresh(File room, String name) throws IOException {
        return File.createTempFile("file-share-", "-" + name, room);
    }

    static String label(String name) { return name.replaceFirst("^file-(?:share-[0-9]+-)?", ""); }
}
