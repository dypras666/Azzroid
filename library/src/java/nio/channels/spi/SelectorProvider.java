package java.nio.channels.spi;

import azz.nio.Provider;
import java.io.IOException;
import java.net.ProtocolFamily;
import java.nio.channels.Channel;
import java.nio.channels.DatagramChannel;
import java.nio.channels.Pipe;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;

/** Makes selectors and the channels that go with them. */
public abstract class SelectorProvider {
    private static final class Ours { static final SelectorProvider IT = new Provider(); }

    protected SelectorProvider() { }
    public static SelectorProvider provider() { return Ours.IT; }
    public abstract DatagramChannel openDatagramChannel() throws IOException;
    public abstract DatagramChannel openDatagramChannel(ProtocolFamily family) throws IOException;
    public abstract Pipe openPipe() throws IOException;
    public abstract AbstractSelector openSelector() throws IOException;
    public abstract ServerSocketChannel openServerSocketChannel() throws IOException;
    public abstract SocketChannel openSocketChannel() throws IOException;
    public Channel inheritedChannel() throws IOException { return null; }
    public SocketChannel openSocketChannel(ProtocolFamily family) throws IOException { throw unsupported(family); }
    public ServerSocketChannel openServerSocketChannel(ProtocolFamily family) throws IOException { throw unsupported(family); }
    private static UnsupportedOperationException unsupported(ProtocolFamily family) { if (family == null) throw new NullPointerException(); return new UnsupportedOperationException("Protocol family not supported"); }
}
