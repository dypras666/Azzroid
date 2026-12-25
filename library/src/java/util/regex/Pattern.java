package java.util.regex;

import azz.Regex;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Stream;

public final class Pattern implements Serializable {
    public static final int UNIX_LINES = 1, CASE_INSENSITIVE = 2, COMMENTS = 4, MULTILINE = 8, LITERAL = 16, DOTALL = 32, UNICODE_CASE = 64, CANON_EQ = 128, UNICODE_CHARACTER_CLASS = 256;

    private final String pattern;
    private final int flags;
    /** What the engine has made of it: also used by src/rt/charset.rs. */
    final transient Object re;
    private transient Map<String, Integer> names;

    private Pattern(String p, int f) {
        if ((f & ~511) != 0) throw new IllegalArgumentException("Unknown flag 0x" + Integer.toHexString(f));
        pattern = p; flags = f;
        re = Regex.compile(p, f);
    }
    public static Pattern compile(String regex) { return new Pattern(regex, 0); }
    public static Pattern compile(String regex, int flags) { return new Pattern(regex, flags); }
    public String pattern() { return pattern; }
    @Override public String toString() { return pattern; }
    public int flags() { return Regex.flags(re); }
    public Matcher matcher(CharSequence input) { return new Matcher(this, input); }
    public static boolean matches(String regex, CharSequence input) { return compile(regex).matcher(input).matches(); }
    public Map<String, Integer> namedGroups() {
        if (names == null) {
            Map<String, Integer> m = new LinkedHashMap<>();
            Object[] n = Regex.names(re);
            for (int i = 0; i < n.length; i += 2) m.put((String) n[i], (Integer) n[i + 1]);
            names = Collections.unmodifiableMap(m);
        }
        return names;
    }

    public String[] split(CharSequence input) { return split(input, 0); }
    public String[] split(CharSequence input, int limit) { return Regex.split(re, input.toString(), limit); }
    /** The matches too, each behind the part before it. */
    public String[] splitWithDelimiters(CharSequence input, int limit) {
        String s = input.toString();
        List<String> r = new ArrayList<>();
        Matcher m = matcher(s);
        int at = 0, n = 0;
        while ((limit <= 0 || n < limit - 1) && m.find()) { if (m.end() == 0) continue; r.add(s.substring(at, m.start())); r.add(m.group()); at = m.end(); n++; }
        if (n == 0) return new String[] {s};
        r.add(s.substring(at));
        if (limit == 0) while (!r.isEmpty() && r.get(r.size() - 1).isEmpty()) r.remove(r.size() - 1);
        return r.toArray(new String[0]);
    }
    public Stream<String> splitAsStream(CharSequence input) { return Arrays.stream(split(input)); }
    public static String quote(String s) {
        if (!s.contains("\\E")) return "\\Q" + s + "\\E";
        return "\\Q" + s.replace("\\E", "\\E\\\\E\\Q") + "\\E";
    }
    public Predicate<String> asPredicate() { return s -> matcher(s).find(); }
    public Predicate<String> asMatchPredicate() { return s -> matcher(s).matches(); }
    private Object readResolve() { return new Pattern(pattern, flags); }
}
