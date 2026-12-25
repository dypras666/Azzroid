package same;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Packets (UDP) between sockets of the same program. Nothing leaves the computer: groups are only joined on the loopback interface. */
class Datagrams {
    static String text(DatagramPacket p) { return new String(p.getData(), p.getOffset(), p.getLength()); }
    /** Only the class: Android has other messages than the JDK. */
    static void kind(Out o, String what, Callable<?> c) { try { Object r = c.call(); o.p(what, r); } catch (java.nio.channels.UnsupportedAddressTypeException e) { o.p(what, IllegalArgumentException.class.getName()); } catch (Throwable e) { o.p(what, e.getClass().getName()); } }
    static NetworkInterface loopback() throws Exception { for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) if (n.isLoopback()) return n; return null; }

    static void run(Out o) throws Exception {
        InetAddress me = InetAddress.getByName("127.0.0.1"), six = InetAddress.getByName("::1");
        packets(o, me);
        DatagramSocket a = new DatagramSocket(0, me), b = new DatagramSocket(new InetSocketAddress(me, 0));
        a.setSoTimeout(5000); b.setSoTimeout(5000);
        o.p("new", a.isBound() + " " + a.isConnected() + " " + a.isClosed() + " " + a.getInetAddress() + " " + a.getPort() + " " + a.getRemoteSocketAddress() + " " + a.getLocalAddress() + " " + (a.getLocalPort() > 0) + " " + a.getLocalSocketAddress().equals(new InetSocketAddress(me, a.getLocalPort())) + " " + a.getChannel());
        // There and back, and who it was.
        a.send(new DatagramPacket("halo".getBytes(), 4, me, b.getLocalPort()));
        DatagramPacket p = new DatagramPacket(new byte[100], 100);
        b.receive(p); o.p("received", text(p) + " " + p.getLength() + " " + p.getAddress() + " " + (p.getPort() == a.getLocalPort()) + " " + p.getSocketAddress().equals(a.getLocalSocketAddress()));
        p.setData("dunia".getBytes()); b.send(p); p = new DatagramPacket(new byte[100], 100); a.receive(p); o.p("answer", text(p) + " " + (p.getPort() == b.getLocalPort()));
        // A packet is cut to the buffer, and the rest is lost. The next one may be longer again.
        a.send(new DatagramPacket("0123456789".getBytes(), 10, b.getLocalSocketAddress())); a.send(new DatagramPacket("abcdefghij".getBytes(), 2, 6, b.getLocalSocketAddress()));
        p = new DatagramPacket(new byte[20], 3, 4); b.receive(p); o.p("cut", text(p) + " " + p.getOffset() + " " + p.getLength());
        p.setLength(8); b.receive(p); o.p("the next", text(p) + " " + p.getOffset() + " " + p.getLength());
        // The length of what came does not limit what comes.
        a.send(new DatagramPacket("x".getBytes(), 1, b.getLocalSocketAddress())); a.send(new DatagramPacket("longer".getBytes(), 6, b.getLocalSocketAddress()));
        p = new DatagramPacket(new byte[10], 10); b.receive(p); String first = text(p); b.receive(p); o.p("room", first + " " + text(p));
        // Nothing at all is a packet too.
        a.send(new DatagramPacket(new byte[0], 0, b.getLocalSocketAddress())); b.receive(p); o.p("empty", p.getLength() + " " + (p.getPort() == a.getLocalPort()));
        a.send(new DatagramPacket("zz".getBytes(), 2, b.getLocalSocketAddress())); DatagramPacket none = new DatagramPacket(new byte[0], 0); b.receive(none); o.p("no room", none.getLength() + " " + (none.getPort() == a.getLocalPort()));
        // The biggest one there is, in both directions, and one that is too big.
        byte[] big = new byte[60000]; new Random(3).nextBytes(big); b.setReceiveBufferSize(200000); a.setSendBufferSize(100000);
        a.send(new DatagramPacket(big, big.length, b.getLocalSocketAddress())); p = new DatagramPacket(new byte[65536], 65536); b.receive(p); o.p("big", p.getLength() + " " + Arrays.equals(big, Arrays.copyOf(p.getData(), p.getLength())));
        try { a.send(new DatagramPacket(new byte[70000], 70000, b.getLocalSocketAddress())); o.p("too big", "sent"); } catch (IOException e) { o.p("too big", "refused"); }
        // Timeouts.
        b.setSoTimeout(60); long t = System.nanoTime(); kind(o, "timeout", () -> { b.receive(new DatagramPacket(new byte[1], 1)); return "something"; }); long ms = (System.nanoTime() - t) / 1000000; o.p("waited", ms >= 50 && ms < 2000);
        a.send(new DatagramPacket("again".getBytes(), 5, b.getLocalSocketAddress())); p = new DatagramPacket(new byte[100], 100); b.receive(p); o.p("goes on after a timeout", text(p)); b.setSoTimeout(5000);
        options(o, a, b);
        connecting(o, a, b, me);
        closing(o, me);
        binding(o, me);
        o.p("both families", six(six, me));
        many(o, me);
        groups(o);
        a.close(); b.close(); b.close();
        o.p("closed", a.isBound() + " " + a.isConnected() + " " + a.isClosed() + " " + a.getLocalAddress() + " " + a.getLocalPort() + " " + a.getLocalSocketAddress());
    }

    static void packets(Out o, InetAddress me) {
        DatagramPacket p = new DatagramPacket(new byte[10], 2, 5);
        o.p("packet", p.getAddress() + " " + p.getPort() + " " + p.getOffset() + " " + p.getLength() + " " + p.getData().length + " " + p.getSocketAddress());
        p.setLength(8); o.p("length", p.getLength()); kind(o, "too long", () -> { p.setLength(9); return 0; }); kind(o, "negative", () -> { p.setLength(-1); return 0; });
        kind(o, "offset", () -> new DatagramPacket(new byte[4], 3, 2)); kind(o, "offset < 0", () -> new DatagramPacket(new byte[4], -1, 2)); kind(o, "overflow", () -> new DatagramPacket(new byte[4], 1, Integer.MAX_VALUE)); kind(o, "no buffer", () -> new DatagramPacket(null, 0));
        p.setData(new byte[7]); o.p("data", p.getOffset() + " " + p.getLength()); p.setData(new byte[7], 1, 3); o.p("data at", p.getOffset() + " " + p.getLength()); kind(o, "data beyond", () -> { p.setData(new byte[3], 2, 2); return 0; });
        o.t("port", () -> { p.setPort(70000); return 0; }); kind(o, "port < 0", () -> { p.setPort(-1); return 0; }); p.setAddress(me); p.setPort(9); o.p("address", p.getAddress() + " " + p.getPort() + " " + p.getSocketAddress()); p.setAddress(null); o.p("no address", p.getAddress());
        kind(o, "unresolved", () -> { p.setSocketAddress(InetSocketAddress.createUnresolved("nowhere", 1)); return 0; }); kind(o, "null", () -> { p.setSocketAddress(null); return 0; });
        o.p("all of it", new DatagramPacket(new byte[4], 1, 2, me, 5).getSocketAddress() + " " + new DatagramPacket(new byte[4], 2, new InetSocketAddress(me, 6)).getPort());
    }

    static void options(Out o, DatagramSocket a, DatagramSocket b) throws Exception {
        o.p("defaults", a.getBroadcast() + " " + a.getReuseAddress() + " " + a.getTrafficClass() + " " + a.getSoTimeout());
        a.setBroadcast(false); a.setReuseAddress(true); a.setTrafficClass(0x10); a.setSoTimeout(77); o.p("changed", a.getBroadcast() + " " + a.getReuseAddress() + " " + a.getSoTimeout()); a.setBroadcast(true); a.setSoTimeout(5000);
        a.setReceiveBufferSize(20000); a.setSendBufferSize(20000); o.p("buffers", (a.getReceiveBufferSize() >= 20000) + " " + (a.getSendBufferSize() >= 20000));
        kind(o, "timeout < 0", () -> { a.setSoTimeout(-1); return 0; }); kind(o, "size 0", () -> { a.setReceiveBufferSize(0); return 0; }); kind(o, "send size 0", () -> { a.setSendBufferSize(0); return 0; }); kind(o, "class 256", () -> { a.setTrafficClass(256); return 0; }); kind(o, "class -1", () -> { a.setTrafficClass(-1); return 0; });
        a.setOption(StandardSocketOptions.SO_BROADCAST, false); o.p("option", a.getOption(StandardSocketOptions.SO_BROADCAST) + " " + a.getBroadcast() + " " + a.supportedOptions().contains(StandardSocketOptions.IP_MULTICAST_TTL) + " " + a.supportedOptions().contains(StandardSocketOptions.TCP_NODELAY)); a.setBroadcast(true);
        kind(o, "not for this", () -> a.getOption(StandardSocketOptions.TCP_NODELAY)); kind(o, "null option", () -> a.getOption(null)); kind(o, "null value", () -> a.setOption(StandardSocketOptions.SO_SNDBUF, null));
        o.p("names", StandardSocketOptions.SO_SNDBUF + " " + StandardSocketOptions.SO_SNDBUF.name() + " " + StandardSocketOptions.SO_SNDBUF.type() + " " + StandardSocketOptions.IP_MULTICAST_IF.type());
    }

    static void connecting(Out o, DatagramSocket a, DatagramSocket b, InetAddress me) throws Exception {
        kind(o, "no address", () -> { a.send(new DatagramPacket(new byte[1], 1)); return "sent"; });
        // What came before the connection is not from there.
        try (DatagramSocket stranger = new DatagramSocket(0, me)) {
            stranger.send(new DatagramPacket("before".getBytes(), 6, a.getLocalSocketAddress())); Thread.sleep(20);
            a.connect(b.getLocalSocketAddress());
            stranger.send(new DatagramPacket("stranger".getBytes(), 8, a.getLocalSocketAddress()));
        }
        o.p("connected", a.isConnected() + " " + a.getInetAddress() + " " + (a.getPort() == b.getLocalPort()) + " " + a.getRemoteSocketAddress().equals(b.getLocalSocketAddress()));
        DatagramPacket p = new DatagramPacket("to b".getBytes(), 4); a.send(p); o.p("filled in", p.getAddress() + " " + (p.getPort() == b.getLocalPort()));
        DatagramPacket q = new DatagramPacket(new byte[50], 50); b.receive(q); q.setData("to a".getBytes()); b.send(q); q = new DatagramPacket(new byte[50], 50); a.receive(q); o.p("only from there", text(q));
        a.setSoTimeout(50); kind(o, "nothing else", () -> { DatagramPacket x = new DatagramPacket(new byte[50], 50); a.receive(x); return text(x); }); a.setSoTimeout(5000);
        kind(o, "to another", () -> { a.send(new DatagramPacket(new byte[1], 1, me, a.getLocalPort())); return "sent"; });
        int port = a.getLocalPort(); a.disconnect(); o.p("disconnected", a.isConnected() + " " + a.getInetAddress() + " " + a.getPort() + " " + a.getRemoteSocketAddress() + " " + (a.getLocalPort() == port)); a.disconnect();
        try (DatagramSocket x = new DatagramSocket(0, me)) { x.send(new DatagramPacket("anybody".getBytes(), 7, a.getLocalSocketAddress())); q = new DatagramPacket(new byte[50], 50); a.receive(q); o.p("from anybody again", text(q)); }
        // Nobody is there.
        DatagramSocket gone = new DatagramSocket(0, me); int dead = gone.getLocalPort(); gone.close();
        try (DatagramSocket c = new DatagramSocket()) {
            c.setSoTimeout(5000); c.connect(new InetSocketAddress(me, dead)); c.send(new DatagramPacket(new byte[1], 1));
            kind(o, "nobody there", () -> { c.receive(new DatagramPacket(new byte[1], 1)); return "something"; });
            c.connect(b.getLocalSocketAddress()); c.send(new DatagramPacket("second".getBytes(), 6)); q = new DatagramPacket(new byte[50], 50); b.receive(q); o.p("connected again", text(q) + " " + (q.getPort() == c.getLocalPort()));
        }
        try (DatagramSocket c = new DatagramSocket(null)) {
            o.p("not bound", c.isBound() + " " + c.getLocalPort() + " " + c.getLocalAddress() + " " + c.getLocalSocketAddress()); c.connect(b.getLocalAddress(), b.getLocalPort()); o.p("bound by connecting", c.isBound() + " " + (c.getLocalPort() > 0) + " " + c.isConnected() + " " + c.getLocalAddress());
            kind(o, "null", () -> { c.connect(null); return 0; }); kind(o, "null address", () -> { c.connect(null, 1); return 0; }); kind(o, "port", () -> { c.connect(me, -5); return 0; }); kind(o, "unresolved", () -> { c.connect(InetSocketAddress.createUnresolved("nowhere", 1)); return 0; }); kind(o, "another kind", () -> { c.connect(new SocketAddress() { }); return 0; });
        }
    }

    static void closing(Out o, InetAddress me) throws Exception {
        DatagramSocket s = new DatagramSocket(0, me);
        Thread closer = new Thread(() -> { try { Thread.sleep(50); } catch (InterruptedException e) { } s.close(); }); closer.start();
        o.t("closed while receiving", () -> { s.receive(new DatagramPacket(new byte[1], 1)); return "something"; }); closer.join();
        kind(o, "receive when closed", () -> { s.receive(new DatagramPacket(new byte[1], 1)); return 0; }); kind(o, "send when closed", () -> { s.send(new DatagramPacket(new byte[1], 1, me, 9)); return 0; }); kind(o, "option when closed", () -> s.getBroadcast()); kind(o, "timeout when closed", () -> s.getSoTimeout()); kind(o, "bind when closed", () -> { s.bind(null); return 0; }); s.connect(me, 9); s.disconnect(); o.p("after", s.isConnected() + " " + s.isClosed() + " " + s.isBound());
        // Several wait at once and all find out.
        DatagramSocket t = new DatagramSocket(0, me); AtomicInteger out = new AtomicInteger(); List<Thread> all = new ArrayList<>();
        for (int i = 0; i < 5; i++) { Thread x = new Thread(() -> { try { t.receive(new DatagramPacket(new byte[1], 1)); } catch (SocketException e) { out.incrementAndGet(); } catch (IOException e) { } }); x.start(); all.add(x); }
        Thread.sleep(50); t.close(); for (Thread x : all) x.join(5000); o.p("all of them", out);
        // An interrupt is not for a plain socket.
        DatagramSocket u = new DatagramSocket(0, me); u.setSoTimeout(100); Thread waiting = Thread.currentThread(); new Thread(() -> { try { Thread.sleep(20); } catch (InterruptedException e) { } waiting.interrupt(); }).start();
        kind(o, "interrupted", () -> { u.receive(new DatagramPacket(new byte[1], 1)); return 0; }); o.p("flag", Thread.interrupted()); u.close();
    }

    static void binding(Out o, InetAddress me) throws Exception {
        DatagramSocket s = new DatagramSocket(0, me); kind(o, "in use", () -> new DatagramSocket(s.getLocalPort(), me)); kind(o, "bound twice", () -> { s.bind(new InetSocketAddress(me, 0)); return 0; }); s.close();
        kind(o, "not ours", () -> new DatagramSocket(0, InetAddress.getByName("192.0.2.1"))); kind(o, "port 70000", () -> new DatagramSocket(70000)); kind(o, "unresolved", () -> new DatagramSocket(InetSocketAddress.createUnresolved("nowhere", 1))); kind(o, "another kind", () -> new DatagramSocket(new SocketAddress() { }));
        try (DatagramSocket any = new DatagramSocket(); DatagramSocket x = new DatagramSocket(0, me)) {
            any.setSoTimeout(5000); o.p("everywhere", any.getLocalAddress().isAnyLocalAddress() + " " + (any.getLocalPort() > 0) + " " + ((InetSocketAddress) any.getLocalSocketAddress()).getAddress().isAnyLocalAddress());
            x.send(new DatagramPacket("a".getBytes(), 1, me, any.getLocalPort())); DatagramPacket p = new DatagramPacket(new byte[5], 5); any.receive(p); o.p("from", p.getAddress() + " " + p.getAddress().getClass().getSimpleName() + " " + (p.getPort() == x.getLocalPort()));
            p.setData("b".getBytes()); any.send(p); x.setSoTimeout(5000); p = new DatagramPacket(new byte[5], 5); x.receive(p); o.p("and back", p.getAddress() + " " + (p.getPort() == any.getLocalPort()));
        }
    }

    static String six(InetAddress six, InetAddress me) throws Exception {
        StringBuilder out = new StringBuilder();
        try (DatagramSocket any = new DatagramSocket(); DatagramSocket x = new DatagramSocket(0, six); DatagramSocket four = new DatagramSocket(0, me)) {
            any.setSoTimeout(5000); x.setSoTimeout(5000); four.setSoTimeout(5000);
            DatagramPacket p = new DatagramPacket(new byte[9], 9);
            x.send(new DatagramPacket("six".getBytes(), 3, six, any.getLocalPort())); any.receive(p); out.append(text(p)).append(' ').append(p.getAddress().isLoopbackAddress()).append(p.getAddress() instanceof Inet6Address ? 6 : 4).append(' ').append(p.getPort() == x.getLocalPort());
            p.setData("back".getBytes()); any.send(p); p = new DatagramPacket(new byte[9], 9); x.receive(p); out.append(' ').append(text(p)).append(' ').append(p.getAddress().isLoopbackAddress()).append(p.getAddress() instanceof Inet6Address ? 6 : 4).append(' ').append(p.getPort() == any.getLocalPort());
            four.send(new DatagramPacket("four".getBytes(), 4, me, any.getLocalPort())); p = new DatagramPacket(new byte[9], 9); any.receive(p); out.append(' ').append(text(p)).append(' ').append(p.getAddress().isLoopbackAddress()).append(p.getAddress() instanceof Inet6Address ? 6 : 4);
            p.setData("4".getBytes()); any.send(p); p = new DatagramPacket(new byte[9], 9); four.receive(p); out.append(' ').append(text(p)).append(' ').append(p.getAddress().isLoopbackAddress()).append(p.getAddress() instanceof Inet6Address ? 6 : 4);
            any.connect(new InetSocketAddress(six, x.getLocalPort())); any.send(new DatagramPacket("con".getBytes(), 3)); p = new DatagramPacket(new byte[9], 9); x.receive(p); out.append(' ').append(text(p)).append(' ').append(any.getInetAddress().equals(six));
        }
        return out.toString();
    }

    /** Several senders and receivers on the same sockets. */
    static void many(Out o, InetAddress me) throws Exception {
        try (DatagramSocket s = new DatagramSocket(0, me)) {
            s.setSoTimeout(10000); s.setReceiveBufferSize(400000);
            Thread echo = new Thread(() -> { try { DatagramPacket p = new DatagramPacket(new byte[100], 100); while (true) { p.setLength(100); s.receive(p); s.send(p); } } catch (IOException e) { } }); echo.start();
            ExecutorService ex = Executors.newFixedThreadPool(8); List<Future<Long>> all = new ArrayList<>();
            for (int i = 0; i < 24; i++) { final int k = i; all.add(ex.submit(() -> { long sum = 0; try (DatagramSocket c = new DatagramSocket(0, me)) { c.setSoTimeout(10000); for (int j = 0; j < 25; j++) { byte[] b = {(byte) k, (byte) j}; c.send(new DatagramPacket(b, 2, me, s.getLocalPort())); DatagramPacket p = new DatagramPacket(new byte[10], 10); c.receive(p); if (p.getLength() != 2 || p.getData()[0] != k || p.getData()[1] != j) throw new IllegalStateException("another's packet"); sum += k * 100 + j; } } return sum; })); }
            long sum = 0; for (Future<Long> f : all) sum += f.get(30, TimeUnit.SECONDS); o.p("many", sum); ex.shutdown(); s.close(); echo.join(5000); o.p("echo is over", !echo.isAlive());
        }
        // Opened and closed again and again.
        int n = 0; for (int i = 0; i < 1500; i++) try (DatagramSocket s = new DatagramSocket(0, me)) { if (s.getLocalPort() > 0) n++; } o.p("one after the other", n);
    }

    /** With a time to live of 0, so that nothing gets out even if an interface is not the one that it should be. */
    static void groups(Out o) throws Exception {
        NetworkInterface lo = loopback(); InetAddress four = InetAddress.getByName("239.192.5.7"), group = InetAddress.getByName("ff11::57");
        try (MulticastSocket s = new MulticastSocket(0); MulticastSocket t = new MulticastSocket(new InetSocketAddress(0))) {
            s.setSoTimeout(5000);
            o.p("multicast", s.getTimeToLive() + " " + s.getLoopbackMode() + " " + s.getReuseAddress() + " " + s.isBound() + " " + s.getTTL() + " " + s.getInterface());
            t.setTimeToLive(0); s.joinGroup(new InetSocketAddress(group, 0), lo); t.setNetworkInterface(lo); o.p("interface", t.getNetworkInterface().equals(lo) + " " + t.getTimeToLive());
            t.send(new DatagramPacket("to all".getBytes(), 6, group, s.getLocalPort())); DatagramPacket p = new DatagramPacket(new byte[50], 50); s.receive(p); o.p("group", text(p) + " " + (p.getPort() == t.getLocalPort()) + " " + (p.getAddress() instanceof Inet6Address));
            t.send(new DatagramPacket("ttl".getBytes(), 3, group, s.getLocalPort()), (byte) 0); p.setLength(50); s.receive(p); o.p("with a ttl", text(p) + " " + t.getTimeToLive());
            kind(o, "joined twice", () -> { s.joinGroup(new InetSocketAddress(group, 0), lo); return 0; });
            t.setLoopbackMode(true); o.p("loopback mode", t.getLoopbackMode()); s.setSoTimeout(80); t.send(new DatagramPacket("unheard".getBytes(), 7, group, s.getLocalPort())); kind(o, "does not hear itself", () -> { DatagramPacket x = new DatagramPacket(new byte[50], 50); s.receive(x); return text(x); }); t.setLoopbackMode(false);
            s.leaveGroup(new InetSocketAddress(group, 0), lo); t.send(new DatagramPacket("nobody".getBytes(), 6, group, s.getLocalPort())); kind(o, "left", () -> { DatagramPacket x = new DatagramPacket(new byte[50], 50); s.receive(x); return text(x); });
            kind(o, "left twice", () -> { s.leaveGroup(new InetSocketAddress(group, 0), lo); return 0; });
            // The same for IPv4 on the same socket, apart from sending: macOS only takes the interface for that from sockets for IPv4.
            s.joinGroup(new InetSocketAddress(four, 0), lo); kind(o, "joined twice (4)", () -> { s.joinGroup(new InetSocketAddress(four, 0), lo); return 0; }); s.leaveGroup(new InetSocketAddress(four, 0), lo); kind(o, "left twice (4)", () -> { s.leaveGroup(new InetSocketAddress(four, 0), lo); return 0; });
            kind(o, "not a group", () -> { s.joinGroup(new InetSocketAddress("127.0.0.1", 0), lo); return 0; }); kind(o, "not a group either", () -> { s.leaveGroup(InetAddress.getByName("127.0.0.1")); return 0; }); kind(o, "null", () -> { s.joinGroup((InetAddress) null); return 0; }); kind(o, "null group", () -> { s.joinGroup(null, null); return 0; }); kind(o, "another kind", () -> { s.joinGroup(new SocketAddress() { }, lo); return 0; }); kind(o, "unresolved", () -> { s.joinGroup(InetSocketAddress.createUnresolved("nowhere", 1), lo); return 0; });
            kind(o, "ttl", () -> { s.setTimeToLive(256); return 0; }); kind(o, "ttl < 0", () -> { s.setTimeToLive(-1); return 0; }); s.setTTL((byte) 200); o.p("ttl as a byte", s.getTimeToLive() + " " + s.getTTL());
            s.close(); kind(o, "join when closed", () -> { s.joinGroup(new InetSocketAddress(group, 0), lo); return 0; }); kind(o, "ttl when closed", () -> s.getTimeToLive()); kind(o, "interface when closed", () -> s.getNetworkInterface());
        }
        try (MulticastSocket s = new MulticastSocket(null)) { o.p("not bound", s.isBound() + " " + s.getReuseAddress()); s.bind(new InetSocketAddress(0)); o.p("now", s.isBound()); }
        // Newer versions of Java have these for every socket for packets.
        try (DatagramSocket s = new DatagramSocket(0); DatagramSocket t = new DatagramSocket(0)) {
            s.setSoTimeout(5000); DatagramSocket.class.getMethod("joinGroup", SocketAddress.class, NetworkInterface.class).invoke(s, new InetSocketAddress(group, 0), lo); t.setOption(StandardSocketOptions.IP_MULTICAST_IF, lo); t.setOption(StandardSocketOptions.IP_MULTICAST_TTL, 0); o.p("plain", t.getOption(StandardSocketOptions.IP_MULTICAST_IF).equals(lo) + " " + t.getOption(StandardSocketOptions.IP_MULTICAST_TTL) + " " + t.getOption(StandardSocketOptions.IP_MULTICAST_LOOP));
            t.send(new DatagramPacket("plain".getBytes(), 5, group, s.getLocalPort())); DatagramPacket p = new DatagramPacket(new byte[50], 50); s.receive(p); o.p("plain group", text(p)); DatagramSocket.class.getMethod("leaveGroup", SocketAddress.class, NetworkInterface.class).invoke(s, new InetSocketAddress(group, 0), lo);
        }
    }
}
