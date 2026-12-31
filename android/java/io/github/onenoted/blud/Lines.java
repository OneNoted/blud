package io.github.onenoted.blud;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Lines {
    private static final Pattern ADDRESS = Pattern.compile("[A-Za-z][A-Za-z0-9+.-]*://\\S*");
    private static final Pattern QUOTED = Pattern.compile("\"[^\"]*\"?|“[^”]*”?|`[^`]*`?|(?<![A-Za-z])'[^']*'?");
    private static final Pattern NUMBERS = Pattern.compile("\\b\\d{1,3}(\\.\\d{1,3}){3}\\b(:\\d+)?|\\b[0-9A-Fa-f]{0,4}(:[0-9A-Fa-f]{0,4}){3,}\\b");
    private static final Pattern MAIL = Pattern.compile("\\S+@\\S+");
    private static final Pattern DOTTED = Pattern.compile("[A-Za-z0-9_$-]+(\\.[A-Za-z0-9_$<>-]+)+");
    private static final Pattern LONG = Pattern.compile("[A-Za-z0-9_+/=-]{24,}");
    private static final Pattern OURS = Pattern.compile("(java|javax|android|androidx|com\\.android|dalvik|libcore|sun|jdk|org\\.bloodlang|io\\.github\\.onenoted\\.blud|blud|droid|ui|std|http)\\..*|[0-9.]+|TLSv[0-9.]+");

    private static final Pattern DETAIL = Pattern.compile("(not saved|not written|the key of the files is lost|a folder was not synced|there is no key|nothing was signed|camera|the update failed|picture not loaded, [^:]+): ([\\w.]+).*");
    private static final Pattern PRIVATE = Pattern.compile("(?i)\\b(?:token|bearer|key)[ :=]+\\S+|\\S*[/\\\\]\\S+|\\b0x[0-9a-f]+");
    private static final Pattern STAMP = Pattern.compile("^\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d\\.\\d{3} ");

    private static final String KIND = "(integer_overflow|division_by_zero|shift_out_of_bounds|bounds_check|requires_violation|ensures_violation|arena_out_of_memory|step_budget_exceeded|assertion_failed|utf8_boundary|heap_budget_exceeded|callback_off_thread|host_memory_limit|host_depth_limit|buffer_copy_budget_exceeded|host_step_limit|empty_read|use_after_free|double_free|change_under_view|deadlock)";
    private static final String SOURCE = "((?:app|line|android|desktop|pkg|std)(?:/[a-z0-9_]{1,48}){1,8}\\.blood:[1-9][0-9]{0,5})";
    private static final Pattern TRAP = Pattern.compile("(?:blood )?trap: " + KIND + " in \\S+ (?:at |\\()" + SOURCE + "(?=[: ]|$)");
    private static final Pattern CODE = Pattern.compile("(?:blood )?trap: " + KIND + " in ");
    private static final Pattern PLACE = Pattern.compile("blood trap: " + KIND + "(?: at " + SOURCE + ")?");

    private Lines() { }

    static String clean(String said) {
        String s = String.valueOf(said).replaceAll("[\\p{Cc}\\p{Cf}]+", " ");
        Matcher stamp = STAMP.matcher(s);
        if (stamp.find()) return stamp.group() + clean(s.substring(stamp.end()));
        if (s.contains(" can not be read: ")) return "a file can not be read";
        if (s.startsWith("the end of ")) s = s.replaceFirst("the end of .* is damaged", "the end of a file is damaged");
        if (s.startsWith("stopped by an exception on ")) return "stopped by an exception";
        if (s.startsWith("blood trap:")) return PLACE.matcher(s).matches() ? s : "blood trap:";
        if (s.startsWith("said ")) return "said (words)";
        if (s.startsWith("thread wire")) return "thread wire";
        s = DETAIL.matcher(s).replaceFirst("$1: $2");
        s = ADDRESS.matcher(s).replaceAll("(address)");
        s = QUOTED.matcher(s).replaceAll("(words)");
        s = MAIL.matcher(s).replaceAll("(name)");
        s = NUMBERS.matcher(s).replaceAll("(address)");
        s = PRIVATE.matcher(s).replaceAll("(private)");
        s = swap(DOTTED, s, "(name)");
        s = swap(LONG, s, "(code)");
        return s.length() > 220 ? s.substring(0, 220) : s;
    }

    private static String swap(Pattern what, String in, String to) {
        Matcher m = what.matcher(in);
        StringBuffer out = new StringBuffer();
        while (m.find()) m.appendReplacement(out, Matcher.quoteReplacement(OURS.matcher(m.group()).matches() || (what == LONG && m.start() > 0 && in.charAt(m.start() - 1) == '.') ? m.group() : to));
        m.appendTail(out);
        return out.toString();
    }

    static String report(String head, Iterable<String> lines) {
        byte[] body = (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8);
        int start = body.length + head.getBytes(StandardCharsets.UTF_8).length - 256 * 1024;
        if (start < 0) start = 0;
        while (start > 0 && start < body.length && body[start - 1] != '\n') start++;
        return head + new String(body, start, body.length - start, StandardCharsets.UTF_8);
    }

    static List<String> fault(Throwable bad) {
        List<String> out = new ArrayList<>();
        int deep = 0;
        for (Throwable t = bad; t != null && deep < 4; t = t.getCause(), deep++) {
            out.add((deep == 0 ? "" : "because of ") + t.getClass().getName());
            StackTraceElement[] all = t.getStackTrace();
            for (int i = 0; i < Math.min(all.length, 14); i++) out.add("  at " + all[i].getClassName() + "." + all[i].getMethodName() + ":" + all[i].getLineNumber());
        }
        return out;
    }

    static List<String> stacks(String trace) {
        List<String> out = new ArrayList<>();
        int left = 0;
        for (String line : trace.split("\n")) {
            if (line.startsWith("\"")) {
                String name = line.substring(1, Math.max(line.indexOf('"', 1), 1));
                boolean ours = name.equals("main") || name.equals("BloodView") || name.startsWith("wire");
                left = ours ? 24 : 0;
                if (ours) out.add(name.startsWith("wire") ? "thread wire" : "thread " + name);
            } else if (left > 0 && (line.startsWith("  at ") || line.startsWith("  native: "))) {
                left--;
                out.add("  " + clean(line.trim().replaceAll("\\(BuildId: [0-9a-f]+\\)", "").replaceAll("\\S*/([^/ ]+)", "$1")));
            }
            if (out.size() > 90) break;
        }
        return out;
    }

    private static final class Proto {
        private final byte[] all;
        private int at;
        private final int end;
        int field, kind;
        long number;
        int from, to;

        Proto(byte[] all, int at, int end) {
            this.all = all;
            this.at = at;
            this.end = end;
        }

        private long varint() {
            long out = 0;
            for (int shift = 0; shift < 64 && at < end; shift += 7) {
                byte b = all[at++];
                out |= (long)(b & 127) << shift;
                if (b >= 0) return out;
            }
            return out;
        }

        boolean next() {
            if (at >= end) return false;
            long key = varint();
            field = (int)(key >>> 3);
            kind = (int)(key & 7);
            if (kind == 0) number = varint();
            else if (kind == 1) at += 8;
            else if (kind == 5) at += 4;
            else if (kind == 2) {
                long n = varint();
                if (n < 0 || n > end - at) return false;
                from = at;
                to = at + (int)n;
                at = to;
            } else return false;
            return field > 0 && at <= end;
        }

        Proto inside() { return new Proto(all, from, to); }

        String text() { return new String(all, from, to - from, StandardCharsets.UTF_8); }
    }

    static List<String> tomb(byte[] raw) {
        List<String> out = new ArrayList<>();
        long tid = -1;
        String signal = "", why = "";
        for (Proto p = new Proto(raw, 0, raw.length); p.next(); ) {
            if (p.field == 6 && p.kind == 0) tid = p.number;
            if (p.field == 14 && p.kind == 2) why = p.text();
            if (p.field != 10 || p.kind != 2) continue;
            String name = "", code = "";
            for (Proto s = p.inside(); s.next(); ) {
                if (s.field == 2 && s.kind == 2) name = s.text();
                if (s.field == 4 && s.kind == 2) code = s.text();
            }
            signal = name + " " + code;
        }
        out.add("signal " + clean(signal));
        if (!why.isEmpty()) {
            Matcher place = TRAP.matcher(why), code = CODE.matcher(why);
            if (place.lookingAt()) out.add("blood trap: " + place.group(1) + " at " + place.group(2));
            else if (code.lookingAt()) out.add("blood trap: " + code.group(1));
            else out.add("said (words)");
        }
        for (Proto p = new Proto(raw, 0, raw.length); p.next(); ) if ((p.field == 16 || p.field == 25) && p.kind == 2) thread(p.inside(), tid, p.field == 25, out);
        return out;
    }

    private static void thread(Proto entry, long tid, boolean guest, List<String> out) {
        long id = -1;
        Proto body = null;
        while (entry.next()) {
            if (entry.field == 1 && entry.kind == 0) id = entry.number;
            if (entry.field == 2 && entry.kind == 2) body = entry.inside();
        }
        if (id != tid || body == null) return;
        out.add(guest ? "frames as arm64" : "frames");
        int n = 0;
        while (body.next() && n < 40) {
            if (body.field != 4 || body.kind != 2) continue;
            long pc = 0, off = 0;
            String name = "", file = "", build = "";
            for (Proto f = body.inside(); f.next(); ) {
                if (f.field == 1 && f.kind == 0) pc = f.number;
                if (f.field == 4 && f.kind == 2) name = f.text();
                if (f.field == 5 && f.kind == 0) off = f.number;
                if (f.field == 6 && f.kind == 2) file = f.text();
                if (f.field == 8 && f.kind == 2) build = f.text();
            }
            file = file.substring(file.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9_.!-]", "");
            name = name.replaceAll("[^A-Za-z0-9_.$:<>~]", "");
            out.add("  #" + n++ + " " + Long.toHexString(pc) + " " + (file.contains("blud") ? "blud" : "system") + " " + (name.length() > 90 ? name.substring(0, 90) : name) + (off > 0 ? "+" + off : "") + (file.contains("blud") && build.matches("[0-9a-f]{8,}") ? " build " + build.substring(0, 8) : ""));
        }
    }
}
