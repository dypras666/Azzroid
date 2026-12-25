package javax.net;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.UnknownHostException;

/** Makes sockets, so that a program can be given other ones. */
public abstract class SocketFactory {
    private static final class Plain extends SocketFactory {
        static final SocketFactory IT = new Plain();
        @Override public Socket createSocket() { return new Socket(); }
        @Override public Socket createSocket(String host, int port) throws IOException { return new Socket(host, port); }
        @Override public Socket createSocket(InetAddress a, int port) throws IOException { return new Socket(a, port); }
        @Override public Socket createSocket(String host, int port, InetAddress from, int fromPort) throws IOException { return new Socket(host, port, from, fromPort); }
        @Override public Socket createSocket(InetAddress a, int port, InetAddress from, int fromPort) throws IOException { return new Socket(a, port, from, fromPort); }
    }

    protected SocketFactory() { }
    public static SocketFactory getDefault() { return Plain.IT; }
    /** One that is not connected yet. */
    public Socket createSocket() throws IOException {
        SocketException e = new SocketException("Unconnected sockets not implemented");
        e.initCause(new UnsupportedOperationException());
        throw e;
    }
    public abstract Socket createSocket(String host, int port) throws IOException, UnknownHostException;
    public abstract Socket createSocket(String host, int port, InetAddress from, int fromPort) throws IOException, UnknownHostException;
    public abstract Socket createSocket(InetAddress a, int port) throws IOException;
    public abstract Socket createSocket(InetAddress a, int port, InetAddress from, int fromPort) throws IOException;
}
