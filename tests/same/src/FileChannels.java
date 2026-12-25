package same;

import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.StandardOpenOption;
import java.util.*;

/** Files as channels, and channels as streams. */
class FileChannels {
    static String kind(Out.Part p) { try { return String.valueOf(p.get()); } catch (IndexOutOfBoundsException t) { return "out of bounds"; } catch (Throwable t) { return t.getClass().getName(); } }
    static String at(Buffer b) { return b.position() + "/" + b.limit() + "/" + b.capacity(); }
    static byte[] some(int n) { byte[] b = new byte[n]; for (int i = 0; i < n; i++) b[i] = (byte) (i * 7 + (i >> 8)); return b; }
    static byte[] get(File f) throws IOException { try (FileInputStream i = new FileInputStream(f)) { return i.readAllBytes(); } }
    static void put(File f, byte[] b) throws IOException { try (FileOutputStream o = new FileOutputStream(f)) { o.write(b); } }
    static ByteBuffer of(int... b) { ByteBuffer x = ByteBuffer.allocate(b.length); for (int c : b) x.put((byte) c); x.flip(); return x; }

    static void run(Out o) throws Exception {
        File f = File.createTempFile("same", ".channel"), g = File.createTempFile("same", ".channel");
        try { opened(o, f); moved(o, f); poured(o, f, g); mapped(o, f); locked(o, f); streams(o, f); } finally { f.delete(); g.delete(); }
    }

    static void opened(Out o, File f) throws Exception {
        FileChannel c = FileChannel.open(f.toPath(), StandardOpenOption.READ, StandardOpenOption.WRITE);
        o.p("new", c.isOpen() + " " + c.size() + " " + c.position() + " " + c.read(ByteBuffer.allocate(3)) + " " + c.read(ByteBuffer.allocate(0)));
        o.p("write", c.write(of(1, 2, 3, 4, 5)) + " " + c.position() + " " + c.size() + " " + c.write(of()) + " " + c.position());
        ByteBuffer b = ByteBuffer.allocate(8);
        b.position(1);
        o.p("read", c.read(b) + " " + c.position(1).read(b) + " " + at(b) + Arrays.toString(b.array()) + c.position() + " " + c.read(b));
        b.clear();
        o.p("at a place", c.read(b, 3) + " " + at(b) + " " + c.read(b, 5) + " " + c.read(b, 99) + " " + c.position() + " " + c.write(of(9, 9), 4) + " " + c.size() + " " + c.position() + " " + c.write(of(7), 8) + " " + c.size() + " " + Arrays.toString(get(f)));
        o.p("wrong places", kind(() -> c.read(b, -1)) + " " + kind(() -> c.write(b, -1)) + " " + kind(() -> c.position(-1)) + " " + kind(() -> c.truncate(-1)));
        o.p("fixed buffer", kind(() -> c.read(b.asReadOnlyBuffer())) + " " + c.write(ByteBuffer.wrap(new byte[] {1, 2, 3, 4}, 1, 2).asReadOnlyBuffer()) + " " + kind(() -> c.read((ByteBuffer) null)));
        ByteBuffer d = ByteBuffer.allocateDirect(4); d.put(some(4)).position(1);
        o.p("direct", c.position(0).write(d) + " " + at(d) + " " + c.position(0).read(d) + " " + c.read((ByteBuffer) d.clear()) + d.get(0) + d.get(3) + " " + ByteBuffer.wrap(new byte[] {1, 2, 3, 4, 5, 6}, 2, 3).slice().position());
        ByteBuffer s = ((ByteBuffer) ByteBuffer.wrap(new byte[8]).position(2)).slice();
        o.p("slice", c.position(0).read(s) + Arrays.toString(s.array()));
        o.p("truncate", c.position(9).truncate(20).size() + " " + c.position() + " " + c.truncate(3).size() + " " + c.position() + " " + c.position(50).position() + " " + c.size() + " " + c.read(of(1)) + " " + c.write(of(1)) + " " + c.size());
        c.force(true); c.force(false);
        c.close(); c.close();
        o.p("closed", c.isOpen() + " " + kind(() -> c.read(b)) + " " + kind(() -> c.write(b)) + " " + kind(() -> c.size()) + " " + kind(() -> c.position()) + " " + kind(() -> c.position(1)) + " " + kind(() -> c.truncate(1)) + " " + kind(() -> { c.force(true); return "?"; }) + " " + kind(() -> c.map(FileChannel.MapMode.READ_ONLY, 0, 1)) + " " + kind(() -> c.lock()) + " " + kind(() -> c.read(b, 0)) + " " + kind(() -> c.transferTo(0, 1, c)));
        try (FileChannel r = FileChannel.open(f.toPath())) { o.p("only to read", r.read(of(1)) + " " + kind(() -> r.write(of(1))) + " " + kind(() -> r.write(of(1), 0)) + " " + kind(() -> r.truncate(0)) + " " + kind(() -> r.transferFrom(r, 0, 1)) + " " + kind(() -> r.map(FileChannel.MapMode.READ_WRITE, 0, 1)) + " " + kind(() -> r.lock()) + " " + r.tryLock(0, 1, true).isShared()); }
        try (FileChannel w = FileChannel.open(f.toPath(), StandardOpenOption.WRITE)) { o.p("only to write", w.write(of(1)) + " " + kind(() -> w.read(of(1))) + " " + kind(() -> w.read(of(1), 0)) + " " + kind(() -> w.transferTo(0, 1, w)) + " " + kind(() -> w.map(FileChannel.MapMode.READ_ONLY, 0, 1)) + " " + kind(() -> w.lock(0, 1, true))); }
        try (FileChannel a = FileChannel.open(f.toPath(), StandardOpenOption.APPEND)) { long n = a.size(); a.write(of(5, 6)); o.p("append", (a.size() - n) + " " + (a.position() == a.size()) + " " + (a.position(0).write(of(7))) + " " + get(f)[(int) n + 2] + " " + kind(() -> a.read(of(1)))); }
        o.p("options", kind(() -> FileChannel.open(f.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) + " " + kind(() -> FileChannel.open(f.toPath(), StandardOpenOption.READ, StandardOpenOption.APPEND)) + " " + kind(() -> FileChannel.open(f.toPath(), StandardOpenOption.APPEND, StandardOpenOption.TRUNCATE_EXISTING)) + " " + kind(() -> FileChannel.open(f.toPath(), (StandardOpenOption) null)) + " " + kind(() -> FileChannel.open(new File(f, "x").toPath())) + " " + kind(() -> FileChannel.open(new File(f + "x").toPath())) + " " + kind(() -> FileChannel.open(new File(f + "x").toPath(), StandardOpenOption.CREATE)));
        try (FileChannel t = FileChannel.open(f.toPath(), StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.SYNC)) { o.p("emptied", t.size()); }
        FileChannel h = FileChannel.open(f.toPath());
        Thread.currentThread().interrupt();
        o.p("interrupted", kind(() -> h.read(of(1))) + " " + h.isOpen() + " " + Thread.interrupted());
        File once = new File(f + ".once");
        try (FileChannel t = FileChannel.open(once.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.DELETE_ON_CLOSE)) { t.write(of(1)); }
        o.p("gone after closing", once.exists());
    }

    static void moved(Out o, File f) throws Exception {
        put(f, some(10));
        FileInputStream i = new FileInputStream(f);
        FileChannel c = i.getChannel();
        o.p("shared place", c.position() + " " + i.read() + i.read() + " " + c.position() + " " + c.position(5).position() + " " + i.read() + " " + i.available() + " " + (c == i.getChannel()) + " " + kind(() -> c.write(of(1))));
        c.close();
        o.p("closed with it", kind(() -> i.read()) + " " + i.getFD().valid());
        FileInputStream j = new FileInputStream(f);
        FileChannel e = j.getChannel();
        j.close();
        o.p("the other way", e.isOpen() + " " + kind(() -> e.size()) + " " + kind(() -> new FileInputStream(f) {{ close(); }}.getChannel().isOpen()));
        FileOutputStream w = new FileOutputStream(f, true);
        o.p("at the end", w.getChannel().position() + " " + w.getChannel().write(of(1)) + " " + w.getChannel().size() + " " + kind(() -> w.getChannel().read(of(1))));
        w.close();
        RandomAccessFile r = new RandomAccessFile(f, "rw");
        FileChannel q = r.getChannel();
        r.seek(3);
        ByteBuffer[] v = {ByteBuffer.allocate(2), ByteBuffer.allocate(0), ByteBuffer.allocate(3), ByteBuffer.allocate(9)};
        o.p("scattered", q.position() + " " + q.read(v) + " " + at(v[0]) + at(v[1]) + at(v[2]) + at(v[3]) + Arrays.toString(v[2].array()) + r.getFilePointer() + " " + q.read(v) + " " + q.position(0).read(v, 3, 1) + " " + at(v[3]) + " " + kind(() -> q.read(v, 3, 2)) + " " + kind(() -> q.read(v, -1, 1)) + " " + q.read(v, 0, 0));
        for (ByteBuffer b : v) b.flip();
        o.p("gathered", q.position(0).write(v) + " " + at(v[0]) + at(v[3]) + " " + q.position() + " " + q.write(v) + " " + q.write(v, 1, 2) + " " + kind(() -> q.write(v, 1, 9)) + Arrays.toString(get(f)));
        r.close();
        o.p("closed", q.isOpen());
        RandomAccessFile only = new RandomAccessFile(f, "r");
        o.p("only to read", kind(() -> only.getChannel().write(of(1))) + " " + only.getChannel().size());
        only.close();
    }

    static void poured(Out o, File f, File g) throws Exception {
        put(f, some(200000));
        try (FileChannel a = new FileInputStream(f).getChannel(); FileChannel b = new FileOutputStream(g).getChannel()) {
            long at = 0; while (at < a.size()) at += a.transferTo(at, a.size() - at, b);
            o.p("to", at + " " + a.position() + " " + b.position() + " " + Arrays.equals(get(f), get(g)));
            o.p("odd", a.transferTo(300000, 5, b) + " " + a.transferTo(199999, 50, b) + " " + a.transferTo(0, 0, b) + " " + b.size() + " " + kind(() -> a.transferTo(-1, 1, b)) + " " + kind(() -> a.transferTo(0, -1, b)));
        }
        try (FileChannel a = new FileInputStream(f).getChannel(); FileChannel b = new RandomAccessFile(g, "rw").getChannel()) {
            b.truncate(0);
            long at = 0; for (long k; (k = b.transferFrom(a, at, 70000)) > 0; ) at += k;
            o.p("from", at + " " + a.position() + " " + b.position() + " " + b.size() + " " + Arrays.equals(get(f), get(g)));
            o.p("odd 2", b.transferFrom(a, 0, 10) + " " + kind(() -> b.transferFrom(a, -1, 1)) + " " + kind(() -> b.transferFrom(a, 0, -1)) + " " + a.position(5).position() + " " + b.transferFrom(a, 200000, 10) + " " + b.size() + " " + a.position());
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (FileChannel a = new FileInputStream(f).getChannel()) { o.p("to a stream", a.transferTo(10, 5, Channels.newChannel(out)) + Arrays.toString(out.toByteArray())); }
        try (FileChannel b = new FileOutputStream(g).getChannel()) { o.p("from a stream", b.transferFrom(Channels.newChannel(new ByteArrayInputStream(some(30))), 0, 100) + " " + b.size()); }
        o.p("content", get(g));
    }

    static void mapped(Out o, File f) throws Exception {
        put(f, some(10000));
        try (FileInputStream i = new FileInputStream(f)) {
            MappedByteBuffer m = i.getChannel().map(FileChannel.MapMode.READ_ONLY, 100, 5000);
            o.p("map", at(m) + " " + m.get(0) + m.get(4999) + " " + m.isReadOnly() + m.isDirect() + m.hasArray() + " " + m.order() + " " + m.getInt() + " " + kind(() -> m.put((byte) 1)) + " " + at(m.load()) + " " + at(m.slice()) + " " + m.force().position());
            i.close();
            o.p("stays", m.get(1));
        }
        try (RandomAccessFile r = new RandomAccessFile(f, "rw"); FileChannel c = r.getChannel()) {
            MappedByteBuffer m = c.map(FileChannel.MapMode.READ_WRITE, 9990, 20), p = c.map(FileChannel.MapMode.PRIVATE, 0, 4);
            o.p("longer file", c.size() + " " + at(m) + " " + m.get(9) + m.get(10));
            m.put(0, (byte) 11).put(19, (byte) 12); m.force();
            p.put(0, (byte) 13);
            byte[] b = get(f);
            o.p("written", b[9990] + " " + b[10009] + " " + b[0] + " " + p.get(0) + " " + p.isReadOnly());
            o.p("wrong", kind(() -> c.map(null, 0, 1)) + " " + kind(() -> c.map(FileChannel.MapMode.READ_ONLY, -1, 1)) + " " + kind(() -> c.map(FileChannel.MapMode.READ_ONLY, 0, -1)) + " " + kind(() -> c.map(FileChannel.MapMode.READ_ONLY, 0, 1L << 31)) + " " + at(c.map(FileChannel.MapMode.READ_ONLY, 5, 0)) + " " + FileChannel.MapMode.PRIVATE);
            m.put(1, (byte) 14);
        }
        o.p("after closing", get(f)[9991]);
        try (FileInputStream i = new FileInputStream(f)) { o.p("not longer", kind(() -> i.getChannel().map(FileChannel.MapMode.READ_ONLY, 10000, 100)) + " " + kind(() -> i.getChannel().map(FileChannel.MapMode.PRIVATE, 0, 1))); }
    }

    static void locked(Out o, File f) throws Exception {
        try (RandomAccessFile r = new RandomAccessFile(f, "rw"); FileChannel c = r.getChannel(); FileChannel d = FileChannel.open(f.toPath(), StandardOpenOption.WRITE)) {
            FileLock l = c.lock();
            o.p("lock", l.isValid() + " " + l.isShared() + " " + l.position() + " " + l.size() + " " + (l.channel() == c) + (l.acquiredBy() == c) + " " + l.overlaps(5, 1) + " " + l.toString().endsWith("[0:9223372036854775807 exclusive valid]"));
            o.p("twice", kind(() -> c.lock()) + " " + kind(() -> c.tryLock(5, 1, true)) + " " + kind(() -> d.tryLock()));
            l.release(); l.release();
            o.p("released", l.isValid() + " " + l.toString().endsWith("exclusive invalid]"));
            FileLock a = c.tryLock(0, 10, false), b = c.tryLock(10, 5, true);
            o.p("parts", a.isValid() + " " + b.isShared() + " " + a.overlaps(9, 1) + a.overlaps(10, 1) + b.overlaps(0, 10) + b.overlaps(0, 11) + " " + kind(() -> c.lock(14, 1, true)) + " " + kind(() -> c.lock(9, 1, true)) + " " + c.lock(15, 1, true).isValid());
            o.p("wrong", kind(() -> c.lock(-1, 1, false)) + " " + kind(() -> c.lock(0, -1, false)) + " " + kind(() -> c.lock(Long.MAX_VALUE, 1, false)));
            a.close();
            c.close();
            o.p("closed", a.isValid() + " " + b.isValid() + " " + kind(() -> { b.release(); return "?"; }));
            try (FileLock again = d.tryLock()) { o.p("then the other", again.isValid()); }
        }
    }

    static class Slow implements ReadableByteChannel, WritableByteChannel {
        final ByteArrayOutputStream got = new ByteArrayOutputStream(); int n; boolean open = true;
        @Override public int read(ByteBuffer b) { if (n == 10) return -1; b.put((byte) n++); return 1; }
        @Override public int write(ByteBuffer b) { got.write(b.get()); return 1; }
        @Override public boolean isOpen() { return open; }
        @Override public void close() { open = false; }
    }

    static void streams(Out o, File f) throws Exception {
        Slow s = new Slow();
        InputStream i = Channels.newInputStream(s);
        byte[] b = new byte[4];
        o.p("in", i.read() + " " + i.read(b) + " " + i.read(b, 1, 3) + Arrays.toString(b) + " " + i.available() + " " + i.read(b, 0, 0) + " " + kind(() -> i.read(b, 2, 3)) + " " + i.skip(3) + " " + i.read() + " " + i.readAllBytes().length + " " + i.read() + " " + i.read(b));
        OutputStream w = Channels.newOutputStream(s);
        w.write(5); w.write(new byte[] {6, 7, 8}); w.write(new byte[] {6, 7, 8}, 1, 1); w.write(b, 0, 0);
        o.p("out", Arrays.toString(s.got.toByteArray()) + " " + kind(() -> { w.write(b, 2, 3); return "?"; }));
        i.close();
        o.p("closed", s.open);
        ReadableByteChannel r = Channels.newChannel(new ByteArrayInputStream(some(20)));
        ByteBuffer t = ByteBuffer.allocate(16);
        o.p("channel", r.isOpen() + " " + r.read(t) + " " + r.read(t) + " " + r.read((ByteBuffer) t.clear()) + " " + r.read(t) + " " + at(t));
        r.close();
        o.p("closed 2", r.isOpen() + " " + kind(() -> r.read(t)));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        WritableByteChannel q = Channels.newChannel(out);
        o.p("written", q.write(ByteBuffer.wrap(some(20000), 100, 10000)) + " " + out.size() + " " + out.toByteArray()[0] + " " + q.write(ByteBuffer.allocateDirect(3)));
        q.close();
        o.p("closed 3", kind(() -> q.write(of(1))));
        o.p("null", kind(() -> Channels.newInputStream((ReadableByteChannel) null)) + " " + kind(() -> Channels.newChannel((OutputStream) null)));
        put(f, some(50));
        try (InputStream x = Channels.newInputStream(FileChannel.open(f.toPath()))) { o.p("of a file", x.available() + " " + x.skip(10) + " " + x.available() + " " + x.read() + " " + x.skip(100) + " " + x.read() + " " + x.skip(-5) + " " + x.read()); }
        o.p("the file itself", Channels.newChannel(new FileInputStream(f)) instanceof FileChannel);
        try (Writer x = Channels.newWriter(new FileOutputStream(f).getChannel(), "UTF-8")) { x.write("gr\u00fc\u00dfe\nzwei"); }
        try (Reader x = Channels.newReader(new FileInputStream(f).getChannel(), "UTF-8")) { char[] c = new char[20]; o.p("reader", new String(c, 0, x.read(c))); }
    }
}
