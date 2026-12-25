package java.util.zip;

import android.system.ErrnoException;
import azz.Fd;
import azz.Files;
import azz.Zlib;
import java.io.Closeable;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.NoSuchElementException;
import java.util.stream.Stream;

/** A ZIP file that is read here and there. Its directory is read when it is opened, contents only when somebody wants them. */
public class ZipFile implements Closeable {
    public static final int OPEN_READ = 1, OPEN_DELETE = 4;

    private final String path;
    private final Charset names;
    private final FileDescriptor fd;
    private final int count;
    private boolean closed;

    public ZipFile(String path) throws IOException { this(new File(path), OPEN_READ); }
    public ZipFile(String path, Charset names) throws IOException { this(new File(path), OPEN_READ, names); }
    public ZipFile(File f) throws ZipException, IOException { this(f, OPEN_READ); }
    public ZipFile(File f, Charset names) throws IOException { this(f, OPEN_READ, names); }
    public ZipFile(File f, int mode) throws IOException { this(f, mode, StandardCharsets.UTF_8); }
    public ZipFile(File f, int mode, Charset names) throws IOException {
        if (mode != OPEN_READ && mode != (OPEN_READ | OPEN_DELETE)) throw new IllegalArgumentException("Illegal mode: 0x" + Integer.toHexString(mode));
        if (names == null) throw new NullPointerException("charset is null");
        path = f.getPath();
        this.names = names;
        long size = f.length();
        if (size < 22) { if (size == 0 && !f.exists()) throw new FileNotFoundException("File doesn't exist: " + f); throw new ZipException("File too short to be a zip file: " + size); }
        try { fd = Files.open(f.getAbsolutePath(), Files.READ); } catch (ErrnoException e) { throw new FileNotFoundException(f + ": " + e.getMessage()); }
        // The name goes, the file stays until it is closed.
        if (mode != OPEN_READ) f.delete();
        try { count = Zlib.index(this, fd); } catch (Throwable e) { Fd.close(fd); throw e; }
    }

    private void check() { if (closed) throw new IllegalStateException("zip file closed"); }
    private int find(String name) {
        int n = Zlib.find(this, name.getBytes(StandardCharsets.UTF_8));
        return n < 0 && !names.equals(StandardCharsets.UTF_8) ? Zlib.find(this, name.getBytes(names)) : n;
    }
    private String text(int n, int what, boolean modern) {
        byte[] b = Zlib.part(this, n, what);
        return b == null ? null : new String(b, modern ? StandardCharsets.UTF_8 : names);
    }
    private ZipEntry entry(int n) {
        long[] v = new long[7];
        Zlib.facts(this, n, v);
        boolean modern = (v[0] & 0x800) != 0;
        String name = text(n, Zlib.NAME, modern);
        ZipEntry e = new ZipEntry(name == null ? "" : name);
        e.flags = (int) v[0]; e.method = (int) v[1]; e.setDos(v[2]); e.crc = v[3]; e.packed = v[4]; e.size = v[5];
        e.extra = Zlib.part(this, n, Zlib.EXTRA);
        if (e.extra != null) e.look(e.extra, false);
        e.comment = text(n, Zlib.COMMENT, modern);
        return e;
    }

    public ZipEntry getEntry(String name) {
        if (name == null) throw new NullPointerException("name");
        check();
        int n = find(name);
        // A folder is also found without its slash.
        if (n < 0) n = find(name + "/");
        return n < 0 ? null : entry(n);
    }
    public InputStream getInputStream(ZipEntry entry) throws IOException {
        if (entry == null) throw new NullPointerException("entry");
        check();
        int n = find(entry.name);
        if (n < 0) return null;
        long[] v = new long[7];
        Zlib.facts(this, n, v);
        // What lies before the contents is said there once more, and its size may be another one.
        byte[] b = new byte[30];
        for (int k = 0, i; k < 30; k += i) if ((i = Files.read(fd, b, k, 30 - k, Math.max(v[6], 0) + k)) < 0) throw new ZipException("ZipFile invalid LOC header (bad signature)");
        if (v[6] < 0 || ZipEntry.number(b, 0, 4) != 0x04034b50) throw new ZipException("ZipFile invalid LOC header (bad signature)");
        InputStream in = new Part(v[6] + 30 + ZipEntry.number(b, 26, 2) + ZipEntry.number(b, 28, 2), v[4]);
        if (v[1] == ZipEntry.STORED) return in;
        if (v[1] == ZipEntry.DEFLATED) return new Contents(in, v[5], (int) Math.max(512, Math.min(v[4], 16384)));
        throw new ZipException("invalid compression method");
    }

    public String getName() { return path; }
    public String getComment() { check(); return text(-1, Zlib.COMMENT, false); }
    public int size() { check(); return count; }
    @Override public String toString() { return path + "@" + Integer.toHexString(System.identityHashCode(this)); }

    private final class Entries implements Enumeration<ZipEntry> {
        private int next;
        @Override public boolean hasMoreElements() { check(); return next < count; }
        @Override public ZipEntry nextElement() { check(); if (next >= count) throw new NoSuchElementException(); return entry(next++); }
    }
    public Enumeration<? extends ZipEntry> entries() { check(); return new Entries(); }
    public Stream<? extends ZipEntry> stream() {
        check();
        ArrayList<ZipEntry> all = new ArrayList<>(count);
        for (int i = 0; i < count; i++) all.add(entry(i));
        return all.stream();
    }

    @Override public void close() throws IOException { if (!closed) { closed = true; Fd.close(fd); } }

    /** Bytes of the file as they are. */
    private final class Part extends InputStream {
        private long at, left;
        Part(long at, long left) { this.at = at; this.left = Math.max(left, 0); }
        @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 255; }
        @Override public int read(byte[] b, int from, int n) throws IOException {
            if (closed) throw new IOException("ZipFile closed");
            InflaterInputStream.check(b, from, n);
            if (n == 0) return 0;
            if (left == 0 || (n = Files.read(fd, b, from, (int) Math.min(n, left), at)) < 0) return -1;
            at += n; left -= n;
            return n;
        }
        @Override public long skip(long n) { n = Math.max(0, Math.min(n, left)); at += n; left -= n; return n; }
        @Override public int available() { return (int) Math.min(left, Integer.MAX_VALUE); }
        @Override public void close() { left = 0; }
    }
    private final class Contents extends InflaterInputStream {
        private final long size;
        private boolean over;
        Contents(InputStream in, long size, int buffer) { super(in, new Inflater(true), buffer); own = true; this.size = size; }
        @Override public int read(byte[] b, int from, int n) throws IOException { if (closed) throw new IOException("Stream closed"); return super.read(b, from, n); }
        @Override public int available() { return over ? 0 : (int) Math.max(0, Math.min(size - inf.getBytesWritten(), Integer.MAX_VALUE)); }
        @Override public void close() throws IOException { over = true; super.close(); }
    }
}
