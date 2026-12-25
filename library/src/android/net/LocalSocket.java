package android.net;

import android.os.Process;
import azz.PairSocket;
import java.io.Closeable;
import java.io.FileDescriptor;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** One end of a connection inside the app. */
public class LocalSocket implements Closeable {
    public static final int SOCKET_DGRAM = 1, SOCKET_STREAM = 2, SOCKET_SEQPACKET = 3;
    /** Does everything once there is a connection. */
    private PairSocket line;
    private LocalPort port;
    private LocalSocketAddress to;
    private int timeout;
    private boolean closed;

    public LocalSocket() { this(SOCKET_STREAM); }
    public LocalSocket(int type) { if (type != SOCKET_STREAM) throw new UnsupportedOperationException("only SOCKET_STREAM"); }
    LocalSocket(FileDescriptor f) throws IOException { line = new PairSocket(f); }

    public void connect(LocalSocketAddress a) throws IOException {
        if (line != null) throw new IOException("already connected");
        if (closed) throw new IOException("socket not created");
        line = new PairSocket(LocalPort.call(a));
        line.setSoTimeout(timeout);
        to = a;
    }
    public void connect(LocalSocketAddress a, int timeout) throws IOException { throw new UnsupportedOperationException(); }
    public void bind(LocalSocketAddress a) throws IOException { if (port != null) throw new IOException("already bound"); port = LocalPort.open(a); }
    public LocalSocketAddress getLocalSocketAddress() { return port == null ? null : port.address; }
    public LocalSocketAddress getRemoteSocketAddress() { throw new UnsupportedOperationException(); }

    private PairSocket line() throws IOException { if (line == null) throw new IOException(closed ? "socket not created" : "Transport endpoint is not connected"); return line; }
    public InputStream getInputStream() throws IOException { return line().getInputStream(); }
    public OutputStream getOutputStream() throws IOException { return line().getOutputStream(); }
    @Override public void close() throws IOException { closed = true; if (line != null) line.close(); if (port != null) port.close(); }
    public void shutdownInput() throws IOException { line().shutdownInput(); }
    public void shutdownOutput() throws IOException { line().shutdownOutput(); }
    public void setSoTimeout(int ms) throws IOException { timeout = ms; if (line != null) line.setSoTimeout(ms); }
    public int getSoTimeout() throws IOException { return timeout; }
    public void setReceiveBufferSize(int n) throws IOException { line().setReceiveBufferSize(n); }
    public int getReceiveBufferSize() throws IOException { return line().getReceiveBufferSize(); }
    public void setSendBufferSize(int n) throws IOException { line().setSendBufferSize(n); }
    public int getSendBufferSize() throws IOException { return line().getSendBufferSize(); }
    public boolean isConnected() { return line != null; }
    public boolean isBound() { return port != null; }
    // Android does not answer these either.
    public boolean isClosed() { throw new UnsupportedOperationException(); }
    public boolean isInputShutdown() { throw new UnsupportedOperationException(); }
    public boolean isOutputShutdown() { throw new UnsupportedOperationException(); }
    public FileDescriptor getFileDescriptor() { return line != null ? line.getFileDescriptor$() : port != null ? port.file : null; }
    public Credentials getPeerCredentials() throws IOException { line(); return new Credentials(Process.myPid(), Process.myUid(), Process.myUid()); }
    @Override public String toString() { return "LocalSocket[" + (to == null ? "" : to.getName()) + "]"; }
}
