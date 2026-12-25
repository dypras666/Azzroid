package java.nio.channels;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.nio.channels.spi.AbstractInterruptibleChannel;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;

/** Streams as channels, and channels as streams. */
public final class Channels {
    private Channels() { }

    public static InputStream newInputStream(ReadableByteChannel c) { return new In(some(c)); }
    public static OutputStream newOutputStream(WritableByteChannel c) { return new Out(some(c)); }
    public static ReadableByteChannel newChannel(InputStream in) { return some(in).getClass() == FileInputStream.class ? ((FileInputStream) in).getChannel() : new From(in); }
    public static WritableByteChannel newChannel(OutputStream out) { return some(out).getClass() == FileOutputStream.class ? ((FileOutputStream) out).getChannel() : new To(out); }
    public static Reader newReader(ReadableByteChannel c, CharsetDecoder d, int least) { return new InputStreamReader(newInputStream(c), d.reset()); }
    public static Reader newReader(ReadableByteChannel c, String charset) { return newReader(c, Charset.forName(some(charset)).newDecoder(), -1); }
    public static Reader newReader(ReadableByteChannel c, Charset charset) { return newReader(c, charset.newDecoder(), -1); }
    public static Writer newWriter(WritableByteChannel c, CharsetEncoder e, int least) { return new OutputStreamWriter(newOutputStream(c), e.reset()); }
    public static Writer newWriter(WritableByteChannel c, String charset) { return newWriter(c, Charset.forName(some(charset)).newEncoder(), -1); }
    public static Writer newWriter(WritableByteChannel c, Charset charset) { return newWriter(c, charset.newEncoder(), -1); }

    private static <T> T some(T v) { if (v == null) throw new NullPointerException(); return v; }
    private static void check(byte[] b, int from, int n) { if (from < 0 || n < 0 || from > b.length - n) throw new IndexOutOfBoundsException(); }
    /** A stream waits, which a channel that does not cannot give. */
    private static void waits(Channel c) { if (c instanceof SelectableChannel && !((SelectableChannel) c).isBlocking()) throw new IllegalBlockingModeException(); }

    private static final class In extends InputStream {
        private final ReadableByteChannel c;
        In(ReadableByteChannel c) { this.c = c; }
        @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 0xff; }
        @Override public int read(byte[] b) throws IOException { return read(b, 0, b.length); }
        @Override public int read(byte[] b, int from, int n) throws IOException {
            check(b, from, n);
            if (n == 0) return 0;
            waits(c);
            return c.read(ByteBuffer.wrap(b, from, n));
        }
        @Override public int available() throws IOException {
            if (!(c instanceof SeekableByteChannel)) return 0;
            SeekableByteChannel s = (SeekableByteChannel) c;
            return (int) Math.min(Integer.MAX_VALUE, Math.max(0, s.size() - s.position()));
        }
        @Override public long skip(long n) throws IOException {
            if (!(c instanceof SeekableByteChannel)) return super.skip(n);
            SeekableByteChannel s = (SeekableByteChannel) c;
            long at = s.position(), to = n > 0 ? at + Math.min(n, Math.max(0, s.size() - at)) : Math.max(0, at + n);
            s.position(to);
            return to - at;
        }
        @Override public void close() throws IOException { c.close(); }
    }

    private static final class Out extends OutputStream {
        private final WritableByteChannel c;
        Out(WritableByteChannel c) { this.c = c; }
        @Override public void write(int b) throws IOException { write(new byte[] { (byte) b }, 0, 1); }
        @Override public void write(byte[] b) throws IOException { write(b, 0, b.length); }
        @Override public synchronized void write(byte[] b, int from, int n) throws IOException {
            check(b, from, n);
            waits(c);
            for (ByteBuffer d = ByteBuffer.wrap(b, from, n); d.hasRemaining(); ) if (c.write(d) <= 0) throw new IOException("no bytes written");
        }
        @Override public void close() throws IOException { c.close(); }
    }

    private static final class From extends AbstractInterruptibleChannel implements ReadableByteChannel {
        private final InputStream in;
        From(InputStream in) { this.in = in; }
        /** Goes on only as long as the stream does not have to wait. */
        @Override public synchronized int read(ByteBuffer to) throws IOException {
            if (!isOpen()) throw new ClosedChannelException();
            if (to.isReadOnly()) throw new IllegalArgumentException("Read-only buffer");
            byte[] b = new byte[Math.min(to.remaining(), 8192)];
            int all = 0;
            while (to.hasRemaining() && (all == 0 || in.available() > 0)) {
                int k = in.read(b, 0, Math.min(b.length, to.remaining()));
                if (k <= 0) return all == 0 ? k : all;
                to.put(b, 0, k);
                all += k;
            }
            return all;
        }
        @Override protected void implCloseChannel() throws IOException { in.close(); }
    }

    private static final class To extends AbstractInterruptibleChannel implements WritableByteChannel {
        private final OutputStream out;
        To(OutputStream out) { this.out = out; }
        @Override public synchronized int write(ByteBuffer from) throws IOException {
            if (!isOpen()) throw new ClosedChannelException();
            int n = from.remaining();
            byte[] b = new byte[Math.min(n, 8192)];
            for (int k; (k = Math.min(b.length, from.remaining())) > 0; ) { from.get(b, 0, k); out.write(b, 0, k); }
            return n;
        }
        @Override protected void implCloseChannel() throws IOException { out.close(); }
    }
}
