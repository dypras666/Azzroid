package java.nio.channels;

import java.io.IOException;
import java.net.ProtocolFamily;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketOption;
import java.nio.ByteBuffer;
import java.nio.channels.spi.AbstractSelectableChannel;
import java.nio.channels.spi.SelectorProvider;

/** A TCP connection. */
public abstract class SocketChannel extends AbstractSelectableChannel implements ByteChannel, ScatteringByteChannel, GatheringByteChannel, NetworkChannel {
    protected SocketChannel(SelectorProvider p) { super(p); }
    public static SocketChannel open() throws IOException { return SelectorProvider.provider().openSocketChannel(); }
    public static SocketChannel open(ProtocolFamily family) throws IOException { return SelectorProvider.provider().openSocketChannel(family); }
    public static SocketChannel open(SocketAddress to) throws IOException {
        if (to == null) throw new NullPointerException();
        SocketChannel c = open();
        try { c.connect(to); } catch (Throwable e) { c.close(); throw e; }
        return c;
    }
    @Override public final int validOps() { return SelectionKey.OP_READ | SelectionKey.OP_WRITE | SelectionKey.OP_CONNECT; }

    @Override public abstract SocketChannel bind(SocketAddress local) throws IOException;
    @Override public abstract <T> SocketChannel setOption(SocketOption<T> option, T value) throws IOException;
    public abstract SocketChannel shutdownInput() throws IOException;
    public abstract SocketChannel shutdownOutput() throws IOException;
    public abstract Socket socket();
    public abstract boolean isConnected();
    public abstract boolean isConnectionPending();
    public abstract boolean connect(SocketAddress to) throws IOException;
    public abstract boolean finishConnect() throws IOException;
    public abstract SocketAddress getRemoteAddress() throws IOException;
    @Override public abstract int read(ByteBuffer to) throws IOException;
    @Override public abstract long read(ByteBuffer[] to, int from, int n) throws IOException;
    @Override public final long read(ByteBuffer[] to) throws IOException { return read(to, 0, to.length); }
    @Override public abstract int write(ByteBuffer from) throws IOException;
    @Override public abstract long write(ByteBuffer[] from, int at, int n) throws IOException;
    @Override public final long write(ByteBuffer[] from) throws IOException { return write(from, 0, from.length); }
    @Override public abstract SocketAddress getLocalAddress() throws IOException;
}
