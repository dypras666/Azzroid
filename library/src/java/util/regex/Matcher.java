package java.util.regex;

import azz.Regex;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

public final class Matcher implements MatchResult {
    private Pattern pattern;
    private String text;
    /** The region. */
    private int from, to;
    /** The two ends of the match and of its groups. */
    private int[] groups;
    private boolean matched;
    /** The end of the last match that there was, and what \G stands for: -1 before the first one. */
    private int last, previous;
    private int appended;
    private boolean hitEnd, requireEnd, anchoring = true, transparent;
    private int changes;

    Matcher(Pattern p, CharSequence input) { pattern = p; text = input.toString(); groups = new int[2 * Regex.groups(p.re) + 2]; reset(); }

    public Pattern pattern() { return pattern; }
    public MatchResult toMatchResult() { return new Result(pattern, text, matched ? groups.clone() : null, groups.length / 2 - 1); }
    public Matcher usePattern(Pattern p) {
        if (p == null) throw new IllegalArgumentException("Pattern cannot be null");
        pattern = p;
        groups = new int[2 * Regex.groups(p.re) + 2];
        matched = false;
        changes++;
        return this;
    }
    public Matcher reset() { matched = false; last = 0; previous = -1; appended = 0; from = 0; to = text.length(); changes++; return this; }
    public Matcher reset(CharSequence input) { text = input.toString(); return reset(); }
    public Matcher region(int start, int end) {
        if (start < 0 || start > text.length()) throw new IndexOutOfBoundsException("start");
        if (end < 0 || end > text.length()) throw new IndexOutOfBoundsException("end");
        if (start > end) throw new IndexOutOfBoundsException("start > end");
        reset();
        from = start; to = end;
        return this;
    }
    public int regionStart() { return from; }
    public int regionEnd() { return to; }
    public boolean hasTransparentBounds() { return transparent; }
    public Matcher useTransparentBounds(boolean b) { transparent = b; return this; }
    public boolean hasAnchoringBounds() { return anchoring; }
    public Matcher useAnchoringBounds(boolean b) { anchoring = b; return this; }
    public boolean hitEnd() { return hitEnd; }
    public boolean requireEnd() { return requireEnd; }

    private boolean run(int how, int at) {
        int r = Regex.match(pattern.re, text, how, at, from, to, previous < 0 ? at : previous, (anchoring ? Regex.ANCHORING : 0) | (transparent ? Regex.TRANSPARENT : 0), groups);
        matched = (r & Regex.FOUND) != 0;
        hitEnd = (r & Regex.HIT_END) != 0;
        requireEnd = (r & Regex.REQUIRE_END) != 0;
        if (matched) last = groups[1];
        previous = last;
        changes++;
        return matched;
    }
    public boolean matches() { return run(Regex.WHOLE, from); }
    public boolean lookingAt() { return run(Regex.HERE, from); }
    public boolean find() {
        int at = last;
        // After an empty match the next one begins later.
        if (matched && groups[0] == at) at++;
        if (at < from) at = from;
        if (at > to) { matched = false; return false; }
        return run(Regex.FIND, at);
    }
    public boolean find(int start) {
        if (start < 0 || start > text.length()) throw new IndexOutOfBoundsException("Illegal start index");
        reset();
        return run(Regex.FIND, start);
    }
    @Override public boolean hasMatch() { return matched; }

    // ---- the match ----------------------------------------------------------------------------

    private int check(int group, String none) {
        if (!matched) throw new IllegalStateException(none);
        if (group < 0 || group > groupCount()) throw new IndexOutOfBoundsException("No group " + group);
        return 2 * group;
    }
    private int number(String name) {
        if (name == null) throw new NullPointerException("Group name");
        if (!matched) throw new IllegalStateException("No match found");
        Integer n = pattern.namedGroups().get(name);
        if (n == null) throw new IllegalArgumentException("No group with name <" + name + ">");
        return n;
    }
    @Override public int start() { return start(0); }
    @Override public int start(int group) { return groups[check(group, "No match available")]; }
    @Override public int start(String name) { return start(number(name)); }
    @Override public int end() { return end(0); }
    @Override public int end(int group) { return groups[check(group, "No match available") + 1]; }
    @Override public int end(String name) { return end(number(name)); }
    @Override public String group() { return group(0); }
    @Override public String group(int group) { int i = check(group, "No match found"); return groups[i] < 0 ? null : text.substring(groups[i], groups[i + 1]); }
    @Override public String group(String name) { return group(number(name)); }
    @Override public int groupCount() { return groups.length / 2 - 1; }
    @Override public Map<String, Integer> namedGroups() { return pattern.namedGroups(); }

    // ---- replacing ----------------------------------------------------------------------------

    public static String quoteReplacement(String s) {
        if (s.indexOf('\\') < 0 && s.indexOf('$') < 0) return s;
        return s.replace("\\", "\\\\").replace("$", "\\$");
    }
    private static boolean digit(char c) { return c >= '0' && c <= '9'; }
    private static boolean letter(char c) { return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z'; }
    /** Write what a replacement stands for: $1 and ${name} are groups, and after \ everything is just itself. */
    private void expand(String s, StringBuilder b) {
        for (int i = 0; i < s.length(); ) {
            char c = s.charAt(i++);
            if (c == '\\') { if (i == s.length()) throw new IllegalArgumentException("character to be escaped is missing"); b.append(s.charAt(i++)); continue; }
            if (c != '$') { b.append(c); continue; }
            if (i == s.length()) throw new IllegalArgumentException("Illegal group reference: group index is missing");
            c = s.charAt(i);
            int n;
            if (c == '{') {
                int start = ++i;
                while (i < s.length() && (letter(s.charAt(i)) || digit(s.charAt(i)))) i++;
                if (i == start) throw new IllegalArgumentException("named capturing group has 0 length name");
                if (i == s.length() || s.charAt(i) != '}') throw new IllegalArgumentException("named capturing group is missing trailing '}'");
                String name = s.substring(start, i++);
                if (digit(name.charAt(0))) throw new IllegalArgumentException("capturing group name {" + name + "} starts with digit character");
                Integer k = pattern.namedGroups().get(name);
                if (k == null) throw new IllegalArgumentException("No group with name {" + name + "}");
                n = k;
            } else {
                if (!digit(c)) throw new IllegalArgumentException("Illegal group reference");
                n = c - '0';
                // As many digits as there are groups for.
                for (i++; i < s.length() && digit(s.charAt(i)) && n * 10 + s.charAt(i) - '0' <= groupCount(); i++) n = n * 10 + s.charAt(i) - '0';
            }
            if (start(n) != -1 && end(n) != -1) b.append(text, start(n), end(n));
        }
    }
    private String next(String replacement) {
        if (!matched) throw new IllegalStateException("No match available");
        StringBuilder b = new StringBuilder();
        expand(replacement, b);
        String s = text.substring(appended, start()) + b;
        appended = end();
        changes++;
        return s;
    }
    public Matcher appendReplacement(StringBuffer sb, String replacement) { sb.append(next(replacement)); return this; }
    public Matcher appendReplacement(StringBuilder sb, String replacement) { sb.append(next(replacement)); return this; }
    public StringBuffer appendTail(StringBuffer sb) { return sb.append(text, appended, text.length()); }
    public StringBuilder appendTail(StringBuilder sb) { return sb.append(text, appended, text.length()); }

    private String replace(Function<MatchResult, String> f, String fixed, boolean all) {
        reset();
        if (!find()) return text;
        StringBuilder b = new StringBuilder();
        int at = 0;
        do {
            int c = changes;
            String r = f == null ? fixed : f.apply(this);
            if (c != changes) throw new ConcurrentModificationException();
            b.append(text, at, start());
            expand(r, b);
            at = end();
        } while (all && find());
        return b.append(text, at, text.length()).toString();
    }
    public String replaceAll(String replacement) { if (replacement == null) throw new NullPointerException("replacement"); return replace(null, replacement, true); }
    public String replaceAll(Function<MatchResult, String> replacer) { if (replacer == null) throw new NullPointerException(); return replace(replacer, null, true); }
    public String replaceFirst(String replacement) { if (replacement == null) throw new NullPointerException("replacement"); return replace(null, replacement, false); }
    public String replaceFirst(Function<MatchResult, String> replacer) { if (replacer == null) throw new NullPointerException(); return replace(replacer, null, false); }
    public Stream<MatchResult> results() {
        reset();
        List<MatchResult> l = new ArrayList<>();
        while (find()) l.add(toMatchResult());
        return l.stream();
    }
    @Override public String toString() { return "java.util.regex.Matcher[pattern=" + pattern + " region=" + from + "," + to + " lastmatch=" + (matched && group() != null ? group() : "") + "]"; }

    /** What a matcher has found, for later. */
    private static final class Result implements MatchResult {
        private final Pattern pattern;
        private final String text;
        private final int[] groups;
        private final int count;
        Result(Pattern p, String text, int[] groups, int count) { pattern = p; this.text = text; this.groups = groups; this.count = count; }
        private int check(int group) {
            if (groups == null) throw new IllegalStateException("No match found");
            if (group < 0 || group > count) throw new IndexOutOfBoundsException("No group " + group);
            return 2 * group;
        }
        @Override public int start() { return start(0); }
        @Override public int start(int group) { return groups[check(group)]; }
        @Override public int end() { return end(0); }
        @Override public int end(int group) { return groups[check(group) + 1]; }
        @Override public String group() { return group(0); }
        @Override public String group(int group) { int i = check(group); return groups[i] < 0 ? null : text.substring(groups[i], groups[i + 1]); }
        @Override public int groupCount() { return count; }
        @Override public Map<String, Integer> namedGroups() { return pattern.namedGroups(); }
        @Override public boolean hasMatch() { return groups != null; }
        @Override public String toString() { return "java.util.regex.MatchResult" + (groups == null ? "" : Arrays.toString(groups)); }
    }
}
