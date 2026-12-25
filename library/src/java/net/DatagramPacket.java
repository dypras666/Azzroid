package java.net;

/** Bytes to be sent to somebody, or room for some that come and from whom they came. */
public final class DatagramPacket {
    byte[] data;
    /** `room` is what a packet that comes may fill, whatever the length of the last one was. */
    int offset, length, room, port;
    InetAddress address;

    public DatagramPacket(byte[] b, int offset, int length) { setData(b, offset, length); }
    public DatagramPacket(byte[] b, int length) { this(b, 0, length); }
    public DatagramPacket(byte[] b, int offset, int length, InetAddress address, int port) { this(b, offset, length); setAddress(address); setPort(port); }
    public DatagramPacket(byte[] b, int offset, int length, SocketAddress to) { this(b, offset, length); setSocketAddress(to); }
    public DatagramPacket(byte[] b, int length, InetAddress address, int port) { this(b, 0, length, address, port); }
    public DatagramPacket(byte[] b, int length, SocketAddress to) { this(b, 0, length, to); }

    public synchronized InetAddress getAddress() { return address; }
    public synchronized int getPort() { return port; }
    public synchronized byte[] getData() { return data; }
    public synchronized int getOffset() { return offset; }
    public synchronized int getLength() { return length; }
    public synchronized SocketAddress getSocketAddress() { return new InetSocketAddress(address, port); }

    public synchronized void setData(byte[] b, int offset, int length) {
        if (length < 0 || offset < 0 || length > b.length - offset) throw new IllegalArgumentException("illegal length or offset");
        data = b;
        this.offset = offset;
        this.length = room = length;
    }
    public synchronized void setData(byte[] b) { setData(b, 0, b.length); }
    public synchronized void setLength(int n) {
        if (n < 0 || n > data.length - offset) throw new IllegalArgumentException("illegal length");
        length = room = n;
    }
    public synchronized void setAddress(InetAddress a) { address = a; }
    public synchronized void setPort(int p) { if (p < 0 || p > 65535) throw new IllegalArgumentException("Port out of range:" + p); port = p; }
    public synchronized void setSocketAddress(SocketAddress to) {
        if (!(to instanceof InetSocketAddress)) throw new IllegalArgumentException("unsupported address type");
        InetSocketAddress a = (InetSocketAddress) to;
        if (a.isUnresolved()) throw new IllegalArgumentException("unresolved address");
        setAddress(a.getAddress());
        setPort(a.getPort());
    }
}
