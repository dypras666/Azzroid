package java.io;

import java.util.Objects;

/** Writes what another thread reads from a PipedInputStream. */
public class PipedOutputStream extends OutputStream {
    private volatile PipedInputStream sink;

    public PipedOutputStream() {}
    public PipedOutputStream(PipedInputStream to) throws IOException { connect(to); }

    public synchronized void connect(PipedInputStream to) throws IOException {
        if (to == null) throw new NullPointerException();
        if (sink != null || to.connected) throw new IOException("Already connected");
        sink = to;
        to.in = -1;
        to.out = 0;
        to.connected = true;
    }
    private PipedInputStream sink() throws IOException {
        PipedInputStream s = sink;
        if (s == null) throw new IOException("Pipe not connected");
        return s;
    }
    @Override public void write(int b) throws IOException { sink().receive(b); }
    @Override public void write(byte[] b, int off, int len) throws IOException {
        PipedInputStream s = sink();
        Objects.checkFromIndexSize(off, len, b.length);
        if (len > 0) s.receive(b, off, len);
    }
    /** Tells the reader that there is something. */
    @Override public synchronized void flush() throws IOException {
        PipedInputStream s = sink;
        if (s != null) synchronized (s) { s.notifyAll(); }
    }
    @Override public void close() throws IOException {
        PipedInputStream s = sink;
        if (s != null) s.end();
    }
}
