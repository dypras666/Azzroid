package javax.net;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.SocketException;

/** Makes server sockets, so that a program can be given other ones. */
public abstract class ServerSocketFactory {
    private static final class Plain extends ServerSocketFactory {
        static final ServerSocketFactory IT = new Plain();
        @Override public ServerSocket createServerSocket() throws IOException { return new ServerSocket(); }
        @Override public ServerSocket createServerSocket(int port) throws IOException { return new ServerSocket(port); }
        @Override public ServerSocket createServerSocket(int port, int backlog) throws IOException { return new ServerSocket(port, backlog); }
        @Override public ServerSocket createServerSocket(int port, int backlog, InetAddress a) throws IOException { return new ServerSocket(port, backlog, a); }
    }

    protected ServerSocketFactory() { }
    public static ServerSocketFactory getDefault() { return Plain.IT; }
    /** One that is not bound yet. */
    public ServerSocket createServerSocket() throws IOException { throw new SocketException("Unbound server sockets not implemented"); }
    public abstract ServerSocket createServerSocket(int port) throws IOException;
    public abstract ServerSocket createServerSocket(int port, int backlog) throws IOException;
    public abstract ServerSocket createServerSocket(int port, int backlog, InetAddress a) throws IOException;
}
