package java.io;

import java.util.Objects;

/** Reads what another thread writes to a PipedWriter. */
public class PipedReader extends Reader {
    /** A ring: `in` is where the next character goes, or -1 when it is empty, and `out` where the next one is taken. */
    private char[] buffer;
    int in = -1, out;

    boolean connected, closed;
    private boolean ended;
    private Thread reader, writer;

    public PipedReader() { this(1024); }
    public PipedReader(int size) {
        if (size <= 0) throw new IllegalArgumentException("Pipe size <= 0");
        buffer = new char[size];
    }
    public PipedReader(PipedWriter from) throws IOException { this(from, 1024); }
    public PipedReader(PipedWriter from, int size) throws IOException {
        this(size);
        connect(from);
    }
    public void connect(PipedWriter from) throws IOException { from.connect(this); }

    /** Lets the other side go on, and looks again after a second in case it has died. */
    private void pause() throws IOException {
        notifyAll();
        try { wait(1000); } catch (InterruptedException e) { throw new InterruptedIOException(); }
    }
    synchronized void receive(char[] c, int off, int len) throws IOException {
        while (len > 0) {
            for (;;) {
                if (!connected) throw new IOException("Pipe not connected");
                if (ended || closed) throw new IOException("Pipe closed");
                if (reader != null && !reader.isAlive()) throw new IOException("Read end dead");
                writer = Thread.currentThread();
                if (in != out) break;
                pause();
            }
            if (in < 0) in = out = 0;
            int n = Math.min(len, (in < out ? out : buffer.length) - in);
            System.arraycopy(c, off, buffer, in, n);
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
    private void open() throws IOException {
        if (!connected) throw new IOException("Pipe not connected");
        if (closed) throw new IOException("Pipe closed");
        if (writer != null && !writer.isAlive() && !ended && in < 0) throw new IOException("Write end dead");
    }
    /** Waits until there is something. False at the end. */
    private boolean await() throws IOException {
        open();
        reader = Thread.currentThread();
        for (int tries = 2; in < 0;) {
            if (ended) return false;
            if (writer != null && !writer.isAlive() && --tries < 0) throw new IOException("Pipe broken");
            pause();
        }
        return true;
    }
    private int take(char[] c, int off, int n) {
        n = Math.min(n, (in > out ? in : buffer.length) - out);
        System.arraycopy(buffer, out, c, off, n);
        out = out + n == buffer.length ? 0 : out + n;
        if (in == out) in = -1;
        return n;
    }
    @Override public synchronized int read() throws IOException {
        if (!await()) return -1;
        int c = buffer[out++];
        if (out == buffer.length) out = 0;
        if (in == out) in = -1;
        return c;
    }
    @Override public synchronized int read(char[] c, int off, int len) throws IOException {
        open();
        Objects.checkFromIndexSize(off, len, c.length);
        if (len == 0) return 0;
        if (!await()) return -1;
        int n = take(c, off, len);
        // The rest may begin at the front of the ring.
        if (n < len && in >= 0) n += take(c, off + n, len - n);
        return n;
    }
    @Override public synchronized boolean ready() throws IOException { open(); return in >= 0; }
    @Override public void close() throws IOException {
        in = -1;
        closed = true;
    }
}
