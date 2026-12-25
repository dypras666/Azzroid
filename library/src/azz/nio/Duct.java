package azz.nio;

import android.system.ErrnoException;
import azz.Net;
import java.io.FileDescriptor;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.Pipe;
import java.nio.channels.spi.SelectorProvider;

/** A pipe between threads, which has nothing to do with the network. */
final class Duct extends Pipe {
    private final Source source;
    private final Sink sink;

    Duct(SelectorProvider p) throws ErrnoException, IOException {
        FileDescriptor[] ends = Net.pair();
        Net.shutdown(ends[0], true);
        source = new Source(p, ends[0]);
        sink = new Sink(p, ends[1]);
    }
    @Override public SourceChannel source() { return source; }
    @Override public SinkChannel sink() { return sink; }

    private static final class Source extends SourceChannel implements Polled {
        private final FileDescriptor f;
        private final Flow flow;
        Source(SelectorProvider p, FileDescriptor f) { super(p); this.f = f; flow = new Flow(this, f); }
        @Override public FileDescriptor file() { return f; }
        @Override public int events(int ops) { return ops; }
        @Override public int ready(int events) { return events; }
        private void live() throws IOException { if (!isOpen()) throw new ClosedChannelException(); }
        @Override public int read(ByteBuffer b) throws IOException { if (b == null) throw new NullPointerException(); live(); return flow.read(b); }
        @Override public long read(ByteBuffer[] b, int at, int n) throws IOException { Flow.remaining(b, at, n, true); live(); return flow.read(b, at, n); }
        @Override public long read(ByteBuffer[] b) throws IOException { return read(b, 0, b.length); }
        @Override protected void implCloseSelectableChannel() { Net.close(f); }
        @Override protected void implConfigureBlocking(boolean on) { }
    }
    private static final class Sink extends SinkChannel implements Polled {
        private final FileDescriptor f;
        private final Flow flow;
        Sink(SelectorProvider p, FileDescriptor f) { super(p); this.f = f; flow = new Flow(this, f); }
        @Override public FileDescriptor file() { return f; }
        @Override public int events(int ops) { return ops; }
        @Override public int ready(int events) { return events; }
        private void live() throws IOException { if (!isOpen()) throw new ClosedChannelException(); }
        @Override public int write(ByteBuffer b) throws IOException { if (b == null) throw new NullPointerException(); live(); return flow.write(b); }
        @Override public long write(ByteBuffer[] b, int at, int n) throws IOException { Flow.remaining(b, at, n, false); live(); return flow.write(b, at, n); }
        @Override public long write(ByteBuffer[] b) throws IOException { return write(b, 0, b.length); }
        @Override protected void implCloseSelectableChannel() { Net.close(f); }
        @Override protected void implConfigureBlocking(boolean on) { }
    }
}
