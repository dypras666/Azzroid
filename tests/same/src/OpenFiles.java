package same;

import java.io.*;
import java.net.URI;
import java.util.*;

/** Files by name, as streams, and with places to go to. */
class OpenFiles {
    /** An empty folder for a check. The name of the folder for temporary files is not known everywhere. */
    static File folder(String name) throws IOException {
        File f = new File(System.getProperty("java.io.tmpdir", "/data/data/id.azzura.test.same/cache"), "same-" + name);
        remove(f);
        if (!f.mkdirs()) throw new IOException("no folder " + f);
        return f;
    }
    static void remove(File f) { File[] in = f.listFiles(); if (in != null) for (File x : in) remove(x); f.delete(); }
    static byte[] some(int n) { byte[] b = new byte[n]; for (int i = 0; i < n; i++) b[i] = (byte) (i * 7 + (i >> 8)); return b; }
    static void put(File f, byte[] b) throws IOException { try (FileOutputStream o = new FileOutputStream(f)) { o.write(b); } }
    static byte[] get(File f) throws IOException { try (FileInputStream i = new FileInputStream(f)) { return i.readAllBytes(); } }
    /** Only what kind of exception it is: Android has other words for many, and one kind more for places outside of an array. */
    static String kind(Out.Part p) { try { return String.valueOf(p.get()); } catch (IndexOutOfBoundsException t) { return "out of bounds"; } catch (Throwable t) { return t.getClass().getName(); } }

    static void run(Out o) throws Exception {
        names(o);
        File d = folder("files");
        try { things(o, d); streams(o, d); places(o, d); uris(o, d); } finally { remove(d); }
    }

    static void names(Out o) throws Exception {
        for (String s : new String[] {"", "/", "//", "a", "a/", "/a", "a//b", "//a///b//", "a/b/c.txt", ".", "..", "./a", "a/../b", "/a/./b", " ", "a/b/", ".hidden", "x/.y"}) {
            File f = new File(s);
            o.p("'" + s + "'", f + "|" + f.getPath() + "|" + f.getName() + "|" + f.getParent() + "|" + f.getParentFile() + "|" + f.isAbsolute() + "|" + f.isHidden() + "|" + f.hashCode());
        }
        for (String s : new String[] {"/", "/a", "/a/b/", "/a/../b"}) o.p("whole " + s, new File(s).getAbsolutePath() + " " + new File(s).getAbsoluteFile());
        String[][] two = {{"a", "b"}, {"a/", "/b"}, {"/", "b"}, {null, "b"}, {"a", ""}, {"a", "/"}, {"/", ""}, {"/", "/"}, {null, "/x/"}, {"a", "../b"}};
        for (String[] t : two) {
            o.p(Arrays.toString(t), new File(t[0], t[1]));
            o.p("by file", new File(t[0] == null ? null : new File(t[0]), t[1]));
        }
        o.p("null", kind(() -> new File((String) null)) + " " + kind(() -> new File("a", null)) + " " + kind(() -> new File((File) null, null)));
        o.p("compare", new File("a").compareTo(new File("b")) + " " + new File("b").compareTo(new File("a")) + " " + new File("a").equals(new File("a/")) + " " + new File("a").equals("a") + " " + new File("a").equals(null) + " " + (new File("ab").compareTo(new File("a")) > 0));
        o.p("signs", File.separator + File.separatorChar + File.pathSeparator + File.pathSeparatorChar);
        o.p("roots", File.listRoots());
        o.p("as path", new File("a//b/").toPath() + " " + new File("a//b/").toPath().toFile().equals(new File("a/b")));
        o.p("in a map", new HashSet<>(Arrays.asList(new File("a"), new File("a/"), new File("b"))).size());
    }

    static void uris(Out o, File d) throws Exception {
        for (String s : new String[] {"file:/a/b", "file:/a/b/", "file:///x%20y", "file:/", "http://a/b", "a/b", "file:a", "file://host/x", "file:/a?q", "file:/a#f", "FILE:/a", "file:///"}) o.t("uri " + s, () -> new File(new URI(s)));
        o.p("to uri", new File("/nowhere/a b").toURI() + " " + new File("/nowhere/a b").toURI().getPath() + " " + new File("/nowhere/%41é").toURI().getRawPath().startsWith("/nowhere/%2541"));
        o.p("round", new File(new File("/nowhere/a b#c?d").toURI()));
        o.p("url", new File("/nowhere/x").toURI().toURL() + " " + new File("/nowhere/x").toURL().getProtocol() + " " + new File("/nowhere/x").toURL().getFile());
        File sub = new File(d, "sub"); sub.mkdir();
        o.p("folder as uri", sub.toURI().toString().endsWith("/same-files/sub/") + " " + sub.toURL().toString().endsWith("/same-files/sub/") + " " + new File(sub.toURI()).equals(sub));
    }

    static void things(Out o, File d) throws Exception {
        File a = new File(d, "a"), sub = new File(d, "sub"), deep = new File(d, "x/y/z"), no = new File(d, "no/such");
        o.p("nothing", a.exists() + " " + a.isFile() + " " + a.isDirectory() + " " + a.length() + " " + a.lastModified() + " " + a.canRead() + a.canWrite() + a.canExecute() + " " + a.delete() + " " + a.list() + " " + a.listFiles() + " " + a.renameTo(new File(d, "b")) + " " + a.setLastModified(5) + " " + a.setReadOnly() + a.getTotalSpace() + a.getUsableSpace() + a.getFreeSpace());
        o.p("made", a.createNewFile() + " " + a.createNewFile() + " " + a.exists() + a.isFile() + a.isDirectory() + a.length() + " " + a.canRead() + a.canWrite() + a.canExecute());
        o.t("not made", () -> no.createNewFile());
        o.t("empty name", () -> new File("").createNewFile() + " " + new File("").exists());
        o.p("empty name is nothing", new File("").isDirectory() + " " + new File("").list() + " " + new File("").mkdir() + " " + new File("").delete());
        o.p("folder", sub.mkdir() + " " + sub.mkdir() + " " + sub.mkdirs() + " " + sub.isDirectory() + sub.isFile() + " " + sub.list().length + " " + a.mkdir() + " " + a.mkdirs());
        o.p("deep", deep.mkdir() + " " + deep.mkdirs() + " " + deep.mkdirs() + " " + deep.isDirectory() + " " + new File(a, "under").mkdirs() + " " + new File(d, "x/../q/./r").mkdirs() + " " + new File(d, "q/r").isDirectory());
        o.p("not empty", new File(d, "x").delete() + " " + deep.delete() + " " + deep.exists());
        put(new File(sub, "2"), some(2)); put(new File(sub, "1"), some(1)); put(new File(sub, "three.txt"), some(3)); new File(sub, "dir").mkdir();
        String[] l = sub.list(); Arrays.sort(l);
        o.p("list", l);
        l = sub.list((dir, n) -> dir == sub && n.length() == 1); Arrays.sort(l);
        o.p("some", l);
        File[] f = sub.listFiles((FileFilter) File::isDirectory);
        o.p("folders", f.length + " " + f[0].getName() + " " + f[0].getParentFile().equals(sub));
        f = sub.listFiles((dir, n) -> n.endsWith(".txt"));
        o.p("texts", f.length + " " + f[0].getName() + " " + f[0].length());
        o.p("all", sub.listFiles().length + " " + sub.listFiles((FilenameFilter) null).length + " " + sub.listFiles((FileFilter) null).length + " " + sub.list(null).length + " " + a.list((x, y) -> true) + " " + a.listFiles((FileFilter) x -> true));
        File b = new File(d, "b");
        put(a, some(10));
        o.p("rename", a.renameTo(b) + " " + a.exists() + " " + b.length() + " " + b.renameTo(new File(d, "no/b")) + " " + b.renameTo(new File(sub, "1")) + " " + b.exists() + " " + new File(sub, "1").length() + " " + new File(d, "x").renameTo(new File(d, "w")) + " " + new File(d, "w/y").isDirectory());
        o.p("onto a folder", new File(sub, "2").renameTo(new File(d, "w")) + " " + new File(d, "w").renameTo(new File(sub, "2")));
        File t = new File(sub, "2");
        o.p("time", t.setLastModified(1234567890000L) + " " + t.lastModified() + " " + t.setLastModified(0) + " " + t.lastModified() + " " + t.length());
        o.t("bad time", () -> t.setLastModified(-1));
        o.p("read only", t.setReadOnly() + " " + t.canWrite() + " " + t.canRead() + " " + kind(() -> new FileOutputStream(t)) + " " + t.setWritable(true) + " " + t.canWrite());
        o.p("rights", t.setExecutable(true) + " " + t.canExecute() + " " + t.setExecutable(false) + " " + t.canExecute() + " " + t.setReadable(false) + " " + t.canRead() + " " + kind(() -> new FileInputStream(t)) + " " + t.setReadable(true, false) + " " + t.canRead());
        o.p("whole names", new File(d, "sub/../sub/./2").getCanonicalFile().equals(t.getCanonicalFile()) + " " + new File(d, "sub/../sub/./2").equals(t) + " " + new File("/../..").getCanonicalPath() + " " + new File("/nowhere/./a/../b/").getCanonicalPath());
        o.p("same content through dots", new File(d, "sub/../sub/./2").length());
        File tmp = File.createTempFile("abc", ".x", d), tmp2 = File.createTempFile("abc", null, d), tmp3 = File.createTempFile("abc", "");
        o.p("temporary", tmp.exists() + " " + tmp.getName().startsWith("abc") + tmp.getName().endsWith(".x") + " " + tmp2.getName().endsWith(".tmp") + " " + tmp.equals(tmp2) + " " + tmp.length() + " " + tmp.getParentFile().equals(d) + " " + tmp3.exists() + tmp3.delete());
        o.t("short prefix", () -> File.createTempFile("ab", ".x", d));
        o.p("no folder", kind(() -> File.createTempFile("abc", ".x", no)));
        o.p("prefix with a path", kind(() -> File.createTempFile("../../abc", ".x", d).getParentFile().equals(d)) + " " + kind(() -> File.createTempFile("abc", "/../x", d)));
        o.p("space", (d.getTotalSpace() > 0) + " " + (d.getFreeSpace() > 0) + " " + (d.getUsableSpace() > 0) + " " + (d.getUsableSpace() <= d.getTotalSpace()));
        o.p("zero in a name", new File(d, "a\0b").exists() + " " + new File(d, "a\0b").mkdir() + " " + new File(d, "a\0b").delete() + " " + new File(d, "a\0b").list() + " " + kind(() -> new FileInputStream(new File(d, "a\0b"))) + " " + kind(() -> new File(d, "a\0b").createNewFile()) + " " + kind(() -> new File(d, "a\0b").getCanonicalPath()));
        o.t("text of that", () -> new FileInputStream("a\0b"));
        File odd = new File(d, "\u00e4 \u4e2d\u6587 \ud83d\ude00.txt");
        put(odd, some(4));
        o.p("odd name", odd.exists() + " " + odd.length() + " " + Arrays.asList(d.list()).contains("\u4e2d") + " " + odd.delete());
    }

    static void streams(Out o, File d) throws Exception {
        File f = new File(d, "s"), no = new File(d, "no/s"), none = new File(d, "none");
        FileOutputStream w = new FileOutputStream(f);
        w.write(65); w.write(new byte[] {66, 67}); w.write(new byte[] {1, 68, 69, 2}, 1, 2); w.write(new byte[0]); w.write(0x146); w.flush();
        o.p("length while open", f.length() + " " + w.getFD().valid());
        w.getFD().sync();
        FileDescriptor fd = w.getFD();
        w.close(); w.close();
        o.p("closed", fd.valid());
        o.t("write after", () -> { w.write(1); return "?"; });
        o.t("write after 2", () -> { w.write(new byte[1]); return "?"; });
        o.t("write nothing after", () -> { w.write(new byte[0]); return "well"; });
        o.p("content", new String(get(f), "US-ASCII"));
        for (int[] x : new int[][] {{-1, 1}, {0, -1}, {0, 5}, {5, 0}, {4, 0}, {Integer.MAX_VALUE, 1}, {1, Integer.MAX_VALUE}}) o.p("write " + x[0] + " " + x[1], kind(() -> { try (FileOutputStream q = new FileOutputStream(new File(d, "qq"))) { q.write(new byte[4], x[0], x[1]); } return "well"; }));
        try (FileOutputStream q = new FileOutputStream(f, true)) { q.write("gh".getBytes()); }
        try (FileOutputStream q = new FileOutputStream(f.getPath(), true)) { q.write("ij".getBytes()); }
        o.p("longer", new String(get(f), "US-ASCII"));
        try (FileOutputStream q = new FileOutputStream(f, false)) { q.write("new".getBytes()); }
        o.p("new", new String(get(f), "US-ASCII"));
        o.p("not there", kind(() -> new FileInputStream(none)) + " " + kind(() -> new FileInputStream(no)) + " " + kind(() -> new FileOutputStream(no)) + " " + kind(() -> new FileInputStream(d)) + " " + kind(() -> new FileOutputStream(d)) + " " + kind(() -> new FileInputStream((String) null)) + " " + kind(() -> new FileInputStream((File) null)) + " " + kind(() -> new FileInputStream((FileDescriptor) null)) + " " + kind(() -> new FileInputStream("")) + " " + none.exists());

        put(f, some(100));
        FileInputStream i = new FileInputStream(f.getPath());
        byte[] b = new byte[10];
        o.p("one", i.read() + " " + i.read() + " " + i.available());
        o.p("ten", i.read(b) + Arrays.toString(b));
        o.p("three", i.read(b, 4, 3) + Arrays.toString(b) + i.available());
        o.p("nothing", i.read(b, 0, 0) + " " + i.read(new byte[0]) + " " + i.read(b, 10, 0));
        o.p("skip", i.skip(5) + " " + i.read() + " " + i.skip(0) + " " + i.skip(-3) + " " + i.read() + " " + i.skip(1000) + " " + i.read() + " " + i.available() + " " + i.read(b) + " " + i.read(b, 0, 0) + " " + i.skip(-1019) + " " + i.read());
        o.p("skip to before the beginning", kind(() -> i.skip(-1000)) + " " + i.read());
        for (int[] x : new int[][] {{-1, 1}, {0, -1}, {0, 11}, {11, 0}, {10, 1}, {Integer.MAX_VALUE, 1}, {1, Integer.MAX_VALUE}}) o.p("read " + x[0] + " " + x[1], kind(() -> i.read(b, x[0], x[1])));
        o.p("null", kind(() -> i.read(null)) + " " + kind(() -> i.read(null, 0, 1)));
        o.p("mark", i.markSupported() + " " + kind(() -> { i.reset(); return "?"; }));
        o.p("rest", i.readNBytes(7).length + " " + i.readAllBytes().length + " " + i.readAllBytes().length + " " + i.readNBytes(new byte[5], 1, 3) + " " + i.read() + " " + kind(() -> i.readNBytes(-1)));
        FileInputStream same = new FileInputStream(i.getFD());
        i.skip(-50);
        o.p("same place", same.read() + " " + i.read() + " " + same.read());
        i.close(); i.close();
        o.p("closed", i.getFD().valid() + " " + same.getFD().valid());
        o.t("read after", () -> i.read()); o.t("read after 2", () -> i.read(b)); o.t("available after", () -> i.available()); o.t("skip after", () -> i.skip(1));
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        try (FileInputStream q = new FileInputStream(f)) { q.skip(90); o.p("transfer", q.transferTo(all) + " " + Arrays.toString(all.toByteArray())); }
        try (FileInputStream q = new FileInputStream(f); BufferedInputStream s = new BufferedInputStream(q)) { int sum = 0, n = 0; for (int c; (c = s.read()) >= 0; n++) sum += c; o.p("buffered", n + " " + sum); }
        try (FileInputStream q = new FileInputStream(f); DataInputStream s = new DataInputStream(q)) { o.p("data", s.readInt() + " " + s.readUnsignedByte() + " " + s.available()); }
        // A file that is deleted stays as long as it is open.
        FileInputStream gone = new FileInputStream(f);
        o.p("deleted while open", f.delete() + " " + gone.read() + gone.read() + " " + f.exists() + " " + gone.available());
        gone.close();
        // Written and read at the same time.
        try (FileOutputStream x = new FileOutputStream(f); FileInputStream y = new FileInputStream(f)) {
            o.p("empty", y.read() + " " + y.available());
            x.write(some(5));
            o.p("then", y.available() + " " + y.read(b) + " " + y.read());
            x.write(9);
            o.p("more", y.read() + " " + y.read());
        }
        class Loud extends FileInputStream { int n; Loud(File f) throws IOException { super(f); } @Override public int read() throws IOException { n++; return super.read(); } @Override public void close() throws IOException { n += 100; super.close(); } }
        Loud loud = new Loud(f);
        try (Loud q = loud) { q.read(); q.read(new byte[3]); q.read(); }
        o.p("subclass", loud.n);
        class Upper extends FileOutputStream { Upper(File f) throws IOException { super(f); } @Override public void write(int c) throws IOException { super.write(new byte[] {(byte) Character.toUpperCase(c)}, 0, 1); } @Override public void write(byte[] b) throws IOException { write(b, 0, b.length); } @Override public void write(byte[] b, int from, int n) throws IOException { for (int k = 0; k < n; k++) write(b[from + k]); } }
        try (Upper q = new Upper(f)) { q.write('a'); q.write("bcd".getBytes()); q.write("xefx".getBytes(), 1, 2); }
        o.p("upper", new String(get(f)));
    }

    static void places(Out o, File d) throws Exception {
        File f = new File(d, "r"), none = new File(d, "none");
        o.t("mode", () -> new RandomAccessFile(f, "w"));
        o.t("mode 2", () -> new RandomAccessFile(f, ""));
        o.p("no mode", kind(() -> new RandomAccessFile(f, null)));
        o.p("not there", kind(() -> new RandomAccessFile(none, "r")) + " " + none.exists() + " " + kind(() -> new RandomAccessFile(d, "r")) + " " + kind(() -> new RandomAccessFile(d, "rw")) + " " + kind(() -> new RandomAccessFile(new File(d, "no/x"), "rw")));
        RandomAccessFile r = new RandomAccessFile(f, "rw");
        o.p("new", r.length() + " " + r.getFilePointer() + " " + r.read() + " " + r.read(new byte[3]) + " " + r.getFD().valid() + " " + (r.getChannel() == r.getChannel()));
        r.writeBoolean(true); r.writeByte(300); r.writeShort(-2); r.writeChar('\u4e2d'); r.writeInt(0x12345678); r.writeLong(-5); r.writeFloat(1.5f); r.writeDouble(-Math.PI); r.writeBytes("ab\u00e9\u4e2d"); r.writeChars("x\u00e9"); r.writeUTF("a\0\u00e9\u4e2d\ud83d\ude00"); r.writeUTF(""); r.write(7); r.write(new byte[] {1, 2, 3}); r.write(new byte[] {1, 2, 3}, 1, 1);
        long end = r.getFilePointer();
        o.p("end", end + " " + r.length());
        o.p("bytes", get(f));
        r.seek(0);
        o.p("back", r.readBoolean() + " " + r.readByte() + " " + r.readShort() + " " + (int) r.readChar() + " " + r.readInt() + " " + r.readLong() + " " + r.readFloat() + " " + r.readDouble());
        byte[] b = new byte[4];
        r.readFully(b);
        o.p("text", Arrays.toString(b) + " " + r.readChar() + (int) r.readChar() + " " + r.readUTF() + "|" + r.readUTF() + "|" + r.readUnsignedByte() + " " + r.read(b) + Arrays.toString(b) + " " + r.read(b));
        r.seek(2);
        o.p("without sign", r.readUnsignedShort() + " " + r.getFilePointer());
        r.seek(end - 2);
        o.p("short", kind(() -> r.readInt()) + " " + r.getFilePointer());
        r.seek(end - 1);
        o.p("short 2", kind(() -> { r.readFully(new byte[2]); return "?"; }) + " " + r.getFilePointer() + " " + kind(() -> r.readByte()) + " " + kind(() -> r.readBoolean()) + " " + kind(() -> r.readUTF()) + " " + kind(() -> { r.readFully(new byte[0]); return "well"; }));
        o.p("before the beginning", kind(() -> { r.seek(-1); return "?"; }));
        r.seek(end + 5);
        o.p("after the end", r.getFilePointer() + " " + r.length() + " " + r.read() + " " + r.skipBytes(3));
        r.write(1);
        o.p("with a gap", r.length() + " " + Arrays.toString(Arrays.copyOfRange(get(f), (int) end - 1, (int) end + 6)));
        r.seek(0);
        o.p("skip", r.skipBytes(5) + " " + r.getFilePointer() + " " + r.skipBytes(-5) + " " + r.skipBytes(0) + " " + r.skipBytes(1000000) + " " + (r.getFilePointer() == r.length()));
        r.setLength(10);
        o.p("shorter", r.length() + " " + r.getFilePointer());
        r.seek(3); r.setLength(20);
        o.p("longer", r.length() + " " + r.getFilePointer() + " " + Arrays.toString(get(f)));
        o.p("bad length", kind(() -> { r.setLength(-1); return "?"; }).startsWith("java."));
        for (int[] x : new int[][] {{-1, 1}, {0, -1}, {0, 5}, {5, 0}, {4, 1}}) o.p("range " + x[0] + " " + x[1], kind(() -> r.read(b, x[0], x[1])) + " " + kind(() -> { r.write(b, x[0], x[1]); return "?"; }));
        r.setLength(0);
        r.writeBytes("one\ntwo\r\nthree\rfour\n\n\r\n\u00e9nd");
        r.seek(0);
        StringBuilder s = new StringBuilder();
        for (String l; (l = r.readLine()) != null; ) s.append('[').append(l).append(']');
        o.p("lines", s);
        r.setLength(0);
        r.writeBytes("x\r");
        r.seek(0);
        o.p("last line", r.readLine() + "|" + r.readLine() + "|" + r.getFilePointer());
        o.p("too long", kind(() -> { r.writeUTF(new String(new char[65536]).replace('\0', 'x')); return "?"; }) + " " + r.length());
        char[] long1 = new char[21845]; Arrays.fill(long1, '\u4e2d');
        r.seek(0); r.writeUTF(new String(long1)); r.seek(0);
        o.p("longest", r.length() + " " + r.readUTF().equals(new String(long1)));
        r.seek(0); r.write(new byte[] {0, 2, (byte) 0xc3, 0x28}); r.seek(0);
        o.p("bad text", kind(() -> r.readUTF()));
        r.close(); r.close();
        o.p("closed", r.getFD().valid() + " " + kind(() -> r.read()) + " " + kind(() -> r.length()) + " " + kind(() -> { r.seek(0); return "?"; }) + " " + kind(() -> { r.write(1); return "?"; }) + " " + kind(() -> r.getFilePointer()) + " " + kind(() -> r.readLine()));
        try (RandomAccessFile q = new RandomAccessFile(f, "r")) {
            o.p("only to read", kind(() -> { q.write(1); return "?"; }) + " " + kind(() -> { q.write(new byte[3]); return "?"; }) + " " + kind(() -> { q.setLength(1); return "?"; }) + " " + q.read());
        }
        for (String m : new String[] {"rws", "rwd"}) try (RandomAccessFile q = new RandomAccessFile(f.getPath(), m)) { q.seek(1); q.write(50); q.seek(1); o.p(m, q.read()); }
        class Own extends RandomAccessFile { Own(File f) throws IOException { super(f, "rw"); } @Override public int read() throws IOException { int c = super.read(); return c < 0 ? c : c ^ 1; } @Override public void write(int c) throws IOException { super.write(c ^ 1); } }
        try (Own q = new Own(f)) {
            q.setLength(0); q.writeInt(0x01020304); q.writeLong(5); q.writeShort(6); q.writeDouble(0.5); q.writeByte(7); q.writeBoolean(true); q.writeChar('x'); q.writeFloat(2);
            q.seek(0);
            o.p("own", q.readInt() + " " + q.readLong() + " " + q.readShort() + " " + q.readDouble() + " " + q.readByte() + " " + q.readBoolean() + " " + q.readChar() + " " + q.readFloat() + " " + kind(() -> q.readInt()) + " " + q.length());
        }
        // Two that are open do not share their places.
        try (RandomAccessFile x = new RandomAccessFile(f, "rw"); RandomAccessFile y = new RandomAccessFile(f, "r")) { x.write(new byte[] {5, 6, 7}); o.p("two", y.read() + " " + y.read() + " " + x.getFilePointer() + " " + y.getFilePointer()); }
    }
}
