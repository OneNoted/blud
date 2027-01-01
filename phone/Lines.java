package io.github.onenoted.blud;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Lines {
    private static final Pattern ADDRESS = Pattern.compile("[A-Za-z][A-Za-z0-9+.-]*://\\S*");
    private static final Pattern QUOTED = Pattern.compile("\"[^\"]*\"?|“[^”]*”?|`[^`]*`?|(?<![A-Za-z])'[^']*'?");
    private static final Pattern NUMBERS = Pattern.compile("\\b\\d{1,3}(\\.\\d{1,3}){3}\\b(:\\d+)?|\\b[0-9A-Fa-f]{0,4}(:[0-9A-Fa-f]{0,4}){3,}\\b");
    private static final Pattern MAIL = Pattern.compile("\\S+@\\S+");
    private static final Pattern DOTTED = Pattern.compile("[A-Za-z0-9_$-]+(\\.[A-Za-z0-9_$<>-]+)+");
    private static final Pattern LONG = Pattern.compile("[A-Za-z0-9_+/=-]{24,}");
    private static final Pattern OURS = Pattern.compile("(java|javax|android|androidx|com\\.android|dalvik|libcore|sun|jdk|org\\.bloodlang|io\\.github\\.onenoted\\.blud|blud|phone|ui|std|http)\\..*|[0-9.]+|TLSv[0-9.]+");

    private static final Pattern DETAIL = Pattern.compile("(not saved|not written|the key of the files is lost|a folder was not synced|there is no key|nothing was signed|camera|the update failed|picture not loaded, [^:]+): ([\\w.]+).*");
    private static final Pattern PRIVATE = Pattern.compile("(?i)\\b(?:token|bearer|key)[ :=]+\\S+|\\S*[/\\\\]\\S+|\\b0x[0-9a-f]+");
    private static final Pattern STAMP = Pattern.compile("^\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d\\.\\d{3} ");

    private Lines() { }

    static String clean(String said) {
        String s = String.valueOf(said).replaceAll("[\\p{Cc}\\p{Cf}]+", " ");
        Matcher stamp = STAMP.matcher(s);
        if (stamp.find()) return stamp.group() + clean(s.substring(stamp.end()));
        if (s.contains(" can not be read: ")) return "a file can not be read";
        if (s.startsWith("the end of ")) s = s.replaceFirst("the end of .* is damaged", "the end of a file is damaged");
        if (s.startsWith("stopped by an exception on ")) return "stopped by an exception";
        if (s.startsWith("blood trap:")) return "blood trap:";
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
}
