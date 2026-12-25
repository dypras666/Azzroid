package same;

import java.util.*;
import java.util.regex.*;

/** Regular expressions: patterns that people write, and many thousand random ones. */
public class Regex {
    static String show(String s) {
        if (s == null) return "null";
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) if (c < 32 || c > 126) b.append(String.format("\\u%04x", (int) c)); else b.append(c);
        return b.append('"').toString();
    }
    static String all(Matcher m) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i <= m.groupCount(); i++) b.append(i == 0 ? "" : ",").append(m.start(i)).append('-').append(m.end(i));
        return b.toString();
    }
    static Out out;
    static void line(String name, Out.Part p) { out.t(name, () -> { try { return p.get(); } catch (StackOverflowError e) { return "StackOverflowError"; } }); }
    /** For exceptions with a text of their own in each Java: only their class counts. */
    static void kind(String name, Out.Part p) { out.t(name, () -> { try { return p.get(); } catch (RuntimeException e) { return e.getClass(); } }); }
    /** All that a matcher says. */
    static void look(String p, int flags, String... texts) {
        line("/" + show(p) + "/" + flags, () -> {
            Pattern re = Pattern.compile(p, flags);
            StringBuilder b = new StringBuilder("flags " + re.flags());
            for (String t : texts) {
                Matcher m = re.matcher(t);
                b.append("\n    ").append(show(t)).append(m.matches() ? " all " + all(m) : " -").append(m.hitEnd() ? " hit" : "");
                m.reset();
                b.append(m.lookingAt() ? " here " + all(m) : " -").append(m.hitEnd() ? " hit" : "");
                m.reset();
                for (int i = 0; i < 12 && m.find(); i++) b.append(" [").append(all(m)).append(']');
                b.append(m.hitEnd() ? " hit" : "").append(' ').append(Arrays.toString(re.split(t)).length()).append(' ').append(re.split(t, 3).length).append(' ').append(re.split(t, -1).length);
                b.append(' ').append(show(re.matcher(t).replaceAll("<$0>")));
            }
            return b;
        });
    }

    static void run(Out o) {
        out = o;
        known(); api(); wrong(); strings(); random();
    }

    static void known() {
        look("([a-zA-Z0-9-!#$%&'*+.^_`{|}~]+)/([a-zA-Z0-9-!#$%&'*+.^_`{|}~]+)", 0, "text/html; charset=utf-8", "image/svg+xml", "x");
        look(";\\s*(?:([a-zA-Z0-9-!#$%&'*+.^_`{|}~]+)=(?:([a-zA-Z0-9-!#$%&'*+.^_`{|}~]+)|\"([^\"]*)\"))?", 0, "; charset=utf-8", "; boundary=\"a b\"", ";", ";  ;");
        look("(\\d{4})-(\\d\\d)-(\\d\\d)[Tt ](\\d+):(\\d+)(?::(\\d+)(?:\\.(\\d+))?)?(Z|[+-]\\d\\d:?\\d\\d)?", 0, "2026-12-26T01:02:03.004Z", "1999-01-01 5:06", "2026-1-1");
        look("^(?=.*[A-Z])(?=.*\\d)(?!.*\\s)[\\w@#]{6,12}$", 0, "Abcde1", "abcdef1", "Ab cde1", "Ab1", "ABCDEFGHIJKLM1");
        look("(?<!\\d)(?<area>0\\d{2,3})[ -]?(?<rest>\\d{5,8})(?!\\d)", 0, "0721-123456 and 021 55512345", "10721-123456");
        look("(a+)+b", 0, "aaaaaaaaaaaaaaaab", "aaaaaaaaaaaaaaaaaaaa");
        look("(\\w+)\\s+\\1\\b", 0, "this is is a test test", "a ab", "Paris in the the spring");
        look("(?i)straße|ÄÖ|é", 0, "STRASSE", "straße STRAßE", "äö ÄÖ É");
        look("straße|ÄÖ|é", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE, "STRAßE STRASSE", "äö ÄÖ É é");
        look("\\b\\w+\\b", 0, "Tabik pun, nyak ago ngelopo.", "héllo wörld", "a_b-c 1");
        look("\\b\\w+\\b", Pattern.UNICODE_CHARACTER_CLASS, "héllo wörld", "данные 42");
        look("^\\s*#.*$", Pattern.MULTILINE, "# one\nx\n  # two\r\n#three", "x#");
        look("^.*$", Pattern.MULTILINE | Pattern.UNIX_LINES, "a\r\nb\nc\n", "");
        look("$", 0, "abc\n", "abc\r\n", "", "\n");
        look("\\Z|\\z", 0, "abc\n", "abc\r\n", "");
        look(".+", 0, "a\u0085b\u2028c", "x\ny", "\ud83d\ude00!");
        look(".+", Pattern.DOTALL, "a\nb");
        look(" a  b # comment\n | [ c d ]\\ e", Pattern.COMMENTS, "ab", "c e", "d e", " a  b");
        look("a.b*c", Pattern.LITERAL, "a.b*c", "axbc");
        look("A.b*C", Pattern.LITERAL | Pattern.CASE_INSENSITIVE, "xa.B*c");
        look("[\\p{L}&&[^\\p{Lu}]]+", 0, "Hello Wörld", "ÄÖÜ");
        look("\\p{IsLatin}+|\\p{IsCyrillic}+|\\p{InGreek}+|\\p{Nd}+", 0, "abc где αβγ 12٣");
        look("\\p{Alpha}\\p{Punct}\\P{Digit}\\p{XDigit}", 0, "a.xF", "é,1a", "a!1F");
        look("\\p{javaLowerCase}+|\\p{javaUpperCase}\\p{javaWhitespace}", 0, "aB c", "é");
        look("[^\\d\\s]+[\\h\\v]\\R\\H\\V", 0, "ab \r\ncd", "x\t\nyz");
        look("\\x41\\u0042\\x{1F600}\\t\\n\\e\\a\\cA\\0101", 0, "AB\ud83d\ude00\t\n\u001b\u0007\u0001A");
        look("[a-c[x-z]&&[^b]]+", 0, "abcxyz", "bb");
        look("[]a]", 0, "]a"); look("[a-]", 0, "-a"); look("[-a]", 0, "-a"); look("[&&a]", 0, "&a"); look("[a&&]", 0, "a&"); look("[a^]", 0, "^a"); look("[\\[^a]+", 0, "a^[z"); look("[^\\[^a]+", 0, "a^[zy"); look("[x[^a]]+", 0, "a^xz"); look("[^^a]+", 0, "a^z"); look("(?x)[ ^a]+", 0, "a^z");
        look("a{2}|b{1,}|c{0,2}d", 0, "aaabbbccd", "a");
        look("a*?b|a++c|a?+a", 0, "aab", "aaac", "a", "aa");
        look("(?>a|ab)c|(?>a*)a", 0, "abc", "ac", "aaa");
        look("(?:(a)|(b)|(c))+", 0, "abc", "cab");
        look("((a)|b)*", 0, "ab", "ba", "");
        look("(?s:.)(?m:^)(?x: a )(?i-s:B)", 0, "\nab", "\naB");
        look("\\Ga", 0, "aab a");
        look("(?=(a+))a*b\\1", 0, "baaabac");
        look("(?<=a{1,3})b", 0, "ab aab b aaaab");
        look("(?<=^|,)[^,]*", 0, "a,b,,c");
        look("\\Qa.b\\E+|\\Q\\\\E", 0, "a.bbb", "\\");
        look("(?<year>\\d+)/\\k<year>", 0, "12/12", "12/13");
        look("(.)(.)(.)(.)(.)(.)(.)(.)(.)(.)(.)\\11\\1", 0, "abcdefghijkka", "abcdefghijkaa1");
        look("|a", 0, "a"); look("a||b", 0, "ab"); look("", 0, "ab", ""); look("()", 0, "a");
        look("[\\w.]+@[\\w.]+\\.[a-z]{2,}", 0, "mail kami: info@contoh.co.id, atau a@b.c.");
        look("https?://[^\\s/$.?#].[^\\s]*", Pattern.CASE_INSENSITIVE, "see HTTP://example.com/a?b=c and http://x");
        look("(\\[[^\\]]*\\])|(\\{[^}]*\\})", 0, "[a]{b}[c");
        look("\\X", 0, "e\u0301x\r\n\ud83d\udc4d\ud83c\udffd");
        look("\ud83d\ude00+", 0, "\ud83d\ude00\ud83d\ude00", "\ud83d"); look("[\ud83d\ude00-\ud83d\ude4f]", 0, "\ud83d\ude03"); look("[^a]", 0, "\ud83d\ude03");
        for (String x : new String[] {"\\b", "^", "(?<!x)", "(?<!\\b)", "(?<=\\b)", "(?!x)", "(?=a)", "", "(?<!\\b)(?!x)", "(?<!\\bx)", "x?", "(?<!^)", "$"})
            for (String q : new String[] {"?", "{0,1}", "*", "+", "{0,2}", "{1,2}", "{2}", "*?", "{0,1}?", "{0,1}+"}) look("(" + x + ")" + q + "a?", 0, "ab", "", "xa");
        // Long texts: no stack may run out.
        line("long", () -> { String s = "ab".repeat(20000); return Pattern.compile("(?:[ab])*").matcher(s).matches() + " " + Pattern.compile("a.*b").matcher(s).matches() + " " + Pattern.compile("[^x]*?b$").matcher(s).find() + " " + s.replaceAll("ab", "").length() + " " + s.split("b").length; });
    }

    static void api() {
        Matcher m = Pattern.compile("(?<k>\\w+)=(?<v>\\w*)").matcher("a=1, bb=22, c=");
        line("before", () -> m.group()); kind("before start", () -> m.start()); line("before result", () -> m.toMatchResult().group());
        line("find", () -> m.find() + " " + m.group() + " " + m.group("k") + " " + m.group("v") + " " + m.start("v") + " " + m.end("v") + " " + m.groupCount());
        line("no group", () -> m.group(3)); line("no group -1", () -> m.start(-1)); line("no name", () -> m.group("x")); line("null name", () -> m.group((String) null));
        MatchResult r = m.toMatchResult();
        line("find 2", () -> m.find() + " " + m.group() + " " + r.group() + " " + r.start(2));
        line("find at 8", () -> m.find(8) + " " + m.group() + " " + m.find() + " " + m.group() + " " + m.find()); kind("after", () -> m.end());
        line("find at 99", () -> m.find(99)); line("find at -1", () -> m.find(-1));
        line("region", () -> m.region(5, 9).find() + " " + m.group() + " " + m.regionStart() + " " + m.regionEnd() + " " + m.find() + " " + m.hitEnd() + " " + m);
        line("bad region", () -> m.region(5, 99)); line("bad region 2", () -> m.region(9, 5)); line("bad region 3", () -> m.region(-1, 5));
        for (int i = 0; i < 4; i++) { boolean an = (i & 1) != 0, tr = (i & 2) != 0; line("bounds " + i, () -> { Matcher x = Pattern.compile("^b$|(?<=a)b|b(?=c)|\\bb\\b").matcher("abc").region(1, 2).useAnchoringBounds(an).useTransparentBounds(tr); return x.find() + " " + x.hitEnd() + " " + x.requireEnd() + " " + x.hasAnchoringBounds() + x.hasTransparentBounds(); }); }
        line("usePattern", () -> { Matcher x = Pattern.compile("\\d+").matcher("12ab34"); x.find(); x.usePattern(Pattern.compile("([a-z])")); String s = ""; while (x.find()) s += x.group(1) + x.start(); return s + x.pattern(); });
        line("usePattern null", () -> Pattern.compile("a").matcher("a").usePattern(null));
        line("reset", () -> { Matcher x = Pattern.compile("a").matcher("a"); x.find(); x.reset("ba"); return x.find() + " " + x.start() + " " + x.reset().find(); });
        line("append", () -> { Matcher x = Pattern.compile("(\\w)(\\d)?").matcher("a1 b c3!"); StringBuffer b = new StringBuffer("> "); while (x.find()) x.appendReplacement(b, "$2$1\\$"); return x.appendTail(b); });
        line("append builder", () -> { Matcher x = Pattern.compile("(?<n>\\d+)").matcher("1 + 22"); StringBuilder b = new StringBuilder(); while (x.find()) x.appendReplacement(b, "<${n}>"); return x.appendTail(b); });
        kind("append before", () -> Pattern.compile("a").matcher("a").appendReplacement(new StringBuffer(), "x"));
        for (String s : new String[] {"$", "\\", "$x", "${", "${a", "${1a}", "${nope}", "$2", "$1", "$11", "$0$0", "\\$1", "${}", "a$1b", "$9"}) {
            line("replace " + s, () -> "xyz".replaceAll("(y)", s)); line("replace first " + s, () -> Pattern.compile("(?<nope>y)?").matcher("xyyz").replaceFirst(s)); }
        line("quote", () -> Pattern.quote("a.b") + Pattern.quote("\\E\\Q") + Pattern.quote("") + Matcher.quoteReplacement("a$1\\") + Matcher.quoteReplacement("b"));
        line("quoted", () -> "x\\Ey".matches(Pattern.quote("x\\Ey")) + " " + "$1\\".equals("a".replaceAll("a", Matcher.quoteReplacement("$1\\"))));
        line("function", () -> Pattern.compile("\\d+").matcher("1 22 333").replaceAll(x -> "" + x.group().length()) + Pattern.compile("\\d+").matcher("1 22").replaceFirst(x -> "\\$" + x.start()));
        line("function that searches", () -> { Matcher x = Pattern.compile("\\d").matcher("1 2 3"); return x.replaceAll(y -> { x.find(); return ""; }); });
        line("results", () -> { StringBuilder b = new StringBuilder(); Pattern.compile("(a)|b").matcher("abab").results().forEach(x -> b.append(x.start()).append(x.group(1)).append(' ')); return b; });
        line("predicates", () -> Pattern.compile("a").asPredicate().test("bab") + " " + Pattern.compile("a").asMatchPredicate().test("bab"));
        line("stream", () -> Arrays.toString(Pattern.compile(",").splitAsStream("a,b,,c,,").toArray()));
        for (int l = -1; l < 4; l++) { int most = l; line("with delimiters " + l, () -> { StringBuilder b = new StringBuilder(); for (String t : new String[] {"a,b;;c,", "", ",", "a", ",,a"}) b.append(Arrays.toString((String[]) Pattern.class.getMethod("splitWithDelimiters", CharSequence.class, int.class).invoke(Pattern.compile("[,;]+|(?=b)"), t, most))); return b; }); }
        line("names", () -> new TreeMap<>((Map<?, ?>) Pattern.class.getMethod("namedGroups").invoke(Pattern.compile("(?<b>.)(.)(?<a>.)"))));
        line("static", () -> Pattern.matches("a+", "aaa") + " " + Pattern.compile("a|b", 10) + " " + Pattern.compile("(?i)a").flags() + " " + Pattern.compile("(?i:a)", 8).flags());
        line("flag", () -> Pattern.compile("a", 1 << 20)); kind("null", () -> Pattern.compile(null)); kind("null text", () -> Pattern.compile("a").matcher(null));
        line("sequence", () -> { Matcher x = Pattern.compile("b").matcher(new StringBuilder("abc")); return x.find() + " " + x.start(); });
        line("hit", () -> { StringBuilder b = new StringBuilder(); for (String p : new String[] {"abc", "ab?", "a$", "a\\b", "a+", "a{2}", "[ab]", "a|ab", "(?!a)", "a(?=b)", "\\w+"}) for (String t : new String[] {"", "a", "ab", "aa"}) { Matcher x = Pattern.compile(p).matcher(t); boolean f = x.find(); b.append(f ? 'y' : 'n').append(x.hitEnd() ? 'h' : '.').append(f && x.requireEnd() ? 'r' : '.').append(' '); } return b; });
    }

    static void wrong() {
        for (String p : new String[] {"(", ")", "a)", "(a", "[", "[a", "[a-", "[z-a]", "*", "+a", "?", "a**", "a{", "a{1", "a{2,1}", "a{x}", "{1}", "a{1,2", "a{99999999999}", "\\", "\\k", "\\k<x>", "\\1", "(a)\\2", "(?<a>x)(?<a>y)", "(?<1a>x)", "(?<a", "(?<a-b>x)", "(?z)", "(?", "(?i", "(?P<n>x)", "\\p{Nope}", "\\p{", "\\p", "\\pZ1", "\\x", "\\x1", "\\xgg", "\\u12", "\\u{41}", "\\x{110000}", "\\x{41", "\\0", "\\08", "\\0777", "\\c", "\\y", "\\i", "\\j", "\\l", "\\E", "a\\Eb", "\\Q", "[\\Qa]\\E]", "(?<=a*)b", "(?<=a+)b", "(?<!a|bc*)d", "(?<=(a)\\1)b", "[[a]", "[a]]", "[^]", "[]", "[a&&&&b]", "[&&]", "[a&&&b]", "(?#c)", "(?:", "(?=", "(?>a", "a{,3}", "]", "}", "a}", "\\N", "\\N{X", "\\N{NOPE}", "\\8", "\\b{g}", "\\b{x}", "\\R+", "[\\R]", "[\\b]", "[\\Z]", "[a-\\d]", "[\\d-z]", "\\p{IsLatin", "\\p{script=Latin}", "\\p{sc=Nope}", "\\p{block=Greek}", "\\p{general_category=Lu}", "\\p{x=y}", "\\p{IsAlphabetic}\\p{IsEmoji}", "\\p{^L}", "\t\t(", "a\n("})
            line("wrong " + show(p), () -> { Pattern x = Pattern.compile(p); StringBuilder b = new StringBuilder("fine"); for (String t : new String[] {"", "a", "ab", "aa1", "a{", "A", "&", "\n", "-z5"}) b.append(x.matcher(t).find() ? '1' : '0'); return b; });
        line("exception", () -> { try { Pattern.compile("a(b"); return ""; } catch (PatternSyntaxException e) { return e.getDescription() + "|" + e.getIndex() + "|" + e.getPattern() + "|" + (e instanceof IllegalArgumentException); } });
        line("own exception", () -> new PatternSyntaxException("why", "abc", -1).getMessage() + new PatternSyntaxException("why", "abc", 7).getMessage() + new PatternSyntaxException("why", "\tab", 2).getMessage());
    }

    static void strings() {
        String[] texts = {"", ",", ",,", "a", "a,b", ",a,,b,,", "a|b.c", "abc", "a  b c ", "1\t2\n3"};
        for (String p : new String[] {",", "", "|", "\\|", "\\.", ".", "\\s+", " ", "[,|]", "(?=b)", "(?<=,)", "b*", ",+", "x", "\\t", "\\n", "a", "$", "^"})
            line("split " + show(p), () -> { StringBuilder b = new StringBuilder(); for (String t : texts) for (int l : new int[] {0, 1, 2, -1}) { String[] v = t.split(p, l); b.append(v.length).append(show(String.join("/", v))).append(' '); } return b; });
        line("strings", () -> "a1b22".replaceAll("[0-9]+", "#") + "a1b22".replaceFirst("[0-9]+", "#") + "abc".matches("[a-c]+") + "abcd".matches("[a-c]+") + "a.b".replaceAll(".", "x") + "\u00e4".matches("\\w") + "x".replaceAll("", "-") + "".replaceAll("^", "y") + "aaa".replaceAll("a*", "b"));
        kind("string null", () -> "a".split(null)); kind("string null 2", () -> "a".matches(null)); kind("string null 3", () -> "a".replaceAll("a", null)); kind("string null 4", () -> "b".replaceAll(null, "b")); line("string wrong", () -> "a".split("(")); line("string wrong 2", () -> "a".replaceAll("[", ""));
        line("split with pairs", () -> Arrays.toString("\ud83d\ude00,\ud83d\ude01".split(",")) + Arrays.toString("a\ud83d\ude00b\ud83d\ude00".split("\ud83d\ude00")) + Arrays.toString("a\ud83d\ude00b".split("[\ud83d\ude00x]")));
        line("same", () -> { String s = "abc"; return (s.split(",")[0] == s) + " " + (s.replaceAll("x", "y") == s); });
    }

    // ---- random patterns ----------------------------------------------------------------------

    static Random rnd = new Random(20261226);
    static String pick(String... s) { return s[rnd.nextInt(s.length)]; }
    static int groups;
    static String atom(int deep) {
        switch (rnd.nextInt(deep > 0 ? 16 : 9)) {
            case 0: case 1: case 2: return pick("a", "b", "c", "A", "1", " ", "\u00e9", "\\n", "ab", "bc");
            case 3: return pick(".", "\\w", "\\d", "\\s", "\\W", "\\D", "\\S", "\\R", "\\h", "\\p{Lu}", "\\p{L}", "\\P{L}");
            case 4: return "[" + pick("", "^") + pick("a", "ab", "a-c", "\\w", "\\d", "b-", "A-Z") + pick("", "1", "c", "[bc]", "&&[^b]", "&&b", "\\s") + "]";
            case 5: return pick("^", "$", "\\b", "\\B", "\\A", "\\z", "\\Z", "\\G");
            case 6: return groups > 0 ? "\\" + (1 + rnd.nextInt(groups)) : "b";
            case 7: case 8: return pick("a", "b", "aa", "ba");
            case 9: case 10: case 11: { groups++; return "(" + any(deep - 1) + ")"; }
            case 12: return "(?:" + any(deep - 1) + ")";
            case 13: return "(?" + pick("=", "!", ">", "=") + any(deep - 1) + ")";
            case 14: return "(?<" + pick("=", "!") + pick("a", "ab|c", "[ab]{1,2}", "\\w", "^a", "b?", "\\b") + ")";
            default: return "(?" + pick("i", "s", "m", "x", "i-s", "u") + ":" + any(deep - 1) + ")";
        }
    }
    static String part(int deep) {
        String s = atom(deep);
        if (rnd.nextInt(3) == 0) { if (s.length() > 1 && !"([\\".contains(s.substring(0, 1))) s = "(?:" + s + ")"; s += pick("*", "+", "?", "{2}", "{1,2}", "{0,1}", "{1,}") + pick("", "", "?", "+"); }
        return s;
    }
    static String any(int deep) {
        StringBuilder b = new StringBuilder();
        for (int i = rnd.nextInt(4); i >= 0; i--) b.append(part(deep));
        if (rnd.nextInt(5) == 0) b.append('|').append(rnd.nextInt(6) == 0 ? "" : any(deep));
        return b.toString();
    }
    static String text() {
        StringBuilder b = new StringBuilder();
        for (int i = rnd.nextInt(14); i > 0; i--) b.append(pick("a", "b", "a", "b", "c", "A", "B", "1", " ", "\n", "\u00e9", "\u00c9", "\r\n", "aa", "ab"));
        return b.toString();
    }
    static void random() {
        for (int i = 0; i < 6000; i++) {
            groups = 0;
            String p = any(3);
            int flags = rnd.nextInt(3) == 0 ? rnd.nextInt(8) * 2 & 10 | rnd.nextInt(2) * 32 | rnd.nextInt(2) * 64 | rnd.nextInt(2) : 0;
            String[] t = {text(), text(), text()};
            int x = rnd.nextInt(4), n = i;
            line(n + " " + show(p) + " " + flags, () -> {
                Pattern re = Pattern.compile(p, flags);
                StringBuilder b = new StringBuilder();
                for (String s : t) {
                    Matcher m = re.matcher(s);
                    if (x == 0 && s.length() > 2) m.region(1, s.length() - 1).useAnchoringBounds(n % 2 == 0).useTransparentBounds(n % 3 == 0);
                    if (x == 1) { b.append(m.matches() ? all(m) : "-").append(m.hitEnd() ? " hit; " : "; "); continue; }
                    b.append(show(s));
                    for (int k = 0; k < 20 && m.find(); k++) b.append(' ').append(all(m)).append(m.hitEnd() ? "h" : "").append(m.requireEnd() ? "r" : "");
                    b.append(m.hitEnd() ? " hit; " : "; ");
                }
                return b;
            });
        }
    }
}
