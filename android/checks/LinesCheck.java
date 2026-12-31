package io.github.onenoted.blud;

import java.util.List;

public final class LinesCheck {
    private static int bad;

    private static void hides(String said, String... secrets) {
        String out = Lines.clean(said);
        for (String one : secrets) if (out.contains(one)) {
            bad++;
            System.out.println("kept a secret in: " + out.replace(one, "****"));
        }
    }

    private static void keeps(String said) {
        if (Lines.clean(said).equals(said)) return;
        bad++;
        System.out.println("lost a line: " + said + " -> " + Lines.clean(said));
    }

    private static void trap(String why, String expected) {
        byte[] text = why.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] tomb = new byte[text.length + 2];
        tomb[0] = 114;
        tomb[1] = (byte)text.length;
        System.arraycopy(text, 0, tomb, 2, text.length);
        String line = Lines.tomb(tomb).get(1);
        if (!line.equals(expected) || !Lines.clean(line).equals(expected)) throw new AssertionError(line);
    }

    public static void main(String[] none) {
        String code = "ABCD" + "EFGH" + "JKLM", token = "eyJ" + "hbGciOiJFUzI1NiJ9" + ".eyJzdWIiOiJ4In0" + ".c2lnbmF0dXJlLXNpZ25hdHVyZQ";
        hides("asked https://box.example.net/pair#token=" + code + " and failed", "box", "example", code);
        hides("blud://pair?pairingUrl=http%3A%2F%2Fbox%3A80%2Fpair%23token%3D" + code, code, "pairingUrl", "box");
        hides("Unable to resolve host \"prod-1234.tunnel.example\": No address", "prod-1234", "tunnel");
        hides("no route to prod-1234abcd.tunnel.example:443 today", "prod-1234", "tunnel.example");
        hides("failed to connect to acacia.tail12.ts.net/100.64.1.2 (port 443)", "acacia", "tail12", "100.64");
        hides("refused by 192.168.1.4:3773 and fd7a:115c:a1e0::1", "192.168", "fd7a", "115c");
        hides("Authorization: Bearer " + token, token.substring(5, 20), "c2lnbmF0dXJl");
        hides("key 0f8fad5bd9cb469fa1652f3b1c0de123 was refused", "0f8fad5b");
        hides("panicked while showing \"Move billing to the new ledger\" to ada@example.org", "billing", "ledger", "ada", "example");
        hides("open 'Plan the regatta' failed", "regatta");
        keeps("state: lost, T3 Code stopped answering.");
        keeps("shown 812 ms after the process started, 1204 sessions");
        keeps("graphics Adreno (TM) 830, driver 2150637568, vulkan 1.3.284, vendor 5143");
        keeps("no line after 10004 ms, kind 3, java.net.SocketTimeoutException");
        keeps("screen 2184x1968 px, 832x749 dp, density 2.625, text 1.0, portrait");
        keeps("index 7 is out of bounds in blud.inbox.recount");
        keeps("12-30 13:15:00.012 scrolling: 34 pictures in 281 ms, 120 a second, longest wait 8.2");
        keeps("slow frame 45.6: before 42.9, draw 2.7");
        keeps("ms for 240 frames: draw 0.6, show 1.3, after vsync 0.1, finger to queue 1.7");
        hides("12-30 13:15:00.012 not saved: java.io.IOException: regatta-message PrivateProject office-pc", "regatta", "Private", "office");
        hides("picture not loaded, from the computer: IOException private title", "private", "title");
        hides("the end of Confidential is damaged, 27 bytes left out", "Confidential");
        hides("my secret file can not be read: IOException", "secret");
        hides("said private message", "private", "message");
        hides("stopped by an exception on secret-thread", "secret");
        hides("Bearer short token=quack key: trick /home/fred/project/private.java foo.so", "short", "quack", "trick", "fred", "project", "private.java", "foo");
        trap("trap: bounds_check in blud.private at app/talk/pages.blood:12: index 4 out of bounds for len 3", "blood trap: bounds_check at app/talk/pages.blood:12");
        trap("trap: utf8_boundary in #ab12 at std/text.blood:145", "blood trap: utf8_boundary at std/text.blood:145");
        trap("trap: assertion_failed in secret (expr 19)", "blood trap: assertion_failed");
        trap("trap: integer_overflow in secret at /home/fred/app/private.blood:9", "blood trap: integer_overflow");
        trap("trap: bounds_check in secret at app/../private.blood:9", "blood trap: bounds_check");
        trap("trap: private in secret at app/talk/pages.blood:12", "said (words)");
        trap("private trap: bounds_check in secret at app/talk/pages.blood:12", "said (words)");
        hides("blood trap: bounds_check at app/talk/pages.blood:12 private words", "private", "words");
        String report = Lines.report("head\n", List.of("old", "新".repeat(87377), "latest"));
        if (!report.startsWith("head\n新") || !report.endsWith("latest\n") || report.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 262144) bad++;
        List<String> fault = Lines.fault(new IllegalStateException("cannot open https://box.example.net/" + code, new java.io.IOException("Plan the regatta")));
        for (String line : fault) if (line.contains("box") || line.contains(code) || line.contains("regatta") || line.contains("cannot")) {
            bad++;
            System.out.println("a message stayed in: " + line);
        }
        if (!fault.get(0).equals("java.lang.IllegalStateException")) bad++;
        byte[] tomb = { 48, 7, 82, 15, 18, 7, 'S', 'I', 'G', 'S', 'E', 'G', 'V', 34, 4, 'M', 'A', 'P', 'E', (byte)130, 1, 27, 8, 7, 18, 23, 34, 21, 8, 16, 34, 4, 'd', 'r', 'a', 'w', 40, 8, 50, 9, '/', 'a', '/', 'b', 'l', 'u', 'd', '.', 's', 'o' };
        List<String> native_ = Lines.tomb(tomb);
        if (!native_.get(0).equals("signal SIGSEGV MAPE")) {
            bad++;
            System.out.println(native_);
        }
        System.out.println(bad == 0 ? "the report keeps no secrets" : bad + " failed");
        System.exit(bad == 0 ? 0 : 1);
    }
}
