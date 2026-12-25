package java.io;

import java.util.Objects;

/** Writes what another thread reads from a PipedReader. */
public class PipedWriter extends Writer {
    private PipedReader sink;
    private boolean closed;

    public PipedWriter() {}
    public PipedWriter(PipedReader to) throws IOException { connect(to); }

    public synchronized void connect(PipedReader to) throws IOException {
        if (to == null) throw new NullPointerException();
        if (sink != null || to.connected) throw new IOException("Already connected");
        if (to.closed || closed) throw new IOException("Pipe closed");
        sink = to;
        to.in = -1;
        to.out = 0;
        to.connected = true;
    }
    @Override public void write(int c) throws IOException { write(new char[] {(char) c}, 0, 1); }
    @Override public void write(char[] c, int off, int len) throws IOException {
        if (sink == null) throw new IOException("Pipe not connected");
        Objects.checkFromIndexSize(off, len, c.length);
        sink.receive(c, off, len);
    }
    /** Tells the reader that there is something. */
    @Override public synchronized void flush() throws IOException {
        if (sink == null) return;
        if (sink.closed || closed) throw new IOException("Pipe closed");
        synchronized (sink) { sink.notifyAll(); }
    }
    @Override public void close() throws IOException {
        closed = true;
        if (sink != null) sink.end();
    }
}
