package java.util.zip;

import java.io.IOException;
import java.io.OutputStream;

/** Writes a gzip file. */
public class GZIPOutputStream extends DeflaterOutputStream {
    protected CRC32 crc = new CRC32();

    public GZIPOutputStream(OutputStream out) throws IOException { this(out, 512, false); }
    public GZIPOutputStream(OutputStream out, int size) throws IOException { this(out, size, false); }
    public GZIPOutputStream(OutputStream out, boolean flushes) throws IOException { this(out, 512, flushes); }
    public GZIPOutputStream(OutputStream out, int size, boolean flushes) throws IOException {
        super(out, new Deflater(Deflater.DEFAULT_COMPRESSION, true), size, flushes);
        own = true;
        out.write(new byte[] {0x1f, (byte) 0x8b, Deflater.DEFLATED, 0, 0, 0, 0, 0, 0, 0});
    }

    @Override public synchronized void write(byte[] b, int from, int n) throws IOException { super.write(b, from, n); crc.update(b, from, n); }
    @Override public void finish() throws IOException {
        if (def.finished()) return;
        super.finish();
        byte[] b = new byte[8];
        long both = crc.getValue() | def.getBytesRead() << 32;
        for (int i = 0; i < 8; i++) b[i] = (byte) (both >>> 8 * i);
        out.write(b);
    }
}
