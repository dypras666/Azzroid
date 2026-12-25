package azz.nio;

import android.system.ErrnoException;
import azz.Sock;
import java.io.IOException;
import java.net.ProtocolFamily;
import java.net.StandardProtocolFamily;
import java.nio.channels.DatagramChannel;
import java.nio.channels.Pipe;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.channels.spi.AbstractSelector;
import java.nio.channels.spi.SelectorProvider;

/** The channels that stand on `azz.Net`. */
public final class Provider extends SelectorProvider {
    @Override public DatagramChannel openDatagramChannel() throws IOException { return new UdpChannel(this, false); }
    @Override public DatagramChannel openDatagramChannel(ProtocolFamily f) throws IOException { check(f); return new UdpChannel(this, f == StandardProtocolFamily.INET); }
    @Override public Pipe openPipe() throws IOException { try { return new Duct(this); } catch (ErrnoException e) { throw e.rethrowAsIOException(); } }
    @Override public AbstractSelector openSelector() throws IOException { return new Poller(this); }
    @Override public ServerSocketChannel openServerSocketChannel() throws IOException { return new ServerChannel(this); }
    @Override public ServerSocketChannel openServerSocketChannel(ProtocolFamily f) throws IOException { check(f); return new ServerChannel(this); }
    @Override public SocketChannel openSocketChannel() throws IOException { return new TcpChannel(this, new Sock(Sock.STREAM)); }
    @Override public SocketChannel openSocketChannel(ProtocolFamily f) throws IOException { check(f); return openSocketChannel(); }
    private static void check(ProtocolFamily f) {
        if (f == null) throw new NullPointerException();
        if (f != StandardProtocolFamily.INET && f != StandardProtocolFamily.INET6) throw new UnsupportedOperationException("Protocol family not supported");
    }
}
