package io.github.onenoted.blud;

import java.io.File;
import java.io.IOException;
final class Shares {
    static final int MAX_FILES = 20;

    static String issue(int count, String words) {
        if (count > MAX_FILES) return "choose up to " + MAX_FILES + " files at a time";
        if (words != null && words.length() > 100_000) return "share up to 100,000 characters at a time";
        return "";
    }
    static File fresh(File room, String name) throws IOException {
        return File.createTempFile("file-share-", "-" + name, room);
    }
}
