package io.github.onenoted.blud;

import java.io.File;
import java.io.IOException;

final class Shares {
    static File fresh(File room, String name) throws IOException {
        return File.createTempFile("file-share-", "-" + name, room);
    }

    static String label(String name) { return name.replaceFirst("^file-(?:share-[0-9]+-)?", ""); }
}
