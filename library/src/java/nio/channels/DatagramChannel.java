package java.nio.channels;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.ProtocolFamily;
import java.net.SocketAddress;
import java.net.SocketOption;
import java.nio.ByteBuffer;
import java.nio.channels.spi.AbstractSelectableChannel;
import java.nio.channels.spi.SelectorProvider;

/** Sends and receives packets (UDP). */
public abstract class DatagramChannel extends AbstractSelectableChannel implements ByteChannel, ScatteringByteChannel, GatheringByteChannel, MulticastChannel {
    protected DatagramChannel(SelectorProvider p) { super(p); }
    public static DatagramChannel open() throws IOException { return SelectorProvider.provider().openDatagramChannel(); }
    public static DatagramChannel open(ProtocolFamily family) throws IOException { return SelectorProvider.provider().openDatagramChannel(family); }
    @Override public final int validOps() { return SelectionKey.OP_READ | SelectionKey.OP_WRITE; }

    @Override public abstract DatagramChannel bind(SocketAddress local) throws IOException;
    @Override public abstract <T> DatagramChannel setOption(SocketOption<T> option, T value) throws IOException;
    public abstract DatagramSocket socket();
    public abstract boolean isConnected();
    public abstract DatagramChannel connect(SocketAddress to) throws IOException;
    public abstract DatagramChannel disconnect() throws IOException;
    public abstract SocketAddress getRemoteAddress() throws IOException;
    /** Take one packet, of which the buffer gets no more than fits. Returns who has sent it; null if there is none, which only happens without waiting. */
    public abstract SocketAddress receive(ByteBuffer to) throws IOException;
    public abstract int send(ByteBuffer from, SocketAddress to) throws IOException;
    @Override public abstract int read(ByteBuffer to) throws IOException;
    @Override public abstract long read(ByteBuffer[] to, int from, int n) throws IOException;
    @Override public final long read(ByteBuffer[] to) throws IOException { return read(to, 0, to.length); }
    @Override public abstract int write(ByteBuffer from) throws IOException;
    @Override public abstract long write(ByteBuffer[] from, int at, int n) throws IOException;
    @Override public final long write(ByteBuffer[] from) throws IOException { return write(from, 0, from.length); }
    @Override public abstract SocketAddress getLocalAddress() throws IOException;
}
