package java.util.zip;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** Reads the files in a ZIP file one after another, without knowing its directory. */
public class ZipInputStream extends InflaterInputStream {
    private final Charset names;
    private final CRC32 crc = new CRC32();
    private ZipEntry entry;
    /** Where in `buf` that begins which nobody has taken, and what is still to come of a stored file. */
    private int at;
    private long left;
    private boolean closed, over;

    public ZipInputStream(InputStream in) { this(in, StandardCharsets.UTF_8); }
    public ZipInputStream(InputStream in, Charset names) {
        super(in, new Inflater(true), 512);
        own = true;
        if (names == null) throw new NullPointerException("charset is null");
        this.names = names;
    }

    private void check() throws IOException { if (closed) throw new IOException("Stream closed"); }
    private int next(byte[] b, int from, int n) throws IOException {
        if (at >= len) return in.read(b, from, n);
        n = Math.min(n, len - at);
        System.arraycopy(buf, at, b, from, n);
        at += n;
        return n;
    }
    private byte[] next(int n) throws IOException {
        byte[] b = new byte[n];
        for (int from = 0, k; from < n; from += k) if ((k = next(b, from, n - from)) < 0) throw new EOFException();
        return b;
    }

    public ZipEntry getNextEntry() throws IOException {
        check();
        if (entry != null) closeEntry();
        crc.reset();
        byte[] b;
        try { b = next(30); } catch (EOFException e) { return null; }
        // After the last file comes the directory.
        if (ZipEntry.number(b, 0, 4) != 0x04034b50) return null;
        int flags = (int) ZipEntry.number(b, 6, 2);
        ZipEntry e = createZipEntry(new String(next((int) ZipEntry.number(b, 26, 2)), (flags & 0x800) != 0 ? StandardCharsets.UTF_8 : names));
        if ((flags & 1) != 0) throw new ZipException("encrypted ZIP entry not supported");
        e.flags = flags;
        e.method = (int) ZipEntry.number(b, 8, 2);
        e.setDos(ZipEntry.number(b, 10, 4));
        if ((flags & 8) == 0) {
            e.crc = ZipEntry.number(b, 14, 4); e.packed = ZipEntry.number(b, 18, 4); e.size = ZipEntry.number(b, 22, 4);
        } else if (e.method != ZipEntry.DEFLATED) throw new ZipException("only DEFLATED entries can have EXT descriptor");
        int n = (int) ZipEntry.number(b, 28, 2);
        if (n > 0) { e.extra = next(n); e.look(e.extra, true); }
        if (e.method == ZipEntry.DEFLATED) { inf.reset(); if (at < len) inf.setInput(buf, at, len - at); }
        left = e.size;
        over = false;
        return entry = e;
    }
    protected ZipEntry createZipEntry(String name) { return new ZipEntry(name); }
    public void closeEntry() throws IOException {
        check();
        byte[] b = new byte[4096];
        while (read(b, 0, b.length) >= 0) {}
        over = true;
    }

    @Override public int available() throws IOException { check(); return over ? 0 : 1; }
    @Override public int read(byte[] b, int from, int n) throws IOException {
        check();
        check(b, from, n);
        if (n == 0) return 0;
        if (entry == null) return -1;
        if (entry.method == ZipEntry.DEFLATED) {
            n = super.read(b, from, n);
            if (n < 0) { at = len - inf.getRemaining(); end(inf.getBytesRead(), inf.getBytesWritten()); } else crc.update(b, from, n);
            return n;
        }
        if (entry.method != ZipEntry.STORED) throw new ZipException("invalid compression method");
        if (left <= 0) { over = true; entry = null; return -1; }
        n = next(b, from, (int) Math.min(n, left));
        if (n < 0) throw new ZipException("unexpected EOF");
        crc.update(b, from, n);
        left -= n;
        if (left == 0 && entry.crc != crc.getValue()) throw sum(entry);
        return n;
    }
    private ZipException sum(ZipEntry e) { return new ZipException("invalid entry CRC (expected 0x" + Long.toHexString(e.crc) + " but got 0x" + Long.toHexString(crc.getValue()) + ")"); }
    /** Compare what was read with what is said about it, sometimes only here behind the data. */
    private void end(long packed, long size) throws IOException {
        ZipEntry e = entry;
        entry = null;
        over = true;
        if ((e.flags & 8) != 0) {
            // It may begin with a mark, and its sizes may have eight bytes. That is seen by what fits.
            byte[] b = next(4);
            long first = ZipEntry.number(b, 0, 4);
            e.crc = first == 0x08074b50 ? ZipEntry.number(next(4), 0, 4) : first;
            boolean big = packed > 0xFFFFFFFFL || size > 0xFFFFFFFFL;
            e.packed = ZipEntry.number(next(big ? 8 : 4), 0, big ? 8 : 4);
            e.size = ZipEntry.number(next(big ? 8 : 4), 0, big ? 8 : 4);
        }
        if (e.size != size) throw new ZipException("invalid entry size (expected " + e.size + " but got " + size + " bytes)");
        if (e.packed != packed) throw new ZipException("invalid entry compressed size (expected " + e.packed + " but got " + packed + " bytes)");
        if (e.crc != crc.getValue()) throw sum(e);
    }
    @Override protected void fill() throws IOException { at = 0; super.fill(); }
    @Override public void close() throws IOException { closed = true; super.close(); }
}
