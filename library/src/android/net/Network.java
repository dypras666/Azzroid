package android.net;

import java.io.FileDescriptor;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.URL;
import java.net.URLConnection;
import java.net.UnknownHostException;
import javax.net.SocketFactory;

/** A network that this computer has been in. As it is never in two of them, whatever goes through one goes the usual way. */
public class Network extends Packed {
    private static final long MAGIC = 0xcafed00dL;
    private final int number;

    Network(int number) { this.number = number; }
    public InetAddress[] getAllByName(String host) throws UnknownHostException { return InetAddress.getAllByName(host); }
    public InetAddress getByName(String host) throws UnknownHostException { return InetAddress.getByName(host); }
    public SocketFactory getSocketFactory() { return SocketFactory.getDefault(); }
    public URLConnection openConnection(URL u) throws IOException { return u.openConnection(); }
    public URLConnection openConnection(URL u, java.net.Proxy p) throws IOException { if (p == null) throw new IllegalArgumentException("proxy is null"); return u.openConnection(p); }
    public void bindSocket(Socket s) throws IOException { if (s.isConnected()) throw new SocketException("Socket is connected"); if (s.isClosed()) throw new SocketException("Socket is closed"); }
    public void bindSocket(DatagramSocket s) throws IOException { if (s.isClosed()) throw new SocketException("Socket is closed"); }
    public void bindSocket(FileDescriptor f) throws IOException { if (!f.valid()) throw new SocketException("Bad file descriptor"); }
    public static Network fromNetworkHandle(long h) {
        if (h == 0) throw new IllegalArgumentException("Network.fromNetworkHandle refusing to instantiate NETID_UNSET Network.");
        if ((int) h != (int) MAGIC || h >>> 32 == 0) throw new IllegalArgumentException("Value passed to fromNetworkHandle() is not a network handle.");
        return new Network((int) (h >>> 32));
    }
    public long getNetworkHandle() { return (long) number << 32 | MAGIC; }
    @Override public boolean equals(Object o) { return o instanceof Network && number == ((Network) o).number; }
    @Override public int hashCode() { return number * 11; }
    @Override public String toString() { return Integer.toString(number); }
}
