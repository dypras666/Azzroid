package java.io;

import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.Objects;

/** Collects bytes in an array. */
public class ByteArrayOutputStream extends OutputStream {
    protected byte[] buf;
    protected int count;

    public ByteArrayOutputStream() { this(32); }
    public ByteArrayOutputStream(int size) {
        if (size < 0) throw new IllegalArgumentException("Negative initial size: " + size);
        buf = new byte[size];
    }

    private byte[] grow(int more) {
        if (more > InputStream.MOST - count) throw new OutOfMemoryError("Required length exceeds implementation limit");
        return buf = Arrays.copyOf(buf, (int) Math.max(Math.min(buf.length * 2L, InputStream.MOST), count + more));
    }
    @Override public synchronized void write(int b) {
        byte[] to = buf;
        int n = count;
        if (n >= to.length) to = grow(1);
        to[n] = (byte) b;
        count = n + 1;
    }
    @Override public synchronized void write(byte[] b, int off, int len) {
        if (off < 0 || len < 0 || len > b.length - off) Objects.checkFromIndexSize(off, len, b.length);
        if (len > buf.length - count) grow(len);
        System.arraycopy(b, off, buf, count, len);
        count += len;
    }
    public void writeBytes(byte[] b) { write(b, 0, b.length); }
    public synchronized void writeTo(OutputStream out) throws IOException { out.write(buf, 0, count); }
    public synchronized void reset() { count = 0; }
    public synchronized byte[] toByteArray() { return Arrays.copyOf(buf, count); }
    public synchronized int size() { return count; }
    @Override public synchronized String toString() { return new String(buf, 0, count); }
    public synchronized String toString(String charset) throws UnsupportedEncodingException { return new String(buf, 0, count, charset); }
    public synchronized String toString(Charset charset) { return new String(buf, 0, count, charset); }
    @Deprecated public synchronized String toString(int high) { return new String(buf, high, 0, count); }
    @Override public void close() throws IOException {}
}
