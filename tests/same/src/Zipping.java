package same;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.attribute.FileTime;
import java.util.*;
import java.util.zip.*;

/** Compression, checksums and ZIP files. What is between two ends may differ from the JDK's, what comes out may not. */
class Zipping {
    static String kind(Out.Part p) { try { return String.valueOf(p.get()); } catch (IndexOutOfBoundsException t) { return "out of bounds"; } catch (NullPointerException t) { return "null"; } catch (Throwable t) { return t.getClass().getSimpleName(); } }
    static String say(Out.Part p) { try { return String.valueOf(p.get()); } catch (Throwable t) { return t.getClass().getSimpleName() + (t.getMessage() == null ? "" : " " + t.getMessage()); } }
    static byte[] hex(String s) { byte[] b = new byte[s.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16); return b; }
    static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    static byte[] cat(byte[]... all) { ByteArrayOutputStream o = new ByteArrayOutputStream(); for (byte[] b : all) o.write(b, 0, b.length); return o.toByteArray(); }
    static String sum(byte[] b) { CRC32 c = new CRC32(); c.update(b, 0, b.length); return b.length + ":" + Long.toHexString(c.getValue()); }
    static String sum(String s) { return sum(bytes(s)); }
    /** Data of several kinds: of which much can be saved, some, and nothing. */
    static byte[] data(int kind, int n) {
        byte[] b = new byte[n];
        Random r = new Random(kind * 31 + n);
        if (kind == 1) for (int i = 0; i < n; i++) b[i] = (byte) ("lorem ipsum dolor sit amet ".charAt((i * i / 7 + i / 5) % 27));
        if (kind == 2) for (int i = 0; i < n; i++) b[i] = (byte) (r.nextInt() >> 9);
        if (kind == 3) for (int i = 0; i < n; i++) b[i] = (byte) (r.nextInt(100) < 90 ? 'a' + r.nextInt(4) : r.nextInt(256));
        return b;
    }
    static byte[] pack(byte[] b, Deflater d, int in, int out) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] t = new byte[out];
        int at = 0;
        while (!d.finished()) {
            if (d.needsInput()) { int n = Math.min(in, b.length - at); if (n > 0) d.setInput(b, at, n); at += n; if (at == b.length) d.finish(); }
            o.write(t, 0, d.deflate(t, 0, out));
        }
        return o.toByteArray();
    }
    static byte[] unpack(byte[] b, Inflater i, int in, int out) throws DataFormatException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] t = new byte[out];
        int at = 0;
        while (!i.finished()) {
            if (i.needsInput()) { int n = Math.min(in, b.length - at); if (n <= 0) throw new DataFormatException("cut"); i.setInput(b, at, n); at += n; }
            o.write(t, 0, i.inflate(t, 0, out));
        }
        return o.toByteArray();
    }

    static void run(Out o) throws Exception {
        sums(o); there(o); made(o); wrong(o); flushed(o); named(o); buffers(o); streams(o); gzip(o); members(o); entries(o); archive(o); refused(o); damaged(o); files(o);
    }

    static void sums(Out o) {
        byte[] b = data(2, 20000);
        Checksum[] all = {new CRC32(), new Adler32(), new CRC32C()};
        for (Checksum c : all) {
            StringBuilder s = new StringBuilder(c.getClass().getSimpleName()).append(' ').append(c.getValue());
            c.update(bytes("123456789"), 0, 9); s.append(' ').append(c.getValue());
            c.update(300); c.update(-1); s.append(' ').append(c.getValue());
            c.reset(); s.append(' ').append(c.getValue());
            for (int i = 0, n = 0; i + n <= b.length; i += n, n = n * 3 / 2 + 1) c.update(b, i, n);
            s.append(' ').append(c.getValue());
            ByteBuffer x = ByteBuffer.wrap(b, 3, 5000).slice(); x.position(2);
            c.update(x); s.append(' ').append(c.getValue()).append(' ').append(x.position());
            c.update(ByteBuffer.wrap(b).asReadOnlyBuffer()); s.append(' ').append(c.getValue());
            s.append(' ').append(kind(() -> { c.update(b, 19999, 2); return "?"; })).append(' ').append(kind(() -> { c.update(b, -1, 2); return "?"; })).append(' ').append(kind(() -> { c.update(null, 0, 0); return "?"; }));
            o.p("sum", s);
        }
    }

    /** There and back in all ways. */
    static void there(Out o) throws Exception {
        for (int kind = 0; kind < 4; kind++) for (int n : new int[] {0, 1, 100, 40000}) {
            byte[] b = data(kind, n);
            StringBuilder s = new StringBuilder();
            for (int level = -1; level < 10; level++) for (int st = 0; st < 3; st++) {
                boolean raw = (level + st) % 2 == 0;
                Deflater d = new Deflater(level, raw);
                d.setStrategy(st);
                byte[] c = pack(b, d, 7000, 900);
                Inflater i = new Inflater(raw);
                boolean same = Arrays.equals(b, unpack(c, i, 1 + n / 30, 1 + n / 9));
                if (!same || i.getAdler() != (raw ? 0 : d.getAdler()) || i.getTotalOut() != n || i.getTotalIn() != c.length || d.getTotalIn() != n || d.getTotalOut() != c.length || i.getRemaining() != 0) s.append(" wrong at ").append(level).append('/').append(st);
                if (c.length > n + n / 1000 * 5 + 40) s.append(" too long at ").append(level).append('/').append(st).append(": ").append(c.length);
                if (level > 0 && st == 0 && n > 1000 && kind != 2 && c.length > (kind == 0 ? 300 : n * 6 / 10)) s.append(" hardly smaller at ").append(level).append(": ").append(c.length);
                d.end(); i.end();
            }
            o.p("kind " + kind + ", " + n, s);
        }
        byte[] b = data(1, 3000);
        for (int in : new int[] {1, 2, 3, 100}) for (int out : new int[] {1, 2, 5, 1000}) o.p("pieces " + in + " " + out, Arrays.equals(b, unpack(pack(b, new Deflater(), in, out), new Inflater(), out, in)));
    }

    /** Made by zlib: a block with codes of its own, a flush, a stored one, a flush, and one with the fixed codes. */
    static final byte[] MADE = hex("78daac90490e82401444af522730804834ae1c70445b119c760d32a9742383d3e9319ce02f4c6a572fbfaabee2c401fc5cbe0464088ba7592522c4bc804844804c26a22c5a5069984ec37ac45083c6691d1ad726ded389fd0ce2dc2ef17baaa210414d05"
        + "f7fcff0ae52ffb5125fe0d5ed320946f5cab342b209f41ded877fefde022a33e9c9989ad3b1f2d31b4d9618d093b62e1ae363bb0bd6937b635389f3066d31a0000ffff002800d7ff000102030405060708090a0b0c0d0e0f101112131415161718191a1b"
        + "1c1d1e1f2021222324252627000000ffff3308c94855482eca2fcf53c84f53f049cc2d28cd4b57c8482c56c8cbcc4b5528c8cfcc2b29d65330244e990992b2ffff264ca4260600c5e5354f");
    static String state(Inflater i) { return (i.needsInput() ? "n" : "-") + (i.needsDictionary() ? "d" : "-") + (i.finished() ? "f" : "-") + i.getRemaining() + "/" + i.getTotalIn() + "/" + i.getTotalOut() + "/" + i.getAdler(); }
    /** What zlib has made is read in pieces. After each, both sides must be at the same place. */
    static void made(Out o) throws Exception {
        for (int in : new int[] {1, 2, 3, 10, 1000}) for (int out : new int[] {1, 2, 10, 258, 1000}) {
            Inflater i = new Inflater();
            byte[] t = new byte[out];
            StringBuilder s = new StringBuilder();
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            for (int at = 0, n; !i.finished(); ) {
                if (i.needsInput()) { n = Math.min(in, MADE.length - at); i.setInput(MADE, at, n); at += n; }
                n = i.inflate(t);
                all.write(t, 0, n);
                // Between, it is only told how far it is with what comes out: nobody can see how much waits inside.
                s.append(n).append(i.finished() ? state(i) : i.getAdler()).append(' ');
            }
            o.p("made " + in + " " + out, sum(all.toByteArray()) + " " + sum(s.toString()) + " " + state(i));
        }
        Inflater i = new Inflater(true);
        i.setInput(cat(Arrays.copyOfRange(MADE, 2, MADE.length), new byte[5]));
        byte[] t = new byte[5000];
        int n = i.inflate(t);
        o.p("raw, with more behind it", n + " " + state(i) + " " + i.inflate(t) + " " + state(i));
        i.reset();
        i.setInput(MADE, 2, 50);
        o.p("the first part", (i.inflate(t) + i.inflate(t)) + " " + i.needsInput() + " " + i.finished() + " " + i.getRemaining());
        i.end(); i.end();
        o.p("ended", kind(() -> i.inflate(t)) + " " + kind(() -> i.getAdler()) + " " + kind(() -> i.getTotalOut()) + " " + kind(() -> { i.reset(); return "?"; }) + " " + kind(() -> i.finished()));
        Inflater j = new Inflater();
        o.p("arguments", kind(() -> j.inflate(t, 1, t.length)) + " " + kind(() -> j.inflate(t, -1, 1)) + " " + kind(() -> j.inflate(t, 0, -1)) + " " + kind(() -> j.inflate((byte[]) null)) + " " + kind(() -> { j.setInput(t, 1, t.length); return "?"; }) + " " + kind(() -> { j.setInput((byte[]) null); return "?"; }) + " " + j.inflate(t) + " " + j.inflate(t, 5000, 0) + " " + state(j));
        // One array for both.
        byte[] both = new byte[3000];
        System.arraycopy(MADE, 0, both, 3000 - MADE.length, MADE.length);
        j.setInput(both, 3000 - MADE.length, MADE.length);
        n = j.inflate(both, 0, 1500);
        o.p("one array", sum(Arrays.copyOf(both, n)) + " " + j.finished());
    }
    /** Each byte of it is changed, or it ends there. */
    static void wrong(Out o) {
        for (int bit : new int[] {1, 16, 128}) {
            StringBuilder s = new StringBuilder();
            for (int k = 0; k < MADE.length; k++) {
                byte[] b = MADE.clone();
                b[k] ^= bit;
                Inflater i = new Inflater();
                i.setInput(b);
                try { byte[] t = new byte[6000]; int n = i.inflate(t); s.append(i.finished() ? "f" : i.needsDictionary() ? "d" : i.needsInput() ? "n" + n : "?"); } catch (DataFormatException e) { s.append('x'); }
            }
            o.p("changed " + bit, s);
        }
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < MADE.length; k += 5) {
            Inflater i = new Inflater();
            i.setInput(MADE, 0, k);
            s.append(' ').append(say(() -> i.inflate(new byte[6000]) + (i.finished() ? "f" : "") + (i.needsInput() ? "n" : "") + i.inflate(new byte[10])));
        }
        o.p("cut", s);
        int bad = 0;
        for (int k = 0; k < 300; k++) {
            byte[] b = data(2, 200 + k);
            Inflater i = new Inflater(true);
            i.setInput(b);
            try { byte[] t = new byte[500]; for (int n = 0; n < 100 && !i.finished() && !i.needsInput(); n++) i.inflate(t); } catch (DataFormatException e) { bad++; }
        }
        o.p("anything", bad);
    }

    static void flushed(Out o) throws Exception {
        byte[] t = new byte[1000];
        for (boolean raw : new boolean[] {false, true}) {
            Deflater d = new Deflater(6, raw);
            Inflater i = new Inflater(raw);
            StringBuilder s = new StringBuilder();
            int[] how = {2, 2, 3, 3, 2, 0, 2, 3, 0, 0, 2};
            for (int k = 0; k < how.length; k++) {
                if (k % 4 == 1) d.setInput(bytes("message " + k));
                int n = d.deflate(t, 0, t.length, how[k]);
                s.append(n).append(d.needsInput() ? "" : "!");
                if (n >= 5) s.append(t[n - 1] == -1 && t[n - 2] == -1 && t[n - 3] == 0 && t[n - 4] == 0 ? "e" : "?");
                i.setInput(t, 0, n);
                byte[] back = new byte[100];
                s.append(new String(back, 0, i.inflate(back), StandardCharsets.UTF_8)).append(' ');
            }
            // Little room: then the empty block comes again and again, as with zlib.
            d.setInput(bytes("hello"));
            for (int k = 0; k < 8; k++) { int n = d.deflate(t, 0, 3, Deflater.SYNC_FLUSH); s.append(n); for (int j = 0; j < n; j++) s.append('.').append(t[j]); s.append(' '); }
            d.finish();
            s.append(d.finished()).append(d.deflate(t, 0, 0)).append(d.finished());
            while (!d.finished()) s.append(' ').append(d.deflate(t, 0, 1));
            s.append(' ').append(d.getTotalIn()).append(' ').append(d.getTotalOut()).append(' ').append(d.getAdler());
            d.setInput(t); s.append(' ').append(d.deflate(t)).append(d.finished()).append(d.needsInput());
            o.p("flush", s);
            d.reset();
            o.p("after reset", d.getTotalIn() + " " + d.getTotalOut() + " " + d.getAdler() + " " + d.finished() + " " + d.needsInput() + " " + d.deflate(t) + " " + d.deflate(t));
        }
        // The level may change on the way.
        Deflater d = new Deflater(9);
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        for (int k = 0; k < 12; k++) {
            d.setLevel(k % 10); d.setStrategy(k % 3);
            d.setInput(data(1, 5000 + k));
            if (k == 11) d.finish();
            for (int n = 1; n > 0 || !d.needsInput() || k == 11 && !d.finished(); ) all.write(t, 0, n = d.deflate(t));
        }
        Inflater i = new Inflater();
        byte[] back = unpack(all.toByteArray(), i, 777, 999);
        o.p("levels", sum(back) + " " + i.getRemaining());
        o.p("wrong", say(() -> new Deflater(10)) + "; " + say(() -> { d.setLevel(-2); return "?"; }) + "; " + say(() -> { d.setStrategy(3); return "?"; }) + "; " + say(() -> d.deflate(t, 0, 10, 4)) + "; " + kind(() -> d.deflate(t, 1, 1000)) + " " + kind(() -> { d.setInput(t, -1, 1); return "?"; }) + " " + kind(() -> { d.setDictionary(t, 5, 1000); return "?"; }));
        d.end();
        o.p("ended", say(() -> d.deflate(t)) + "; " + say(() -> d.getAdler()) + "; " + say(() -> { d.reset(); return "?"; }));
    }

    static void named(Out o) throws Exception {
        byte[] words = bytes("the of and to in is you that it he was for on are as with his they"), b = bytes("they was with his words that it is for you and he"), t = new byte[1000];
        Deflater d = new Deflater();
        d.setDictionary(words);
        int id = d.getAdler();
        d.setInput(b); d.finish();
        int n = d.deflate(t);
        o.p("smaller", (n < pack(b, new Deflater(), 100, 100).length) + " " + id + " " + d.getAdler() + " " + t[2] + t[3] + t[4] + t[5]);
        Inflater i = new Inflater();
        i.setInput(t, 0, n);
        byte[] back = new byte[100];
        o.p("asks", i.inflate(back) + " " + i.needsInput() + i.needsDictionary() + i.finished() + " " + kind(() -> { i.setDictionary(b); return "?"; }) + " " + i.inflate(back) + i.needsDictionary() + (i.getAdler() == id));
        i.setDictionary(words);
        o.p("gets", i.needsDictionary() + " " + new String(back, 0, i.inflate(back), StandardCharsets.UTF_8) + " " + i.finished());
        Deflater e = new Deflater(); e.setInput(b); e.deflate(t);
        o.p("too late", kind(() -> { e.setDictionary(words); return "?"; }) + " " + kind(() -> { new Inflater().setDictionary(words); return "?"; }));
        Deflater r = new Deflater(9, true); r.setDictionary(words); r.setInput(b); r.finish(); n = r.deflate(t);
        Inflater j = new Inflater(true); j.setDictionary(words); j.setInput(t, 0, n);
        o.p("raw", new String(back, 0, j.inflate(back), StandardCharsets.UTF_8) + " " + r.getAdler());
    }

    static void buffers(Out o) throws Exception {
        byte[] b = data(1, 2000);
        Deflater d = new Deflater();
        ByteBuffer in = ByteBuffer.wrap(b).asReadOnlyBuffer(), out = ByteBuffer.allocateDirect(3000);
        in.position(100); out.position(7);
        d.setInput(in); d.finish();
        int n = d.deflate(out);
        o.p("deflate", in.position() + " " + (out.position() == n + 7) + " " + d.getTotalIn() + " " + d.finished() + d.needsInput() + " " + kind(() -> d.deflate(out.asReadOnlyBuffer())));
        out.flip().position(7);
        Inflater i = new Inflater();
        ByteBuffer part = out.slice(), back = ByteBuffer.allocate(5000);
        part.limit(20); back.position(9);
        i.setInput(part);
        n = i.inflate(back);
        o.p("first part", (back.position() == n + 9) + " " + part.position() + " " + i.needsInput() + " " + i.getRemaining());
        // The same buffer, with more in it.
        part.limit(part.capacity());
        o.p("the rest", i.needsInput() + " " + (n + i.inflate(back)) + " " + back.position() + " " + part.hasRemaining() + " " + i.finished() + " " + sum(Arrays.copyOfRange(back.array(), 9, 1909)) + " " + sum(Arrays.copyOfRange(b, 100, 2000)) + " " + kind(() -> i.inflate(back.asReadOnlyBuffer())));
    }

    static byte[] all(InputStream in, int n) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[n]; for (int k; (k = in.read(b)) >= 0; ) o.write(b, 0, k); return o.toByteArray(); }
    static void streams(Out o) throws Exception {
        byte[] b = data(3, 10000);
        ByteArrayOutputStream to = new ByteArrayOutputStream();
        DeflaterOutputStream d = new DeflaterOutputStream(to, true);
        d.write(b, 0, 5000); d.flush();
        int half = to.size();
        InflaterInputStream i = new InflaterInputStream(new ByteArrayInputStream(to.toByteArray()));
        byte[] t = new byte[6000];
        int n = 0;
        while (n < 5000) n += i.read(t, n, 5000 - n);
        o.p("what was flushed is all there", Arrays.equals(Arrays.copyOf(t, 5000), Arrays.copyOf(b, 5000)) + " " + (half > 100) + " " + i.available() + " " + say(() -> i.read()));
        d.write(b[5000]); d.write(b, 5001, 0); d.write(b, 5001, 4999);
        d.close(); d.close();
        o.p("closed", say(() -> { d.write(1); return "?"; }) + "; " + say(() -> { d.finish(); return "?"; }));
        for (int k : new int[] {1, 7, 512, 20000}) o.p("read " + k, sum(all(new InflaterInputStream(new ByteArrayInputStream(to.toByteArray()), new Inflater(), k), k)));
        InflaterInputStream s = new InflaterInputStream(new ByteArrayInputStream(cat(to.toByteArray(), new byte[100])));
        o.p("skip", s.skip(9000) + " " + s.read() + " " + s.skip(0) + " " + s.available() + " " + s.skip(5000) + " " + s.available() + " " + s.read() + s.read(t) + " " + s.markSupported() + " " + say(() -> { s.reset(); return "?"; }) + "; " + say(() -> s.skip(-1)) + "; " + s.read(t, 0, 0) + " " + kind(() -> s.read(t, 0, 6001)) + " " + kind(() -> s.read(null, 0, 1)));
        s.close(); s.close();
        o.p("closed", say(() -> s.read()) + "; " + say(() -> s.available()) + "; " + say(() -> s.skip(1)));
        DeflaterInputStream e = new DeflaterInputStream(new ByteArrayInputStream(b));
        byte[] packed = all(e, 333);
        o.p("DeflaterInputStream", sum(unpack(packed, new Inflater(), 100, 100)) + " " + e.available() + " " + e.read() + " " + say(() -> { e.reset(); return "?"; }));
        ByteArrayOutputStream back = new ByteArrayOutputStream();
        InflaterOutputStream u = new InflaterOutputStream(back);
        for (int k = 0; k < packed.length; k += 50) u.write(packed, k, Math.min(50, packed.length - k));
        u.write(1); u.flush(); u.close();
        o.p("InflaterOutputStream", sum(back.toByteArray()) + " " + say(() -> { u.write(1); return "?"; }) + "; " + kind(() -> { new InflaterOutputStream(back).write(bytes("nonsense")); return "?"; }));
        o.p("nonsense", say(() -> new InflaterInputStream(new ByteArrayInputStream(bytes("nonsense"))).read()) + "; " + say(() -> new InflaterInputStream(new ByteArrayInputStream(new byte[0])).read()) + "; " + kind(() -> new InflaterInputStream(null)) + " " + kind(() -> new InflaterInputStream(i, new Inflater(), 0)) + " " + kind(() -> new DeflaterOutputStream(null)) + " " + kind(() -> new DeflaterOutputStream(to, new Deflater(), 0)));
        CheckedInputStream c = new CheckedInputStream(new ByteArrayInputStream(b), new CRC32());
        CheckedOutputStream w = new CheckedOutputStream(back, new Adler32());
        c.read(); c.read(t, 5, 700); c.skip(300); w.write(b[0]); w.write(b, 1, 1000);
        o.p("checked", c.getChecksum().getValue() + " " + w.getChecksum().getValue() + " " + c.read(t, 0, 0));
    }

    static byte[] gz(byte[] b) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); try (GZIPOutputStream g = new GZIPOutputStream(o)) { g.write(b); } return o.toByteArray(); }
    static void gzip(Out o) throws Exception {
        byte[] b = data(3, 9000), g = gz(b);
        o.p("header", (g[0] & 255) + " " + (g[1] & 255) + " " + g[2] + g[3] + g[4] + g[5] + g[6] + g[7] + g[8]);
        for (int k : new int[] {1, 100, 512, 10000}) o.p("read " + k, sum(all(new GZIPInputStream(new ByteArrayInputStream(g), k), k)));
        ByteArrayOutputStream to = new ByteArrayOutputStream();
        GZIPOutputStream f = new GZIPOutputStream(to, true);
        f.write(b, 0, 100); f.flush();
        GZIPInputStream early = new GZIPInputStream(new ByteArrayInputStream(to.toByteArray()));
        o.p("flushed", sum(early.readNBytes(100)) + " " + say(() -> early.read()));
        f.write(b, 100, 200); f.finish(); f.finish(); f.close();
        o.p("finished", sum(all(new GZIPInputStream(new ByteArrayInputStream(to.toByteArray())), 99)) + " " + say(() -> { f.write(1); return "?"; }));
        // Every flag: a sum of the header, extra data, name, comment.
        byte[] head = cat(hex("1f8b081f00000000000305006162636465"), bytes("name\0"), bytes("a comment\0"));
        CRC32 c = new CRC32(); c.update(head);
        byte[] body = Arrays.copyOfRange(g, 10, g.length), sum = {(byte) c.getValue(), (byte) (c.getValue() >> 8)};
        o.p("all flags", say(() -> sum(all(new GZIPInputStream(new ByteArrayInputStream(cat(head, sum, body))), 1000))));
        sum[0]++;
        o.p("wrong sum of the header", say(() -> all(new GZIPInputStream(new ByteArrayInputStream(cat(head, sum, body))), 1000).length));
        o.p("no gzip", say(() -> new GZIPInputStream(new ByteArrayInputStream(new byte[20]))) + "; " + say(() -> new GZIPInputStream(new ByteArrayInputStream(hex("1f8b0700000000000000")))) + "; " + say(() -> new GZIPInputStream(new ByteArrayInputStream(new byte[0]))) + "; " + say(() -> new GZIPInputStream(new ByteArrayInputStream(hex("1f8b08")))) + "; " + kind(() -> new GZIPInputStream(null)));
        byte[] small = gz(bytes("a small file"));
        StringBuilder s = new StringBuilder();
        for (int k = 0; k <= small.length; k++) { byte[] x = Arrays.copyOf(small, k); s.append(kind(() -> new String(all(new GZIPInputStream(new ByteArrayInputStream(x)), 4))).replace("Exception", "")).append(' '); }
        o.p("cut", s);
        s = new StringBuilder();
        for (int k = 1; k <= 8; k++) { byte[] x = small.clone(); x[x.length - k]++; s.append(say(() -> new String(all(new GZIPInputStream(new ByteArrayInputStream(x)), 100)))).append("; "); }
        o.p("wrong trailer", s);
    }
    static void members(Out o) throws Exception {
        byte[] a = gz(bytes("first ")), b = gz(new byte[0]), c = gz(bytes("second"));
        o.p("two", new String(all(new GZIPInputStream(new ByteArrayInputStream(cat(a, b, b, c))), 5)));
        o.p("two, read in small pieces", new String(all(new GZIPInputStream(new ByteArrayInputStream(cat(a, b, c)), 1), 5)));
        o.p("nonsense behind", new String(all(new GZIPInputStream(new ByteArrayInputStream(cat(a, bytes("something else that is not of this kind")))), 5)));
        o.p("less than a file behind", new String(all(new GZIPInputStream(new ByteArrayInputStream(cat(a, Arrays.copyOf(c, 12)))), 5)));
        o.p("a broken one behind", say(() -> new String(all(new GZIPInputStream(new ByteArrayInputStream(cat(a, Arrays.copyOf(c, c.length - 1)))), 5))));
        GZIPInputStream g = new GZIPInputStream(new ByteArrayInputStream(a));
        o.p("available", g.available() + " " + g.read() + " " + all(g, 100).length + " " + g.available() + " " + g.read());
        g.close();
        o.p("closed", say(() -> g.read()) + "; " + say(() -> g.available()));
        ByteArrayOutputStream many = new ByteArrayOutputStream();
        for (int i = 0; i < 3000; i++) many.write(b);
        o.p("many empty ones", all(new GZIPInputStream(new ByteArrayInputStream(cat(Arrays.copyOf(many.toByteArray(), b.length * 500), c))), 100).length);
    }

    static final long WHEN = 1700000000123L;
    static void entries(Out o) throws Exception {
        ZipEntry e = new ZipEntry("a/b.txt");
        o.p("new", e.getName() + " " + e.getTime() + " " + e.getSize() + " " + e.getCompressedSize() + " " + e.getCrc() + " " + e.getMethod() + " " + e.getComment() + " " + e.getExtra() + " " + e.isDirectory() + " " + e.getLastModifiedTime() + " " + e.getLastAccessTime() + " " + e + " " + e.hashCode() + " " + new ZipEntry("x/").isDirectory());
        StringBuilder s = new StringBuilder();
        for (long t : new long[] {WHEN, 0, -1, 315532800000L, 315532799999L, 315532801999L, 4354819200000L, 1000000000999L, 1711843200000L}) { e.setTime(t); s.append(e.getTime() - t).append(' ').append(e.getLastModifiedTime()).append(' '); }
        o.p("time", s);
        e.setLastModifiedTime(FileTime.fromMillis(WHEN)).setCreationTime(FileTime.fromMillis(5000)).setLastAccessTime(FileTime.fromMillis(7000));
        e.setSize(5); e.setCompressedSize(4); e.setCrc(3); e.setMethod(0); e.setComment("said"); e.setExtra(new byte[] {9, 9, 1, 0, 7});
        ZipEntry f = new ZipEntry(e), g = (ZipEntry) e.clone();
        for (ZipEntry x : new ZipEntry[] {f, g}) o.p("copy", x.getName() + x.getTime() + " " + x.getSize() + x.getCompressedSize() + x.getCrc() + x.getMethod() + x.getComment() + Arrays.toString(x.getExtra()) + x.getCreationTime() + x.getLastAccessTime() + x.equals(e) + (x.getExtra() == e.getExtra()));
        o.p("wrong", say(() -> { e.setSize(-1); return "?"; }) + "; " + say(() -> { e.setCrc(-1); return "?"; }) + "; " + say(() -> { e.setCrc(1L << 32); return "?"; }) + "; " + say(() -> { e.setMethod(9); return "?"; }) + "; " + say(() -> { e.setExtra(new byte[65536]); return "?"; }) + "; " + kind(() -> new ZipEntry((String) null)) + " " + kind(() -> new ZipEntry(new String(new char[65536]))) + " " + kind(() -> new ZipEntry(new String(new char[65535])).getName().length()));
        // Times in extra data: UT of Unix, and those of Windows.
        ZipEntry u = new ZipEntry("u"), w = new ZipEntry("w");
        u.setExtra(hex("55540d0007" + "00f15365" + "01f15365" + "02f15365"));
        w.setExtra(hex("0a002000" + "00000000" + "01001800" + "00803ed5deb19d01" + "80969800deb19d01" + "0000000000000000"));
        o.p("times", u.getLastModifiedTime() + " " + u.getLastAccessTime() + " " + u.getCreationTime() + " " + u.getTime() + " " + w.getLastModifiedTime() + " " + w.getLastAccessTime() + " " + w.getCreationTime());
    }

    static ZipEntry entry(String name) { ZipEntry e = new ZipEntry(name); e.setTime(WHEN); return e; }
    static byte[] archive() throws IOException {
        ByteArrayOutputStream to = new ByteArrayOutputStream();
        ZipOutputStream z = new ZipOutputStream(to);
        z.setComment("about it all \u00e9");
        z.putNextEntry(entry("folder/")); z.closeEntry();
        z.putNextEntry(entry("folder/text.txt")); z.write(data(1, 5000)); z.closeEntry();
        ZipEntry e = entry("stored.bin"); byte[] b = data(2, 700); CRC32 c = new CRC32(); c.update(b);
        e.setMethod(ZipEntry.STORED); e.setSize(700); e.setCrc(c.getValue()); e.setComment("as it is"); e.setExtra(new byte[] {1, 2, 3, 0, 4, 5, 6});
        z.putNextEntry(e); z.write(b, 0, 300); z.write(b, 300, 400); z.closeEntry();
        z.setLevel(9);
        z.putNextEntry(entry("na\u00efve \u4e2d\u6587.txt")); z.write('x');
        z.putNextEntry(entry("empty")); z.closeEntry(); z.closeEntry();
        ZipEntry t = new ZipEntry("times"); t.setLastModifiedTime(FileTime.fromMillis(WHEN)); t.setLastAccessTime(FileTime.fromMillis(WHEN - 60000)); t.setCreationTime(FileTime.fromMillis(3600000));
        z.putNextEntry(t); z.write(bytes("time")); z.closeEntry();
        z.close(); z.close();
        return to.toByteArray();
    }
    static String line(ZipEntry e, boolean sizes) { return e.getName() + " " + e.getMethod() + " " + e.getTime() + " " + (sizes ? e.getSize() + " " + Long.toHexString(e.getCrc()) + " " : "") + e.getComment() + " " + Arrays.toString(e.getExtra()) + " " + e.isDirectory() + " " + e.getLastModifiedTime() + " " + e.getLastAccessTime() + " " + e.getCreationTime(); }
    static void archive(Out o) throws Exception {
        byte[] b = archive();
        ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(b));
        o.p("before the first", z.read() + " " + z.available());
        for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
            o.p("entry", line(e, false) + " " + z.available());
            if (e.getName().equals("folder/text.txt")) { z.read(); z.skip(10); continue; }
            byte[] c = all(z, 99);
            o.p("contents", sum(c) + " " + z.available() + " " + z.read() + " " + e.getSize() + " " + Long.toHexString(e.getCrc()));
        }
        o.p("behind the last", z.getNextEntry() + " " + z.read() + " " + z.available());
        z.close();
        o.p("closed", say(() -> z.getNextEntry()) + "; " + say(() -> z.read()) + "; " + say(() -> z.available()) + "; " + say(() -> { z.closeEntry(); return "?"; }));
        // From a stream that gives little at a time.
        ZipInputStream y = new ZipInputStream(new ByteArrayInputStream(b) { @Override public synchronized int read(byte[] t, int from, int n) { return super.read(t, from, Math.min(n, 3)); } });
        StringBuilder s = new StringBuilder();
        for (ZipEntry e; (e = y.getNextEntry()) != null; ) s.append(e).append(' ').append(sum(all(y, 1000))).append(' ');
        o.p("in small pieces", s);
    }

    static void refused(Out o) throws Exception {
        ByteArrayOutputStream to = new ByteArrayOutputStream();
        ZipOutputStream z = new ZipOutputStream(to);
        o.p("no entry", say(() -> { z.write(1); return "?"; }));
        z.putNextEntry(entry("a"));
        o.p("twice", say(() -> { z.putNextEntry(entry("a")); return "?"; }));
        ZipEntry e = entry("b"); e.setMethod(ZipEntry.STORED);
        o.p("nothing said", say(() -> { z.putNextEntry(e); return "?"; }));
        e.setSize(3); e.setCompressedSize(4);
        o.p("two sizes", say(() -> { z.putNextEntry(e); return "?"; }));
        e.setCompressedSize(3); e.setCrc(1);
        z.putNextEntry(e);
        o.p("too much", say(() -> { z.write(new byte[4]); return "?"; }));
        ZipOutputStream y = new ZipOutputStream(to);
        ZipEntry f = entry("c"); f.setMethod(ZipEntry.STORED); f.setSize(3); f.setCrc(1);
        y.putNextEntry(f); y.write(new byte[2]);
        o.p("too little", say(() -> { y.closeEntry(); return "?"; }));
        y.write(1);
        o.p("another sum", say(() -> { y.closeEntry(); return "?"; }));
        o.p("arguments", say(() -> { y.setMethod(3); return "?"; }) + "; " + say(() -> { y.setLevel(10); return "?"; }) + "; " + kind(() -> { y.setComment(new String(new char[70000])); return "?"; }) + "; " + kind(() -> { y.write(new byte[3], 2, 2); return "?"; }));
        ZipEntry g = entry("d"); g.setSize(9); g.setCrc(9); g.setCompressedSize(9);
        ZipOutputStream x = new ZipOutputStream(to);
        x.putNextEntry(g); x.write(1);
        o.p("sizes said before", say(() -> { x.closeEntry(); return "?"; }));
        ZipOutputStream none = new ZipOutputStream(to = new ByteArrayOutputStream());
        none.finish(); none.finish(); none.close();
        o.p("empty", to.size() + " " + new ZipInputStream(new ByteArrayInputStream(to.toByteArray())).getNextEntry() + " " + say(() -> { none.putNextEntry(entry("x")); return "?"; }));
    }
    static String walk(byte[] b) {
        StringBuilder s = new StringBuilder();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(b))) { for (ZipEntry e; (e = z.getNextEntry()) != null; ) s.append(e.getName().length()).append(':').append(all(z, 500).length).append(' '); } catch (Throwable t) { s.append(t.getClass().getSimpleName()); }
        return s.toString();
    }
    static void damaged(Out o) throws Exception {
        ByteArrayOutputStream to = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(to)) {
            z.putNextEntry(entry("one")); z.write(bytes("the first of them")); z.closeEntry();
            ZipEntry e = entry("two"); e.setMethod(ZipEntry.STORED); e.setSize(6); CRC32 c = new CRC32(); c.update(bytes("second")); e.setCrc(c.getValue());
            z.putNextEntry(e); z.write(bytes("second")); z.closeEntry();
        }
        byte[] b = to.toByteArray();
        o.p("whole", walk(b));
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < 130; k += 3) s.append(walk(Arrays.copyOf(b, k))).append("; ");
        o.p("cut", s);
        s = new StringBuilder();
        // Not where the packed data lies: what is wrong there is found at different places.
        for (int k = 0; k < 33; k++) if (k < 10 || k > 13) { byte[] x = b.clone(); x[k] ^= 1; s.append(walk(x)).append("; "); }
        o.p("changed", s);
    }

    static void files(Out o) throws Exception {
        File f = File.createTempFile("same", ".zip");
        try {
            try (FileOutputStream w = new FileOutputStream(f)) { w.write(archive()); }
            ZipFile z = new ZipFile(f);
            o.p("file", z.size() + " " + z.getComment() + " " + z.getName().equals(f.getPath()));
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                ZipEntry x = e.nextElement();
                InputStream in = z.getInputStream(x);
                o.p("entry", line(x, true) + " " + in.available() + " " + sum(all(in, 77)) + " " + in.available() + " " + in.read());
            }
            Enumeration<? extends ZipEntry> e = z.entries();
            for (int i = 0; i < 6; i++) e.nextElement();
            o.p("find", kind(() -> e.nextElement()) + " " + z.getEntry("empty") + " " + z.getEntry("folder") + " " + z.getEntry("nothing") + " " + z.getEntry("") + " " + kind(() -> z.getEntry(null)) + " " + z.getInputStream(new ZipEntry("nothing")) + " " + z.getInputStream(new ZipEntry("stored.bin")).skip(650) + " " + z.stream().count());
            InputStream a = z.getInputStream(z.getEntry("folder/text.txt")), b = z.getInputStream(z.getEntry("folder/text.txt"));
            byte[] x = a.readNBytes(1000), y = b.readNBytes(1000);
            o.p("two at a time", Arrays.equals(x, y) + " " + a.skip(100) + " " + a.available() + " " + b.available() + " " + (a.read() == data(1, 5000)[1100]));
            z.close(); z.close();
            o.p("closed", say(() -> z.getEntry("empty")) + "; " + say(() -> z.size()) + "; " + say(() -> z.entries()) + "; " + say(() -> b.readAllBytes().length));
            // Something before the archive, and a comment that looks like an end.
            byte[] all = archive();
            try (FileOutputStream w = new FileOutputStream(f)) { w.write(new byte[1000]); w.write(all); }
            try (ZipFile p = new ZipFile(f)) { o.p("prefix", p.size() + " " + sum(p.getInputStream(p.getEntry("stored.bin")).readAllBytes())); }
            StringBuilder s = new StringBuilder();
            for (int k : new int[] {0, 5, 21, 22, 100, all.length - 1, all.length - 30}) { try (FileOutputStream w = new FileOutputStream(f)) { w.write(all, 0, k); } s.append(say(() -> new ZipFile(f).size()).startsWith("ZipException")).append(' '); }
            o.p("no archive", s + kind(() -> new ZipFile(f, 0)) + " " + (new File(f + ".none").exists() ? "?" : "") + say(() -> { try { return new ZipFile(f + ".none"); } catch (IOException t) { return "not there"; } }));
            try (FileOutputStream w = new FileOutputStream(f)) { w.write(all); }
            ZipFile once = new ZipFile(f, ZipFile.OPEN_READ | ZipFile.OPEN_DELETE);
            o.p("open and deleted", f.exists() + " " + sum(once.getInputStream(once.getEntry("stored.bin")).readAllBytes()));
            once.close();
        } finally { f.delete(); }
    }
}
