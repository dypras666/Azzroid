package same;

import java.io.*;
import java.util.*;

/** The byte streams of java.io. */
public class Streams {
    /** Gives at most `most` bytes at a time and says that `says` more are there. Notes what it is asked. */
    static class Source extends InputStream {
        final byte[] b;
        final int most, says;
        int at, failAt = -1;
        final StringBuilder log = new StringBuilder();
        Source(byte[] b, int most, int says) { this.b = b; this.most = most; this.says = says; }
        Source failing(int at) { failAt = at; return this; }
        @Override public int read() throws IOException {
            log.append("r ");
            if (at == failAt) throw new IOException("broken at " + at);
            return at < b.length ? b[at++] & 255 : -1;
        }
        @Override public int read(byte[] to, int off, int len) throws IOException {
            log.append("r").append(off).append(',').append(len).append(' ');
            if (at == failAt) throw new IOException("broken at " + at);
            if (at >= b.length) return -1;
            int n = Math.min(Math.min(len, most), (failAt > at ? failAt : b.length) - at);
            System.arraycopy(b, at, to, off, n);
            at += n;
            return n;
        }
        @Override public long skip(long n) throws IOException {
            log.append("s").append(n).append(' ');
            long k = Math.max(0, Math.min(Math.min(n, most), b.length - at));
            at += k;
            return k;
        }
        @Override public int available() throws IOException { log.append("a "); return Math.min(says, b.length - at); }
        @Override public void close() throws IOException { log.append("c "); }
        String log() { String s = log.toString().trim(); log.setLength(0); return s; }
    }
    /** Only what every InputStream must have. */
    static class Bare extends InputStream {
        final byte[] b;
        int at, failAt = -1;
        Bare(byte[] b) { this.b = b; }
        @Override public int read() throws IOException { if (at == failAt) throw new IOException("broken at " + at); return at < b.length ? b[at++] & 255 : -1; }
    }
    static class Sink extends OutputStream {
        final StringBuilder log = new StringBuilder();
        int failAfter = Integer.MAX_VALUE;
        boolean failClose, failFlush;
        void one() throws IOException { if (failAfter-- <= 0) throw new IOException("sink is full"); }
        @Override public void write(int b) throws IOException { one(); log.append('w').append(b & 255).append(' '); }
        @Override public void write(byte[] b, int off, int len) throws IOException { one(); log.append("w[").append(new String(b, off, len, "ISO-8859-1")).append("] "); }
        @Override public void flush() throws IOException { log.append("f "); if (failFlush) throw new IOException("no flush"); }
        @Override public void close() throws IOException { log.append("c "); if (failClose) throw new IOException("no close"); }
        String log() { String s = log.toString().trim(); log.setLength(0); return s; }
    }
    static byte[] bytes(int n) { byte[] b = new byte[n]; for (int i = 0; i < n; i++) b[i] = (byte) (i * 7 + i / 256); return b; }
    static byte[] ascii(String s) { byte[] b = new byte[s.length()]; for (int i = 0; i < b.length; i++) b[i] = (byte) s.charAt(i); return b; }
    static String text(byte[] b) throws IOException { return new String(b, "ISO-8859-1"); }
    static long sum(byte[] b) { long s = b.length; for (byte x : b) s = s * 31 + x; return s; }
    /** For methods that are newer than Java 11, which the checks are compiled for. */
    static Object call(Class<?> c, Object x, String name, Class<?> type, Object arg) throws Exception { try { return c.getMethod(name, type).invoke(x, arg); } catch (java.lang.reflect.InvocationTargetException e) { throw (Exception) e.getCause(); } }
    static void skipN(InputStream s, long n) throws Exception { call(InputStream.class, s, "skipNBytes", long.class, n); }
    static int seed;
    static int random(int n) { seed = seed * 1103515245 + 12345; return (seed >>> 16) % n; }

    static void run(Out o) throws Exception {
        base(o); nothing(o); filters(o); bufferedIn(o); bufferedRandom(o); bufferedOut(o); arrays(o); data(o); pushback(o); sequence(o); pipes(o); print(o); standard(o);
    }

    static void base(Out o) {
        byte[] ten = ascii("abcdefghij");
        o.t("read all", () -> new Bare(ten).readAllBytes());
        o.t("read all of much", () -> sum(new Source(bytes(100000), 777, 0).readAllBytes()));
        o.t("read n", () -> new Bare(ten).readNBytes(4));
        o.t("read n more", () -> new Bare(ten).readNBytes(40));
        o.t("read n none", () -> new Bare(ten).readNBytes(0));
        o.t("read n negative", () -> new Bare(ten).readNBytes(-1));
        o.t("read into", () -> { byte[] b = new byte[6]; Bare s = new Bare(ten); int n = s.read(b, 1, 4), m = s.read(b); return n + " " + m + " " + text(b) + s.read(b) + s.read(b, 0, 0); });
        o.t("read n into", () -> { byte[] b = new byte[12]; Source s = new Source(ten, 3, 0); int n = s.readNBytes(b, 1, 11); return n + s.log(); });
        for (int[] x : new int[][] {{-1, 1}, {0, 11}, {5, 6}, {10, 0}, {11, 0}, {3, -1}, {Integer.MAX_VALUE, 1}, {1, Integer.MAX_VALUE}})
            o.t("range " + x[0] + " " + x[1], () -> new Bare(ten).read(new byte[10], x[0], x[1]));
        o.t("null array", () -> { try { return new Bare(ten).read((byte[]) null); } catch (NullPointerException e) { return "npe"; } });
        o.t("error first", () -> { Bare s = new Bare(ten); s.failAt = 0; return s.read(new byte[5]); });
        o.t("error later", () -> { Bare s = new Bare(ten); s.failAt = 3; int n = s.read(new byte[5]); try { s.read(new byte[5]); } catch (IOException e) { return n + " " + e.getMessage(); } return n; });
        o.t("skip", () -> { Bare s = new Bare(ten); return s.skip(3) + " " + s.skip(-1) + " " + s.skip(0) + " " + s.read() + " " + s.skip(100) + " " + s.skip(1); });
        o.t("skip much", () -> { Source s = new Source(bytes(10000), 10000, 0); InputStream t = new InputStream() { @Override public int read() throws IOException { return s.read(); } @Override public int read(byte[] b, int off, int len) throws IOException { return s.read(b, off, len); } }; return t.skip(5000) + s.log() + t.skip(9000) + s.log(); });
        o.t("skip n", () -> { Bare s = new Bare(ten); skipN(s, 4); return s.read(); });
        o.t("skip n too much", () -> { skipN(new Bare(ten), 11); return ""; });
        o.t("skip n exactly", () -> { Bare s = new Bare(ten); skipN(s, 10); skipN(s, 0); skipN(s, -3); return s.read(); });
        o.t("skip n zero", () -> { InputStream s = new Bare(ten) { @Override public long skip(long n) { return 0; } }; skipN(s, 3); return s.read(); });
        o.t("skip n lies", () -> { InputStream s = new Bare(ten) { @Override public long skip(long n) { return n + 1; } }; skipN(s, 3); return s.read(); });
        o.t("transfer", () -> { Sink t = new Sink(); return new Source(ten, 4, 0).transferTo(t) + t.log(); });
        o.t("transfer to null", () -> new Bare(ten).transferTo(null));
        o.t("defaults", () -> { Bare s = new Bare(ten); s.mark(3); s.close(); return s.available() + " " + s.markSupported() + " " + s.read(); });
        o.t("reset", () -> { new Bare(ten).reset(); return ""; });
        o.t("write one by one", () -> { StringBuilder l = new StringBuilder(); OutputStream s = new OutputStream() { @Override public void write(int b) { l.append(b).append(' '); } }; s.write(new byte[] {1, -2, 3}); s.write(new byte[] {4, 5, 6}, 1, 2); s.flush(); s.close(); return l; });
        o.t("write range", () -> { new Sink() { @Override public void write(byte[] b, int off, int len) throws IOException { throw new IOException(off + " " + len); } }.write(new byte[7]); return ""; });
        o.t("write bad range", () -> { new OutputStream() { @Override public void write(int b) {} }.write(new byte[3], 2, 2); return ""; });
        o.t("write null", () -> { try { new Sink().write((byte[]) null); } catch (NullPointerException e) { return "npe"; } return ""; });
    }

    static void nothing(Out o) {
        o.t("null in", () -> { InputStream s = InputStream.nullInputStream(); return s.read() + " " + s.read(new byte[3]) + " " + s.read(new byte[0]) + " " + s.available() + " " + s.skip(5) + " " + s.readAllBytes().length + " " + s.readNBytes(5).length + " " + s.readNBytes(new byte[3], 0, 3) + " " + s.transferTo(new Sink()) + s.markSupported(); });
        InputStream s = InputStream.nullInputStream();
        o.t("null close", () -> { s.close(); s.close(); return ""; });
        o.t("null read", () -> s.read());
        o.t("null read array", () -> s.read(new byte[3]));
        o.t("null read none", () -> s.read(new byte[0]));
        o.t("null available", () -> s.available());
        o.t("null skip", () -> s.skip(1));
        o.t("null skip n", () -> { skipN(InputStream.nullInputStream(), 1); return ""; });
        o.t("null all", () -> s.readAllBytes());
        o.t("null n", () -> s.readNBytes(2));
        o.t("null transfer", () -> s.transferTo(new Sink()));
        o.t("null reset", () -> { s.reset(); return ""; });
        OutputStream t = OutputStream.nullOutputStream();
        o.t("null out", () -> { t.write(1); t.write(new byte[3]); t.write(new byte[3], 1, 1); t.flush(); return ""; });
        o.t("null out range", () -> { t.write(new byte[3], 1, 3); return ""; });
        o.t("null out closed", () -> { t.close(); t.flush(); t.write(1); return ""; });
        o.t("null out closed array", () -> { t.write(new byte[1]); return ""; });
    }

    static class In extends FilterInputStream {
        In(InputStream in) { super(in); }
        InputStream in() { return in; }
    }
    static void filters(Out o) {
        o.t("filter", () -> { Source s = new Source(ascii("abcdefghij"), 4, 7); In f = new In(s); f.mark(1); return f.read() + " " + f.read(new byte[3]) + " " + f.read(new byte[9], 2, 5) + " " + f.skip(2) + " " + f.available() + " " + f.markSupported() + (f.in() == s) + s.log(); });
        o.t("filter close", () -> { Source s = new Source(new byte[0], 1, 0); In f = new In(s); f.close(); f.close(); return s.log(); });
        o.t("filter reset", () -> { new In(new Source(new byte[0], 1, 0)).reset(); return ""; });
        o.t("filter of nothing", () -> { try { new In(null).read(); } catch (NullPointerException e) { return "npe"; } return ""; });
        o.t("filter overridden", () -> { In f = new In(new Source(ascii("abc"), 9, 0)) { @Override public int read(byte[] b, int off, int len) throws IOException { int n = super.read(b, off, len); for (int i = 0; i < n; i++) b[off + i] ^= 32; return n; } }; byte[] b = new byte[3]; f.read(b); return text(b); });
        o.t("filter out", () -> { Sink k = new Sink(); FilterOutputStream f = new FilterOutputStream(k); f.write(1); f.write(new byte[] {2, 3}); f.write(new byte[] {4, 5, 6}, 1, 1); f.flush(); f.close(); f.close(); return k.log(); });
        o.t("filter out range", () -> { new FilterOutputStream(new Sink()).write(new byte[2], 1, 2); return ""; });
        o.t("filter out fails", () -> { Sink k = new Sink(); k.failFlush = true; FilterOutputStream f = new FilterOutputStream(k); try { f.close(); } catch (IOException e) { return e.getMessage() + k.log() + e.getSuppressed().length; } return ""; });
        o.t("filter out fails twice", () -> { Sink k = new Sink(); k.failFlush = k.failClose = true; FilterOutputStream f = new FilterOutputStream(k); try { f.close(); } catch (IOException e) { return e.getMessage() + k.log(); } return ""; });
        o.t("filter out overridden", () -> { StringBuilder l = new StringBuilder(); FilterOutputStream f = new FilterOutputStream(new Sink()) { @Override public void write(int b) { l.append(b).append(' '); } }; f.write(new byte[] {1, 2}); f.write(new byte[] {3, 4, 5}, 1, 2); return l; });
        o.t("filter out null", () -> { FilterOutputStream f = new FilterOutputStream(null); try { f.write(1); } catch (NullPointerException e) { return "npe"; } return ""; });
    }

    /** Shows the protected fields. */
    static class Buffered extends BufferedInputStream {
        Buffered(InputStream in, int n) { super(in, n); }
        String state() { return (buf == null ? "closed" : buf.length) + " " + pos + "/" + count + " mark " + markpos + "/" + marklimit; }
    }
    static void bufferedIn(Out o) {
        for (int size : new int[] {1, 4, 100}) for (int most : new int[] {1, 3, 1000}) for (int says : new int[] {0, 1000}) o.t("buffered " + size + " " + most + " " + says, () -> {
            Source s = new Source(bytes(50), most, says);
            Buffered b = new Buffered(s, size);
            StringBuilder l = new StringBuilder();
            byte[] x = new byte[20];
            l.append(b.read()).append(' ').append(b.read(x, 3, 7)).append(' ').append(b.available()).append(' ').append(b.skip(5)).append(' ').append(b.read(x)).append(' ').append(b.read(x, 0, 0)).append(' ').append(b.state()).append(" | ").append(s.log());
            b.mark(3);
            l.append(" | ").append(b.read(x, 0, 2)).append(b.state());
            b.reset();
            l.append(" | ").append(b.read(x)).append(' ').append(b.state());
            try { b.reset(); l.append(" back ").append(b.read()); } catch (IOException e) { l.append(' ').append(e.getMessage()); }
            l.append(" | ").append(b.state()).append(" | ").append(s.log()).append(" | ").append(sum(x));
            byte[] rest = b.readAllBytes();
            return l.append(" | ").append(rest.length).append(' ').append(sum(rest)).append(' ').append(b.read()).append(' ').append(b.read(x)).append(' ').append(b.skip(2)).append(' ').append(b.available());
        });
        o.t("mark at the start", () -> { Buffered b = new Buffered(new Source(bytes(100), 9, 0), 10); b.mark(25); byte[] x = new byte[25]; int n = b.readNBytes(x, 0, 25); String s = b.state(); b.reset(); byte[] y = new byte[25]; b.readNBytes(y, 0, 25); return n + s + " " + Arrays.equals(x, y) + b.state(); });
        o.t("mark in the middle", () -> { Buffered b = new Buffered(new Source(bytes(100), 9, 0), 10); b.skip(7); b.read(); b.mark(12); byte[] x = new byte[12]; b.readNBytes(x, 0, 12); String s = b.state(); b.reset(); byte[] y = new byte[12]; b.readNBytes(y, 0, 12); return s + " " + Arrays.equals(x, y) + b.state(); });
        o.t("mark lost", () -> { Buffered b = new Buffered(new Source(bytes(100), 9, 0), 4); b.mark(2); for (int i = 0; i < 5; i++) b.read(); String s = b.state(); try { b.reset(); } catch (IOException e) { return s + e.getMessage(); } return s; });
        o.t("mark kept beyond the limit", () -> { Buffered b = new Buffered(new Source(bytes(100), 9, 0), 40); b.mark(2); for (int i = 0; i < 7; i++) b.read(); b.reset(); return b.read() + b.state(); });
        o.t("no mark", () -> { new BufferedInputStream(new Bare(new byte[3])).reset(); return ""; });
        o.t("size 0", () -> new BufferedInputStream(new Bare(new byte[3]), 0));
        o.t("size -1", () -> new BufferedInputStream(new Bare(new byte[3]), -1));
        o.t("closed", () -> { Source s = new Source(bytes(9), 9, 0); Buffered b = new Buffered(s, 4); b.read(); b.close(); b.close(); return b.state() + s.log(); });
        BufferedInputStream closed = new BufferedInputStream(new Bare(bytes(9)));
        o.t("close", () -> { closed.read(); closed.mark(4); closed.close(); return ""; });
        o.t("closed read", () -> closed.read());
        o.t("closed read array", () -> closed.read(new byte[3]));
        o.t("closed read none", () -> closed.read(new byte[0]));
        o.t("closed skip", () -> closed.skip(1));
        o.t("closed skip none", () -> closed.skip(0));
        o.t("closed available", () -> closed.available());
        o.t("closed reset", () -> { closed.reset(); return ""; });
        o.t("closed mark", () -> { closed.mark(1); return closed.markSupported(); });
        o.t("of null", () -> { BufferedInputStream b = new BufferedInputStream(null); return b.read(); });
        o.t("range", () -> new BufferedInputStream(new Bare(bytes(9))).read(new byte[3], 1, 3));
        o.t("error", () -> { BufferedInputStream b = new BufferedInputStream(new Source(bytes(9), 9, 0).failing(5)); int n = b.read(new byte[9]); try { b.read(); } catch (IOException e) { return n + e.getMessage(); } return n; });
        o.t("error then more", () -> { Source s = new Source(bytes(9), 2, 9).failing(4); BufferedInputStream b = new BufferedInputStream(s); String l = ""; try { l += b.read(new byte[9]); } catch (IOException e) { l += e.getMessage(); } s.failAt = -1; return l + " " + b.read() + " " + b.read(new byte[9]); });
        o.t("transfer", () -> { Sink t = new Sink(); BufferedInputStream b = new BufferedInputStream(new Source(ascii("abcdefghij"), 4, 0)); b.read(); return b.transferTo(t) + t.log() + b.read(); });
        o.t("transfer after a mark", () -> { Sink t = new Sink(); BufferedInputStream b = new BufferedInputStream(new Source(ascii("abcdefghij"), 4, 0)); b.mark(20); b.read(); long n = b.transferTo(t); b.reset(); return n + t.log() + b.read(); });
        o.t("one read overridden", () -> { StringBuilder l = new StringBuilder(); BufferedInputStream b = new BufferedInputStream(new Bare(bytes(9))) { @Override public synchronized int read() throws IOException { l.append("one "); return super.read(); } }; b.read(new byte[3]); b.read(); b.skip(1); return l.append(b.read()); });
    }
    /** Any order of operations gives the same as on the JDK. */
    static void bufferedRandom(Out o) {
        for (int run = 0; run < 60; run++) {
            seed = run * 7919 + 1;
            int size = 1 + random(12), most = 1 + random(9), says = random(3) == 0 ? 0 : random(20);
            StringBuilder l = new StringBuilder();
            Source s = new Source(bytes(200), most, says);
            Buffered b = new Buffered(s, size);
            for (int i = 0; i < 30; i++) try {
                byte[] x = new byte[random(25)];
                switch (random(7)) {
                    case 0: l.append(b.read()); break;
                    case 1: l.append(b.read(x)).append(':').append(sum(x) & 0xffff); break;
                    case 2: l.append('s').append(b.skip(x.length - 3)); break;
                    case 3: b.mark(x.length); l.append('m').append(x.length); break;
                    case 4: b.reset(); l.append("back"); break;
                    case 5: l.append('a').append(b.available()); break;
                    default: l.append(b.read(x, x.length / 3, x.length / 2)).append(':').append(sum(x) & 0xffff);
                }
                l.append(' ');
            } catch (IOException e) { l.append(e.getMessage()).append(' '); }
            o.p("random " + size + "/" + most + "/" + says, l + b.state() + " " + s.log());
        }
    }

    static void bufferedOut(Out o) {
        o.t("out", () -> { Sink k = new Sink(); BufferedOutputStream b = new BufferedOutputStream(k, 4); b.write('a'); b.write(ascii("bc")); String s = k.log() + "|"; b.write(ascii("de")); s += k.log() + "|"; b.write(ascii("fghijk")); s += k.log() + "|"; b.write(ascii("lmno"), 1, 3); s += k.log() + "|"; b.write('p'); b.write('q'); s += k.log() + "|"; b.flush(); s += k.log() + "|"; b.flush(); b.close(); b.close(); return s + k.log(); });
        o.t("out size 0", () -> new BufferedOutputStream(new Sink(), 0));
        o.t("out size -1", () -> new BufferedOutputStream(new Sink(), -1));
        o.t("out range", () -> { try { new BufferedOutputStream(new Sink()).write(new byte[3], 2, 2); } catch (IndexOutOfBoundsException e) { return "range"; } return ""; });
        o.t("out closed then written", () -> { Sink k = new Sink(); BufferedOutputStream b = new BufferedOutputStream(k); b.close(); b.write(65); b.flush(); return k.log(); });
        o.t("out fails", () -> { Sink k = new Sink(); k.failAfter = 1; BufferedOutputStream b = new BufferedOutputStream(k, 2); b.write(ascii("ab")); String s = ""; b.write('c'); b.write('d'); for (int i = 0; i < 2; i++) try { b.write('e'); } catch (IOException e) { s += e.getMessage() + " "; } k.failAfter = 9; b.flush(); return s + k.log(); });
        o.t("out close fails", () -> { Sink k = new Sink(); k.failAfter = 0; BufferedOutputStream b = new BufferedOutputStream(k); b.write('a'); try { b.close(); } catch (IOException e) { return e.getMessage() + k.log(); } return ""; });
        o.t("out close fails twice", () -> { Sink k = new Sink(); k.failAfter = 0; k.failClose = true; BufferedOutputStream b = new BufferedOutputStream(k); b.write('a'); try { b.close(); } catch (IOException e) { return e.getMessage() + k.log(); } return ""; });
        o.t("out fields", () -> { class B extends BufferedOutputStream { B() { super(new Sink(), 9); } String s() { return buf.length + " " + count; } } B b = new B(); b.write(1); b.write(new byte[3]); return b.s(); });
        o.t("out overridden", () -> { StringBuilder l = new StringBuilder(); BufferedOutputStream b = new BufferedOutputStream(new Sink(), 4) { @Override public synchronized void write(int c) throws IOException { l.append("one "); super.write(c); } @Override public synchronized void flush() throws IOException { l.append("flush "); super.flush(); } }; b.write(ascii("ab")); b.write(1); b.write(ascii("abcdefg")); b.close(); return l; });
        for (int run = 0; run < 25; run++) {
            seed = run * 104729 + 3;
            Sink k = new Sink();
            int size = 1 + random(10);
            o.t("out random " + size, () -> { BufferedOutputStream b = new BufferedOutputStream(k, size); for (int i = 0; i < 25; i++) { byte[] x = new byte[random(14)]; Arrays.fill(x, (byte) ('a' + i)); switch (random(4)) { case 0: b.write('A' + i); break; case 1: b.write(x); break; case 2: b.flush(); break; default: b.write(x, x.length / 2, x.length / 3); } } b.close(); return k.log(); });
        }
    }

    static void arrays(Out o) {
        o.t("array in", () -> { class A extends ByteArrayInputStream { A(byte[] b, int off, int len) { super(b, off, len); } String s() { return pos + "/" + count + "/" + mark + "/" + buf.length; } } A a = new A(bytes(20), 5, 10); String s = a.s() + " " + a.read() + " " + a.available() + " " + a.skip(2) + " " + a.skip(-1) + " "; a.mark(0); s += a.read(new byte[20]) + " " + a.read() + " " + a.read(new byte[3]) + " " + a.read(new byte[0]) + a.s(); a.reset(); s += a.read(); a.close(); return s + a.read() + a.markSupported() + new A(bytes(5), 3, 10).s() + new A(bytes(5), 9, 10).available(); });
        o.t("array reset to the start", () -> { ByteArrayInputStream a = new ByteArrayInputStream(bytes(9), 4, 3); a.read(); a.read(); a.reset(); return a.read() + " " + a.available(); });
        o.t("array all", () -> { ByteArrayInputStream a = new ByteArrayInputStream(bytes(9), 4, 3); a.read(); return a.readAllBytes().length + " " + a.readAllBytes().length + a.read(); });
        o.t("array n", () -> { ByteArrayInputStream a = new ByteArrayInputStream(bytes(9)); byte[] b = new byte[20]; return a.readNBytes(b, 2, 5) + " " + a.readNBytes(b, 2, 9) + " " + a.readNBytes(b, 2, 9) + " " + a.readNBytes(3).length; });
        o.t("array transfer", () -> { Sink k = new Sink(); ByteArrayInputStream a = new ByteArrayInputStream(ascii("abcdef")); a.read(); return a.transferTo(k) + k.log() + a.transferTo(k) + k.log() + a.read(); });
        o.t("array skip much", () -> new ByteArrayInputStream(bytes(9)).skip(Long.MAX_VALUE));
        o.t("array range", () -> new ByteArrayInputStream(bytes(9)).read(new byte[3], 2, 2));
        o.t("array range at the end", () -> new ByteArrayInputStream(new byte[0]).read(new byte[3], 2, 2));
        o.t("array null", () -> { try { new ByteArrayInputStream(null); } catch (NullPointerException e) { return "npe"; } return ""; });
        o.t("array negative", () -> { ByteArrayInputStream a = new ByteArrayInputStream(bytes(9), 5, -2); return a.available() + " " + a.read() + " " + a.skip(1); });
        o.t("array out", () -> { class A extends ByteArrayOutputStream { A() { super(3); } String s() { return buf.length + "/" + count; } } A a = new A(); a.write('a'); a.write(ascii("bcdefg")); a.write(ascii("0123"), 1, 2); String s = a.s() + a + a.size(); byte[] b = a.toByteArray(); b[0] = 'z'; a.reset(); a.writeBytes(ascii("hi")); a.close(); a.write('!'); Sink k = new Sink(); a.writeTo(k); return s + a + a.size() + k.log(); });
        o.t("array out size", () -> new ByteArrayOutputStream(-1));
        o.t("array out size 0", () -> { ByteArrayOutputStream a = new ByteArrayOutputStream(0); a.write(65); a.write(ascii("bc")); return a; });
        o.t("array out charsets", () -> { ByteArrayOutputStream a = new ByteArrayOutputStream(); a.write(new byte[] {(byte) 0xc3, (byte) 0xa9}); return a + " " + a.toString("ISO-8859-1") + " " + a.toString(java.nio.charset.StandardCharsets.UTF_8) + " " + a.toString(1).length(); });
        o.t("array out no charset", () -> new ByteArrayOutputStream().toString("nix"));
        o.t("array out range", () -> { new ByteArrayOutputStream().write(new byte[3], 2, 2); return ""; });
    }

    static void data(Out o) throws Exception {
        ByteArrayOutputStream a = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(a);
        d.writeBoolean(true); d.writeBoolean(false); d.writeByte(-3); d.writeByte(300); d.writeShort(-1234); d.writeShort(70000); d.writeChar('\u20ac'); d.writeInt(0x89abcdef); d.writeLong(0x8123456789abcdefL); d.writeFloat(1.5f); d.writeFloat(Float.NaN); d.writeDouble(-1e300); d.writeDouble(Double.MIN_NORMAL);
        d.writeUTF("a\0\u00e9\u20ac\ud83d\ude00z"); d.writeBytes("h\u00e9\u20ac"); d.writeChars("ab\u20ac"); d.write(7); d.write(new byte[] {1, 2, 3}); d.write(new byte[] {1, 2, 3}, 1, 1); d.writeUTF("");
        o.p("data size", d.size() + " " + a.size());
        o.p("data", a.toByteArray());
        for (int most : new int[] {1, 3, 1000}) o.t("data in " + most, () -> {
            DataInputStream i = new DataInputStream(new Source(a.toByteArray(), most, 0));
            StringBuilder s = new StringBuilder();
            s.append(i.readBoolean()).append(i.readBoolean()).append(i.readByte()).append(' ').append(i.readUnsignedByte()).append(' ').append(i.readShort()).append(' ').append(i.readUnsignedShort()).append(' ').append(i.readChar()).append(i.readInt()).append(' ').append(i.readLong()).append(' ').append(i.readFloat()).append(' ').append(i.readFloat()).append(' ').append(i.readDouble()).append(' ').append(i.readDouble()).append(i.readUTF());
            byte[] b = new byte[3];
            i.readFully(b);
            s.append(text(b)).append(i.readChar()).append(i.skipBytes(2)).append(i.readChar()).append(i.read());
            i.readFully(b, 1, 2);
            return s.append(b[1]).append(b[2]).append(i.read(b, 0, 1)).append(i.readByte()).append(i.readUTF()).append('.').append(i.read());
        });
        o.t("data ends", () -> { DataInputStream i = new DataInputStream(new Bare(new byte[3])); i.readInt(); return ""; });
        o.t("data ends short", () -> new DataInputStream(new Bare(new byte[1])).readShort());
        o.t("data ends long", () -> new DataInputStream(new Bare(new byte[7])).readLong());
        o.t("data ends byte", () -> new DataInputStream(new Bare(new byte[0])).readByte());
        o.t("data ends boolean", () -> new DataInputStream(new Bare(new byte[0])).readBoolean());
        o.t("data ends fully", () -> { new DataInputStream(new Bare(new byte[5])).readFully(new byte[6]); return ""; });
        o.t("data fully nothing", () -> { new DataInputStream(new Bare(new byte[0])).readFully(new byte[0]); return "ok"; });
        o.t("data fully range", () -> { new DataInputStream(new Bare(new byte[5])).readFully(new byte[6], 3, 4); return ""; });
        o.t("data fully negative", () -> { new DataInputStream(new Bare(new byte[5])).readFully(new byte[6], 3, -1); return ""; });
        o.t("data skip", () -> { DataInputStream i = new DataInputStream(new Bare(new byte[5])); return i.skipBytes(3) + " " + i.skipBytes(-1) + " " + i.skipBytes(9) + " " + i.skipBytes(1); });
        o.t("data ends utf", () -> new DataInputStream(new Bare(new byte[] {0, 5, 'a'})).readUTF());
        for (byte[] b : new byte[][] {{0, 1, (byte) 0x80}, {0, 1, (byte) 0xc3}, {0, 2, 'a', (byte) 0xe2}, {0, 3, (byte) 0xe2, (byte) 0x82, 'a'}, {0, 3, (byte) 0xe2, 'a', (byte) 0x82}, {0, 2, (byte) 0xc3, 'a'}, {0, 1, (byte) 0xf0}, {0, 4, (byte) 0xf0, (byte) 0x9f, (byte) 0x98, (byte) 0x80}, {0, 2, (byte) 0xc1, (byte) 0x81}, {0, 3, 'a', 'b', 0}})
            o.t("data bad utf " + Arrays.toString(b), () -> new DataInputStream(new Bare(b)).readUTF());
        o.t("data long utf", () -> { char[] c = new char[70000]; Arrays.fill(c, 'x'); new DataOutputStream(new Sink()).writeUTF(new String(c)); return ""; });
        o.t("data long utf of others", () -> { char[] c = new char[30000]; Arrays.fill(c, '\u20ac'); c[0] = 'a'; new DataOutputStream(new Sink()).writeUTF(new String(c)); return ""; });
        o.t("data longest utf", () -> { char[] c = new char[65535]; Arrays.fill(c, 'x'); ByteArrayOutputStream b = new ByteArrayOutputStream(); new DataOutputStream(b).writeUTF(new String(c)); return new DataInputStream(new ByteArrayInputStream(b.toByteArray())).readUTF().equals(new String(c)); });
        o.t("data utf null", () -> { try { new DataOutputStream(new Sink()).writeUTF(null); } catch (NullPointerException e) { return "npe"; } return ""; });
        o.t("data lines", () -> { DataInputStream i = new DataInputStream(new Bare(ascii("one\ntwo\r\nthree\rfour\r\n\r\n\nend"))); StringBuilder s = new StringBuilder(); for (String x; (x = i.readLine()) != null;) s.append(x).append('|'); return s; });
        o.t("data line then bytes", () -> { DataInputStream i = new DataInputStream(new Bare(ascii("one\rtwo"))); return i.readLine() + i.read() + i.readLine() + i.readLine(); });
        o.t("data out calls", () -> { Sink k = new Sink(); DataOutputStream x = new DataOutputStream(k); x.writeByte(65); x.writeBoolean(true); x.write(ascii("cd")); x.flush(); x.close(); return k.log() + x.size(); });
        o.t("data interface", () -> { DataInput i = new DataInputStream(new Bare(new byte[] {0, 1, 'x'})); return DataInputStream.readUTF(i); });
        o.t("data size overflow", () -> { class D extends DataOutputStream { D() { super(new Sink() { @Override public void write(byte[] b, int off, int len) {} }); written = Integer.MAX_VALUE - 2; } } D x = new D(); x.writeInt(1); int n = x.size(); x.write(1); return n + " " + x.size(); });
    }

    static void pushback(Out o) {
        o.t("pushback", () -> { Source s = new Source(ascii("abcdefgh"), 3, 4); PushbackInputStream p = new PushbackInputStream(s, 4); String l = "" + p.read() + p.read(); p.unread('X'); p.unread(ascii("YZ")); byte[] b = new byte[6]; l += " " + p.available() + " " + p.read(b) + text(b) + " "; p.unread(ascii("0123"), 1, 2); l += p.skip(1) + " " + p.read() + " " + p.skip(5) + " " + p.read(b, 1, 2) + " " + p.read(b) + p.read() + p.markSupported(); return l + s.log(); });
        o.t("pushback at the end", () -> { PushbackInputStream p = new PushbackInputStream(new Bare(new byte[0])); String l = "" + p.read(); p.unread(5); byte[] b = new byte[3]; return l + p.read(b) + p.read(b) + p.read(b, 0, 0); });
        o.t("pushback full", () -> { PushbackInputStream p = new PushbackInputStream(new Bare(new byte[3])); p.unread(1); p.unread(2); return ""; });
        o.t("pushback full array", () -> { PushbackInputStream p = new PushbackInputStream(new Bare(new byte[3]), 3); p.unread(new byte[4]); return ""; });
        o.t("pushback size", () -> new PushbackInputStream(new Bare(new byte[3]), 0));
        o.t("pushback reset", () -> { PushbackInputStream p = new PushbackInputStream(new Bare(new byte[3])); p.mark(3); p.reset(); return ""; });
        o.t("pushback range", () -> new PushbackInputStream(new Bare(new byte[3])).read(new byte[3], 2, 2));
        o.t("pushback transfer", () -> { PushbackInputStream p = new PushbackInputStream(new Bare(ascii("abc")), 2); p.unread('x'); Sink k = new Sink(); return p.transferTo(k) + k.log(); });
        PushbackInputStream c = new PushbackInputStream(new Bare(new byte[3]));
        o.t("pushback close", () -> { c.close(); c.close(); return ""; });
        o.t("pushback closed read", () -> c.read());
        o.t("pushback closed array", () -> c.read(new byte[1]));
        o.t("pushback closed unread", () -> { c.unread(1); return ""; });
        o.t("pushback closed unread array", () -> { c.unread(new byte[1]); return ""; });
        o.t("pushback closed available", () -> c.available());
        o.t("pushback closed skip", () -> c.skip(1));
        for (int run = 0; run < 20; run++) {
            seed = run * 31337 + 5;
            Source s = new Source(bytes(100), 1 + random(6), random(8));
            o.t("pushback random", () -> {
                PushbackInputStream p = new PushbackInputStream(s, 1 + random(6));
                StringBuilder l = new StringBuilder();
                for (int i = 0; i < 25; i++) try { byte[] x = bytes(random(9)); switch (random(6)) { case 0: l.append(p.read()); break; case 1: l.append(p.read(x)).append(':').append(sum(x) & 0xfff); break; case 2: p.unread(random(256)); break; case 3: p.unread(x); break; case 4: l.append('s').append(p.skip(x.length - 1)); break; default: l.append('a').append(p.available()); } l.append(' '); } catch (IOException e) { l.append(e.getMessage()).append(' '); }
                return l + s.log();
            });
        }
    }

    static void sequence(Out o) {
        o.t("sequence", () -> { Source a = new Source(ascii("abc"), 2, 9), b = new Source(ascii("de"), 9, 1); SequenceInputStream s = new SequenceInputStream(a, b); byte[] x = new byte[9]; String l = s.available() + " " + s.read() + " " + s.read(x) + " " + s.read(x) + " " + s.available() + " " + s.read() + s.read() + s.read() + s.read(x) + s.available(); s.close(); return l + a.log() + b.log(); });
        o.t("sequence of many", () -> { Vector<InputStream> v = new Vector<>(); StringBuilder l = new StringBuilder(); for (int i = 0; i < 4; i++) v.add(new Source(ascii("" + i + i), 1, 0) { @Override public void close() { l.append('c'); } }); v.add(1, new Bare(new byte[0])); SequenceInputStream s = new SequenceInputStream(v.elements()); l.append(s.read()); byte[] all = s.readAllBytes(); return l + text(all); });
        o.t("sequence closed early", () -> { Source a = new Source(ascii("abc"), 2, 9), b = new Source(ascii("de"), 9, 1); SequenceInputStream s = new SequenceInputStream(a, b); s.read(); s.close(); return a.log() + "|" + b.log() + s.read(); });
        o.t("sequence of nothing", () -> { SequenceInputStream s = new SequenceInputStream(new Vector<InputStream>().elements()); return s.read() + " " + s.read(new byte[3]) + " " + s.available(); });
        o.t("sequence with null", () -> new SequenceInputStream(new Bare(new byte[1]), null) { @Override public String toString() { return "made"; } });
        o.t("sequence reaches null", () -> { SequenceInputStream s = new SequenceInputStream(new Bare(new byte[1]), null); String l = "" + s.read(); try { l += s.read(); } catch (NullPointerException e) { l += "npe"; } return l; });
        o.t("sequence range", () -> new SequenceInputStream(new Bare(new byte[1]), new Bare(new byte[1])).read(new byte[2], 1, 2));
        o.t("sequence close fails", () -> { InputStream bad = new Bare(new byte[1]) { @Override public void close() throws IOException { throw new IOException("no close"); } }; Source b = new Source(new byte[1], 1, 0); SequenceInputStream s = new SequenceInputStream(bad, b); try { s.close(); } catch (IOException e) { return e.getMessage() + b.log(); } return ""; });
        o.t("sequence transfer", () -> { Sink k = new Sink(); return new SequenceInputStream(new Bare(ascii("abc")), new Bare(ascii("de"))).transferTo(k) + k.log(); });
    }

    static void pipes(Out o) throws Exception {
        for (int size : new int[] {1, 7, 1024}) o.t("pipe " + size, () -> {
            PipedOutputStream out = new PipedOutputStream();
            PipedInputStream in = new PipedInputStream(out, size);
            byte[] all = bytes(5000);
            Thread t = new Thread(() -> { try { for (int i = 0; i < 5000;) { int n = Math.min(1 + i % 97, 5000 - i); if (n == 1) out.write(all[i]); else out.write(all, i, n); i += n; } out.close(); } catch (IOException e) { throw new RuntimeException(e); } });
            t.start();
            ByteArrayOutputStream got = new ByteArrayOutputStream();
            byte[] b = new byte[33];
            got.write(in.read());
            for (int n; (n = in.read(b)) > 0;) got.write(b, 0, n);
            t.join();
            return got.size() + " " + Arrays.equals(got.toByteArray(), all) + in.read() + in.available();
        });
        o.t("pipe available", () -> { PipedInputStream in = new PipedInputStream(8); PipedOutputStream out = new PipedOutputStream(in); String s = "" + in.available(); out.write(ascii("abcdef")); s += in.available(); in.read(); in.read(); out.write(ascii("ghi")); s += in.available(); byte[] b = new byte[9]; int n = in.read(b); return s + " " + n + text(b).substring(0, n) + in.available(); });
        o.t("pipe not connected", () -> new PipedInputStream().read());
        o.t("pipe not connected array", () -> new PipedInputStream().read(new byte[2]));
        o.t("pipe not connected out", () -> { new PipedOutputStream().write(1); return ""; });
        o.t("pipe not connected close", () -> { new PipedOutputStream().close(); new PipedOutputStream().flush(); new PipedInputStream().close(); return "ok"; });
        o.t("pipe twice", () -> { PipedInputStream in = new PipedInputStream(); new PipedOutputStream(in); new PipedOutputStream(in); return ""; });
        o.t("pipe twice out", () -> { PipedOutputStream out = new PipedOutputStream(); new PipedInputStream(out); new PipedInputStream(out); return ""; });
        o.t("pipe size", () -> new PipedInputStream(0));
        o.t("pipe to null", () -> { try { new PipedOutputStream(null); } catch (NullPointerException e) { return "npe"; } return ""; });
        o.t("pipe closed reader", () -> { PipedInputStream in = new PipedInputStream(); PipedOutputStream out = new PipedOutputStream(in); in.close(); out.write(1); return ""; });
        o.t("pipe closed reader reads", () -> { PipedInputStream in = new PipedInputStream(); new PipedOutputStream(in); in.close(); return in.read(); });
        o.t("pipe closed writer", () -> { PipedInputStream in = new PipedInputStream(); PipedOutputStream out = new PipedOutputStream(in); out.write(ascii("ab")); out.close(); String s = "" + in.read() + in.read() + in.read() + in.read(); try { out.write(1); } catch (IOException e) { s += e.getMessage(); } return s; });
        o.t("pipe dead writer", () -> { PipedInputStream in = new PipedInputStream(); PipedOutputStream out = new PipedOutputStream(in); Thread t = new Thread(() -> { try { out.write(65); } catch (IOException e) {} }); t.start(); t.join(); String s = "" + in.read(); try { in.read(); } catch (IOException e) { s += e.getMessage(); } return s; });
        o.t("pipe interrupted", () -> { PipedInputStream in = new PipedInputStream(); new PipedOutputStream(in); Thread.currentThread().interrupt(); try { return in.read(); } finally { Thread.interrupted(); } });
        o.t("pipe range", () -> { PipedInputStream in = new PipedInputStream(); return in.read(new byte[2], 1, 2); });
        o.t("pipe writes nothing", () -> { PipedInputStream in = new PipedInputStream(); PipedOutputStream out = new PipedOutputStream(in); out.write(new byte[0]); return in.available(); });
    }

    static void print(Out o) {
        o.t("print", () -> { ByteArrayOutputStream a = new ByteArrayOutputStream(); PrintStream p = new PrintStream(a, false, "UTF-8"); p.print(true); p.print('c'); p.print(1); p.print(2L); p.print(1.5f); p.print(2.5); p.print(new char[] {'x', '\u20ac'}); p.print("s"); p.print((String) null); p.print((Object) null); p.print(new StringBuilder("b")); p.println(); p.println(true); p.println('c'); p.println(1); p.println(2L); p.println(1.5f); p.println(2.5); p.println(new char[] {'x'}); p.println("\u00e9"); p.println((String) null); p.println((Object) "o"); p.printf("%d-%s", 1, "x"); p.format("%5d", 7).append("app").append('c').append("0123", 1, 3).append(null); p.printf(Locale.US, "%.2f", 1.0); p.write(65); p.write(ascii("bytes")); p.write(ascii("range"), 1, 2); call(PrintStream.class, p, "writeBytes", byte[].class, ascii("!")); return a.toString("UTF-8") + p.checkError(); });
        o.t("print calls", () -> { Sink k = new Sink(); PrintStream p = new PrintStream(k); p.print("a\nb"); p.println("c"); p.write('\n'); p.write(ascii("x\n")); p.flush(); p.close(); p.close(); p.print("d"); p.flush(); return k.log() + p.checkError(); });
        o.t("print calls with auto flush", () -> { Sink k = new Sink(); PrintStream p = new PrintStream(k, true); p.print("a"); p.print("a\nb"); p.println("c"); p.println(); p.write('\n'); p.write('x'); p.write(ascii("x")); p.println(5); p.printf("%s", "f\n"); return k.log(); });
        o.t("print fails", () -> { Sink k = new Sink(); k.failAfter = 1; PrintStream p = new PrintStream(k); p.print("a"); boolean x = p.checkError(); p.print("b"); boolean y = p.checkError(); k.failAfter = 9; p.print("c"); return k.log() + x + y + p.checkError(); });
        o.t("print errors set by a subclass", () -> { class P extends PrintStream { P() { super(new Sink()); } void bad() { setError(); } void good() { clearError(); } } P p = new P(); boolean a = p.checkError(); p.bad(); boolean b = p.checkError(); p.good(); return a + " " + b + p.checkError(); });
        o.t("print null", () -> new PrintStream((OutputStream) null));
        o.t("print bad charset", () -> new PrintStream(new Sink(), true, "nix"));
        o.t("print null charset", () -> { try { new PrintStream(new Sink(), true, (String) null); } catch (NullPointerException e) { return "npe"; } return ""; });
        o.t("print null chars", () -> { try { new PrintStream(new Sink()).print((char[]) null); } catch (NullPointerException e) { return "npe"; } return ""; });
        o.t("print overridden", () -> { StringBuilder l = new StringBuilder(); PrintStream p = new PrintStream(new Sink()) { @Override public void write(byte[] b, int off, int len) { l.append('[').append(new String(b, off, len)).append(']'); } @Override public void print(String s) { l.append("print "); super.print(s); } }; p.print("ab"); p.print(5); p.println("cd"); p.println(6); p.append("ef"); p.append('g'); p.println((Object) "h"); return l; });
        o.t("print surrogates", () -> { ByteArrayOutputStream a = new ByteArrayOutputStream(); PrintStream p = new PrintStream(a, false, "UTF-8"); p.print("\ud83d\ude00"); p.print('\ud83d'); p.print('\ude00'); p.print("\ud83d"); p.print("x"); return a.toByteArray(); });
        o.t("print other charset", () -> { ByteArrayOutputStream a = new ByteArrayOutputStream(); PrintStream p = new PrintStream(a, false, "UTF-16LE"); p.print("a\u20ac"); p.println('b'); return a.toByteArray(); });
        o.t("print nested", () -> { Sink k = new Sink(); k.failAfter = 0; PrintStream in = new PrintStream(k), out = new PrintStream(in); out.print("x"); return out.checkError() + " " + in.checkError(); });
    }

    static void standard(Out o) {
        o.t("standard", () -> { PrintStream was = System.out; ByteArrayOutputStream a = new ByteArrayOutputStream(); System.setOut(new PrintStream(a)); try { System.out.print("caught"); } finally { System.setOut(was); } return a + " " + (System.out == was) + (System.err != null); });
        o.t("standard err", () -> { PrintStream was = System.err; ByteArrayOutputStream a = new ByteArrayOutputStream(); System.setErr(new PrintStream(a)); try { System.err.print("caught"); new IOException("trace").printStackTrace(); } finally { System.setErr(was); } return a.toString().startsWith("caughtjava.io.IOException: trace"); });
        o.t("standard in", () -> { InputStream was = System.in; System.setIn(new Bare(ascii("xy"))); try { return System.in.read(); } finally { System.setIn(was); } });
    }
}
