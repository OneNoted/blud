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
        String facts = Lines.facts(List.of(
            "12-30 13:15:00.012 slow frame 29.4: private message",
            "graphics computer-name, driver 42, vulkan 1.3.2, vendor 77",
            "earlier end at 12-29 17:00:00: native crash, status 11, memory 50 MB",
            "stopped by an exception on secret-thread", "exception in PrivateProject",
            "said title plan the regatta", "  #0 1f45 private.so myKey", "private.java",
            "192.168.0.1 user@example.org", "Bearer " + token, "key " + code));
        if (!facts.equals("vulkan 1.3.2, vendor 77, driver 42\nslow frames logged: 1, longest 29.4 ms\nlast faults: native crash, status 11, memory 50 MB\nuncaught exception\nexception\n")) bad++;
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
