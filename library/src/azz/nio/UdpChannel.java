package azz.nio;

import android.system.ErrnoException;
import azz.Net;
import azz.Sock;
import java.io.FileDescriptor;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketAddress;
import java.net.SocketException;
import java.net.SocketOption;
import java.nio.ByteBuffer;
import java.nio.channels.AlreadyBoundException;
import java.nio.channels.AlreadyConnectedException;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.DatagramChannel;
import java.nio.channels.IllegalBlockingModeException;
import java.nio.channels.MembershipKey;
import java.nio.channels.MulticastChannel;
import java.nio.channels.NotYetConnectedException;
import java.nio.channels.UnsupportedAddressTypeException;
import java.nio.channels.spi.SelectorProvider;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Packets (UDP) as a channel. */
final class UdpChannel extends DatagramChannel implements Polled {
    /** No packet is longer. */
    private static final int MOST = 65536;
    private final Sock s;
    private final boolean four;
    private final Object reading = new Object(), writing = new Object();
    /** Who has sent the last packet, for whoever has `reading`: see `Net.receive`. */
    private final byte[] who = new byte[16];
    private final int[] about = new int[3];
    private InetSocketAddress last;
    private final List<Member> members = new ArrayList<>();
    private DatagramSocket view;

    UdpChannel(SelectorProvider p, boolean four) throws IOException { super(p); this.four = four; s = new Sock(Sock.PACKETS, four); s.fd(); }

    @Override public FileDescriptor file() { return s.file(); }
    @Override public int events(int ops) { return ops; }
    @Override public int ready(int events) { return events; }

    private void live() throws ClosedChannelException { if (!isOpen()) throw new ClosedChannelException(); }
    private InetSocketAddress check(SocketAddress to) {
        InetSocketAddress a = Flow.check(to);
        if (four && a.getAddress() instanceof Inet6Address) throw new UnsupportedAddressTypeException();
        return a;
    }
    @Override public DatagramChannel bind(SocketAddress to) throws IOException {
        live();
        if (s.bound) throw new AlreadyBoundException();
        try { s.bind(to == null ? new InetSocketAddress(0) : check(to)); } catch (ErrnoException e) { throw Flow.error(e); }
        return this;
    }
    @Override public DatagramChannel connect(SocketAddress to) throws IOException {
        InetSocketAddress a = check(to);
        live();
        if (s.connected) throw new AlreadyConnectedException();
        if (!s.bound) bind(null);
        try { Net.connect(s.file(), a.getAddress().getAddress(), Sock.scope(a.getAddress()), a.getPort(), -1); } catch (ErrnoException e) { throw Flow.error(e); }
        s.address = a.getAddress();
        s.port = a.getPort();
        s.connected = true;
        return this;
    }
    @Override public DatagramChannel disconnect() throws IOException {
        if (isOpen() && s.connected) { Net.disconnect(s.file()); s.connected = false; s.address = null; }
        return this;
    }
    @Override public boolean isConnected() { return s.connected && isOpen(); }

    /** The length of a packet; -1 if there is none and the channel does not wait. */
    private int take(byte[] b, int from, int n) throws IOException {
        boolean wait = Flow.begin(this);
        int k = -1;
        try { while (isOpen() && (k = Net.receive(s.file(), b, from, n, who, about, -1)) < 0 && wait) Flow.await(this, s.file(), Flow.IN, 0, null); } finally { Flow.end(this, wait, k >= 0); }
        return k;
    }
    private int take(ByteBuffer b) throws IOException {
        int at = b.position();
        if (!b.hasArray()) {
            byte[] some = new byte[Math.min(b.remaining(), MOST)];
            int k = take(some, 0, some.length);
            if (k > 0) b.put(some, 0, k);
            return k;
        }
        int k = take(b.array(), b.arrayOffset() + at, b.remaining());
        if (k > 0) b.position(at + k);
        return k;
    }
    @Override public SocketAddress receive(ByteBuffer b) throws IOException {
        Flow.writable(b);
        synchronized (reading) {
            live();
            if (!s.bound) bind(null);
            if (take(b) < 0) return null;
            byte[] a = Arrays.copyOf(who, about[0]);
            // Most often it is the same one again.
            if (last == null || last.getPort() != about[2] || Sock.scope(last.getAddress()) != about[1] || !Arrays.equals(last.getAddress().getAddress(), a)) last = new InetSocketAddress(Sock.address(a, about[1]), about[2]);
            return last;
        }
    }
    private void connected() throws IOException { live(); if (!s.connected) throw new NotYetConnectedException(); }
    @Override public int read(ByteBuffer b) throws IOException { Flow.writable(b); synchronized (reading) { connected(); return Math.max(take(b), 0); } }
    @Override public long read(ByteBuffer[] b, int at, int n) throws IOException {
        byte[] all = new byte[(int) Math.min(Flow.remaining(b, at, n, true), MOST)];
        synchronized (reading) {
            connected();
            int k = Math.max(take(all, 0, all.length), 0);
            Flow.scatter(all, k, b, at);
            return k;
        }
    }

    /** Send one packet, to an address or with null to whom the channel is connected. Returns its length; 0 if there is no room and the channel does not wait. */
    private int give(byte[] b, int from, int n, InetSocketAddress to) throws IOException {
        boolean wait = Flow.begin(this);
        int k = -1;
        byte[] a = to == null ? null : to.getAddress().getAddress();
        try { while (isOpen() && (k = Net.send(s.file(), b, from, n, a, to == null ? 0 : Sock.scope(to.getAddress()), to == null ? 0 : to.getPort(), -1)) < 0 && wait) Flow.await(this, s.file(), Flow.OUT, 0, null); }
        catch (ErrnoException e) { throw Flow.error(e); }
        finally { Flow.end(this, wait, k >= 0); }
        s.bound = true;
        return Math.max(k, 0);
    }
    private int give(ByteBuffer b, InetSocketAddress to) throws IOException {
        int n = b.remaining(), k;
        if (b.hasArray()) k = give(b.array(), b.arrayOffset() + b.position(), n, to);
        else { byte[] all = new byte[n]; b.duplicate().get(all); k = give(all, 0, n, to); }
        b.position(b.position() + k);
        return k;
    }
    @Override public int send(ByteBuffer b, SocketAddress to) throws IOException {
        if (b == null) throw new NullPointerException();
        InetSocketAddress a = check(to);
        synchronized (writing) {
            live();
            if (s.connected) { if (!a.getAddress().equals(s.address) || a.getPort() != s.port) throw new AlreadyConnectedException(); a = null; }
            else if (a.getPort() == 0) throw new SocketException("Can't send to port 0");
            return give(b, a);
        }
    }
    @Override public int write(ByteBuffer b) throws IOException { if (b == null) throw new NullPointerException(); synchronized (writing) { connected(); return give(b, null); } }
    @Override public long write(ByteBuffer[] b, int at, int n) throws IOException {
        // One that is too long stays so, for the system to say it.
        byte[] all = Flow.gather(b, at, n, (int) Math.min(Flow.remaining(b, at, n, false), MOST));
        synchronized (writing) { connected(); int k = give(all, 0, all.length, null); Flow.taken(k, b, at); return k; }
    }

    // ---- multicast ----

    @Override public MembershipKey join(InetAddress group, NetworkInterface on) throws IOException { return member(group, on, null); }
    @Override public MembershipKey join(InetAddress group, NetworkInterface on, InetAddress source) throws IOException { if (source == null) throw new NullPointerException("source address is null"); return member(group, on, source); }
    private MembershipKey member(InetAddress group, NetworkInterface on, InetAddress source) throws IOException {
        if (!group.isMulticastAddress()) throw new IllegalArgumentException("Group not a multicast address");
        if (on == null) throw new NullPointerException();
        if (four && group instanceof Inet6Address) throw new IllegalArgumentException("Only IPv6 sockets can join IPv6 multicast group");
        if (source != null) {
            if (source.isAnyLocalAddress()) throw new IllegalArgumentException("Source address is a wildcard address");
            check(group, source);
        }
        synchronized (members) {
            live();
            for (Member m : members) if (m.group.equals(group) && m.on.equals(on)) {
                if ((m.source == null) != (source == null)) throw new IllegalStateException("Already a member");
                if (source == null || source.equals(m.source)) return m;
            }
            Member m = new Member(group, on, source);
            m.tell(source, source == null ? 0 : 2);
            members.add(m);
            return m;
        }
    }
    private static void check(InetAddress group, InetAddress source) {
        if (source.isMulticastAddress()) throw new IllegalArgumentException("Source address is multicast address");
        if (source.getClass() != group.getClass()) throw new IllegalArgumentException("Source address is different type to group");
    }
    private final class Member extends MembershipKey {
        private final InetAddress group, source;
        private final NetworkInterface on;
        private final Set<InetAddress> blocked = new HashSet<>();

        Member(InetAddress group, NetworkInterface on, InetAddress source) { this.group = group; this.on = on; this.source = source; }
        void tell(InetAddress source, int what) throws IOException {
            try { Net.group(s.file(), group.getAddress(), source == null ? null : source.getAddress(), on.getIndex(), what); }
            catch (ErrnoException e) { if (e.errno == android.system.OsConstants.EOPNOTSUPP) throw new UnsupportedOperationException(); throw Flow.error(e); }
        }
        @Override public boolean isValid() { synchronized (members) { return isOpen() && members.contains(this); } }
        @Override public void drop() { synchronized (members) { if (isOpen() && members.remove(this)) try { tell(source, source == null ? 1 : 3); } catch (IOException e) { } } }
        private void check() { if (source != null) throw new IllegalStateException("key is source-specific"); if (!isValid()) throw new IllegalStateException("key is no longer valid"); }
        @Override public MembershipKey block(InetAddress a) throws IOException { synchronized (members) { check(); UdpChannel.check(group, a); if (!blocked.contains(a)) { tell(a, 4); blocked.add(a); } return this; } }
        @Override public MembershipKey unblock(InetAddress a) { synchronized (members) { check(); if (!blocked.remove(a)) throw new IllegalStateException("not blocked"); try { tell(a, 5); } catch (IOException e) { throw new AssertionError(e); } return this; } }
        @Override public MulticastChannel channel() { return UdpChannel.this; }
        @Override public InetAddress group() { return group; }
        @Override public NetworkInterface networkInterface() { return on; }
        @Override public InetAddress sourceAddress() { return source; }
        @Override public String toString() { return "<" + group.getHostAddress() + "," + on.getName() + (source == null ? "" : "," + source.getHostAddress()) + ">"; }
    }

    // ---- the rest ----

    @Override protected void implCloseSelectableChannel() { s.close(); }
    @Override protected void implConfigureBlocking(boolean on) { }
    @Override public SocketAddress getRemoteAddress() throws IOException { live(); return s.connected ? new InetSocketAddress(s.address, s.port) : null; }
    @Override public SocketAddress getLocalAddress() throws IOException { live(); return s.bound ? s.local() : null; }
    @Override public <T> DatagramChannel setOption(SocketOption<T> o, T value) throws IOException { live(); s.set(o, value); return this; }
    @Override public <T> T getOption(SocketOption<T> o) throws IOException { live(); return s.get(o); }
    @Override public Set<SocketOption<?>> supportedOptions() { return s.options(); }
    @Override public DatagramSocket socket() { synchronized (members) { if (view == null) view = new View(this); return view; } }

    /** The same as a java.net.DatagramSocket. Sending and receiving with that need the blocking mode. */
    private static final class View extends DatagramSocket {
        private final UdpChannel c;
        View(UdpChannel c) { super(c.s); this.c = c; }
        private void blocking() { if (!c.isBlocking()) throw new IllegalBlockingModeException(); }
        @Override public void send(DatagramPacket p) throws IOException { blocking(); super.send(p); }
        @Override public void receive(DatagramPacket p) throws IOException {
            blocking();
            if (!isBound()) bind(null);
            boolean wait = Flow.begin(c), done = false;
            try { if (c.isOpen()) Flow.await(c, c.file(), Flow.IN, getSoTimeout(), "Receive timed out"); done = c.isOpen(); }
            finally { try { Flow.end(c, wait, done); } catch (AsynchronousCloseException e) { throw new SocketException("Socket closed"); } }
            super.receive(p);
        }
        @Override public DatagramChannel getChannel() { return c; }
        @Override public void close() { try { c.close(); } catch (IOException e) { } }
    }
}
