package java.nio.channels;

import java.io.IOException;
import java.net.ProtocolFamily;
import java.net.ServerSocket;
import java.net.SocketAddress;
import java.net.SocketOption;
import java.nio.channels.spi.AbstractSelectableChannel;
import java.nio.channels.spi.SelectorProvider;

/** Waits for others to connect. */
public abstract class ServerSocketChannel extends AbstractSelectableChannel implements NetworkChannel {
    protected ServerSocketChannel(SelectorProvider p) { super(p); }
    public static ServerSocketChannel open() throws IOException { return SelectorProvider.provider().openServerSocketChannel(); }
    public static ServerSocketChannel open(ProtocolFamily family) throws IOException { return SelectorProvider.provider().openServerSocketChannel(family); }
    @Override public final int validOps() { return SelectionKey.OP_ACCEPT; }

    @Override public final ServerSocketChannel bind(SocketAddress local) throws IOException { return bind(local, 0); }
    public abstract ServerSocketChannel bind(SocketAddress local, int backlog) throws IOException;
    @Override public abstract <T> ServerSocketChannel setOption(SocketOption<T> option, T value) throws IOException;
    public abstract ServerSocket socket();
    public abstract SocketChannel accept() throws IOException;
    @Override public abstract SocketAddress getLocalAddress() throws IOException;
}
