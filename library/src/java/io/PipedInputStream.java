package java.io;

import java.util.Objects;

/** Reads what another thread writes to a PipedOutputStream. */
public class PipedInputStream extends InputStream {
    protected static final int PIPE_SIZE = 1024;

    /** A ring: `in` is where the next byte goes, or -1 when it is empty, and `out` where the next one is taken. */
    protected byte[] buffer;
    protected int in = -1, out;

    boolean connected;
    private boolean ended;
    private volatile boolean closed;
    private Thread reader, writer;

    public PipedInputStream() { this(PIPE_SIZE); }
    public PipedInputStream(int size) {
        if (size <= 0) throw new IllegalArgumentException("Pipe Size <= 0");
        buffer = new byte[size];
    }
    public PipedInputStream(PipedOutputStream from) throws IOException { this(from, PIPE_SIZE); }
    public PipedInputStream(PipedOutputStream from, int size) throws IOException {
        this(size);
        connect(from);
    }
    public void connect(PipedOutputStream from) throws IOException { from.connect(this); }

    /** Lets the other side go on, and looks again after a second in case it has died. */
    private void pause() throws IOException {
        notifyAll();
        try { wait(1000); } catch (InterruptedException e) { throw new InterruptedIOException(); }
    }
    private void writable() throws IOException {
        if (!connected) throw new IOException("Pipe not connected");
        if (ended || closed) throw new IOException("Pipe closed");
        if (reader != null && !reader.isAlive()) throw new IOException("Read end dead");
    }
    protected synchronized void receive(int b) throws IOException {
        writable();
        writer = Thread.currentThread();
        while (in == out) { writable(); pause(); }
        if (in < 0) in = out = 0;
        buffer[in++] = (byte) b;
        if (in == buffer.length) in = 0;
    }
    synchronized void receive(byte[] b, int off, int len) throws IOException {
        writable();
        writer = Thread.currentThread();
        while (len > 0) {
            while (in == out) { writable(); pause(); }
            if (in < 0) in = out = 0;
            int n = Math.min(len, (in < out ? out : buffer.length) - in);
            System.arraycopy(b, off, buffer, in, n);
            in = in + n == buffer.length ? 0 : in + n;
            off += n;
            len -= n;
        }
    }
    /** The writer has closed its end. */
    synchronized void end() {
        ended = true;
        notifyAll();
    }

    /** Waits until there is something. False at the end. */
    private boolean await() throws IOException {
        if (!connected) throw new IOException("Pipe not connected");
        if (closed) throw new IOException("Pipe closed");
        if (writer != null && !writer.isAlive() && !ended && in < 0) throw new IOException("Write end dead");
        reader = Thread.currentThread();
        for (int tries = 2; in < 0;) {
            if (ended) return false;
            if (writer != null && !writer.isAlive() && --tries < 0) throw new IOException("Pipe broken");
            pause();
        }
        return true;
    }
    /** Take up to `n` bytes that lie together. */
    private int take(byte[] b, int off, int n) {
        n = Math.min(n, (in > out ? in : buffer.length) - out);
        System.arraycopy(buffer, out, b, off, n);
        out = out + n == buffer.length ? 0 : out + n;
        if (in == out) in = -1;
        return n;
    }
    @Override public synchronized int read() throws IOException {
        if (!await()) return -1;
        int c = buffer[out++] & 255;
        if (out == buffer.length) out = 0;
        if (in == out) in = -1;
        return c;
    }
    @Override public synchronized int read(byte[] b, int off, int len) throws IOException {
        Objects.checkFromIndexSize(off, len, b.length);
        if (len == 0) return 0;
        if (!await()) return -1;
        int n = take(b, off, len);
        // The rest may begin at the front of the ring.
        if (n < len && in >= 0) n += take(b, off + n, len - n);
        return n;
    }
    @Override public synchronized int available() throws IOException { return in < 0 ? 0 : in > out ? in - out : in + buffer.length - out; }
    @Override public void close() throws IOException {
        closed = true;
        synchronized (this) { in = -1; }
    }
}
