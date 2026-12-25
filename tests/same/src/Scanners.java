package same;

import java.io.*;
import java.math.*;
import java.nio.CharBuffer;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

/** java.util.Scanner. */
public class Scanners {
    static int seed;
    static int random(int n) { seed = seed * 1103515245 + 12345; return (seed >>> 16) % n; }
    /** Gives so many characters at a time and notes what it gave. */
    static class Source implements Readable, Closeable {
        final String s;
        final int most;
        int at, closed, failAt = Integer.MAX_VALUE;
        Source(String s, int most) { this.s = s; this.most = most; }
        @Override public int read(CharBuffer c) throws IOException {
            if (at >= failAt) throw new IOException("source broke");
            if (at == s.length()) return -1;
            int n = Math.min(Math.min(most, c.remaining()), s.length() - at);
            for (int i = 0; i < n; i++) c.put(s.charAt(at + i));
            at += n;
            return n;
        }
        @Override public void close() { closed++; }
    }
    static Scanner on(String s) { return new Scanner(s).useLocale(Locale.US); }
    static String all(Scanner s) { StringBuilder b = new StringBuilder(); while (s.hasNext()) b.append('<').append(s.next()).append('>'); try { b.append(s.next()); } catch (NoSuchElementException e) { b.append(e); } return b.toString(); }

    static void run(Out o) throws Exception { tokens(o); lines(o); numbers(o); patterns(o); waiting(o); states(o); sources(o); large(o); random(o); }

    static void tokens(Out o) {
        for (String t : new String[] {"", " ", "a", " a", "a ", "  a \n b\tc\r\n", "a\u001cb\u00a0c\u2003d\u3000e\u2007f\u0085g\u000bh\u200bi", "\ud83d\ude00 \ud83d x"}) for (int n : new int[] {1, 3, 1000}) o.t("words " + n + " " + t, () -> all(new Scanner(new Source(t, n))));
        String t = "a, b,,c ,\n,d, ";
        for (String d : new String[] {",", ", ", "\\s*,\\s*", "[, ]+", "[, ]", ",|\n", "\\n", "", "x", "b", "a", ",?", ",*", "\\A", "\\Z", "\\z", "$", "^", "\\b", ",$", "(,)( )?", "\\p{javaWhitespace}+", "\\s", "\\s+", ".", ".+", "(?s).*"}) for (int n : new int[] {1, 3, 1000}) if (n > 3 || !d.equals("\\z") && (n > 1 || !d.equals(".") && !d.equals("[, ]"))) o.t("delimiter " + d + " " + n, () -> all(new Scanner(new Source(t, n)).useDelimiter(d)));
        for (String x : new String[] {"", "\n", "a", "a\n", "a\r\n", "a\n\n", "\r\n", "\n\r", "a\r", "a\u2028", "\na", "a\nb", "a\nb\n"}) for (String d : new String[] {"\\Z", "\\z", "\\A"}) for (int n : new int[] {1, 100}) if (n > 1 || !d.equals("\\z")) o.t("the rest " + d + n + " " + x, () -> all(new Scanner(new Source(x, n)).useDelimiter(d)));
        o.t("delimiter changes", () -> { Scanner s = on("a,b c,d"); s.useDelimiter(","); StringBuilder b = new StringBuilder(); b.append(s.next()).append('|').append(s.hasNext()); s.useDelimiter(" "); b.append(s.next()).append('|'); s.useDelimiter(Pattern.compile("X", Pattern.CASE_INSENSITIVE)); return b.append(s.next()).append(s.hasNext()).append(s.delimiter()); });
        o.t("delimiter flags", () -> all(on("oneXtwoxthree").useDelimiter(Pattern.compile("x", Pattern.CASE_INSENSITIVE))));
        o.t("default delimiter", () -> on("").delimiter() + " " + on("").radix());
        o.t("whole input", () -> { StringBuilder b = new StringBuilder(); for (int i = 0; i < 5000; i++) b.append("line ").append(i).append(i % 3 == 0 ? "\r\n" : "\n"); String s = new Scanner(new ByteArrayInputStream(b.toString().getBytes("UTF-8")), "UTF-8").useDelimiter("\\A").next(); return s.equals(b.toString()) + " " + s.length(); });
        o.t("mismatch leaves the token", () -> { Scanner s = on("  abc 5"); String l = ""; try { s.nextInt(); } catch (InputMismatchException e) { l = e + "|"; } return l + s.nextLine() + "|" + s.hasNext(); });
        o.t("no token uses the rest", () -> { Scanner s = on("  \n "); String l = ""; try { s.next(); } catch (NoSuchElementException e) { l = e + "|"; } return l + s.hasNextLine(); });
        o.t("has leaves everything", () -> { Scanner s = on("  a b"); return s.hasNext() + "" + s.hasNextInt() + s.nextLine(); });
        o.t("empty tokens", () -> { Scanner s = on(",,a").useDelimiter(","); String l = s.hasNext("\\d+") + "|"; try { s.next("\\d+"); } catch (InputMismatchException e) { l += e; } return l + "|" + s.next() + "|" + s.hasNext(); });
        o.t("iterator", () -> { StringBuilder b = new StringBuilder(); Iterator<String> i = on("a b c"); while (i.hasNext()) b.append(i.next()).append('.'); return b; });
        o.t("remove", () -> { on("a").remove(); return ""; });
        o.t("tokens()", () -> Arrays.asList(on("a b  c").tokens().toArray()));
    }
    static void lines(Out o) {
        String t = "one\ntwo\r\n\r\nthree\rfour\n\rfive\u0085six\u2028seven\u2029\u000b\u000ceight\r";
        for (int n : new int[] {1, 2, 3, 1000}) {
            o.t("lines " + n, () -> { Scanner s = new Scanner(new Source(t, n)); StringBuilder b = new StringBuilder(); while (s.hasNextLine()) b.append('<').append(s.nextLine()).append('>'); return b; });
            o.t("lines without asking " + n, () -> { Scanner s = new Scanner(new Source(t, n)); StringBuilder b = new StringBuilder(); try { while (true) b.append('<').append(s.nextLine()).append('>'); } catch (NoSuchElementException e) { b.append(e); } return b; });
        }
        for (String x : new String[] {"", "\n", "a", "a\n", "\r\n", "\r", "a\r", "\n\n"}) o.t("line of " + x, () -> { Scanner s = on(x); StringBuilder b = new StringBuilder(); while (s.hasNextLine()) b.append('<').append(s.nextLine()).append('>'); return b; });
        o.t("line after a token", () -> { Scanner s = on("5 apples\nnext line\n"); return s.nextInt() + "|" + s.nextLine() + "|" + s.nextLine() + "|" + s.hasNextLine(); });
        o.t("line after a number", () -> { Scanner s = on("5\nnext"); return s.nextInt() + "|" + s.nextLine() + "|" + s.nextLine(); });
        o.t("line match", () -> { Scanner s = on("ab\r\nc"); s.nextLine(); MatchResult m = s.match(); String l = m.start() + "," + m.end(); s.nextLine(); return l + " " + s.match().group(); });
        o.t("line has match", () -> { Scanner s = on("ab\ncd"); s.nextLine(); s.hasNextLine(); return s.match().group() + s.nextLine(); });
    }

    static final String[] NUMBERS = {"0", "5", "-5", "+5", "007", "12", "2147483647", "2147483648", "-2147483648", "-2147483649", "127", "128", "-129", "32768", "9223372036854775807", "9223372036854775808", "1,234", "1,234,567", "12,34", "1234,567", "0,123", ",123", "1,", "1,234.5", "1.5", "1.", ".5", ".", "-.5", "+1.5e3", "1e5", "1E-5", "1e", "e5", "1e+", "1.5.2", "abc", "ff", "FF", "-7f", "zz", "0x10", "0x1p3", "NaN", "-NaN", "nan", "Infinity", "-Infinity", "infinity", "\u221e", "-\u221e", "1f", "1d", "1L", "--5", "+-5", "-", "+", "1e400", "4.9e-300", "3.4028236e38", "1_000", "5%", "$5", "(5)", "1.234.567", "1.234,5", "true", "TRUE", "False", "yes", "00", "-0", "-0.0", "1,234,56", "1,2345", "123456789012345678901234567890", "0.1234567890123456789012345678901234567890", "1 5"};
    interface Get { Object get(Scanner s); }
    static void numbers(Out o) {
        String[] names = {"byte", "short", "int", "long", "float", "double", "big", "decimal", "boolean", "int 16", "int 36", "long 2", "byte 8"};
        Get[] has = {Scanner::hasNextByte, Scanner::hasNextShort, Scanner::hasNextInt, Scanner::hasNextLong, Scanner::hasNextFloat, Scanner::hasNextDouble, Scanner::hasNextBigInteger, Scanner::hasNextBigDecimal, Scanner::hasNextBoolean, s -> s.hasNextInt(16), s -> s.hasNextInt(36), s -> s.hasNextLong(2), s -> s.hasNextByte(8)};
        Get[] get = {Scanner::nextByte, Scanner::nextShort, Scanner::nextInt, Scanner::nextLong, Scanner::nextFloat, Scanner::nextDouble, Scanner::nextBigInteger, Scanner::nextBigDecimal, Scanner::nextBoolean, s -> s.nextInt(16), s -> s.nextInt(36), s -> s.nextLong(2), s -> s.nextByte(8)};
        for (int i = 0; i < names.length; i++) for (Locale l : new Locale[] {Locale.US, Locale.GERMANY}) {
            int k = i;
            o.t("numbers " + names[i] + " " + l, () -> {
                StringBuilder b = new StringBuilder();
                for (String n : NUMBERS) {
                    // Numbers of more digits than fit into 128 bits belong to another part.
                    if (n.length() > 25 && (k == 6 || k == 7) || k == 7 && n.contains("e")) continue;
                    Scanner s = new Scanner(n + " x").useLocale(l);
                    boolean h = (Boolean) has[k].get(s);
                    if (!h) { try { b.append("!").append(get[k].get(s)); } catch (InputMismatchException e) { b.append('.'); } if (!s.next().equals(n.split(" ")[0])) b.append("lost"); continue; }
                    b.append(' ').append(n).append('=').append(get[k].get(s)).append(s.hasNext());
                }
                return b;
            });
        }
        o.t("several", () -> { Scanner s = on("1 2.5 true x 7 1,000 ff"); return s.nextInt() + "|" + s.nextDouble() + "|" + s.nextBoolean() + "|" + s.hasNextInt() + s.next() + "|" + s.nextLong() + "|" + s.nextInt() + "|" + s.nextInt(16); });
        o.t("no number", () -> on("").nextInt());
        o.t("no number after space", () -> on("  ").nextInt());
        o.t("bad number", () -> on("x").nextInt());
        o.t("large byte", () -> { try { on("300").nextByte(); } catch (InputMismatchException e) { return "mismatch"; } return ""; });
        o.t("large int", () -> on("99999999999").nextInt());
        o.t("radix", () -> { Scanner s = on("ff 10 z").useRadix(16); return s.nextInt() + " " + s.nextLong() + " " + s.hasNextInt() + s.radix() + s.reset().radix(); });
        o.t("radix 1", () -> { try { on("1").useRadix(1); } catch (IllegalArgumentException e) { return e; } return ""; });
        o.t("radix 37", () -> { try { on("1").useRadix(37); } catch (IllegalArgumentException e) { return e; } return ""; });
        o.t("radix of a call", () -> { try { on("1").nextInt(40); } catch (IllegalArgumentException e) { return "bad"; } return ""; });
        o.t("locale", () -> { Scanner s = new Scanner("1,5 1.5").useLocale(Locale.GERMANY); return s.locale() + " " + s.nextDouble() + s.hasNextDouble() + s.useLocale(Locale.US).nextDouble(); });
        o.t("locale null", () -> { try { on("").useLocale(null); } catch (NullPointerException e) { return "npe"; } return ""; });
    }

    static void patterns(Out o) {
        o.t("find in line", () -> { Scanner s = on("1 fish 2 fish red fish blue fish"); s.findInLine("(\\d+) fish (\\d+) fish (\\w+) fish (\\w+)"); MatchResult r = s.match(); StringBuilder b = new StringBuilder(); for (int i = 0; i <= r.groupCount(); i++) b.append(r.group(i)).append('@').append(r.start(i)).append('-').append(r.end(i)).append(' '); return b.append(r.groupCount()); });
        o.t("find in line stops there", () -> { Scanner s = on("ab\ncd5"); String a = s.findInLine("\\d"); String b = s.nextLine(); return a + b + s.findInLine("\\d") + s.findInLine("x") + s.hasNextLine(); });
        o.t("find in an empty line", () -> { Scanner s = on("\nab"); return s.findInLine("a") + s.nextLine() + s.findInLine("a") + s.nextLine(); });
        o.t("characters", () -> { Scanner s = on("abc"); return s.findInLine(".") + s.findInLine(".") + s.findInLine(".") + s.findInLine("."); });
        for (int h : new int[] {0, 1, 2, 3, 4, 5, 100}) for (int n : new int[] {1, 1000}) o.t("horizon " + h + " " + n, () -> { Scanner s = new Scanner(new Source("abcabcabc", n)); return s.findWithinHorizon("ca", h) + "|" + s.findWithinHorizon("b+", h) + "|" + s.findWithinHorizon("", h) + "|" + s.nextLine(); });
        o.t("horizon -1", () -> on("a").findWithinHorizon("a", -1));
        o.t("groups", () -> { Scanner s = on("key=value"); s.findInLine("(\\w+)(:)?=(\\w+)"); MatchResult m = s.match(); return m.group(1) + m.group(2) + m.group(3) + m.start(2) + m.end() + m.groupCount(); });
        o.t("no group", () -> { Scanner s = on("ab"); s.findInLine("a"); return s.match().group(1); });
        o.t("no match", () -> on("a").match());
        o.t("no match any more", () -> { Scanner s = on("a b"); s.next(); s.findInLine("x"); return s.match(); });
        o.t("match of a token", () -> { Scanner s = on("ab cd"); s.next(); s.next(); MatchResult m = s.match(); return m.group() + m.start() + m.end() + m.groupCount(); });
        o.t("match stays", () -> { Scanner s = on("ab cd"); s.next(); MatchResult m = s.match(); s.next(); s.close(); return m.group() + m.end(); });
        o.t("next by pattern", () -> { Scanner s = on("ab 12 cd"); return s.next("[a-z]+") + s.hasNext("[a-z]+") + s.hasNext("\\d+") + s.next("(\\d)(\\d)") + s.match().group(2) + s.next(Pattern.compile("CD", Pattern.CASE_INSENSITIVE)); });
        o.t("next by a longer alternative", () -> on("abc").next("a|abc|ab"));
        o.t("next by a wrong pattern", () -> on("abc").next("\\d+"));
        o.t("next by a pattern at the end", () -> on(" ").next("\\d+"));
        o.t("skip", () -> { Scanner s = on("  ab12cd"); return s.skip("\\s*").skip("[a-z]+").nextLine(); });
        o.t("skip nothing", () -> { Scanner s = on("ab"); return s.skip("x?").next(); });
        o.t("skip a wrong thing", () -> { on("ab").skip("b"); return ""; });
        o.t("skip a line end", () -> { Scanner s = on("5\r\n6\n\n7"); String p = "(\r\n|[\n\r\u2028\u2029\u0085])?"; int a = s.nextInt(); s.skip(p); int b = s.nextInt(); s.skip(p); return a + " " + b + "<" + s.nextLine() + ">" + s.nextLine(); });
        o.t("find all", () -> { StringBuilder b = new StringBuilder(); on("a1b22c333").findAll("[a-z](\\d+)").forEach(m -> b.append(m.group(1)).append(',')); return b; });
        for (Out.Part p : new Out.Part[] {() -> on("a").next((Pattern) null), () -> on("a").hasNext((Pattern) null), () -> on("a").next((String) null), () -> on("a").findInLine((Pattern) null), () -> on("a").findWithinHorizon((Pattern) null, 0), () -> on("a").skip((Pattern) null), () -> new Scanner((String) null), () -> new Scanner((InputStream) null), () -> new Scanner((Readable) null), () -> new Scanner(new ByteArrayInputStream(new byte[0]), (String) null)}) o.t("null", () -> { try { return p.get(); } catch (NullPointerException e) { return "npe"; } });
    }

    /** How far it reads before it answers. */
    static void waiting(Out o) {
        String t = "ab  12,5 x\r\ncd\n\nlast one";
        for (int n : new int[] {1, 2, 5}) o.t("reads " + n, () -> {
            Source r = new Source(t, n);
            Scanner s = new Scanner(r).useLocale(Locale.US);
            StringBuilder b = new StringBuilder();
            b.append(s.hasNext()).append(r.at).append(' ').append(s.next()).append(r.at).append(' ').append(s.hasNextInt()).append(r.at).append(' ').append(s.hasNextLine()).append(r.at).append(' ').append(s.findInLine("\\d")).append(r.at).append(' ');
            b.append(s.useDelimiter(",").next()).append(r.at).append(' ').append(s.nextLine()).append(r.at).append(' ').append(s.nextLine()).append(r.at).append(' ').append(s.nextLine()).append(r.at).append(' ').append(s.skip("la").next()).append(r.at).append(s.hasNext()).append(s.hasNextLine());
            return b;
        });
        o.t("waits for the rest of a word", () -> { Source r = new Source("abcdef", 2); Scanner s = new Scanner(r); return s.findWithinHorizon("[a-z]+", 0) + r.at; });
        o.t("does not wait", () -> { Source r = new Source("abcdef", 2); Scanner s = new Scanner(r); return s.findWithinHorizon("[a-b]", 0) + r.at + s.findWithinHorizon("[a-z]", 2) + r.at + s.findWithinHorizon("[a-z]+", 1) + r.at; });
        o.t("nothing at times", () -> { Scanner s = new Scanner(new Readable() { int n; @Override public int read(CharBuffer c) { if (n++ % 3 != 0) return 0; if (n > 12) return -1; c.put("a "); return 2; } }); return all(s); });
        for (int n : new int[] {1, 2, 100}) o.t("letters of a range " + n, () -> { Scanner s = new Scanner(new Source("\u4e00\u4e8c\u4e09abc\u0431\u0432 12", n)); return s.findWithinHorizon("[\\u4e00-\\u9fff]+", 0) + "|" + s.findInLine("[a-z]+") + "|" + s.findInLine("[\\u0400-\\u04ff]+") + "|" + s.nextInt(); });
        o.t("asks for", () -> { StringBuilder l = new StringBuilder(); Scanner s = new Scanner(new Readable() { int n; @Override public int read(CharBuffer c) { l.append(c.remaining()).append(' '); if (n++ > 40) return -1; int k = Math.min(100, c.remaining()); for (int i = 0; i < k; i++) c.put('x'); return k; } }); int k = 0; while (s.hasNext()) k += s.next().length(); return l + "" + k; });
    }
    static void states(Out o) {
        o.t("closes", () -> { Source r = new Source("a b", 9); Scanner s = new Scanner(r); s.next(); s.close(); s.close(); return r.closed; });
        Scanner c = on("a b");
        c.close();
        for (Out.Part p : new Out.Part[] {() -> c.hasNext(), () -> c.next(), () -> c.hasNextInt(), () -> c.nextInt(), () -> c.hasNextLine(), () -> c.nextLine(), () -> c.findInLine("a"), () -> c.findWithinHorizon("a", 0), () -> c.skip("a"), () -> c.hasNext("a"), () -> c.hasNextBoolean(), () -> c.radix(), () -> c.ioException(), () -> c.match(), () -> c.useRadix(5).radix()}) o.t("closed", p);
        o.t("source breaks", () -> { Source r = new Source("abc def ghi", 6); r.failAt = 6; Scanner s = new Scanner(r); return s.next() + "|" + s.ioException() + "|" + s.next() + "|" + s.ioException() + "|" + s.hasNext() + s.hasNextLine(); });
        o.t("source does not close", () -> { Scanner s = new Scanner(new Reader() { @Override public int read(char[] b, int off, int len) { return -1; } @Override public void close() throws IOException { throw new IOException("no"); } }); s.close(); return s.ioException(); });
        o.t("no source to close", () -> { Scanner s = new Scanner(new Readable() { @Override public int read(CharBuffer b) { return -1; } }); s.close(); return s.ioException(); });
        o.t("source throws", () -> { Scanner s = new Scanner(new Readable() { @Override public int read(CharBuffer b) { throw new IllegalStateException("my own"); } }); return s.hasNext(); });
        o.t("reset", () -> { Scanner s = on("1,2 3").useDelimiter(",").useRadix(5); s.reset(); return s.delimiter() + " " + s.radix() + s.next(); });
    }
    static void sources(Out o) throws Exception {
        o.t("stream", () -> all(new Scanner(new ByteArrayInputStream("a \u20ac b".getBytes("UTF-8")))));
        o.t("stream charset", () -> all(new Scanner(new ByteArrayInputStream("a \u20ac b".getBytes("UTF-16LE")), "UTF-16LE")));
        o.t("stream charset object", () -> all(new Scanner(new ByteArrayInputStream("a \u00e9".getBytes("ISO-8859-1")), StandardCharsets.ISO_8859_1.name())));
        o.t("no charset", () -> { try { return new Scanner(new ByteArrayInputStream(new byte[1]), "nix"); } catch (IllegalArgumentException e) { return e.getClass() + " " + e.getCause(); } });
        o.t("bad charset", () -> { try { return new Scanner(new ByteArrayInputStream(new byte[1]), "n x"); } catch (IllegalArgumentException e) { return e.getClass() + " " + e.getCause(); } });
        o.t("reader", () -> all(new Scanner(new StringReader("a b"))));
        File f = File.createTempFile("scanner", ".txt");
        try {
            try (FileOutputStream w = new FileOutputStream(f)) { w.write("a \u20ac\nb".getBytes("UTF-8")); }
            o.t("file", () -> { try (Scanner s = new Scanner(f)) { return s.nextLine() + "|" + all(s); } });
            o.t("file charset", () -> { try (Scanner s = new Scanner(f, "ISO-8859-1")) { return s.nextLine() + "|" + all(s); } });
            o.t("file no charset", () -> { try { new Scanner(f, "nix"); } catch (IllegalArgumentException e) { return "none"; } return ""; });
        } finally { f.delete(); }
        o.t("no file", () -> { try { new Scanner(new File("/not/there")); } catch (FileNotFoundException e) { return "not found"; } return ""; });
        o.t("null file", () -> { try { new Scanner((File) null); } catch (NullPointerException e) { return "npe"; } return ""; });
    }
    static void large(Out o) {
        o.t("long tokens", () -> { StringBuilder b = new StringBuilder(); for (int i = 0; i < 50; i++) { for (int j = 0; j < i * 97; j++) b.append((char) ('a' + j % 26)); b.append(i % 2 == 0 ? " " : "\n"); } StringBuilder l = new StringBuilder(); Scanner s = new Scanner(new Source(b.toString(), 700)); while (s.hasNext()) l.append(s.next().hashCode()).append(' '); s = new Scanner(new Source(b.toString(), 700)); while (s.hasNextLine()) l.append(s.nextLine().hashCode()).append(' '); s = new Scanner(new Source(b.toString(), 700)).useDelimiter("a(?:b|c)|\\n"); while (s.hasNext()) l.append(s.next().length()).append(' '); return l; });
        o.t("many numbers", () -> { StringBuilder b = new StringBuilder(); for (int i = 0; i < 3000; i++) b.append(i * 7919).append(i % 10 == 9 ? "\n" : " "); Scanner s = on(b.toString()); long n = 0; int k = 0; while (s.hasNextInt()) { n = n * 31 + s.nextInt(); k++; } return k + " " + n; });
        o.t("surrogates", () -> { StringBuilder b = new StringBuilder(); for (int i = 0; i < 800; i++) b.append(i % 5 == 0 ? ";" : "\ud83d\ude00\u20ac"); Scanner s = new Scanner(new Source(b.toString(), 333)).useDelimiter(";"); StringBuilder l = new StringBuilder(); while (s.hasNext()) l.append(s.next().length()).append(' '); return l; });
    }
    /** Anything in any order. */
    static void random(Out o) {
        String[] parts = {"a", "bc", "12", "-7", "1,234", "3.5", "true", " ", "  ", "\n", "\r\n", "\r", ",", ";", "x1", "\u20ac", "\t", "\u2028"};
        String[] delimiters = {"\\p{javaWhitespace}+", ",", "[,;]+", "\\s*;\\s*", "\\s", "a", "\\n|\\r\\n"};
        for (int run = 0; run < 150; run++) {
            seed = run * 48271 + 11;
            StringBuilder t = new StringBuilder();
            for (int i = 0; i < 40; i++) t.append(parts[random(parts.length)]);
            int n = new int[] {1, 4, 1000}[random(3)];
            o.t("random " + run, () -> {
                Source r = new Source(t.toString(), n);
                Scanner s = new Scanner(r).useLocale(Locale.US);
                StringBuilder l = new StringBuilder();
                for (int i = 0; i < 40; i++) {
                    int op = random(20);
                    l.append(op).append(':');
                    try {
                        switch (op) {
                            case 0: case 1: l.append(s.next()); break;
                            case 2: l.append(s.hasNext()); break;
                            case 3: l.append(s.nextLine()); break;
                            case 4: l.append(s.hasNextLine()); break;
                            case 5: l.append(s.nextInt()); break;
                            case 6: l.append(s.hasNextInt()); break;
                            case 7: l.append(s.nextDouble()); break;
                            case 8: l.append(s.hasNextDouble()); break;
                            case 9: l.append(s.findInLine("[a-c]+")); break;
                            case 10: l.append(s.findWithinHorizon("[0-9]", random(6))); break;
                            case 11: s.useDelimiter(delimiters[random(delimiters.length)]); break;
                            case 12: l.append(s.next("[a-c]+")); break;
                            case 13: l.append(s.hasNext("\\d+")); break;
                            case 14: s.skip("\\s*"); break;
                            case 15: l.append(s.hasNextBoolean()); break;
                            case 16: l.append(s.next()).append(s.match().group()); break;
                            case 17: l.append(s.hasNextLong(16)); break;
                            case 18: l.append(s.skip("[ab]").next()); break;
                            default: l.append(s.nextBigDecimal());
                        }
                    } catch (NoSuchElementException e) { l.append(e instanceof InputMismatchException ? "mismatch" : "none"); }
                    l.append('@').append(r.at).append(' ');
                }
                return l;
            });
        }
    }
}
