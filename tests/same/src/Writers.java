package same;

import java.io.*;
import java.nio.charset.*;
import java.util.*;

/** The writers of java.io, and StreamTokenizer. */
public class Writers {
    /** Notes what it is told. */
    static class Sink extends Writer {
        final StringBuilder log = new StringBuilder();
        int failAfter = Integer.MAX_VALUE;
        boolean failClose, failFlush;
        void one() throws IOException { if (failAfter-- <= 0) throw new IOException("sink is full"); }
        @Override public void write(char[] c, int off, int len) throws IOException { one(); log.append('[').append(c, off, len).append("] "); }
        @Override public void flush() throws IOException { log.append("f "); if (failFlush) throw new IOException("no flush"); }
        @Override public void close() throws IOException { log.append("c "); if (failClose) throw new IOException("no close"); }
        String log() { String s = log.toString().trim(); log.setLength(0); return s; }
    }
    static class Bytes extends OutputStream {
        final StringBuilder log = new StringBuilder();
        int failAfter = Integer.MAX_VALUE;
        boolean failClose;
        void one() throws IOException { if (failAfter-- <= 0) throw new IOException("stream is full"); }
        @Override public void write(int b) throws IOException { one(); log.append('w').append(b & 255).append(' '); }
        @Override public void write(byte[] b, int off, int len) throws IOException { one(); log.append("w["); for (int i = 0; i < len; i++) log.append(i == 0 ? "" : " ").append(Integer.toHexString(b[off + i] & 255)); log.append("] "); }
        @Override public void flush() { log.append("f "); }
        @Override public void close() throws IOException { log.append("c "); if (failClose) throw new IOException("no close"); }
        String log() { String s = log.toString().trim(); log.setLength(0); return s; }
    }
    static int seed;
    static int random(int n) { seed = seed * 1103515245 + 12345; return (seed >>> 16) % n; }
    static String npe(Out.Part p) throws Exception { try { p.get(); } catch (NullPointerException e) { return "npe"; } return "none"; }
    static String range(Out.Part p) throws Exception { try { p.get(); } catch (IndexOutOfBoundsException e) { return "range"; } return "none"; }

    static void run(Out o) throws Exception { base(o); memory(o); encoding(o); buffered(o); print(o); others(o); files(o); tokens(o); }

    static void base(Out o) {
        o.t("base", () -> { Sink s = new Sink(); s.write('a'); s.write(new char[] {'b', 'c'}); s.write("def"); s.write("ghijk", 1, 3); s.append('l').append("mn").append("opqr", 1, 2).append(null).append(null, 1, 3); return s.log(); });
        o.t("base range", () -> range(() -> { new Sink().write("abc", 2, 2); return ""; }));
        o.t("base null", () -> npe(() -> { new Sink().write((String) null); return ""; }));
        o.t("base overridden", () -> { StringBuilder l = new StringBuilder(); Writer w = new Writer() { @Override public void write(int c) { l.append("one "); } @Override public void write(char[] c, int off, int len) { l.append(off).append(',').append(len).append(' '); } @Override public void write(String s) throws IOException { l.append("text "); super.write(s); } @Override public void flush() {} @Override public void close() {} }; w.write("abc"); w.append('c'); w.append("ab"); w.write("abcd", 1, 2); return l; });
        o.t("null writer", () -> { Writer w = Writer.nullWriter(); w.write(1); w.write("abc"); w.write("abc", 1, 1); w.write(new char[3]); w.append('a').append("b").append("abc", 1, 2).append(null); w.flush(); w.close(); w.close(); return "ok"; });
        o.t("null writer range", () -> { Writer.nullWriter().write("abc", 2, 2); return ""; });
        o.t("null writer append range", () -> range(() -> Writer.nullWriter().append("abc", 2, 5)));
        Writer n = Writer.nullWriter();
        o.t("null writer closed", () -> { n.close(); n.write(1); return ""; });
        o.t("null writer closed flush", () -> { n.flush(); return ""; });
        o.t("null writer closed append", () -> n.append("a"));
        o.t("lock null", () -> npe(() -> new Writer(null) { @Override public void write(char[] c, int off, int len) {} @Override public void flush() {} @Override public void close() {} }));
    }
    static void memory(Out o) {
        o.t("string", () -> { StringWriter w = new StringWriter(); w.write('a'); w.write(new char[] {'b', 'c', 'd'}, 1, 2); w.write("ef"); w.write("ghij", 1, 2); w.append('k').append("lm").append("nop", 1, 2).append(null); w.flush(); w.close(); w.write("!"); return w + " " + w.getBuffer().length() + w.getBuffer(); });
        o.t("string buffer is alive", () -> { StringWriter w = new StringWriter(4); w.write("abc"); w.getBuffer().setLength(1); w.getBuffer().append("zz"); w.write('x'); return w.toString(); });
        o.t("string size", () -> new StringWriter(-1));
        o.t("string range", () -> { new StringWriter().write(new char[3], 2, 2); return ""; });
        o.t("string text range", () -> range(() -> { new StringWriter().write("abc", 2, 2); return ""; }));
        o.t("string null", () -> { StringWriter w = new StringWriter(); w.write((String) null); return w; });
        o.t("array", () -> { class A extends CharArrayWriter { A() { super(2); } String s() { return buf.length + "/" + count; } } A w = new A(); w.write('a'); w.write(new char[] {'b', 'c', 'd'}, 1, 2); w.write("ef"); w.write("ghij", 1, 2); w.append('k').append("lm").append("nop", 1, 2).append(null); w.flush(); w.close(); w.write('!'); Sink s = new Sink(); w.writeTo(s); String l = w + " " + w.size() + w.s() + s.log() + w.toCharArray().length; w.reset(); w.write("new"); return l + w; });
        o.t("array size", () -> new CharArrayWriter(-5));
        o.t("array size 0", () -> { CharArrayWriter w = new CharArrayWriter(0); w.write("ab"); w.write('c'); return w; });
        o.t("array range", () -> range(() -> { new CharArrayWriter().write(new char[3], 2, 2); return ""; }));
        o.t("array text range", () -> range(() -> { new CharArrayWriter().write("abc", 2, 2); return ""; }));
    }

    static final String TEXT = "a\u00e9\u20ac\ud83d\ude00z\r\n\u0416\u4e2d\ud834\udd1e\0\ufeffq";
    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(Integer.toHexString(x & 255 | 256).substring(1)); return s.toString(); }
    static void encoding(Out o) {
        for (String n : new String[] {"UTF-8", "UTF-16", "UTF-16LE", "UTF-16BE", "UTF-32", "UTF-32LE", "ISO-8859-1", "US-ASCII", "windows-1251", "windows-1252", "ISO-8859-15"}) o.t("encode " + n, () -> {
            StringBuilder l = new StringBuilder();
            for (int part = 1; part < 5; part++) for (int way = 0; way < 3; way++) {
                ByteArrayOutputStream a = new ByteArrayOutputStream();
                OutputStreamWriter w = new OutputStreamWriter(a, n);
                for (int i = 0; i < TEXT.length(); i += part) {
                    int k = Math.min(part, TEXT.length() - i);
                    if (way == 0) w.write(TEXT, i, k); else if (way == 1) w.write(TEXT.toCharArray(), i, k); else for (int j = i; j < i + k; j++) w.write(TEXT.charAt(j));
                }
                w.close();
                String h = hex(a.toByteArray());
                if (l.length() == 0) l.append(h).append(' '); else l.append(l.indexOf(h + " ") == 0 ? "." : h);
            }
            return l;
        });
        o.t("calls", () -> { Bytes b = new Bytes(); OutputStreamWriter w = new OutputStreamWriter(b, "UTF-8"); w.write("abc"); w.write('d'); String l = b.log() + "|"; w.flush(); l += b.log() + "|"; w.flush(); l += b.log() + "|"; w.write("e"); w.close(); l += b.log() + "|"; w.close(); return l + b.log(); });
        o.t("surrogates", () -> { ByteArrayOutputStream a = new ByteArrayOutputStream(); OutputStreamWriter w = new OutputStreamWriter(a, "UTF-8"); w.write("\ud83d"); w.flush(); w.write("\ude00"); w.write("x\ude00y\ud83dz\ud83d\ud83d\ude00"); w.write('\ud83d'); w.write("a"); w.write("\ud83d"); w.close(); return hex(a.toByteArray()); });
        o.t("surrogate waits", () -> { Bytes b = new Bytes(); OutputStreamWriter w = new OutputStreamWriter(b, "UTF-8"); w.write("a\ud83d"); w.flush(); String l = b.log() + "|"; w.flush(); l += b.log() + "|"; w.write('\ude00'); w.flush(); return l + b.log(); });
        for (String n : new String[] {"UTF-8", "US-ASCII", "ISO-8859-1", "UTF-16"}) {
            o.t("encoder reports " + n, () -> { Bytes b = new Bytes(); OutputStreamWriter w = new OutputStreamWriter(b, Charset.forName(n).newEncoder()); String l = ""; for (String s : new String[] {"ab", "\u20ac", "c", "\ud83dx", "d"}) try { w.write(s); l += "ok "; } catch (IOException e) { l += e + " "; } w.flush(); return l + b.log(); });
            o.t("encoder ignores " + n, () -> { Bytes b = new Bytes(); OutputStreamWriter w = new OutputStreamWriter(b, Charset.forName(n).newEncoder().onMalformedInput(CodingErrorAction.IGNORE).onUnmappableCharacter(CodingErrorAction.IGNORE)); w.write("a\u20ac\ud83dx\ud83d\ude00\ude00"); w.write("\ud83d"); w.close(); return b.log(); });
            o.t("encoder replaces " + n, () -> { Bytes b = new Bytes(); OutputStreamWriter w = new OutputStreamWriter(b, Charset.forName(n).newEncoder().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE).replaceWith(n.equals("UTF-16") ? new byte[] {0, '!'} : new byte[] {'!'})); w.write("a\u20ac\ud83dx\ud83d\ude00\ude00"); w.write("\ud83d"); w.close(); return b.log(); });
        }
        o.t("no charset", () -> new OutputStreamWriter(new Bytes(), "nix"));
        o.t("bad charset", () -> new OutputStreamWriter(new Bytes(), "n x"));
        o.t("null charset name", () -> npe(() -> new OutputStreamWriter(new Bytes(), (String) null)));
        o.t("null charset", () -> npe(() -> new OutputStreamWriter(new Bytes(), (Charset) null)));
        o.t("null encoder", () -> npe(() -> new OutputStreamWriter(new Bytes(), (CharsetEncoder) null)));
        o.t("null stream", () -> npe(() -> new OutputStreamWriter(null)));
        o.t("encoding name", () -> { OutputStreamWriter w = new OutputStreamWriter(new Bytes(), "UTF-32LE"); String s = w.getEncoding(); w.close(); return s + w.getEncoding(); });
        o.t("range", () -> range(() -> { new OutputStreamWriter(new Bytes()).write(new char[3], 2, 2); return ""; }));
        o.t("text range", () -> range(() -> { new OutputStreamWriter(new Bytes()).write("abc", 2, 2); return ""; }));
        o.t("text range negative", () -> range(() -> { new OutputStreamWriter(new Bytes()).write("abc", 2, -1); return ""; }));
        OutputStreamWriter c = new OutputStreamWriter(new Bytes());
        o.t("close", () -> { c.close(); c.close(); return ""; });
        o.t("closed", () -> { c.write(1); return ""; });
        o.t("closed text", () -> { c.write("a"); return ""; });
        o.t("closed array", () -> { c.write(new char[1]); return ""; });
        o.t("closed flush", () -> { c.flush(); return ""; });
        o.t("fails", () -> { Bytes b = new Bytes(); b.failAfter = 0; OutputStreamWriter w = new OutputStreamWriter(b); w.write("abc"); try { w.close(); } catch (IOException e) { return e.getMessage() + b.log(); } return ""; });
        o.t("fails twice", () -> { Bytes b = new Bytes(); b.failAfter = 0; b.failClose = true; OutputStreamWriter w = new OutputStreamWriter(b); w.write("abc"); try { w.close(); } catch (IOException e) { return e.getMessage() + b.log(); } return ""; });
        o.t("fails, then more", () -> { Bytes b = new Bytes(); b.failAfter = 0; OutputStreamWriter w = new OutputStreamWriter(b); w.write("abc"); String l = ""; try { w.flush(); } catch (IOException e) { l += e.getMessage(); } b.failAfter = 9; w.write("d"); w.close(); return l + b.log(); });
        o.t("fails to close", () -> { Bytes b = new Bytes(); b.failClose = true; OutputStreamWriter w = new OutputStreamWriter(b); w.write("abc"); try { w.close(); } catch (IOException e) { w.close(); return e.getMessage() + b.log(); } return ""; });
        o.t("large", () -> { StringBuilder s = new StringBuilder(); for (int i = 0; i < 40000; i++) s.append("\u20acx\ud83d\ude00".charAt(i % 4)); StringBuilder l = new StringBuilder(); for (String n : new String[] {"UTF-8", "UTF-16", "UTF-32LE"}) { ByteArrayOutputStream a = new ByteArrayOutputStream(); OutputStreamWriter w = new OutputStreamWriter(a, n); w.write(s.toString()); w.write(s.toString().toCharArray(), 1, 20000); w.close(); l.append(a.size()).append(new String(a.toByteArray(), n).equals(s + s.substring(1, 20000) + '?') || new String(a.toByteArray(), n).startsWith(s.toString())).append(' '); } return l; });
    }

    static void buffered(Out o) {
        o.t("buffered", () -> { Sink s = new Sink(); BufferedWriter b = new BufferedWriter(s, 4); b.write('a'); b.write("bc"); String l = s.log() + "|"; b.write("de"); l += s.log() + "|"; b.write("fghijk"); l += s.log() + "|"; b.write("lmno".toCharArray(), 1, 3); l += s.log() + "|"; b.write("0123456789".toCharArray()); l += s.log() + "|"; b.newLine(); b.write("p"); l += s.log() + "|"; b.flush(); l += s.log() + "|"; b.close(); b.close(); return l + s.log(); });
        o.t("buffered size", () -> new BufferedWriter(new Sink(), 0));
        o.t("buffered null", () -> npe(() -> new BufferedWriter(null)));
        o.t("buffered range", () -> range(() -> { new BufferedWriter(new Sink()).write(new char[3], 2, 2); return ""; }));
        o.t("buffered text range", () -> range(() -> { new BufferedWriter(new Sink()).write("abc", 2, 2); return ""; }));
        o.t("buffered text negative", () -> { Sink s = new Sink(); BufferedWriter b = new BufferedWriter(s); b.write("abc", 2, -2); b.write("abc", 5, 0); b.flush(); return s.log(); });
        BufferedWriter c = new BufferedWriter(new Sink());
        o.t("buffered close", () -> { c.close(); c.close(); return ""; });
        o.t("buffered closed", () -> { c.write(1); return ""; });
        o.t("buffered closed text", () -> { c.write("a"); return ""; });
        o.t("buffered closed array", () -> { c.write(new char[1]); return ""; });
        o.t("buffered closed flush", () -> { c.flush(); return ""; });
        o.t("buffered closed line", () -> { c.newLine(); return ""; });
        o.t("buffered fails", () -> { Sink s = new Sink(); s.failAfter = 0; BufferedWriter b = new BufferedWriter(s); b.write("abc"); try { b.close(); } catch (IOException e) { b.close(); return e.getMessage() + s.log(); } return ""; });
        o.t("buffered fails twice", () -> { Sink s = new Sink(); s.failAfter = 0; s.failClose = true; BufferedWriter b = new BufferedWriter(s); b.write("abc"); try { b.close(); } catch (IOException e) { return e.getMessage() + s.log(); } return ""; });
        for (int run = 0; run < 30; run++) {
            seed = run * 104729 + 3;
            Sink s = new Sink();
            int size = 1 + random(10);
            o.t("buffered random " + size, () -> { BufferedWriter b = new BufferedWriter(s, size); for (int i = 0; i < 25; i++) { char[] x = new char[random(14)]; Arrays.fill(x, (char) ('a' + i)); switch (random(6)) { case 0: b.write('A' + i); break; case 1: b.write(x); break; case 2: b.flush(); break; case 3: b.write(new String(x)); break; case 4: b.append(new String(x), x.length / 2, x.length); break; default: b.write(x, x.length / 2, x.length / 3); } } b.close(); return s.log(); });
        }
    }
    static void print(Out o) {
        o.t("print", () -> { StringWriter w = new StringWriter(); PrintWriter p = new PrintWriter(w); p.print(true); p.print('c'); p.print(1); p.print(2L); p.print(1.5f); p.print(2.5); p.print(new char[] {'x', '\u20ac'}); p.print("s"); p.print((String) null); p.print((Object) null); p.print(new StringBuilder("b")); p.println(); p.println(true); p.println('c'); p.println(1); p.println(2L); p.println(1.5f); p.println(2.5); p.println(new char[] {'x'}); p.println("\u00e9"); p.println((String) null); p.println((Object) "o"); p.printf("%d-%s", 1, "x"); p.format("%5d", 7).append("app").append('c').append("0123", 1, 3).append(null); p.printf(Locale.US, "%.2f", 1.0); p.write(65); p.write("text"); p.write("text", 1, 2); p.write(new char[] {'q'}); p.write(new char[] {'q', 'r'}, 1, 1); return w.toString() + p.checkError(); });
        for (boolean auto : new boolean[] {false, true}) o.t("print calls " + auto, () -> { Sink s = new Sink(); PrintWriter p = new PrintWriter(s, auto); p.print("a\nb"); p.println("c"); p.println(5); p.println(); p.write("x\n"); p.printf("%s", "f"); p.flush(); p.close(); p.close(); return s.log(); });
        o.t("print to a stream", () -> { Bytes b = new Bytes(); PrintWriter p = new PrintWriter(b); p.print("a"); p.println("b"); String l = b.log() + "|"; p.flush(); l += b.log() + "|"; p.print("c"); p.close(); return l + b.log(); });
        o.t("print to a stream at once", () -> { Bytes b = new Bytes(); PrintWriter p = new PrintWriter(b, true); p.print("a"); String l = b.log() + "|"; p.println("b"); return l + b.log(); });
        o.t("print fails", () -> { Sink s = new Sink(); s.failAfter = 1; PrintWriter p = new PrintWriter(s); p.print("a"); boolean x = p.checkError(); p.print("b"); boolean y = p.checkError(); s.failAfter = 9; p.print("c"); return s.log() + x + y + p.checkError(); });
        o.t("print closed", () -> { Sink s = new Sink(); PrintWriter p = new PrintWriter(s); p.close(); boolean x = p.checkError(); p.print("a"); return s.log() + x + p.checkError(); });
        o.t("print close fails", () -> { Sink s = new Sink(); s.failClose = true; PrintWriter p = new PrintWriter(s); p.close(); return s.log() + p.checkError(); });
        o.t("print errors set by a subclass", () -> { class P extends PrintWriter { P() { super(new Sink()); } void bad() { setError(); } void good() { clearError(); } Writer w() { return out; } } P p = new P(); boolean a = p.checkError(); p.bad(); boolean b = p.checkError(); p.good(); return a + " " + b + p.checkError() + (p.w() instanceof Sink); });
        o.t("print nested", () -> { Sink s = new Sink(); s.failAfter = 0; PrintWriter in = new PrintWriter(s), out = new PrintWriter(in); out.print("x"); return out.checkError() + " " + in.checkError(); });
        o.t("print over a print stream", () -> { Bytes b = new Bytes(); b.failAfter = 0; PrintStream in = new PrintStream(b); PrintWriter out = new PrintWriter(in); out.print("x"); return out.checkError() + " " + in.checkError(); });
        o.t("print null", () -> npe(() -> new PrintWriter((Writer) null)));
        o.t("print null chars", () -> npe(() -> { new PrintWriter(new Sink()).print((char[]) null); return ""; }));
        o.t("print overridden", () -> { StringBuilder l = new StringBuilder(); PrintWriter p = new PrintWriter(new Sink()) { @Override public void write(String s) { l.append("w").append(s.replace('\n', '/')).append(' '); super.write(s); } @Override public void write(char[] c, int off, int len) { l.append("a").append(len).append(' '); super.write(c, off, len); } @Override public void write(String s, int off, int len) { l.append("t").append(len).append(' '); super.write(s, off, len); } @Override public void write(int c) { l.append("c").append((char) c).append(' '); } @Override public void println() { l.append("ln "); super.println(); } @Override public void print(String s) { l.append("p "); super.print(s); } }; p.print("ab"); p.print(5); p.print('x'); p.print(new char[2]); p.println("cd"); p.println(6); p.append("ef"); p.append('g'); p.println((Object) "h"); return l; });
        o.t("print auto flush overridden", () -> { StringBuilder l = new StringBuilder(); PrintWriter p = new PrintWriter(new Sink(), true) { @Override public void flush() { l.append("f "); super.flush(); } @Override public void println() { l.append("ln "); super.println(); } }; p.println("a"); p.format("b"); p.print("c"); return l; });
    }
    static void others(Out o) throws Exception {
        class F extends FilterWriter { F(Writer w) { super(w); } Writer w() { return out; } Object lock() { return lock; } }
        o.t("filter", () -> { Sink s = new Sink(); F f = new F(s); f.write('a'); f.write("bc"); f.write("def".toCharArray(), 1, 1); f.write("ghi", 1, 1); f.append("jk"); f.flush(); f.close(); f.close(); return s.log() + (f.w() == s) + (f.lock() == s); });
        o.t("filter null", () -> npe(() -> new F(null)));
        o.t("pipe not connected", () -> { new PipedWriter().write("a"); return ""; });
        o.t("pipe not connected close", () -> { new PipedWriter().close(); new PipedWriter().flush(); return "ok"; });
        o.t("pipe twice", () -> { PipedWriter w = new PipedWriter(); w.connect(new PipedReader()); w.connect(new PipedReader()); return ""; });
        o.t("pipe range", () -> { new PipedWriter(new PipedReader()).write(new char[2], 1, 2); return ""; });
        o.t("pipe null", () -> npe(() -> new PipedWriter(null)));
        o.t("pipe dead reader", () -> { PipedReader r = new PipedReader(); PipedWriter w = new PipedWriter(r); w.write("ab"); Thread t = new Thread(() -> { try { r.read(); } catch (IOException e) {} }); t.start(); t.join(); w.write('c'); return ""; });
        o.t("unchecked", () -> { IOException e = new IOException("why"); UncheckedIOException u = new UncheckedIOException(e), v = new UncheckedIOException("text", e); return u.getMessage() + "|" + v.getMessage() + (u.getCause() == e); });
        o.t("unchecked null", () -> npe(() -> new UncheckedIOException(null)));
        o.t("exceptions", () -> new UTFDataFormatException("a") + " " + new CharConversionException() + new IOError(new IOException("b")) + new StreamCorruptedException("c") + new NotActiveException("d") + (new UTFDataFormatException() instanceof IOException));
        o.t("interrupted", () -> { InterruptedIOException e = new InterruptedIOException("x"); int n = e.bytesTransferred; e.bytesTransferred = 7; return n + " " + e.bytesTransferred + e.getMessage(); });
    }
    static void files(Out o) throws Exception {
        File f = File.createTempFile("writers", ".txt");
        try {
            o.t("file", () -> { try (FileWriter w = new FileWriter(f)) { w.write("a\u20ac"); w.append("b"); } try (FileWriter w = new FileWriter(f, true)) { w.write("c"); } return f.length(); });
            o.t("file by name", () -> { try (FileWriter w = new FileWriter(f.getPath())) { w.write("abc"); } try (FileWriter w = new FileWriter(f.getPath(), true)) { w.write("d"); } return f.length(); });
            o.t("file charset", () -> { try (FileWriter w = new FileWriter(f, StandardCharsets.UTF_16LE)) { w.write("abc"); } try (FileWriter w = new FileWriter(f, StandardCharsets.UTF_16LE, true)) { w.write("d"); } return f.length(); });
            o.t("file name charset", () -> { try (FileWriter w = new FileWriter(f.getPath(), StandardCharsets.UTF_16LE)) { w.write("abc"); } try (FileWriter w = new FileWriter(f.getPath(), StandardCharsets.UTF_16LE, true)) { w.write("de"); } return f.length(); });
            o.t("file print", () -> { try (PrintWriter w = new PrintWriter(f)) { w.println("abc"); } long a = f.length(); try (PrintWriter w = new PrintWriter(f.getPath(), "UTF-16BE")) { w.print("abc"); } long b = f.length(); try (PrintWriter w = new PrintWriter(f, "UTF-8")) { w.print("\u20ac"); } return a + " " + b + " " + f.length(); });
            o.t("file print no charset", () -> { try { new PrintWriter(f, "nix"); } catch (UnsupportedEncodingException e) { return e.getMessage() + f.length(); } return ""; });
            o.t("file print stream", () -> { try (PrintStream w = new PrintStream(f)) { w.println("abc"); } long a = f.length(); try (PrintStream w = new PrintStream(f.getPath(), "UTF-16BE")) { w.print("abc"); } return a + " " + f.length(); });
            o.t("no folder", () -> { try { new FileWriter(new File(f.getPath() + "/not/there")); } catch (IOException e) { return e instanceof FileNotFoundException; } return ""; });
        } finally { f.delete(); }
    }

    static StringBuilder all(StreamTokenizer t) throws IOException {
        StringBuilder l = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            int k = t.nextToken();
            l.append(k == StreamTokenizer.TT_WORD ? "w" + t.sval : k == StreamTokenizer.TT_NUMBER ? "n" + t.nval : k == StreamTokenizer.TT_EOL ? "eol" : k == StreamTokenizer.TT_EOF ? "eof" : (char) k + (t.sval == null ? "" : "(" + t.sval + ")")).append('@').append(t.lineno()).append(' ');
            if (k == StreamTokenizer.TT_EOF) break;
        }
        return l;
    }
    static void tokens(Out o) {
        String text = "int x = 12.5; // note\ny=-3 'one two' \"a\\n\\t\\101\\7q\\\\\\\"\" /* c\n * d */ z.5 .5 - -. 1.2.3 a_b\r\n\r#hash 5e3 'open\nend/ /x\u00e9\u20ac";
        o.t("tokens", () -> all(new StreamTokenizer(new StringReader(text))));
        o.t("tokens of a stream", () -> all(new StreamTokenizer(new ByteArrayInputStream(text.getBytes("ISO-8859-1")))));
        for (int k = 0; k < 64; k++) {
            int f = k;
            o.t("tokens " + k, () -> {
                StreamTokenizer t = new StreamTokenizer(new StringReader(text));
                t.eolIsSignificant((f & 1) != 0); t.slashSlashComments((f & 2) != 0); t.slashStarComments((f & 4) != 0); t.lowerCaseMode((f & 8) != 0);
                if ((f & 16) != 0) t.ordinaryChar('/');
                if ((f & 32) != 0) { t.wordChars('_', '_'); t.commentChar('#'); t.ordinaryChar('.'); t.quoteChar(';'); }
                return all(t);
            });
        }
        o.t("tokens without syntax", () -> { StreamTokenizer t = new StreamTokenizer(new StringReader("ab 1\n\"")); t.resetSyntax(); return all(t); });
        o.t("tokens of words only", () -> { StreamTokenizer t = new StreamTokenizer(new StringReader("ab-1.5 c/d,'e'")); t.resetSyntax(); t.wordChars(33, 255); t.whitespaceChars(0, 32); t.whitespaceChars(',', ','); return all(t); });
        o.t("tokens digits as letters", () -> { StreamTokenizer t = new StreamTokenizer(new StringReader("12ab -5 a-b")); t.ordinaryChars('0', '9'); t.ordinaryChar('-'); t.ordinaryChar('.'); t.wordChars('0', '9'); return all(t); });
        o.t("tokens odd ranges", () -> { StreamTokenizer t = new StreamTokenizer(new StringReader("a b")); t.wordChars(-5, 1000); t.ordinaryChar(-1); t.ordinaryChar(256); t.quoteChar(300); t.commentChar(-3); return all(t); });
        o.t("push back", () -> { StreamTokenizer t = new StreamTokenizer(new StringReader("a 5 b")); t.pushBack(); String l = t.ttype + " " + t + "|"; t.nextToken(); t.pushBack(); l += t.nextToken() + t.sval + t + "|"; t.nextToken(); t.pushBack(); t.pushBack(); return l + t.nextToken() + t.nval + t + t.sval + "|" + t.nextToken() + t.sval + t.nextToken() + t; });
        o.t("names", () -> { StreamTokenizer t = new StreamTokenizer(new StringReader("'q' + \n")); t.eolIsSignificant(true); StringBuilder l = new StringBuilder(); for (int i = 0; i < 4; i++) { t.nextToken(); l.append(t).append('|'); } return l; });
        for (String s : new String[] {"", " ", "\r", "\r\n", "\n\n", "/", "/*", "/**/", "/***/x", "/*\n\n*/x", "/*\r\n\r\n*/x", "/*\r*/x", "/* *\n/ */x", "//", "//\n", "//\r\nx", "-", "-a", "--1", "1-2", "1.", ".", "-.", "..", "1..2", "00012.500", "123456789012345678901234567890", "0.1", "3.14159265358979", ".000001", "'", "''", "'\\", "'\\'", "'\\x'", "'\\400'", "'\\377'", "'\\38'", "'\\0'", "'a\rb'", "'a\\\nb'", "a'b'", "#", "\u20ac1 x", "/\nfoo\nbar", "/ foo\nbar", "a/b", "a//b\nc"}) for (int f = 0; f < 4; f++) {
            int k = f;
            o.t("token " + s + " " + f, () -> { StreamTokenizer t = new StreamTokenizer(new StringReader(s)); t.eolIsSignificant((k & 1) != 0); t.slashSlashComments((k & 2) != 0); t.slashStarComments((k & 2) != 0); return all(t); });
        }
        o.t("tokens null", () -> npe(() -> new StreamTokenizer((Reader) null)));
        o.t("tokens fail", () -> { StreamTokenizer t = new StreamTokenizer(new Reader() { int n; @Override public int read(char[] c, int off, int len) throws IOException { if (n++ == 2) throw new IOException("broken"); c[off] = 'a'; return 1; } @Override public void close() {} }); try { t.nextToken(); } catch (IOException e) { return e.getMessage() + t.sval; } return ""; });
        for (int run = 0; run < 60; run++) {
            seed = run * 7817 + 13;
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < 60; i++) s.append("ab1.-/*'\"\\\n\r #7".charAt(random(15)));
            int f = random(16);
            o.t("tokens random", () -> { StreamTokenizer t = new StreamTokenizer(new StringReader(s.toString())); t.eolIsSignificant((f & 1) != 0); t.slashSlashComments((f & 2) != 0); t.slashStarComments((f & 4) != 0); if ((f & 8) != 0) t.ordinaryChar('/'); return all(t); });
        }
    }
}
