package java.util.zip;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.concurrent.TimeUnit;

/** Writes a ZIP file. */
public class ZipOutputStream extends DeflaterOutputStream {
    public static final int STORED = 0, DEFLATED = 8;
    private static final long MAX = 0xFFFFFFFFL;

    private final Charset names;
    private final ArrayList<ZipEntry> entries = new ArrayList<>();
    private final HashSet<String> known = new HashSet<>();
    private final CRC32 crc = new CRC32();
    private byte[] comment = {};
    private int method = DEFLATED;
    private ZipEntry entry;
    /** How much there is in the file, and where the contents of the entry begin. */
    private long written, start;
    private boolean finished, closed;

    public ZipOutputStream(OutputStream out) { this(out, StandardCharsets.UTF_8); }
    public ZipOutputStream(OutputStream out, Charset names) {
        super(out, new Deflater(Deflater.DEFAULT_COMPRESSION, true));
        own = true;
        if (names == null) throw new NullPointerException("charset is null");
        this.names = names;
    }

    private void check() throws IOException { if (closed) throw new IOException("Stream closed"); }

    public void setComment(String s) {
        byte[] b = s == null ? new byte[0] : s.getBytes(names);
        if (b.length > 0xFFFF) throw new IllegalArgumentException("ZIP file comment too long.");
        comment = b;
    }
    public void setMethod(int m) { if (m != STORED && m != DEFLATED) throw new IllegalArgumentException("invalid compression method"); method = m; }
    public void setLevel(int level) { def.setLevel(level); }

    private static void put(ByteArrayOutputStream b, int size, long... v) { for (long x : v) for (int i = 0; i < size; i++) b.write((int) (x >>> 8 * i)); }
    private void out(ByteArrayOutputStream b) throws IOException { b.writeTo(out); written += b.size(); }
    /** Times that do not fit elsewhere, and what the app has put there; but not what is said anew. */
    private static byte[] extra(ZipEntry e, boolean all) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        FileTime[] t = {e.changed, e.used, e.made};
        int which = 0, n = 0;
        for (int i = 0; i < 3; i++) if (t[i] != null) { which |= 1 << i; if (all || i == 0) n++; }
        if (which != 0) {
            put(b, 2, 0x5455, 1 + 4 * n); b.write(which);
            for (int i = 0; i < 3; i++) if (t[i] != null && (all || i == 0)) put(b, 4, t[i].to(TimeUnit.SECONDS));
        }
        byte[] x = e.extra == null ? new byte[0] : e.extra;
        for (int at = 0, end; at + 4 <= x.length; at = end) {
            int id = (int) ZipEntry.number(x, at, 2);
            end = Math.min(x.length, at + 4 + (int) ZipEntry.number(x, at + 2, 2));
            if (id != 1 && !(id == 0x5455 && which != 0)) b.write(x, at, end - at);
        }
        return b.toByteArray();
    }

    public void putNextEntry(ZipEntry e) throws IOException {
        check();
        if (entry != null) closeEntry();
        if (e.getDos() < 0) e.setTime(System.currentTimeMillis());
        if (e.method < 0) e.method = method;
        e.flags = names.equals(StandardCharsets.UTF_8) ? 0x800 : 0;
        if (e.method == DEFLATED) {
            // Sizes and sum are known afterwards. What another file has said about the packed size means nothing here.
            if (e.size < 0 || e.packed < 0 || e.crc < 0 || !e.sure) e.flags |= 8;
        } else if (e.method == STORED) {
            if (e.size < 0) e.size = e.packed; else if (e.packed < 0) e.packed = e.size; else if (e.size != e.packed) throw new ZipException("STORED entry where compressed != uncompressed size");
            if (e.size < 0 || e.crc < 0) throw new ZipException("STORED entry missing size, compressed size, or crc-32");
        } else throw new ZipException("unsupported compression method");
        if (!known.add(e.name)) throw new ZipException("duplicate entry: " + e.name);
        entries.add(entry = e);
        e.at = written;
        boolean later = (e.flags & 8) != 0, big = !later && (e.size >= MAX || e.packed >= MAX);
        byte[] name = e.name.getBytes(names), extra = extra(e, true);
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        put(b, 4, 0x04034b50); put(b, 2, big ? 45 : e.method == STORED ? 10 : 20, e.flags, e.method); put(b, 4, e.getDos());
        put(b, 4, later ? 0 : e.crc, later ? 0 : big ? MAX : e.packed, later ? 0 : big ? MAX : e.size);
        put(b, 2, name.length, extra.length + (big ? 20 : 0));
        b.write(name, 0, name.length);
        if (big) { put(b, 2, 1, 16); put(b, 8, e.size, e.packed); }
        b.write(extra, 0, extra.length);
        out(b);
        start = written;
    }
    @Override public synchronized void write(byte[] b, int from, int n) throws IOException {
        check();
        InflaterInputStream.check(b, from, n);
        if (n == 0) return;
        if (entry == null) throw new ZipException("no current ZIP entry");
        if (entry.method == DEFLATED) super.write(b, from, n); else {
            written += n;
            if (written - start > entry.size) throw new ZipException("attempt to write past end of STORED entry");
            out.write(b, from, n);
        }
        crc.update(b, from, n);
    }
    public void closeEntry() throws IOException {
        check();
        ZipEntry e = entry;
        if (e == null) return;
        if (e.method == DEFLATED) {
            super.finish();
            long size = def.getBytesRead(), packed = def.getBytesWritten();
            written += packed;
            if ((e.flags & 8) != 0) {
                e.size = size; e.packed = packed; e.crc = crc.getValue();
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                put(b, 4, 0x08074b50, e.crc); put(b, size > MAX || packed > MAX ? 8 : 4, packed, size);
                out(b);
            } else {
                if (e.size != size) throw new ZipException("invalid entry size (expected " + e.size + " but got " + size + " bytes)");
                if (e.packed != packed) throw new ZipException("invalid entry compressed size (expected " + e.packed + " but got " + packed + " bytes)");
            }
            def.reset();
        } else if (e.size != written - start) throw new ZipException("invalid entry size (expected " + e.size + " but got " + (written - start) + " bytes)");
        if (e.crc != crc.getValue()) throw new ZipException("invalid entry crc-32 (expected 0x" + Long.toHexString(e.crc) + " but got 0x" + Long.toHexString(crc.getValue()) + ")");
        crc.reset();
        entry = null;
    }

    @Override public void finish() throws IOException {
        check();
        if (finished) return;
        if (entry != null) closeEntry();
        long from = written;
        for (ZipEntry e : entries) {
            byte[] name = e.name.getBytes(names), extra = extra(e, false), comment = e.comment == null ? new byte[0] : e.comment.getBytes(names);
            // Only what is too large for its place is said in the extra data.
            ByteArrayOutputStream x = new ByteArrayOutputStream(), b = new ByteArrayOutputStream();
            if (e.size >= MAX) put(x, 8, e.size);
            if (e.packed >= MAX) put(x, 8, e.packed);
            if (e.at >= MAX) put(x, 8, e.at);
            int more = x.size() == 0 ? 0 : 4 + x.size(), version = more > 0 ? 45 : e.method == STORED ? 10 : 20, said = Math.min(comment.length, 0xFFFF);
            put(b, 4, 0x02014b50); put(b, 2, version, version, e.flags, e.method); put(b, 4, e.getDos(), e.crc, Math.min(e.packed, MAX), Math.min(e.size, MAX));
            put(b, 2, name.length, extra.length + more, said, 0, 0); put(b, 4, 0, Math.min(e.at, MAX));
            b.write(name, 0, name.length);
            if (more > 0) { put(b, 2, 1, x.size()); x.writeTo(b); }
            b.write(extra, 0, extra.length);
            b.write(comment, 0, said);
            out(b);
        }
        long size = written - from;
        int n = entries.size();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        if (n >= 0xFFFF || size >= MAX || from >= MAX) {
            put(b, 4, 0x06064b50); put(b, 8, 44); put(b, 2, 45, 45); put(b, 4, 0, 0); put(b, 8, n, n, size, from);
            put(b, 4, 0x07064b50, 0); put(b, 8, written); put(b, 4, 1);
        }
        put(b, 4, 0x06054b50); put(b, 2, 0, 0, Math.min(n, 0xFFFF), Math.min(n, 0xFFFF)); put(b, 4, Math.min(size, MAX), Math.min(from, MAX)); put(b, 2, comment.length);
        b.write(comment, 0, comment.length);
        out(b);
        finished = true;
    }
    @Override public void close() throws IOException { if (!closed) try { super.close(); } finally { closed = true; } }
}
