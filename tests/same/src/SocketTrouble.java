package same;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** What goes wrong with TCP: peers that break off, sockets that are closed or interrupted at any time, thousands of connections, and both families. */
class SocketTrouble {
    static final InetAddress ME = InetAddress.getLoopbackAddress();
    static String kind(Callable<?> c) { try { return "" + c.call(); } catch (Throwable t) { return t.getClass().getSimpleName(); } }
    static Thread later(int ms, Closeable c) { Thread t = new Thread(() -> { try { Thread.sleep(ms); c.close(); } catch (Exception e) { } }); t.start(); return t; }
    /** Two ends of a connection. */
    static Socket[] pair() throws IOException { try (ServerSocket s = new ServerSocket(0, 5, ME)) { Socket a = new Socket(ME, s.getLocalPort()); return new Socket[] {a, s.accept()}; } }

    static void run(Out o) throws Exception { broken(o); half(o); closing(o); interrupts(o); both(o); many(o); edges(o); }

    static void broken(Out o) throws Exception {
        Socket[] p = pair(); p[1].getOutputStream().write(new byte[] {1, 2, 3}); InputStream in = p[0].getInputStream(); o.p("first", in.read()); p[0].getOutputStream().write(9); Thread.sleep(30); p[1].setSoLinger(true, 0); p[1].close(); Thread.sleep(30);
        for (int i = 0; i < 4; i++) { try { if (in.read() < 0) { o.p("reset", "end"); break; } } catch (SocketException e) { o.p("reset", e.getMessage()); } }
        o.p("after a reset", p[0].isClosed() + " " + p[0].isConnected()); p[0].close(); o.p("closed", kind(() -> in.read()) + " " + kind(() -> in.available()) + " " + kind(() -> p[0].getOutputStream()) + " " + kind(() -> { p[0].setSoTimeout(5); return 0; }));
        Socket[] q = pair(); q[1].close(); Thread.sleep(20); o.p("end", q[0].getInputStream().read() + " " + q[0].getInputStream().read(new byte[5]) + " " + q[0].getInputStream().available()); q[0].close();
    }
    static void half(Out o) throws Exception {
        Socket[] p = pair(); Socket a = p[0], b = p[1]; a.getOutputStream().write("satu".getBytes()); a.shutdownOutput(); o.p("all", new String(b.getInputStream().readAllBytes())); o.p("still open", b.isInputShutdown() + " " + b.isClosed() + " " + a.isOutputShutdown()); b.getOutputStream().write("dua".getBytes()); byte[] c = new byte[3]; new DataInputStream(a.getInputStream()).readFully(c); o.p("back", new String(c));
        o.p("twice", kind(() -> { a.shutdownOutput(); return 0; }) + " " + kind(() -> a.getOutputStream())); InputStream in = b.getInputStream(); b.shutdownInput(); o.p("input shut", in.read() + " " + in.available() + " " + b.isInputShutdown() + " " + kind(() -> b.getInputStream()) + " " + kind(() -> { b.shutdownInput(); return 0; })); in.close(); o.p("closed by its stream", b.isClosed() + " " + kind(() -> { b.shutdownOutput(); return 0; })); a.close(); a.close();
    }
    static void closing(Out o) throws Exception {
        Socket[] p = pair(); later(50, p[0]); o.p("reading", kind(() -> p[0].getInputStream().read())); Socket[] q = pair(); later(80, q[0]); o.p("writing", kind(() -> { while (true) q[0].getOutputStream().write(new byte[100_000]); }));
        ServerSocket s = new ServerSocket(0, 5, ME); ExecutorService ex = Executors.newCachedThreadPool(); List<Future<String>> all = new ArrayList<>(); for (int i = 0; i < 5; i++) all.add(ex.submit(() -> kind(s::accept))); later(50, s); for (Future<String> f : all) o.p("accepting", f.get(5, TimeUnit.SECONDS)); o.p("closed", kind(s::accept) + " " + s.isClosed() + " " + s.isBound() + " " + kind(() -> { s.setSoTimeout(1); return 0; }));
        // Many threads read and write the same socket while it is closed.
        for (int round = 0; round < 10; round++) { Socket[] r = pair(); all.clear(); for (int i = 0; i < 4; i++) { all.add(ex.submit(() -> kind(() -> { while (r[0].getInputStream().read(new byte[1000]) >= 0); return "end"; }))); all.add(ex.submit(() -> kind(() -> { while (true) r[0].getOutputStream().write(new byte[1000]); }))); } Thread.sleep(5); r[0].close(); r[0].close(); Set<String> said = new TreeSet<>(); for (Future<String> f : all) said.add(f.get(5, TimeUnit.SECONDS)); if (round == 9) o.p("many threads", said); r[1].close(); }
        ex.shutdown(); o.p("over", ex.awaitTermination(5, TimeUnit.SECONDS));
    }
    static void interrupts(Out o) throws Exception {
        Socket[] p = pair(); AtomicReference<String> said = new AtomicReference<>(); Thread t = new Thread(() -> said.set(kind(() -> p[0].getInputStream().read()) + " " + Thread.currentThread().isInterrupted())); t.start(); Thread.sleep(30); t.interrupt(); Thread.sleep(30); o.p("reads on", said.get()); p[1].getOutputStream().write(5); t.join(3000); o.p("and gets it", said.get());
        Thread.currentThread().interrupt(); p[1].getOutputStream().write(6); o.p("interrupted before", p[0].getInputStream().read()); p[0].setSoTimeout(30); o.p("with a timeout", kind(() -> p[0].getInputStream().read())); o.p("still", Thread.interrupted()); try (ServerSocket s = new ServerSocket(0, 5, ME)) { s.setSoTimeout(30); Thread.currentThread().interrupt(); o.p("accept", kind(s::accept) + " " + Thread.interrupted()); } p[0].close(); p[1].close();
    }
    static void both(Out o) throws Exception {
        InetAddress four = InetAddress.getByName("127.0.0.1"), six = InetAddress.getByName("::1"); byte[] b = new byte[1];
        try (ServerSocket s = new ServerSocket(0)) { for (InetAddress a : new InetAddress[] {four, six}) { Socket c = new Socket(a, s.getLocalPort()), d = s.accept(); o.p("on both", c.getInetAddress().equals(a) + " " + c.getLocalAddress().equals(a) + " " + d.getInetAddress().equals(a) + " " + d.getLocalAddress().equals(a) + " " + (d.getPort() == c.getLocalPort()) + " " + (d.getLocalPort() == s.getLocalPort())); d.getOutputStream().write(3); o.p("hears", c.getInputStream().read(b)); c.close(); d.close(); } }
        try (ServerSocket s = new ServerSocket(0, 5, InetAddress.getByName("::"))) { Socket c = new Socket(four, s.getLocalPort()), d = s.accept(); o.p("on ::", d.getInetAddress().equals(four)); c.close(); d.close(); o.p("any", s.getInetAddress().isAnyLocalAddress()); }
        try (ServerSocket s = new ServerSocket(0, 5, six)) { int port = s.getLocalPort(); o.p("only six", kind(() -> new Socket(four, port))); }
        try (ServerSocket s = new ServerSocket(0, 5, four)) { Socket c = new Socket("localhost", s.getLocalPort()), d = s.accept(); o.p("by name", c.getInetAddress().equals(four)); c.close(); d.close(); int port = s.getLocalPort(); o.p("only four", kind(() -> new Socket(six, port))); }
        try (ServerSocket s = new ServerSocket(0, 5, four)) { Socket c = new Socket(); c.bind(new InetSocketAddress(four, 0)); int from = c.getLocalPort(); c.connect(s.getLocalSocketAddress()); Socket d = s.accept(); o.p("bound first", (from == c.getLocalPort()) + " " + (d.getPort() == from) + " " + kind(() -> { c.bind(null); return 0; })); c.close(); d.close(); Socket e = new Socket(four, s.getLocalPort(), four, 0), f = s.accept(); o.p("bound at once", e.getLocalAddress().equals(four) + " " + (f.getPort() == e.getLocalPort())); e.close(); f.close(); }
    }
    static void many(Out o) throws Exception {
        int n = 1500; long sum = 0; try (ServerSocket s = new ServerSocket(0, 50, ME)) { Thread t = new Thread(() -> { try { for (int i = 0; i < n; i++) try (Socket c = s.accept()) { c.getOutputStream().write(c.getInputStream().read() + 1); } } catch (IOException e) { } }); t.start(); for (int i = 0; i < n; i++) try (Socket c = new Socket(ME, s.getLocalPort())) { c.setTcpNoDelay(true); c.getOutputStream().write(i & 63); sum += c.getInputStream().read(); } t.join(); } o.p("one after the other", sum);
        // Waiting for the first ones must not hold up the later ones.
        List<Socket[]> all = new ArrayList<>(); try (ServerSocket s = new ServerSocket(0, 50, ME)) { for (int i = 0; i < 300; i++) { Socket a = new Socket(ME, s.getLocalPort()); all.add(new Socket[] {a, s.accept()}); } } AtomicInteger got = new AtomicInteger(); List<Thread> ts = new ArrayList<>(); for (Socket[] p : all) { Thread t = new Thread(() -> { try { got.addAndGet(p[0].getInputStream().read()); } catch (IOException e) { got.addAndGet(1000); } }); t.start(); ts.add(t); } for (int i = all.size(); i-- > 0; ) all.get(i)[1].getOutputStream().write(i % 100); for (Thread t : ts) t.join(10_000); o.p("all at once", got.get()); for (Socket[] p : all) { p[0].close(); p[1].close(); }
    }
    static void edges(Out o) throws Exception {
        Socket s = new Socket(); o.p("null", kind(() -> { s.connect(null); return 0; }) + " " + kind(() -> new Socket((InetAddress) null, 1)) + " " + kind(() -> new Socket((Proxy) null))); o.p("numbers", kind(() -> { s.connect(new InetSocketAddress(ME, 1), -1); return 0; }) + " " + kind(() -> new Socket(ME, -1)) + " " + kind(() -> new ServerSocket(65536)) + " " + kind(() -> new InetSocketAddress(ME, 70000))); o.p("strange address", kind(() -> { s.connect(new SocketAddress() { }); return 0; }) + " " + kind(() -> { s.bind(new SocketAddress() { }); return 0; })); s.close(); o.p("closed before", kind(() -> { s.connect(new InetSocketAddress(ME, 1)); return 0; }) + " " + kind(() -> { s.bind(null); return 0; }) + " " + s.getLocalPort() + " " + s.getPort() + " " + s.getInetAddress() + " " + s.isConnected());
        o.p("options", kind(() -> { new Socket().setTrafficClass(256); return 0; }) + " " + kind(() -> { new Socket().setSendBufferSize(0); return 0; }) + " " + kind(() -> { new Socket().setSoLinger(true, -1); return 0; }) + " " + kind(() -> { new ServerSocket().setReceiveBufferSize(-1); return 0; })); ServerSocket t = new ServerSocket(); o.p("server", t.isBound() + " " + t.getLocalPort() + " " + t.getInetAddress() + " " + t.getLocalSocketAddress() + " " + kind(t::accept)); t.setReuseAddress(true); o.p("reuse", t.getReuseAddress()); t.bind(null); o.p("bound", t.isBound() + " " + (t.getLocalPort() > 0) + " " + kind(() -> { t.bind(null); return 0; })); t.close(); o.p("then", t.isBound() + " " + (t.getLocalPort() > 0) + " " + kind(() -> { t.bind(null); return 0; }));
        // A socket of the app's own kind can be filled by a server.
        class Mine extends Socket { int closed; @Override public synchronized void close() throws IOException { closed++; super.close(); } } class Server extends ServerSocket { Server() throws IOException { super(0, 5, ME); } @Override public Socket accept() throws IOException { Mine m = new Mine(); implAccept(m); return m; } }
        try (Server v = new Server(); Socket a = new Socket(ME, v.getLocalPort())) { Mine m = (Mine) v.accept(); a.getOutputStream().write(77); o.p("own kind", m.getInputStream().read() + " " + m.isConnected() + " " + m.isBound() + " " + (m.getPort() == a.getLocalPort())); m.getInputStream().close(); o.p("closes itself", m.closed + " " + m.isClosed()); }
        try (ServerSocket e = new ServerSocket(0, 5, ME)) { Socket a = new Socket(ME, e.getLocalPort()), b = e.accept(); b.setSoTimeout(20); int late = 0; for (int i = 0; i < 5; i++) try { b.getInputStream().read(); } catch (SocketTimeoutException x) { late++; } a.getOutputStream().write(new byte[10]); Thread.sleep(20); o.p("late", late + " " + b.getInputStream().available() + " " + b.getInputStream().skip(4) + " " + b.getInputStream().read(new byte[20], 3, 17) + " " + kind(() -> b.getInputStream().read(null, 0, 1)) + " " + kind(() -> b.getInputStream().read(new byte[2], 0, 0))); a.close(); b.close(); }
    }
}
