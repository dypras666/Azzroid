package java.util.zip;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;

/** Reads gzip files: one or more, one behind the other, whose contents belong together. */
public class GZIPInputStream extends InflaterInputStream {
    public static final int GZIP_MAGIC = 0x8b1f;
    protected CRC32 crc = new CRC32();
    protected boolean eos;
    /** Where in `buf` that begins which the Inflater has not taken. */
    private int at;
    private boolean closed;

    public GZIPInputStream(InputStream in) throws IOException { this(in, 512); }
    public GZIPInputStream(InputStream in, int size) throws IOException {
        super(in, new Inflater(true), size);
        own = true;
        try { header(); } catch (Throwable e) { inf.end(); throw e; }
    }

    private int next() throws IOException {
        int b = at < len ? buf[at++] & 255 : in.read();
        if (b < 0) throw new EOFException();
        crc.update(b);
        return b;
    }
    private int two() throws IOException { int b = next(); return b | next() << 8; }
    private long four() throws IOException { int b = two(); return (b | (long) two() << 16) & 0xFFFFFFFFL; }
    private void header() throws IOException {
        crc.reset();
        if (two() != GZIP_MAGIC) throw new ZipException("Not in GZIP format");
        if (next() != 8) throw new ZipException("Unsupported compression method");
        int flags = next();
        // Time, how it was compressed, and on what system.
        for (int i = 0; i < 6; i++) next();
        if ((flags & 4) != 0) for (int n = two(); n > 0; n--) next();
        // Name and comment.
        if ((flags & 8) != 0) while (next() != 0) {}
        if ((flags & 16) != 0) while (next() != 0) {}
        if ((flags & 2) != 0) { int sum = (int) crc.getValue() & 0xFFFF; if (two() != sum) throw new ZipException("Corrupt GZIP header"); }
        crc.reset();
    }
    /** The sum and the size are behind the data, and maybe one more file. Is this the end? */
    private boolean trailer() throws IOException {
        at = len - inf.getRemaining();
        long sum = crc.getValue();
        if (four() != sum || four() != (inf.getBytesWritten() & 0xFFFFFFFFL)) throw new ZipException("Corrupt GZIP trailer");
        // What is behind it and no such file is left alone.
        if (len - at <= 18 && in.available() <= 0) return true;
        try { header(); } catch (IOException e) { return true; }
        inf.reset();
        if (at < len) inf.setInput(buf, at, len - at);
        return false;
    }

    @Override public int read(byte[] b, int from, int n) throws IOException {
        if (closed) throw new IOException("Stream closed");
        while (!eos) {
            int k = super.read(b, from, n);
            if (k >= 0) { crc.update(b, from, k); return k; }
            eos = trailer();
        }
        return -1;
    }
    @Override public void close() throws IOException { closed = eos = true; super.close(); }
}
