package java.util.zip;

import azz.Zlib;
import java.nio.charset.StandardCharsets;
import java.nio.file.attribute.FileTime;
import java.util.concurrent.TimeUnit;

/** What a ZIP file says about one of the files in it. */
public class ZipEntry implements Cloneable {
    public static final int STORED = 0, DEFLATED = 8;

    String name;
    /** Local time as ZIP files have it, and how much later it was exactly, in milliseconds. -1 if it is not known. */
    private long time = -1, rest;
    /** Times that need more than that: they are in the extra data. */
    FileTime changed, used, made;
    long crc = -1, size = -1, packed = -1;
    /** Was the packed size set by the app, and not read somewhere? */
    boolean sure;
    int method = -1, flags;
    byte[] extra;
    String comment;
    /** Where it begins in a file that is being written. */
    long at;

    public ZipEntry(String name) {
        if (name.length() > 0xFFFF || name.length() > 0x5555 && name.getBytes(StandardCharsets.UTF_8).length > 0xFFFF) throw new IllegalArgumentException("entry name too long");
        this.name = name;
    }
    public ZipEntry(ZipEntry e) {
        name = e.name; time = e.time; rest = e.rest; changed = e.changed; used = e.used; made = e.made; crc = e.crc; size = e.size;
        packed = e.packed; sure = e.sure; method = e.method; flags = e.flags; extra = e.extra; comment = e.comment;
    }

    public String getName() { return name; }
    public boolean isDirectory() { return name.endsWith("/"); }

    public void setTime(long ms) {
        time = Zlib.toDos(ms);
        rest = Math.floorMod(ms, 2000L);
        changed = time < 0 ? FileTime.fromMillis(ms) : null;
        if (time < 0) { time = 1 << 21 | 1 << 16; rest = 0; }
    }
    public long getTime() { return changed != null ? changed.toMillis() : time < 0 ? -1 : Zlib.fromDos(time) + rest; }
    void setDos(long time) { this.time = time; rest = 0; }
    long getDos() { return time; }
    public ZipEntry setLastModifiedTime(FileTime t) { setTime(t.toMillis()); changed = t; return this; }
    public FileTime getLastModifiedTime() { return changed != null || time < 0 ? changed : FileTime.fromMillis(getTime()); }
    public ZipEntry setLastAccessTime(FileTime t) { if (t == null) throw new NullPointerException("lastAccessTime"); used = t; return this; }
    public FileTime getLastAccessTime() { return used; }
    public ZipEntry setCreationTime(FileTime t) { if (t == null) throw new NullPointerException("creationTime"); made = t; return this; }
    public FileTime getCreationTime() { return made; }

    public void setSize(long n) { if (n < 0) throw new IllegalArgumentException("invalid entry size"); size = n; }
    public long getSize() { return size; }
    public void setCompressedSize(long n) { packed = n; sure = true; }
    public long getCompressedSize() { return packed; }
    public void setCrc(long sum) { if (sum < 0 || sum > 0xFFFFFFFFL) throw new IllegalArgumentException("invalid entry crc-32"); crc = sum; }
    public long getCrc() { return crc; }
    public void setMethod(int m) { if (m != STORED && m != DEFLATED) throw new IllegalArgumentException("invalid compression method"); method = m; }
    public int getMethod() { return method; }
    public void setComment(String s) { comment = s; }
    public String getComment() { return comment; }

    public void setExtra(byte[] b) {
        if (b != null && b.length > 0xFFFF) throw new IllegalArgumentException("invalid extra field length");
        extra = b;
        if (b != null) look(b, false);
    }
    public byte[] getExtra() { return extra; }
    static long number(byte[] b, int at, int size) {
        long v = 0;
        for (int i = size - 1; i >= 0; i--) v = v << 8 | b[at + i] & 255;
        return v;
    }
    /** Find times, and sizes that are too large for their own place. */
    void look(byte[] b, boolean sizes) {
        for (int at = 0, end; at + 4 <= b.length; at = end) {
            int id = (int) number(b, at, 2), n = (int) number(b, at + 2, 2);
            at += 4; end = at + n;
            if (end > b.length) return;
            if (id == 1 && sizes) {
                if (size == 0xFFFFFFFFL && at + 8 <= end) { size = number(b, at, 8); at += 8; }
                if (packed == 0xFFFFFFFFL && at + 8 <= end) packed = number(b, at, 8);
            } else if (id == 0x5455 && n > 0) {
                int which = b[at++];
                if ((which & 1) != 0 && at + 4 <= end) { changed = seconds(b, at); at += 4; }
                if ((which & 2) != 0 && at + 4 <= end) { used = seconds(b, at); at += 4; }
                if ((which & 4) != 0 && at + 4 <= end) made = seconds(b, at);
            } else if (id == 10 && n >= 32 && number(b, at + 4, 4) == (1 | 24 << 16)) {
                changed = ticks(b, at + 8); used = ticks(b, at + 16); made = ticks(b, at + 24);
            }
        }
    }
    private static FileTime seconds(byte[] b, int at) { return FileTime.from((int) number(b, at, 4), TimeUnit.SECONDS); }
    /** Windows counts tenths of microseconds since 1601. */
    private static FileTime ticks(byte[] b, int at) { return FileTime.from(number(b, at, 8) / 10 - 11644473600000000L, TimeUnit.MICROSECONDS); }

    @Override public String toString() { return name; }
    @Override public int hashCode() { return name.hashCode(); }
    @Override public Object clone() {
        try {
            ZipEntry e = (ZipEntry) super.clone();
            if (extra != null) e.extra = extra.clone();
            return e;
        } catch (CloneNotSupportedException e) { throw new InternalError(e); }
    }
}
