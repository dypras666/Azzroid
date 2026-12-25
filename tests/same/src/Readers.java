package same;

import java.io.*;
import java.nio.CharBuffer;
import java.nio.charset.*;
import java.util.*;

/** The readers of java.io. */
public class Readers {
    /** Gives at most `most` characters at a time, notes what it is asked. */
    static class Source extends Reader {
        final String s;
        final int most;
        final boolean ready;
        int at, failAt = -1;
        final StringBuilder log = new StringBuilder();
        Source(String s, int most, boolean ready) { this.s = s; this.most = most; this.ready = ready; }
        @Override public int read(char[] c, int off, int len) throws IOException {
            log.append('r').append(off).append(',').append(len).append(' ');
            if (at == failAt) throw new IOException("broken at " + at);
            if (at >= s.length()) return -1;
            int n = Math.min(Math.min(most, len), (failAt > at ? failAt : s.length()) - at);
            s.getChars(at, at + n, c, off);
            at += n;
            return n;
        }
        @Override public boolean ready() { log.append("? "); return ready && at < s.length(); }
        @Override public void close() { log.append("c "); }
        String log() { String l = log.toString().trim(); log.setLength(0); return l; }
    }
    /** The same with bytes, of which `says` more are there. */
    static class Bytes extends InputStream {
        final byte[] b;
        final int most, says;
        int at, failAt = -1;
        final StringBuilder log = new StringBuilder();
        Bytes(byte[] b, int most, int says) { this.b = b; this.most = most; this.says = says; }
        Bytes failing(int at) { failAt = at; return this; }
        @Override public int read() throws IOException { byte[] c = new byte[1]; return read(c, 0, 1) < 0 ? -1 : c[0] & 255; }
        @Override public int read(byte[] to, int off, int len) throws IOException {
            log.append('r').append(off).append(',').append(len).append(' ');
            if (at == failAt) throw new IOException("broken at " + at);
            if (at >= b.length) return -1;
            int n = Math.min(Math.min(len, most), (failAt > at ? failAt : b.length) - at);
            System.arraycopy(b, at, to, off, n);
            at += n;
            return n;
        }
        @Override public int available() { log.append("a "); return Math.min(says, b.length - at); }
        @Override public void close() { log.append("c "); }
        String log() { String l = log.toString().trim(); log.setLength(0); return l; }
    }
    static class Bare extends InputStream {
        final byte[] b;
        int at;
        Bare(byte[] b) { this.b = b; }
        @Override public int read() throws IOException { return at < b.length ? b[at++] & 255 : -1; }
    }
    static byte[] ascii(String s) { byte[] b = new byte[s.length()]; for (int i = 0; i < b.length; i++) b[i] = (byte) s.charAt(i); return b; }
    static int seed;
    static int random(int n) { seed = seed * 1103515245 + 12345; return (seed >>> 16) % n; }
    static String all(Reader r) throws IOException { StringBuilder s = new StringBuilder(); for (int c; (c = r.read()) >= 0;) s.append((char) c); return s.toString(); }
    static String many(Reader r, int n) throws IOException { StringBuilder s = new StringBuilder(); char[] c = new char[n]; for (int k; (k = r.read(c)) >= 0;) s.append(c, 0, k); return s.toString(); }
    static String npe(Out.Part p) throws Exception { try { p.get(); } catch (NullPointerException e) { return "npe"; } return "none"; }

    static void run(Out o) throws Exception { base(o); strings(o); arrays(o); decoding(o); splits(o); buffered(o); lines(o); random(o); pushback(o); filters(o); pipes(o); files(o); }

    static void base(Out o) {
        o.t("read", () -> { Source s = new Source("abcdef", 3, true); return s.read() + " " + s.read(new char[9]) + " " + s.log() + s.ready() + s.markSupported(); });
        o.t("skip", () -> { Source s = new Source("abcdef", 3, true); return s.skip(4) + " " + (char) s.read() + s.skip(9) + s.skip(0) + s.log(); });
        o.t("skip much", () -> { Source s = new Source(new String(new char[20000]), 20000, true); return s.skip(9000) + s.log() + s.skip(20000) + s.log(); });
        o.t("skip negative", () -> new Source("abc", 3, true).skip(-1));
        o.t("mark", () -> { new Source("", 1, true).mark(1); return ""; });
        o.t("reset", () -> { new Source("", 1, true).reset(); return ""; });
        o.t("buffer", () -> { Source s = new Source("abcdefgh", 3, true); CharBuffer b = CharBuffer.allocate(5); int n = s.read(b), m = s.read(b), k = s.read(b); return n + " " + m + " " + k + " " + b.position() + s.log(); });
        o.t("transfer", () -> { StringWriter w = new StringWriter(); return new Source("abcdef", 4, true).transferTo(w) + w.toString(); });
        o.t("transfer to null", () -> new Source("abcdef", 4, true).transferTo(null));
        o.t("lock null", () -> npe(() -> new Reader(null) { @Override public int read(char[] c, int off, int len) { return 0; } @Override public void close() {} }));
        o.t("null reader", () -> { Reader r = Reader.nullReader(); String s = r.read() + " " + r.read(new char[2]) + r.read(new char[0]) + r.ready() + r.skip(4) + r.transferTo(new StringWriter()) + r.read(CharBuffer.allocate(2)); r.close(); r.close(); return s; });
        Reader n = Reader.nullReader();
        o.t("null reader closed", () -> { n.close(); return n.read(); });
        o.t("null reader closed ready", () -> n.ready());
        o.t("null reader closed skip", () -> n.skip(1));
        o.t("null reader closed array", () -> n.read(new char[1]));
    }
    static void strings(Out o) {
        o.t("string", () -> { StringReader s = new StringReader("abcdefghij"); char[] c = new char[4]; String l = s.read() + " " + s.read(c, 1, 2) + c[1] + c[2] + s.skip(2) + (char) s.read(); s.mark(0); l += s.read(c) + " " + s.read(c) + s.read() + s.read(c, 0, 0); s.reset(); return l + s.read() + s.ready() + s.markSupported() + s.skip(-3) + s.read() + s.skip(100) + s.skip(-2) + s.read() + s.ready(); });
        o.t("string empty", () -> { StringReader s = new StringReader(""); return s.read() + " " + s.read(new char[3]) + s.read(new char[0]) + s.skip(1); });
        o.t("string null", () -> npe(() -> new StringReader(null)));
        o.t("string mark", () -> { new StringReader("a").mark(-1); return ""; });
        o.t("string range", () -> new StringReader("abc").read(new char[3], 1, 3));
        StringReader c = new StringReader("abc");
        o.t("string close", () -> { c.close(); c.close(); return ""; });
        o.t("string closed", () -> c.read());
        o.t("string closed array", () -> c.read(new char[1]));
        o.t("string closed skip", () -> c.skip(1));
        o.t("string closed ready", () -> c.ready());
        o.t("string closed mark", () -> { c.mark(1); return ""; });
        o.t("string closed reset", () -> { c.reset(); return ""; });
    }
    static void arrays(Out o) {
        o.t("array", () -> { CharArrayReader s = new CharArrayReader("abcdefghij".toCharArray(), 2, 6); char[] c = new char[4]; String l = s.read() + " " + s.read(c, 1, 2) + c[1] + c[2] + s.skip(1) + s.skip(-1); s.mark(0); l += s.ready() + " " + s.read(c) + " " + s.read(c) + s.read() + s.ready(); s.reset(); l += s.read(); s.reset(); return l + s.read(CharBuffer.allocate(9)) + s.read(CharBuffer.allocate(9)) + s.markSupported() + s.skip(2); });
        o.t("array start", () -> { CharArrayReader s = new CharArrayReader("abcdef".toCharArray(), 2, 3); s.read(); s.reset(); return s.read() + " " + s.skip(9); });
        for (int[] x : new int[][] {{-1, 1}, {7, 0}, {6, 1}, {2, 99}, {2, -1}, {3, Integer.MAX_VALUE}}) o.t("array range " + x[0] + " " + x[1], () -> { CharArrayReader r = new CharArrayReader("abcdef".toCharArray(), x[0], x[1]); return r.skip(99); });
        CharArrayReader c = new CharArrayReader(new char[3]);
        o.t("array close", () -> { c.close(); c.close(); return ""; });
        o.t("array closed", () -> c.read());
        o.t("array closed array", () -> c.read(new char[1]));
        o.t("array closed skip", () -> c.skip(1));
        o.t("array closed ready", () -> c.ready());
        o.t("array closed mark", () -> { c.mark(1); return ""; });
        o.t("array closed reset", () -> { c.reset(); return ""; });
        o.t("array read range", () -> new CharArrayReader(new char[3]).read(new char[2], 1, 2));
    }

    static final String TEXT = "a\u00e9\u20ac\ud83d\ude00z\r\n\u0416\u4e2d\ud834\udd1e\0\ufeffq";
    static void decoding(Out o) {
        for (String n : new String[] {"UTF-8", "UTF-16", "UTF-16LE", "UTF-16BE", "UTF-32", "UTF-32LE", "ISO-8859-1", "US-ASCII", "windows-1251", "windows-1252"}) for (int most : new int[] {1, 3, 1000}) for (int says : new int[] {0, 1000})
            o.t("decode " + n + " " + most + " " + says, () -> { byte[] b = (n.startsWith("UTF") || n.startsWith("w") ? TEXT : "a\u00e9\u20acz\r\n\0\ufeffq").getBytes(n); return all(new InputStreamReader(new Bytes(b, most, says), n)) + "|" + many(new InputStreamReader(new Bytes(b, most, says), n), 1) + "|" + many(new InputStreamReader(new Bytes(b, most, says), n), 2) + "|" + many(new InputStreamReader(new Bytes(b, most, says), n), 5); });
        o.t("asks for", () -> { Bytes s = new Bytes(ascii("abcdefghij"), 4, 9); InputStreamReader r = new InputStreamReader(s, "UTF-8"); String l = "" + r.read(); l += s.log() + "|" + r.read(new char[3]) + s.log() + "|" + r.read(new char[3]) + s.log() + "|" + r.ready() + s.log() + "|" + r.read(new char[9]) + s.log() + "|" + r.read() + s.log() + r.ready() + s.log(); r.close(); r.close(); return l + s.log(); });
        o.t("asks for with nothing available", () -> { Bytes s = new Bytes(ascii("abcdefghij"), 4, 0); InputStreamReader r = new InputStreamReader(s, "UTF-8"); String l = "" + r.read(new char[9]); l += s.log() + "|" + r.read(new char[9]) + s.log() + r.ready() + s.log() + "|" + r.read(new char[2]) + r.ready() + s.log(); return l + r.read() + s.log() + r.read() + s.log(); });
        o.t("half a character is waited for", () -> { Bytes s = new Bytes("\u20ac\u20ac".getBytes("UTF-8"), 2, 9); InputStreamReader r = new InputStreamReader(s, "UTF-8"); return r.read(new char[5]) + s.log() + r.read(new char[5]) + s.log(); });
        o.t("reads nothing", () -> new InputStreamReader(new Bare(new byte[2]) { @Override public int read(byte[] b, int off, int len) { return 0; } }).read());
        o.t("fails", () -> { InputStreamReader r = new InputStreamReader(new Bytes(new byte[9], 9, 0).failing(3)); String s = "" + r.read(new char[9]); try { r.read(); } catch (IOException e) { s += e.getMessage(); } return s; });
        o.t("fails while more is there", () -> { InputStreamReader r = new InputStreamReader(new Bytes(new byte[9], 2, 9).failing(4)); String s = ""; try { s += r.read(new char[9]); } catch (IOException e) { s += e.getMessage(); } return s; });
        o.t("goes on after the end", () -> { Bytes s = new Bytes(ascii("abcdef"), 9, 0) { @Override public int read(byte[] b, int off, int len) throws IOException { if (at == 3) { at++; return -1; } return super.read(b, off, at < 3 ? 3 - at : len); } }; InputStreamReader r = new InputStreamReader(s, "UTF-8"); return many(r, 8) + r.read() + many(r, 8); });
        o.t("half a character at the end", () -> { InputStreamReader r = new InputStreamReader(new Bare(new byte[] {'a', (byte) 0xe2, (byte) 0x82}), "UTF-8"); return all(r) + r.read(); });
        o.t("zero length", () -> { Bytes s = new Bytes(new byte[3], 9, 0); InputStreamReader r = new InputStreamReader(s); return r.read(new char[0]) + s.log(); });
        o.t("range", () -> new InputStreamReader(new Bare(new byte[9])).read(new char[2], 1, 2));
        o.t("buffer", () -> { CharBuffer b = CharBuffer.allocate(4); int n = new InputStreamReader(new Bare(ascii("abcdef"))).read(b); return n + " " + b.position(); });
        o.t("no charset", () -> new InputStreamReader(new Bare(new byte[1]), "nix"));
        o.t("bad charset", () -> new InputStreamReader(new Bare(new byte[1]), "n x"));
        o.t("null charset name", () -> npe(() -> new InputStreamReader(new Bare(new byte[1]), (String) null)));
        o.t("null charset", () -> npe(() -> new InputStreamReader(new Bare(new byte[1]), (Charset) null)));
        o.t("null decoder", () -> npe(() -> new InputStreamReader(new Bare(new byte[1]), (CharsetDecoder) null)));
        o.t("null stream", () -> npe(() -> new InputStreamReader(null)));
        o.t("encoding", () -> { InputStreamReader r = new InputStreamReader(new Bare(new byte[1]), "UTF-32BE"); String s = r.getEncoding(); r.close(); return s + r.getEncoding(); });
        InputStreamReader c = new InputStreamReader(new Bare(new byte[1]));
        o.t("close", () -> { c.close(); return ""; });
        o.t("closed", () -> c.read());
        o.t("closed array", () -> c.read(new char[1]));
        o.t("closed ready", () -> c.ready());
        o.t("closed skip", () -> c.skip(1));
        for (String n : new String[] {"UTF-8", "UTF-16", "US-ASCII"}) for (int most : new int[] {1, 2, 100}) {
            byte[] bad = {'a', (byte) 0xc3, 'b', (byte) 0xd8, 0, 0, 'c'};
            o.t("decoder reports " + n + most, () -> { InputStreamReader r = new InputStreamReader(new Bytes(bad, most, 0), Charset.forName(n).newDecoder()); StringBuilder s = new StringBuilder(); try { while (true) s.append(r.read()).append(' '); } catch (IOException e) { s.append(e).append(' '); } return s; });
            o.t("decoder ignores " + n + most, () -> many(new InputStreamReader(new Bytes(bad, most, 0), Charset.forName(n).newDecoder().onMalformedInput(CodingErrorAction.IGNORE)), 3));
            o.t("decoder replaces " + n + most, () -> many(new InputStreamReader(new Bytes(bad, most, 0), Charset.forName(n).newDecoder().onMalformedInput(CodingErrorAction.REPLACE).replaceWith("?")), 3));
        }
        o.t("large", () -> { StringBuilder s = new StringBuilder(); for (int i = 0; i < 9000; i++) s.append("\u20acx\ud83d\ude00".charAt(i % 4)); byte[] b = s.toString().getBytes("UTF-8"); return many(new InputStreamReader(new ByteArrayInputStream(b), "UTF-8"), 100000).equals(s.toString()) + " " + many(new InputStreamReader(new Bytes(b, 7, 3), "UTF-8"), 1000).equals(s.toString()) + b.length; });
    }
    /** Broken text, cut at every place. */
    static void splits(Out o) {
        String[] hex = {"61e282ac62", "61e28262", "f09f988061", "f09f9861", "f09f61", "f061", "c328", "80bf61", "e282", "f09f98", "c0af61", "f4908080", "f5a1a1a1", "eda080".replace("ed", "ee"), "fffe41", "efbbbf61"};
        for (String h : hex) for (String n : new String[] {"UTF-8", "UTF-16", "UTF-16LE"}) {
            byte[] b = new byte[h.length() / 2];
            for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(h.substring(i * 2, i * 2 + 2), 16);
            o.t("split " + h + " " + n, () -> {
                StringBuilder s = new StringBuilder(new String(b, n));
                for (int cut = 0; cut <= b.length; cut++) {
                    int at = cut;
                    InputStream in = new SequenceInputStream(new ByteArrayInputStream(b, 0, at), new ByteArrayInputStream(b, at, b.length - at));
                    String x = many(new InputStreamReader(in, n), 1 + cut % 3);
                    s.append(x.equals(new String(b, n)) ? "." : "[" + x + "]");
                }
                return s;
            });
        }
    }

    static void buffered(Out o) {
        for (int size : new int[] {1, 3, 100}) for (int most : new int[] {1, 4, 1000}) for (boolean ready : new boolean[] {false, true}) o.t("buffered " + size + " " + most + " " + ready, () -> {
            Source s = new Source("ab\ncd\r\nef\rg\n\r\n\nhijklmnopqrst\r\nuvw", most, ready);
            BufferedReader b = new BufferedReader(s, size);
            char[] c = new char[7];
            // Android grows the buffer step by step, the JDK at once: what they ask for then differs.
            boolean same = size > 5;
            StringBuilder l = new StringBuilder();
            l.append(b.readLine()).append(s.log()).append('|').append(b.read()).append('|').append(b.readLine()).append('|').append(b.readLine()).append('|').append(b.read(c)).append(' ').append(s.log());
            b.mark(5);
            l.append('|').append(b.readLine()).append('|').append(b.read());
            try { b.reset(); l.append("back").append(b.readLine()); } catch (IOException e) { l.append(e.getMessage()); }
            String asked = s.log();
            l.append(same ? asked : "").append('|').append(b.skip(3)).append('|').append(same ? b.ready() : "").append('|');
            for (String x; (x = b.readLine()) != null;) l.append(x).append('|');
            return l.append(b.read()).append(b.read(c)).append(b.readLine()).append(b.ready()).append(b.skip(1)).append(same ? s.log() : "");
        });
        o.t("line ends", () -> { StringBuilder l = new StringBuilder(); BufferedReader b = new BufferedReader(new StringReader("\n\r\r\n\n\ra\r")); for (String x; (x = b.readLine()) != null;) l.append('[').append(x).append(']'); return l; });
        o.t("line without an end", () -> { Source s = new Source("abc", 9, false); BufferedReader b = new BufferedReader(s); return b.readLine() + s.log() + b.readLine() + s.log(); });
        o.t("line comes at once", () -> { Source s = new Source("abc\ndef", 4, false); BufferedReader b = new BufferedReader(s); return b.readLine() + s.log(); });
        o.t("line with a return comes at once", () -> { Source s = new Source("abc\r\ndef", 4, false); BufferedReader b = new BufferedReader(s); return b.readLine() + s.log() + "|" + b.ready() + s.log() + "|" + b.readLine() + s.log(); });
        o.t("return then read", () -> { BufferedReader b = new BufferedReader(new StringReader("a\r\nb\r\nc\rd")); char[] c = new char[2]; return b.readLine() + b.read() + b.readLine() + b.readLine() + b.read(c) + c[0]; });
        o.t("return then mark", () -> { BufferedReader b = new BufferedReader(new StringReader("a\r\nb\nc")); String s = b.readLine(); b.mark(9); s += b.read(); b.reset(); return s + b.readLine() + b.readLine(); });
        o.t("return then skip", () -> { BufferedReader b = new BufferedReader(new StringReader("a\r\nbcd")); return b.readLine() + b.skip(1) + (char) b.read(); });
        o.t("lines", () -> { StringBuilder l = new StringBuilder(); new BufferedReader(new StringReader("a\nb\r\nc")).lines().forEach(x -> l.append(x).append('.')); return l; });
        o.t("lines fail", () -> { Source s = new Source("ab\ncd", 9, false); s.failAt = 4; return new BufferedReader(s).lines().count(); });
        o.t("mark", () -> { new BufferedReader(new StringReader("a")).mark(-1); return ""; });
        o.t("reset", () -> { new BufferedReader(new StringReader("a")).reset(); return ""; });
        o.t("mark lost", () -> { BufferedReader b = new BufferedReader(new Source("abcdefghijkl", 9, false), 2); b.mark(3); for (int i = 0; i < 6; i++) b.read(); b.reset(); return ""; });
        o.t("mark kept", () -> { BufferedReader b = new BufferedReader(new Source("abcdefghijkl", 9, false), 2); b.read(); b.mark(8); for (int i = 0; i < 7; i++) b.read(); b.reset(); return b.readLine(); });
        o.t("mark with a large limit", () -> { BufferedReader b = new BufferedReader(new Source("abcdefghijkl", 9, false), 4); b.mark(1000000); String s = b.readLine(); b.reset(); return s + b.readLine(); });
        o.t("size", () -> new BufferedReader(new StringReader(""), 0));
        o.t("null", () -> npe(() -> new BufferedReader(null)));
        o.t("range", () -> new BufferedReader(new StringReader("abc")).read(new char[2], 1, 2));
        o.t("range of nothing", () -> new BufferedReader(new StringReader("abc")).read(new char[2], 2, 0));
        o.t("skip", () -> new BufferedReader(new StringReader("abc")).skip(-1));
        BufferedReader c = new BufferedReader(new Source("abc", 1, true));
        o.t("close", () -> { c.read(); c.close(); c.close(); return ""; });
        o.t("closed", () -> c.read());
        o.t("closed array", () -> c.read(new char[1]));
        o.t("closed line", () -> c.readLine());
        o.t("closed skip", () -> c.skip(1));
        o.t("closed ready", () -> c.ready());
        o.t("closed mark", () -> { c.mark(1); return ""; });
        o.t("closed reset", () -> { c.reset(); return ""; });
        o.t("closed lines", () -> c.lines().count());
        o.t("fails in a line", () -> { Source s = new Source("ab\ncdef", 2, false); s.failAt = 5; BufferedReader b = new BufferedReader(s); String l = b.readLine(); try { b.readLine(); } catch (IOException e) { l += e.getMessage(); } s.failAt = -1; return l + b.readLine(); });
        o.t("overridden read", () -> { StringBuilder l = new StringBuilder(); BufferedReader b = new BufferedReader(new StringReader("ab\ncd")) { @Override public int read() throws IOException { l.append("one "); return super.read(); } @Override public int read(char[] c, int off, int len) throws IOException { l.append("some "); return super.read(c, off, len); } }; b.readLine(); b.read(); b.read(new char[1]); b.skip(1); return l; });
        o.t("long lines", () -> { StringBuilder s = new StringBuilder(); for (int i = 0; i < 30000; i++) s.append((char) ('a' + i % 26)); BufferedReader b = new BufferedReader(new StringReader(s + "\r\n" + s + "\n\nx")); return b.readLine().equals(s.toString()) + " " + b.readLine().equals(s.toString()) + b.readLine() + b.readLine() + b.readLine(); });
    }
    static void lines(Out o) {
        o.t("numbers", () -> { LineNumberReader r = new LineNumberReader(new StringReader("ab\ncd\r\nef\rgh")); StringBuilder s = new StringBuilder(); for (int c; (c = r.read()) >= 0;) s.append(c).append(':').append(r.getLineNumber()).append(' '); return s.append(r.getLineNumber()).append(r.read()).append(r.getLineNumber()); });
        o.t("numbers by line", () -> { LineNumberReader r = new LineNumberReader(new StringReader("ab\ncd\r\n\ref")); StringBuilder s = new StringBuilder(); for (String c; (c = r.readLine()) != null;) s.append(c).append(':').append(r.getLineNumber()).append(' '); r.setLineNumber(77); return s.append(r.readLine()).append(r.getLineNumber()); });
        o.t("numbers by array", () -> { LineNumberReader r = new LineNumberReader(new StringReader("ab\ncd\r\n\ref\r"), 3); StringBuilder s = new StringBuilder(); char[] c = new char[3]; for (int n; (n = r.read(c)) >= 0;) s.append(new String(c, 0, n)).append(':').append(r.getLineNumber()).append(' '); return s.append(r.getLineNumber()); });
        o.t("numbers skipped", () -> { LineNumberReader r = new LineNumberReader(new StringReader("ab\ncd\r\n\ref\r")); return r.skip(4) + " " + r.getLineNumber() + " " + r.skip(3) + " " + r.getLineNumber() + " " + r.skip(100) + " " + r.getLineNumber(); });
        o.t("numbers skip negative", () -> new LineNumberReader(new StringReader("ab\ncd")).skip(-1));
        o.t("numbers marked", () -> { LineNumberReader r = new LineNumberReader(new StringReader("a\nb\r\nc\nd")); r.readLine(); r.mark(20); String s = r.readLine() + r.readLine() + r.getLineNumber(); r.reset(); s += r.getLineNumber() + r.readLine(); r.setLineNumber(5); return s + r.getLineNumber() + r.readLine() + r.getLineNumber() + r.readLine() + r.getLineNumber() + r.readLine() + r.getLineNumber(); });
        for (int run = 0; run < 40; run++) {
            seed = run * 7817 + 11;
            o.t("numbers random", () -> {
                StringBuilder t = new StringBuilder();
                for (int i = 0; i < 60; i++) t.append("ab\n\r\n".charAt(random(5)));
                int size = 2 + random(6);
                LineNumberReader r = new LineNumberReader(new Source(t.toString(), 1 + random(5), random(2) == 0), size);
                StringBuilder l = new StringBuilder();
                for (int i = 0; i < 25; i++) try { switch (random(7)) { case 0: case 1: l.append(r.read()); break; case 2: l.append(r.readLine()); break; case 3: char[] c = new char[random(6)]; int n = r.read(c); l.append(n).append(new String(c, 0, Math.max(n, 0))); break; case 4: l.append('s').append(r.skip(random(5))); break; case 5: r.mark(random(size)); l.append('m'); break; default: r.reset(); l.append("back"); } l.append('@').append(r.getLineNumber()).append(' '); } catch (IOException e) { l.append(e.getMessage()).append(' '); }
                return l;
            });
        }
    }
    static void random(Out o) {
        for (int run = 0; run < 80; run++) {
            seed = run * 104729 + 7;
            o.t("random", () -> {
                StringBuilder t = new StringBuilder();
                for (int i = 0; i < 120; i++) t.append("abcd\n\r\n".charAt(random(7)));
                // When a line feed after a carriage return is passed over shows in what is asked for: with such pairs only the text counts.
                boolean pairs = random(2) == 0;
                if (!pairs) for (int i; (i = t.indexOf("\r\n")) >= 0;) t.deleteCharAt(i + 1);
                Source s = new Source(t.toString(), 1 + random(9), random(2) == 0);
                int size = 1 + random(12);
                BufferedReader r = new BufferedReader(s, size);
                StringBuilder l = new StringBuilder();
                for (int i = 0; i < 30; i++) try { switch (random(8)) { case 0: case 1: l.append(r.read()); break; case 2: l.append(r.readLine()); break; case 3: char[] c = new char[random(15)]; int n = r.read(c); for (int k; pairs && n >= 0 && n < c.length && (k = r.read(c, n, c.length - n)) > 0;) n += k; l.append(n).append(new String(c, 0, Math.max(n, 0))); break; case 4: l.append('s').append(r.skip(random(12))); break; case 5: int m = pairs ? 200 : random(size + 1); r.mark(m); l.append('m').append(m); break; case 6: boolean ready = r.ready(); l.append(pairs ? "" : ready + ""); break; default: r.reset(); l.append("back"); } l.append(' '); } catch (IOException e) { l.append(e.getMessage()).append(' '); }
                return l.append('|').append(pairs ? "" : s.log());
            });
        }
        for (int run = 0; run < 60; run++) {
            seed = run * 15485863 + 7;
            o.t("random bytes", () -> {
                byte[] b = new byte[40];
                for (int i = 0; i < b.length; i++) b[i] = random(3) == 0 ? (byte) random(256) : new byte[] {'a', (byte) 0xe2, (byte) 0x82, (byte) 0xac, (byte) 0xf0, (byte) 0x9f, (byte) 0x98, (byte) 0x80, (byte) 0xc3, (byte) 0xa9}[(i + random(2)) % 10];
                // The two know different things about surrogates.
                for (int i = 0; i < b.length; i++) if (b[i] == (byte) 0xed) b[i] = 'x';
                InputStreamReader r = new InputStreamReader(new Bytes(b, 1 + random(6), random(9)), "UTF-8");
                StringBuilder l = new StringBuilder();
                for (int i = 0; i < 40; i++) { if (random(2) == 0) l.append((char) r.read()); else { char[] c = new char[random(6)]; int n = r.read(c); l.append(c, 0, Math.max(n, 0)); } }
                return l.append(new String(b, "UTF-8"));
            });
        }
    }
    static void pushback(Out o) {
        o.t("pushback", () -> { Source s = new Source("abcdefgh", 3, true); PushbackReader p = new PushbackReader(s, 4); String l = "" + p.read() + p.read(); p.unread('X'); p.unread("YZ".toCharArray()); char[] c = new char[6]; l += p.ready() + " " + p.read(c) + new String(c); p.unread("0123".toCharArray(), 1, 2); return l + p.skip(1) + p.read() + p.skip(5) + p.read(c, 1, 2) + p.read(c) + p.read() + p.markSupported() + p.ready() + s.log(); });
        o.t("pushback full", () -> { PushbackReader p = new PushbackReader(new StringReader("")); p.unread(1); p.unread(2); return ""; });
        o.t("pushback full array", () -> { new PushbackReader(new StringReader(""), 3).unread(new char[4]); return ""; });
        o.t("pushback size", () -> new PushbackReader(new StringReader(""), 0));
        o.t("pushback mark", () -> { new PushbackReader(new StringReader("")).mark(1); return ""; });
        o.t("pushback reset", () -> { new PushbackReader(new StringReader("")).reset(); return ""; });
        o.t("pushback skip", () -> new PushbackReader(new StringReader("")).skip(-1));
        o.t("pushback at the end", () -> { PushbackReader p = new PushbackReader(new StringReader("")); String l = "" + p.read(); p.unread('q'); char[] c = new char[3]; return l + p.read(c) + c[0] + p.read(c); });
        o.t("pushback range", () -> new PushbackReader(new StringReader("abc")).read(new char[2], 1, 2));
        PushbackReader c = new PushbackReader(new StringReader("abc"));
        o.t("pushback close", () -> { c.close(); c.close(); return ""; });
        o.t("pushback closed", () -> c.read());
        o.t("pushback closed array", () -> c.read(new char[1]));
        o.t("pushback closed unread", () -> { c.unread(1); return ""; });
        o.t("pushback closed ready", () -> c.ready());
        o.t("pushback closed skip", () -> c.skip(1));
    }
    static void filters(Out o) {
        class F extends FilterReader { F(Reader r) { super(r); } Reader in() { return in; } Object lock() { return lock; } }
        o.t("filter", () -> { Source s = new Source("abcdefgh", 3, true); F f = new F(s); String l = f.read() + " " + f.read(new char[5]) + " " + f.read(new char[5], 1, 2) + " " + f.skip(1) + f.ready() + f.markSupported() + (f.in() == s) + (f.lock() == s); f.close(); f.close(); return l + s.log(); });
        o.t("filter mark", () -> { F f = new F(new StringReader("abc")); f.mark(1); f.read(); f.reset(); return f.read(); });
        o.t("filter null", () -> npe(() -> new F(null)));
    }
    static void pipes(Out o) throws Exception {
        for (int size : new int[] {1, 7, 1024}) o.t("pipe " + size, () -> {
            PipedWriter out = new PipedWriter();
            PipedReader in = new PipedReader(out, size);
            StringBuilder t = new StringBuilder();
            for (int i = 0; i < 3000; i++) t.append((char) (i * 31));
            Thread w = new Thread(() -> { try { for (int i = 0; i < 3000;) { int n = Math.min(1 + i % 97, 3000 - i); if (n == 1) out.write(t.charAt(i)); else out.write(t.toString(), i, n); i += n; } out.close(); } catch (IOException e) { throw new RuntimeException(e); } });
            w.start();
            String got = (char) in.read() + many(in, 33);
            w.join();
            return got.equals(t.toString()) + " " + in.read() + in.ready();
        });
        o.t("pipe ready", () -> { PipedReader in = new PipedReader(8); PipedWriter out = new PipedWriter(in); String s = "" + in.ready(); out.write("abc"); return s + in.ready() + in.read(new char[9]) + in.ready(); });
        o.t("pipe not connected", () -> new PipedReader().read());
        o.t("pipe not connected ready", () -> new PipedReader().ready());
        o.t("pipe not connected out", () -> { new PipedWriter().write(1); return ""; });
        o.t("pipe twice", () -> { PipedReader in = new PipedReader(); new PipedWriter(in); new PipedWriter(in); return ""; });
        o.t("pipe size", () -> new PipedReader(0));
        o.t("pipe closed", () -> { PipedReader in = new PipedReader(); new PipedWriter(in); in.close(); return in.read(); });
        o.t("pipe closed out", () -> { PipedReader in = new PipedReader(); PipedWriter out = new PipedWriter(in); in.close(); out.write("a"); return ""; });
        o.t("pipe closed flush", () -> { PipedWriter out = new PipedWriter(new PipedReader()); out.close(); out.flush(); return ""; });
        o.t("pipe closed connect", () -> { PipedWriter out = new PipedWriter(); out.close(); out.connect(new PipedReader()); return ""; });
        o.t("pipe end", () -> { PipedReader in = new PipedReader(); PipedWriter out = new PipedWriter(in); out.write("ab"); out.close(); return "" + in.read() + in.read() + in.read(); });
    }
    static void files(Out o) throws Exception {
        File f = File.createTempFile("readers", ".txt");
        try {
            try (OutputStream s = new FileOutputStream(f)) { s.write("a\u00e9\u20ac\n2".getBytes("UTF-8")); }
            o.t("file", () -> { try (FileReader r = new FileReader(f)) { return many(r, 3); } });
            o.t("file by name", () -> { try (BufferedReader r = new BufferedReader(new FileReader(f.getPath()))) { return r.readLine() + r.readLine() + r.readLine(); } });
            o.t("file charset", () -> { try (FileReader r = new FileReader(f, StandardCharsets.ISO_8859_1)) { return many(r, 3); } });
            o.t("file name charset", () -> { try (FileReader r = new FileReader(f.getPath(), StandardCharsets.UTF_8)) { return r.read(); } });
            o.t("no file", () -> { try { new FileReader(f.getPath() + ".not"); } catch (FileNotFoundException e) { return "not found"; } return ""; });
        } finally { f.delete(); }
    }
}
