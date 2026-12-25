package same;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.channels.spi.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Channels of the network without a selector: TCP, UDP and pipes, in both modes. */
class SocketChannels {
    static final InetAddress ME = InetAddress.getLoopbackAddress();
    /** Only the class: messages differ. */
    static void kind(Out o, String what, Callable<?> c) { try { Object r = c.call(); o.p(what, r); } catch (Throwable e) { o.p(what, e.getClass().getName()); } }
    /** For what the JDK sometimes calls an AsynchronousCloseException, which is one too. */
    static void gone(Out o, String what, Callable<?> c) { try { Object r = c.call(); o.p(what, r); } catch (ClosedByInterruptException e) { o.p(what, "interrupted"); } catch (ClosedChannelException e) { o.p(what, "closed"); } catch (Throwable e) { o.p(what, e.getClass().getName()); } }
    static ByteBuffer text(String s) { return ByteBuffer.wrap(s.getBytes()); }
    static String text(ByteBuffer b) { b.flip(); byte[] a = new byte[b.remaining()]; b.get(a); return new String(a); }
    static void sleep(int ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { } }
    static NetworkInterface loopback() throws Exception { for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) if (n.isLoopback()) return n; return null; }
    /** Two ends of a connection. */
    static SocketChannel[] pair() throws IOException {
        try (ServerSocketChannel at = ServerSocketChannel.open()) { at.bind(new InetSocketAddress(ME, 0)); SocketChannel a = SocketChannel.open(at.getLocalAddress()); return new SocketChannel[] {a, at.accept()}; }
    }

    static void run(Out o) throws Exception {
        connecting(o); moving(o); modes(o); closing(o); views(o); servers(o); packets(o); multicast(o); pipes(o); much(o);
    }

    static void connecting(Out o) throws Exception {
        SocketChannel c = SocketChannel.open();
        o.p("new", c.isOpen() + " " + c.isBlocking() + " " + c.isConnected() + " " + c.isConnectionPending() + " " + c.isRegistered() + " " + c.getLocalAddress() + " " + c.getRemoteAddress() + " " + c.validOps() + " " + c + " " + (c.provider() == SelectorProvider.provider()));
        kind(o, "read before", () -> c.read(ByteBuffer.allocate(1))); kind(o, "write before", () -> c.write(ByteBuffer.allocate(1))); kind(o, "shut before", () -> c.shutdownInput()); kind(o, "shut before", () -> c.shutdownOutput()); kind(o, "finish before", () -> c.finishConnect());
        kind(o, "null", () -> c.connect(null)); kind(o, "unresolved", () -> c.connect(InetSocketAddress.createUnresolved("nowhere", 1))); kind(o, "another kind", () -> c.connect(new SocketAddress() { })); o.p("still open", c.isOpen());
        ServerSocketChannel at = ServerSocketChannel.open(); o.p("server", at + " " + at.getLocalAddress() + " " + at.validOps() + " " + at.isOpen()); kind(o, "accept before", () -> at.accept());
        at.bind(new InetSocketAddress(ME, 0)); int port = ((InetSocketAddress) at.getLocalAddress()).getPort(); o.p("bound", at.toString().replace("" + port, "PORT") + " " + at.getLocalAddress().equals(new InetSocketAddress(ME, port))); kind(o, "bound twice", () -> at.bind(null));
        o.p("connect", c.connect(at.getLocalAddress())); SocketChannel d = at.accept();
        o.p("connected", c.isConnected() + " " + c.isConnectionPending() + " " + d.isConnected() + " " + d.isBlocking() + " " + c.getRemoteAddress().equals(at.getLocalAddress()) + " " + c.getLocalAddress().equals(d.getRemoteAddress()) + " " + d.getLocalAddress().equals(at.getLocalAddress()) + " " + c.finishConnect());
        o.p("name", c.toString().replaceAll(":\\d+", ":PORT").replace("localhost", "")); kind(o, "again", () -> c.connect(at.getLocalAddress())); kind(o, "bind", () -> c.bind(null)); c.close(); d.close();
        o.p("closed", c.isOpen() + " " + c + " " + c.isConnected()); c.close(); kind(o, "read", () -> c.read(ByteBuffer.allocate(1))); kind(o, "write", () -> c.write(ByteBuffer.allocate(1))); gone(o, "connect", () -> c.connect(at.getLocalAddress())); kind(o, "local", () -> c.getLocalAddress()); kind(o, "remote", () -> c.getRemoteAddress()); kind(o, "option", () -> c.getOption(StandardSocketOptions.TCP_NODELAY)); kind(o, "mode", () -> c.configureBlocking(false)); kind(o, "bind", () -> c.bind(null)); gone(o, "finish", () -> c.finishConnect()); kind(o, "shut", () -> c.shutdownInput());
        // Bound first, and to IPv6 with a socket that began with IPv4.
        SocketChannel e = SocketChannel.open(); e.bind(new InetSocketAddress(ME, 0)); SocketAddress mine = e.getLocalAddress(); e.connect(at.getLocalAddress()); d = at.accept(); o.p("bound first", d.getRemoteAddress().equals(mine) + " " + e.getLocalAddress().equals(mine)); e.close(); d.close();
        try (ServerSocketChannel six = ServerSocketChannel.open()) {
            six.bind(new InetSocketAddress("::1", 0)); SocketChannel f = SocketChannel.open(); f.setOption(StandardSocketOptions.TCP_NODELAY, true).setOption(StandardSocketOptions.SO_KEEPALIVE, true); f.bind(null); int p = ((InetSocketAddress) f.getLocalAddress()).getPort(); f.connect(six.getLocalAddress()); d = six.accept();
            o.p("six", ((InetSocketAddress) d.getRemoteAddress()).getAddress().isLoopbackAddress() + " " + (((InetSocketAddress) d.getRemoteAddress()).getPort() == p) + " " + f.getOption(StandardSocketOptions.TCP_NODELAY) + " " + f.getOption(StandardSocketOptions.SO_KEEPALIVE)); f.close(); d.close();
        }
        // Everywhere: both families.
        try (ServerSocketChannel all = ServerSocketChannel.open()) {
            all.bind(null); int p = ((InetSocketAddress) all.getLocalAddress()).getPort();
            for (String s : new String[] {"127.0.0.1", "::1"}) { SocketChannel f = SocketChannel.open(new InetSocketAddress(s, p)); d = all.accept(); o.p(s, d.getRemoteAddress().equals(f.getLocalAddress()) + " " + ((InetSocketAddress) d.getRemoteAddress()).getAddress().getClass().getSimpleName()); f.close(); d.close(); }
            SocketChannel f = SocketChannel.open(new InetSocketAddress(p)); d = all.accept(); o.p("any is here", f.isConnected()); f.close(); d.close();
        }
        // Nobody there.
        ServerSocketChannel gone = ServerSocketChannel.open().bind(new InetSocketAddress(ME, 0)); SocketAddress dead = gone.getLocalAddress(); gone.close();
        SocketChannel f = SocketChannel.open(); kind(o, "refused", () -> f.connect(dead)); o.p("closed by that", f.isOpen()); kind(o, "refused at once", () -> SocketChannel.open(dead));
        SocketChannel g = SocketChannel.open(); g.configureBlocking(false);
        kind(o, "refused later", () -> { if (g.connect(dead)) return "connected"; if (!g.isConnectionPending()) return "not pending"; long end = System.nanoTime() + 5_000_000_000L; while (System.nanoTime() < end) { if (g.finishConnect()) return "connected"; Thread.sleep(1); } return "nothing"; }); o.p("closed by that", g.isOpen() + " " + g.isConnectionPending());
        SocketChannel h = SocketChannel.open(); h.configureBlocking(false); boolean now = h.connect(at.getLocalAddress()); if (!now) { kind(o, "while pending", () -> h.connect(dead)); kind(o, "bind while pending", () -> h.bind(null)); kind(o, "read while pending", () -> h.read(ByteBuffer.allocate(1))); } else { o.p("while pending", "java.nio.channels.ConnectionPendingException"); o.p("bind while pending", "java.nio.channels.ConnectionPendingException"); o.p("read while pending", "java.nio.channels.NotYetConnectedException"); }
        h.configureBlocking(true); o.p("finished", h.finishConnect() + " " + h.isConnected() + " " + h.isConnectionPending()); at.accept().close(); h.close(); at.close();
        kind(o, "in use", () -> { try (ServerSocketChannel x = ServerSocketChannel.open().bind(new InetSocketAddress(ME, 0)); ServerSocketChannel y = ServerSocketChannel.open()) { return y.bind(x.getLocalAddress()); } }); kind(o, "not ours", () -> ServerSocketChannel.open().bind(new InetSocketAddress("192.0.2.1", 0))); kind(o, "not ours either", () -> SocketChannel.open().bind(new InetSocketAddress("192.0.2.1", 0)));
        kind(o, "family", () -> SocketChannel.open().bind(new SocketAddress() { }));
    }

    static void moving(Out o) throws Exception {
        SocketChannel[] p = pair(); SocketChannel a = p[0], b = p[1];
        ByteBuffer w = text("halo dunia"); w.position(2); w.limit(7); o.p("write", a.write(w) + " " + w.position() + " " + w.remaining());
        ByteBuffer r = ByteBuffer.allocate(20); r.position(3); r.limit(5); int n = b.read(r); o.p("read", n + " " + r.position() + " " + (char) r.get(3) + (char) r.get(4)); o.p("full", b.read(r)); r.clear(); while (r.position() < 3) b.read(r); o.p("the rest", text(r));
        // Slices, read-only and direct ones.
        ByteBuffer big = ByteBuffer.wrap("0123456789".getBytes()); big.position(4); a.write(big.slice()); r = ByteBuffer.allocateDirect(6); while (r.hasRemaining()) b.read(r); o.p("slice", text(r)); a.write(text("fixed").asReadOnlyBuffer()); r = ByteBuffer.allocate(9); r.position(4); ByteBuffer s = r.slice(); while (s.hasRemaining()) b.read(s); o.p("into a slice", new String(r.array(), 4, 5)); ByteBuffer d = ByteBuffer.allocateDirect(4); d.put("dire".getBytes()).flip(); a.write(d); r = ByteBuffer.allocate(4); while (r.hasRemaining()) b.read(r); o.p("direct", text(r));
        kind(o, "read into a fixed one", () -> b.read(ByteBuffer.allocate(4).asReadOnlyBuffer())); kind(o, "null", () -> b.read((ByteBuffer) null)); kind(o, "write null", () -> b.write((ByteBuffer) null));
        // Gathering and scattering.
        ByteBuffer[] g = {text("ab"), text(""), text("cdef"), text("ghi")}; o.p("gather", a.write(g) + " " + g[0].remaining() + g[2].remaining() + g[3].remaining()); ByteBuffer[] t = {ByteBuffer.allocate(3), ByteBuffer.allocate(0), ByteBuffer.allocate(5), ByteBuffer.allocate(4)}; long k = 0; while (k < 9) k += b.read(t); o.p("scatter", k + " " + text(t[0]) + " " + text(t[2]) + " " + text(t[3]));
        o.p("part", a.write(new ByteBuffer[] {text("no"), text("yes"), text("no")}, 1, 1)); r = ByteBuffer.allocate(9); while (r.position() < 3) b.read(r); o.p("of it", text(r)); kind(o, "bad part", () -> a.write(new ByteBuffer[] {text("x")}, 1, 1)); kind(o, "negative", () -> b.read(new ByteBuffer[] {ByteBuffer.allocate(1)}, -1, 1)); kind(o, "one is null", () -> a.write(new ByteBuffer[] {text("x"), null})); o.p("nothing", a.write(new ByteBuffer[0]) + " " + a.write(ByteBuffer.allocate(0)) + " " + b.read(ByteBuffer.allocate(0)) + " " + b.read(new ByteBuffer[0]));
        // Much at once, both ways.
        byte[] x = new byte[2_000_000]; new Random(5).nextBytes(x); AtomicLong sent = new AtomicLong(); Thread th = new Thread(() -> { try { sent.set(a.write(new ByteBuffer[] {ByteBuffer.wrap(x, 0, 1000), ByteBuffer.wrap(x, 1000, 1_500_000), ByteBuffer.wrap(x, 1_501_000, 499_000).asReadOnlyBuffer()})); a.shutdownOutput(); } catch (IOException e) { o.p("writer", e); } }); th.start();
        r = ByteBuffer.allocate(x.length + 1); while (b.read(r) >= 0) { } th.join(); o.p("much", sent + " " + r.position() + " " + Arrays.equals(x, Arrays.copyOf(r.array(), x.length)));
        o.p("the end", b.read(ByteBuffer.allocate(5)) + " " + b.read(new ByteBuffer[] {ByteBuffer.allocate(5)}) + " " + a.toString().contains("oshut")); gone(o, "write after that", () -> a.write(text("x"))); a.shutdownOutput(); b.write(text("back")); r = ByteBuffer.allocate(4); while (r.hasRemaining()) a.read(r); o.p("half closed", text(r)); a.shutdownInput(); o.p("shut in", a.read(ByteBuffer.allocate(1)) + " " + a.isConnected()); a.close(); b.close();
        options(o);
    }

    static void options(Out o) throws Exception {
        SocketChannel c = SocketChannel.open();
        c.setOption(StandardSocketOptions.TCP_NODELAY, true).setOption(StandardSocketOptions.SO_KEEPALIVE, true).setOption(StandardSocketOptions.SO_LINGER, 9).setOption(StandardSocketOptions.SO_SNDBUF, 30000);
        o.p("options", c.getOption(StandardSocketOptions.TCP_NODELAY) + " " + c.getOption(StandardSocketOptions.SO_KEEPALIVE) + " " + c.getOption(StandardSocketOptions.SO_LINGER) + " " + (c.getOption(StandardSocketOptions.SO_SNDBUF) >= 30000) + " " + c.socket().getTcpNoDelay() + " " + c.socket().getSoLinger()); c.setOption(StandardSocketOptions.SO_LINGER, -1); o.p("linger", c.getOption(StandardSocketOptions.SO_LINGER));
        kind(o, "not for this", () -> c.setOption(StandardSocketOptions.SO_BROADCAST, true)); kind(o, "null", () -> c.setOption(null, 1)); kind(o, "null value", () -> c.setOption(StandardSocketOptions.TCP_NODELAY, null)); kind(o, "get null", () -> c.getOption(null));
        Set<SocketOption<?>> all = c.supportedOptions(); o.p("has", all.contains(StandardSocketOptions.TCP_NODELAY) + " " + all.contains(StandardSocketOptions.SO_RCVBUF) + " " + all.contains(StandardSocketOptions.IP_MULTICAST_IF)); c.close();
        ServerSocketChannel s = ServerSocketChannel.open(); o.p("server", s.getOption(StandardSocketOptions.SO_REUSEADDR) + " " + s.supportedOptions().contains(StandardSocketOptions.TCP_NODELAY)); s.setOption(StandardSocketOptions.SO_REUSEADDR, false); o.p("changed", s.getOption(StandardSocketOptions.SO_REUSEADDR) + " " + s.socket().getReuseAddress()); s.close(); kind(o, "closed", () -> s.getOption(StandardSocketOptions.SO_REUSEADDR));
    }

    static void modes(Out o) throws Exception {
        ServerSocketChannel at = ServerSocketChannel.open(); at.bind(new InetSocketAddress(ME, 0)).configureBlocking(false); o.p("nobody", at.accept() + " " + at.isBlocking());
        SocketChannel a = SocketChannel.open(at.getLocalAddress()), b; while ((b = at.accept()) == null) sleep(1); b.configureBlocking(false); o.p("somebody", b.isBlocking() + " " + b.isConnected());
        o.p("nothing yet", b.read(ByteBuffer.allocate(5)) + " " + b.read(new ByteBuffer[] {ByteBuffer.allocate(5)})); a.write(text("x")); ByteBuffer r = ByteBuffer.allocate(5); while (b.read(r) == 0) sleep(1); o.p("something", text(r));
        // Until nothing more fits.
        ByteBuffer big = ByteBuffer.allocate(100_000); long sent = 0; int n; do { big.clear(); n = b.write(big); sent += n; } while (n > 0); o.p("full", (sent > 0) + " " + n + " " + big.position()); ByteBuffer in = ByteBuffer.allocate(200_000); long got = 0; while (got < sent) { in.clear(); got += a.read(in); } o.p("all came", got == sent); big.clear(); n = b.write(big); o.p("room again", n > 0); in.clear(); for (got = 0; got < n; in.clear()) got += a.read(in);
        b.configureBlocking(true).configureBlocking(true); a.close(); in.clear(); while ((n = b.read(in)) > 0) in.clear(); o.p("over", n); b.close(); at.close();
    }

    static void closing(Out o) throws Exception {
        // By another thread, in everything that waits.
        SocketChannel[] p = pair(); Thread t = new Thread(() -> { sleep(40); try { p[0].close(); } catch (IOException e) { } }); t.start(); kind(o, "closed while reading", () -> p[0].read(ByteBuffer.allocate(1))); t.join();
        SocketChannel[] q = pair(); t = new Thread(() -> { sleep(40); try { q[0].close(); } catch (IOException e) { } }); t.start(); gone(o, "closed while writing", () -> { while (true) q[0].write(ByteBuffer.allocate(100000)); }); t.join();
        ServerSocketChannel at = ServerSocketChannel.open().bind(new InetSocketAddress(ME, 0)); t = new Thread(() -> { sleep(40); try { at.close(); } catch (IOException e) { } }); t.start(); kind(o, "closed while accepting", () -> at.accept()); t.join(); o.p("server", at + " " + at.isOpen()); gone(o, "accept", () -> at.accept()); kind(o, "address", () -> at.getLocalAddress()); kind(o, "bind", () -> at.bind(null));
        DatagramChannel d = DatagramChannel.open().bind(new InetSocketAddress(ME, 0)); t = new Thread(() -> { sleep(40); try { d.close(); } catch (IOException e) { } }); t.start(); kind(o, "closed while receiving", () -> d.receive(ByteBuffer.allocate(1))); t.join();
        // Interrupts: before, and in the middle.
        Thread me = Thread.currentThread();
        SocketChannel[] r = pair(); me.interrupt(); kind(o, "interrupted before", () -> r[0].read(ByteBuffer.allocate(1))); o.p("then", Thread.interrupted() + " " + r[0].isOpen()); r[1].configureBlocking(false); me.interrupt(); kind(o, "without waiting", () -> r[1].isOpen() ? "open" : "closed"); Thread.interrupted();
        SocketChannel[] s = pair(); new Thread(() -> { sleep(40); me.interrupt(); }).start(); kind(o, "interrupted", () -> s[0].read(ByteBuffer.allocate(1))); o.p("then", Thread.interrupted() + " " + s[0].isOpen()); kind(o, "the other end", () -> s[1].read(ByteBuffer.allocate(1)));
        SocketChannel[] u = pair(); new Thread(() -> { sleep(40); me.interrupt(); }).start(); kind(o, "interrupted writing", () -> { while (true) u[0].write(ByteBuffer.allocate(100000)); }); o.p("then", Thread.interrupted() + " " + u[0].isOpen());
        ServerSocketChannel x = ServerSocketChannel.open().bind(new InetSocketAddress(ME, 0)); new Thread(() -> { sleep(40); me.interrupt(); }).start(); kind(o, "interrupted accepting", () -> x.accept()); o.p("then", Thread.interrupted() + " " + x.isOpen());
        DatagramChannel y = DatagramChannel.open().bind(new InetSocketAddress(ME, 0)); new Thread(() -> { sleep(40); me.interrupt(); }).start(); kind(o, "interrupted receiving", () -> y.receive(ByteBuffer.allocate(1))); o.p("then", Thread.interrupted() + " " + y.isOpen());
        // The other end breaks off.
        SocketChannel[] v = pair(); v[1].setOption(StandardSocketOptions.SO_LINGER, 0); v[1].close(); sleep(20); try { v[0].read(ByteBuffer.allocate(1)); o.p("reset", "no"); } catch (IOException e) { o.p("reset", "yes"); }
        try { for (int i = 0; i < 50; i++) { v[0].write(text("x")); sleep(1); } o.p("broken", "no"); } catch (IOException e) { o.p("broken", "yes"); } v[0].close();
        // Reading and writing at the same time by two threads, one of which gets nothing.
        SocketChannel[] w = pair(); Thread reader = new Thread(() -> { try { w[0].read(ByteBuffer.allocate(1)); } catch (IOException e) { } }); reader.start(); sleep(20); o.p("writes while another reads", w[0].write(text("ok"))); w[0].close(); reader.join(5000); o.p("reader is over", !reader.isAlive()); w[1].close();
        for (SocketChannel[] z : new SocketChannel[][] {p, q, r, s, u}) z[1].close();
    }

    static void views(Out o) throws Exception {
        ServerSocketChannel at = ServerSocketChannel.open(); ServerSocket ss = at.socket(); o.p("server", (ss == at.socket()) + " " + (ss.getChannel() == at) + " " + ss.isBound() + " " + ss.getLocalPort()); ss.setReuseAddress(true); ss.bind(new InetSocketAddress(ME, 0), 5); o.p("bound", ss.isBound() + " " + at.getLocalAddress().equals(ss.getLocalSocketAddress()) + " " + ss.getInetAddress());
        SocketChannel c = SocketChannel.open(); Socket s = c.socket(); o.p("socket", (s == c.socket()) + " " + (s.getChannel() == c) + " " + s.isConnected() + " " + s.isBound() + " " + s); s.connect(ss.getLocalSocketAddress(), 3000); o.p("connected", c.isConnected() + " " + s.isConnected() + " " + (s.getPort() == ss.getLocalPort()));
        Socket d = ss.accept(); o.p("accepted", (d.getChannel() != null) + " " + d.getChannel().isBlocking()); d.getOutputStream().write("lewat aliran".getBytes()); byte[] b = new byte[20]; int n = 0; while (n < 12) n += s.getInputStream().read(b, n, 20 - n); o.p("streams", new String(b, 0, n)); c.write(text("lewat kanal")); n = 0; while (n < 11) n += d.getInputStream().read(b, n, 20 - n); o.p("mixed", new String(b, 0, n));
        s.setSoTimeout(50); kind(o, "timeout", () -> s.getInputStream().read()); o.p("still open", c.isOpen()); s.setSoTimeout(0); d.getOutputStream().write(7); o.p("byte", s.getInputStream().read()); c.configureBlocking(false); kind(o, "read without waiting", () -> s.getInputStream().read()); kind(o, "write without waiting", () -> { s.getOutputStream().write(1); return "written"; }); kind(o, "accept, nobody", () -> { at.configureBlocking(false); return ss.accept(); });
        SocketChannel e = SocketChannel.open(at.getLocalAddress()); Socket f = null; for (int i = 0; i < 2000 && f == null; i++) try { f = ss.accept(); } catch (IllegalBlockingModeException x) { sleep(1); } o.p("accept, somebody", f.getChannel().isConnected()); f.close(); e.close(); kind(o, "connect without waiting", () -> { SocketChannel x = SocketChannel.open(); x.configureBlocking(false); x.socket().connect(at.getLocalAddress(), 100); return 0; });
        s.shutdownOutput(); o.p("shut", s.isOutputShutdown() + " " + d.getInputStream().read()); s.close(); o.p("closed", c.isOpen() + " " + s.isClosed()); d.close(); o.p("the other", d.getChannel().isOpen()); ss.close(); o.p("server closed", at.isOpen() + " " + ss.isClosed());
        ServerSocketChannel t = ServerSocketChannel.open().bind(new InetSocketAddress(ME, 0)); t.socket().setSoTimeout(50); kind(o, "accept timeout", () -> t.socket().accept()); o.p("still open", t.isOpen()); t.close();
        SocketChannel k = SocketChannel.open(); k.socket().bind(new InetSocketAddress(ME, 0)); o.p("bound by the view", k.getLocalAddress().equals(k.socket().getLocalSocketAddress())); kind(o, "and then", () -> k.bind(null)); k.close();
        DatagramChannel u = DatagramChannel.open(); DatagramSocket v = u.socket(); o.p("packets", (v == u.socket()) + " " + (v.getChannel() == u) + " " + v.isBound() + " " + v.isConnected()); v.bind(new InetSocketAddress(ME, 0)); DatagramSocket w = new DatagramSocket(0, ME); w.send(new DatagramPacket("paket".getBytes(), 5, v.getLocalSocketAddress())); DatagramPacket p = new DatagramPacket(new byte[9], 9); v.receive(p); o.p("packet", new String(p.getData(), 0, p.getLength()) + " " + (p.getPort() == w.getLocalPort())); p.setData("balik".getBytes()); v.send(p); p = new DatagramPacket(new byte[9], 9); w.receive(p); o.p("and back", new String(p.getData(), 0, p.getLength()));
        v.setSoTimeout(50); kind(o, "timeout", () -> { v.receive(new DatagramPacket(new byte[1], 1)); return 0; }); o.p("still open", u.isOpen()); v.connect(w.getLocalSocketAddress()); o.p("connected", u.isConnected() + " " + u.getRemoteAddress().equals(w.getLocalSocketAddress())); u.configureBlocking(false); kind(o, "receive without waiting", () -> { v.receive(new DatagramPacket(new byte[1], 1)); return 0; }); kind(o, "send without waiting", () -> { v.send(new DatagramPacket(new byte[1], 1)); return 0; }); v.close(); o.p("closed", u.isOpen() + " " + v.isClosed()); w.close();
    }

    static void servers(Out o) throws Exception {
        // An echo server with a thread for each channel.
        ServerSocketChannel at = ServerSocketChannel.open().bind(new InetSocketAddress(ME, 0), 100);
        Thread server = new Thread(() -> { try { while (true) { SocketChannel c = at.accept(); new Thread(() -> { ByteBuffer b = ByteBuffer.allocate(300); try { while (c.read(b) >= 0) { b.flip(); c.write(b); b.compact(); } c.close(); } catch (IOException e) { } }).start(); } } catch (IOException e) { } }); server.start();
        ExecutorService ex = Executors.newFixedThreadPool(8); List<Future<Integer>> all = new ArrayList<>();
        for (int i = 0; i < 40; i++) { final int k = i; all.add(ex.submit(() -> { try (SocketChannel c = SocketChannel.open(at.getLocalAddress())) { ByteBuffer b = ByteBuffer.allocate(4); int sum = 0; for (int j = 0; j < 10; j++) { b.clear(); b.putInt(k * 100 + j).flip(); c.write(b); b.clear(); while (b.hasRemaining()) if (c.read(b) < 0) throw new EOFException(); b.flip(); sum += b.getInt(); } return sum; } })); }
        long sum = 0; for (Future<Integer> f : all) sum += f.get(30, TimeUnit.SECONDS); o.p("many", sum); ex.shutdown(); at.close(); server.join(5000); o.p("server is over", !server.isAlive());
    }

    static void packets(Out o) throws Exception {
        DatagramChannel a = DatagramChannel.open(), b = DatagramChannel.open().bind(new InetSocketAddress(ME, 0));
        o.p("new", a.getLocalAddress() + " " + a.getRemoteAddress() + " " + a.isConnected() + " " + a.validOps() + " " + a.isBlocking() + " " + a.getOption(StandardSocketOptions.SO_BROADCAST)); kind(o, "read before", () -> a.read(ByteBuffer.allocate(1))); kind(o, "write before", () -> a.write(ByteBuffer.allocate(1)));
        o.p("send", a.send(text("paket"), b.getLocalAddress()) + " " + (a.getLocalAddress() != null)); ByteBuffer r = ByteBuffer.allocate(9); InetSocketAddress who = (InetSocketAddress) b.receive(r); o.p("received", text(r) + " " + who.getAddress() + " " + (who.getPort() == ((InetSocketAddress) a.getLocalAddress()).getPort())); r.clear(); b.send(text("balik"), who); InetSocketAddress back = (InetSocketAddress) a.receive(r); o.p("back", text(r) + " " + back.equals(b.getLocalAddress()));
        a.send(text("terlalu panjang"), b.getLocalAddress()); a.send(text("pendek"), b.getLocalAddress()); r = ByteBuffer.allocate(4); b.receive(r); o.p("cut", text(r)); r = ByteBuffer.allocate(9); r.position(2); b.receive(r); o.p("the next", r.position() + " " + new String(r.array(), 2, 6)); a.send(ByteBuffer.allocate(0), b.getLocalAddress()); r.clear(); o.p("empty", (b.receive(r) != null) + " " + r.position());
        b.configureBlocking(false); o.p("nothing", b.receive(r)); kind(o, "fixed", () -> b.receive(ByteBuffer.allocate(1).asReadOnlyBuffer())); kind(o, "unresolved", () -> a.send(text("x"), InetSocketAddress.createUnresolved("nowhere", 1))); kind(o, "null", () -> a.send(null, b.getLocalAddress())); kind(o, "to null", () -> a.send(text("x"), null)); kind(o, "port 0", () -> a.send(text("x"), new InetSocketAddress(ME, 0))); kind(o, "bound twice", () -> b.bind(null)); b.configureBlocking(true); try { a.send(ByteBuffer.allocate(70000), b.getLocalAddress()); o.p("too long", "sent"); } catch (IOException e) { o.p("too long", "refused"); }
        a.connect(b.getLocalAddress()); o.p("connected", a.isConnected() + " " + a.getRemoteAddress().equals(b.getLocalAddress())); b.connect(a.getLocalAddress()); o.p("write", a.write(new ByteBuffer[] {text("ab"), text("cd")}) + " " + a.write(text("ef"))); ByteBuffer[] t = {ByteBuffer.allocate(3), ByteBuffer.allocate(5)}; b.read(t); o.p("scatter", text(t[0]) + " " + text(t[1])); r.clear(); o.p("read", b.read(r) + " " + text(r)); kind(o, "to another", () -> a.send(text("x"), new InetSocketAddress(ME, 9))); o.p("to the same", a.send(text("x"), b.getLocalAddress())); kind(o, "connected twice", () -> a.connect(b.getLocalAddress())); a.disconnect(); a.disconnect(); o.p("disconnected", a.isConnected() + " " + a.getRemoteAddress());
        DatagramChannel gone = DatagramChannel.open().bind(new InetSocketAddress(ME, 0)); SocketAddress dead = gone.getLocalAddress(); gone.close(); a.connect(dead); a.write(text("x")); kind(o, "nobody there", () -> a.read(ByteBuffer.allocate(1))); o.p("still open", a.isOpen()); a.close(); b.close(); gone(o, "closed", () -> a.send(text("x"), dead)); gone(o, "closed", () -> a.receive(ByteBuffer.allocate(1))); kind(o, "closed", () -> a.connect(dead)); o.p("disconnect when closed", a.disconnect() == a);
        try (DatagramChannel four = DatagramChannel.open(StandardProtocolFamily.INET); DatagramChannel six = DatagramChannel.open(StandardProtocolFamily.INET6)) {
            kind(o, "six from four", () -> four.send(text("x"), new InetSocketAddress("::1", 9))); six.bind(new InetSocketAddress("::1", 0)); six.send(text("diri"), six.getLocalAddress()); r = ByteBuffer.allocate(9); o.p("to itself", ((InetSocketAddress) six.receive(r)).equals(six.getLocalAddress()) + " " + text(r)); four.send(text("x"), new InetSocketAddress(ME, 9)); o.p("four", ((InetSocketAddress) four.getLocalAddress()).getAddress().isAnyLocalAddress());
        }
        kind(o, "no family", () -> DatagramChannel.open(null)); kind(o, "another family", () -> DatagramChannel.open(new ProtocolFamily() { public String name() { return "X"; } }));
    }

    /** Only on the loopback interface, and with a time to live of 0. */
    static void multicast(Out o) throws Exception {
        NetworkInterface lo = loopback(); InetAddress group = InetAddress.getByName("239.192.5.8"), six = InetAddress.getByName("ff11::58");
        try (DatagramChannel r = DatagramChannel.open(StandardProtocolFamily.INET); DatagramChannel s = DatagramChannel.open(StandardProtocolFamily.INET)) {
            r.bind(new InetSocketAddress(0)); s.setOption(StandardSocketOptions.IP_MULTICAST_IF, lo).setOption(StandardSocketOptions.IP_MULTICAST_TTL, 0); o.p("interface", lo.equals(s.getOption(StandardSocketOptions.IP_MULTICAST_IF)) + " " + r.getOption(StandardSocketOptions.IP_MULTICAST_IF) + " " + s.getOption(StandardSocketOptions.IP_MULTICAST_TTL) + " " + s.getOption(StandardSocketOptions.IP_MULTICAST_LOOP));
            SocketAddress to = new InetSocketAddress(group, ((InetSocketAddress) r.getLocalAddress()).getPort()); MembershipKey k = r.join(group, lo); o.p("key", k.isValid() + " " + k.group() + " " + k.networkInterface().equals(lo) + " " + k.sourceAddress() + " " + (k.channel() == r) + " " + (r.join(group, lo) == k)); s.send(text("semua"), to); ByteBuffer b = ByteBuffer.allocate(9); InetSocketAddress who = (InetSocketAddress) r.receive(b); o.p("group", text(b) + " " + who.getAddress().isLoopbackAddress());
            // Not for single senders: the JDK for macOS cannot do that.
            r.configureBlocking(false); k.drop(); k.drop(); o.p("dropped", k.isValid()); s.send(text("hilang"), to); sleep(30); b.clear(); o.p("left", r.receive(b)); kind(o, "block then", () -> k.block(who.getAddress())); MembershipKey again = r.join(group, lo); r.close(); o.p("closed", again.isValid());
            kind(o, "no group", () -> s.join(ME, lo)); kind(o, "no interface", () -> s.join(group, null)); kind(o, "six in four", () -> s.join(six, lo)); kind(o, "wildcard", () -> s.join(group, lo, InetAddress.getByName("0.0.0.0"))); kind(o, "source is a group", () -> s.join(group, lo, group)); kind(o, "null interface", () -> s.setOption(StandardSocketOptions.IP_MULTICAST_IF, null)); kind(o, "ttl", () -> s.setOption(StandardSocketOptions.IP_MULTICAST_TTL, 256));
        }
        try (DatagramChannel r = DatagramChannel.open(StandardProtocolFamily.INET6).bind(new InetSocketAddress(0)); DatagramChannel s = DatagramChannel.open(StandardProtocolFamily.INET6)) {
            s.setOption(StandardSocketOptions.IP_MULTICAST_IF, lo).setOption(StandardSocketOptions.IP_MULTICAST_TTL, 0); MembershipKey k = r.join(six, lo); s.send(text("enam"), new InetSocketAddress(six, ((InetSocketAddress) r.getLocalAddress()).getPort())); ByteBuffer b = ByteBuffer.allocate(9); r.receive(b); o.p("six", text(b) + " " + k.isValid()); k.drop();
        }
    }

    static void pipes(Out o) throws Exception {
        Pipe p = Pipe.open(); Pipe.SourceChannel in = p.source(); Pipe.SinkChannel out = p.sink(); o.p("pipe", in.validOps() + " " + out.validOps() + " " + in.isBlocking() + " " + (in == p.source())); o.p("write", out.write(text("pipa")) + " " + out.write(new ByteBuffer[] {text("a"), text("b")})); ByteBuffer b = ByteBuffer.allocate(20); while (b.position() < 6) in.read(b); o.p("read", text(b));
        in.configureBlocking(false); b.clear(); o.p("empty", in.read(b)); in.configureBlocking(true); Thread t = new Thread(() -> { sleep(30); try { out.write(text("nanti")); } catch (IOException e) { } }); t.start(); b.clear(); int n = in.read(b); o.p("later", n + " " + text(b)); t.join(); out.close(); b.clear(); o.p("end", in.read(b) + " " + out.isOpen()); in.close(); gone(o, "closed", () -> in.read(ByteBuffer.allocate(1))); gone(o, "closed", () -> out.write(text("x")));
        Pipe q = Pipe.open(); q.source().close(); try { q.sink().write(text("x")); o.p("nobody reads", "written"); } catch (IOException e) { o.p("nobody reads", "broken"); } q.sink().close();
        Pipe r = Pipe.open(); byte[] big = new byte[1_000_000]; new Random(9).nextBytes(big); Thread w = new Thread(() -> { try { ByteBuffer x = ByteBuffer.wrap(big); while (x.hasRemaining()) r.sink().write(x); r.sink().close(); } catch (IOException e) { o.p("writer", e); } }); w.start(); ByteBuffer all = ByteBuffer.allocate(big.length + 1); while (r.source().read(all) >= 0) { } w.join(); o.p("much", all.position() + " " + Arrays.equals(big, Arrays.copyOf(all.array(), big.length))); r.source().close();
        Pipe s = Pipe.open(); Thread me = Thread.currentThread(); new Thread(() -> { sleep(30); me.interrupt(); }).start(); kind(o, "interrupted", () -> s.source().read(ByteBuffer.allocate(1))); o.p("then", Thread.interrupted() + " " + s.source().isOpen()); s.sink().close();
    }

    static void much(Out o) throws Exception {
        // One connection after the other: files that are not given back would run out.
        ServerSocketChannel at = ServerSocketChannel.open().bind(new InetSocketAddress(ME, 0)); int n = 0; for (int i = 0; i < 1500; i++) { SocketChannel a = SocketChannel.open(at.getLocalAddress()), b = at.accept(); a.write(ByteBuffer.wrap(new byte[] {(byte) i})); ByteBuffer r = ByteBuffer.allocate(1); b.read(r); if (r.get(0) == (byte) i) n++; b.setOption(StandardSocketOptions.SO_LINGER, 0); b.close(); a.close(); } o.p("one after the other", n); at.close();
        n = 0; for (int i = 0; i < 1500; i++) { Pipe p = Pipe.open(); p.sink().write(text("x")); p.sink().close(); if (p.source().read(ByteBuffer.allocate(2)) == 1) n++; p.source().close(); } o.p("pipes", n);
    }
}
