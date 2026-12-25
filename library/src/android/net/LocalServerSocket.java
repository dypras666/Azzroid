package android.net;

import java.io.Closeable;
import java.io.FileDescriptor;
import java.io.IOException;

/** Waits for local sockets of the same app. */
public class LocalServerSocket implements Closeable {
    private final LocalPort port;
    private LocalServerSocket(LocalPort p) { port = p; p.listen(); }
    public LocalServerSocket(String name) throws IOException { this(LocalPort.open(new LocalSocketAddress(name))); }
    /** That of a LocalSocket which has been bound. */
    public LocalServerSocket(FileDescriptor f) throws IOException { this(LocalPort.of(f)); }
    public LocalSocketAddress getLocalSocketAddress() { return port.address; }
    public LocalSocket accept() throws IOException { return new LocalSocket(port.accept()); }
    public FileDescriptor getFileDescriptor() { return port.file; }
    @Override public void close() throws IOException { port.close(); }
}
