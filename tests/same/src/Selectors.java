package same;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.channels.spi.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Selectors and the servers that are built with them. */
class Selectors {
    static final InetAddress ME = InetAddress.getLoopbackAddress();
    static void kind(Out o, String what, Callable<?> c) { SocketChannels.kind(o, what, c); }
    static void sleep(int ms) { SocketChannels.sleep(ms); }
    static ByteBuffer text(String s) { return ByteBuffer.wrap(s.getBytes()); }
    static ServerSocketChannel server() throws IOException { ServerSocketChannel c = ServerSocketChannel.open().bind(new InetSocketAddress(ME, 0)); c.configureBlocking(false); return c; }
    /** Select until this key has these operations, and then forget them. */
    static boolean until(Selector s, SelectionKey k, int ops) throws IOException { for (int i = 0; i < 100; i++) { s.select(50); boolean is = s.selectedKeys().remove(k) && (k.readyOps() & ops) == ops; if (is) return true; } return false; }

    static void run(Out o) throws Exception {
        keys(o); ready(o); waking(o); cancelling(o); consumers(o); closing(o); connecting(o); echo(o); packets(o); crowd(o);
    }

    static void keys(Out o) throws Exception {
        Selector s = Selector.open(); o.p("new", s.isOpen() + " " + s.keys().size() + " " + s.selectedKeys().size() + " " + (s.provider() == SelectorProvider.provider()) + " " + s.selectNow() + " " + s.keys() + " " + (s.keys() == s.keys()) + " " + (s.selectedKeys() == s.selectedKeys()));
        SocketChannel c = SocketChannel.open(); kind(o, "blocking", () -> c.register(s, SelectionKey.OP_READ)); c.configureBlocking(false); kind(o, "not its operation", () -> c.register(s, SelectionKey.OP_ACCEPT)); kind(o, "no selector", () -> c.register(null, SelectionKey.OP_READ)); o.p("none", c.keyFor(s) + " " + c.isRegistered());
        SelectionKey k = c.register(s, SelectionKey.OP_READ, "tas"); o.p("key", k.isValid() + " " + k.interestOps() + " " + k.readyOps() + " " + k.attachment() + " " + (k.channel() == c) + " " + (k.selector() == s) + " " + c.isRegistered() + " " + (c.keyFor(s) == k) + " " + s.keys().size() + " " + s.keys().contains(k) + " " + k.isReadable() + k.isWritable() + k.isConnectable() + k.isAcceptable());
        o.p("again", (c.register(s, SelectionKey.OP_READ | SelectionKey.OP_WRITE) == k) + " " + k.interestOps() + " " + k.attachment()); o.p("attach", k.attach("satu") + " " + k.attach(null) + " " + k.attachment()); kind(o, "bad operations", () -> k.interestOps(SelectionKey.OP_ACCEPT)); o.p("change", (k.interestOps(SelectionKey.OP_CONNECT) == k) + " " + k.interestOps() + " " + k.interestOpsOr(SelectionKey.OP_READ) + " " + k.interestOpsAnd(SelectionKey.OP_READ) + " " + k.interestOps());
        kind(o, "back to blocking", () -> c.configureBlocking(true)); kind(o, "put", () -> s.selectedKeys().add(k)); kind(o, "take", () -> s.keys().remove(k)); kind(o, "empty", () -> { s.keys().clear(); return 0; }); kind(o, "iterator", () -> { Iterator<SelectionKey> i = s.keys().iterator(); i.next(); i.remove(); return 0; });
        Selector t = Selector.open(); SelectionKey l = c.register(t, 0); o.p("two", (c.keyFor(t) == l) + " " + (c.keyFor(s) == k) + " " + l.interestOps()); t.close(); o.p("one closed", l.isValid() + " " + c.keyFor(t) + " " + c.isRegistered()); kind(o, "closed", () -> c.register(t, 0));
        k.cancel(); k.cancel(); o.p("cancelled", k.isValid() + " " + s.keys().size() + " " + c.isRegistered() + " " + (k.channel() == c) + " " + k.attachment()); kind(o, "interest", () -> k.interestOps()); kind(o, "set", () -> k.interestOps(0)); kind(o, "ready", () -> k.readyOps()); kind(o, "readable", () -> k.isReadable()); kind(o, "register too early", () -> c.register(s, 0)); s.selectNow(); o.p("gone", s.keys().size() + " " + c.isRegistered() + " " + c.keyFor(s)); SelectionKey n = c.register(s, SelectionKey.OP_READ); o.p("new one", (n != k) + " " + n.isValid()); c.close(); o.p("channel closed", n.isValid() + " " + s.keys().size() + " " + c.isRegistered()); s.selectNow(); o.p("then", s.keys().size() + " " + c.isRegistered()); kind(o, "register closed", () -> c.register(s, 0)); s.close();
    }

    static void ready(Out o) throws Exception {
        Selector s = Selector.open(); ServerSocketChannel at = server(); SelectionKey a = at.register(s, SelectionKey.OP_ACCEPT, "server"); o.p("nobody", s.selectNow() + " " + s.select(20) + " " + s.selectedKeys().size());
        SocketChannel c = SocketChannel.open(at.getLocalAddress()); o.p("one", s.select() + " " + s.selectedKeys().size() + " " + a.isAcceptable() + " " + a.readyOps()); o.p("still there", s.select(20) + " " + s.selectNow() + " " + s.selectedKeys().size()); s.selectedKeys().clear(); o.p("taken out", s.selectNow() + " " + s.selectedKeys().contains(a)); SocketChannel d = at.accept(); o.p("accepted", at.accept() + " " + s.selectNow() + " " + s.selectedKeys().contains(a)); s.selectedKeys().remove(a); o.p("nothing", s.selectNow() + " " + s.selectedKeys().size() + " " + a.readyOps());
        d.configureBlocking(false); SelectionKey k = d.register(s, SelectionKey.OP_READ | SelectionKey.OP_WRITE); o.p("can write", s.select() + " " + k.isWritable() + " " + k.isReadable()); c.write(text("x")); o.p("or-ed", until2(s, k, 5) + " " + k.readyOps() + " " + s.selectNow());
        // Without taking it out, what was ready stays so.
        d.read(ByteBuffer.allocate(9)); o.p("stays", s.selectNow() + " " + k.readyOps()); s.selectedKeys().clear(); o.p("anew", s.selectNow() + " " + k.readyOps()); s.selectedKeys().clear(); k.interestOps(SelectionKey.OP_READ); o.p("only reading", s.selectNow() + " " + s.select(20)); c.write(text("y")); o.p("news", s.select() + " " + k.readyOps()); s.selectedKeys().clear(); k.interestOps(0); o.p("nothing wanted", s.selectNow() + " " + s.select(20)); k.interestOps(SelectionKey.OP_READ); o.p("still unread", s.select()); d.read(ByteBuffer.allocate(9)); s.selectedKeys().clear();
        // Until nothing fits, and then again.
        k.interestOps(SelectionKey.OP_WRITE); ByteBuffer big = ByteBuffer.allocate(50000); long sent = 0; int n; do { big.clear(); n = d.write(big); sent += n; } while (n > 0); o.p("full", s.selectNow() + " " + s.select(20)); long want = sent; Thread t = new Thread(() -> { ByteBuffer b = ByteBuffer.allocate(100000); try { for (long got = 0; got < want; b.clear()) got += c.read(b); } catch (IOException e) { } }); t.start(); o.p("room", s.select(5000) + " " + k.isWritable()); t.join(); s.selectedKeys().clear();
        // The end counts as something to read.
        k.interestOps(SelectionKey.OP_READ); c.shutdownOutput(); o.p("end", s.select(5000) + " " + k.isReadable() + " " + d.read(ByteBuffer.allocate(1))); s.selectedKeys().clear(); o.p("still the end", s.select(5000)); s.selectedKeys().clear(); c.setOption(StandardSocketOptions.SO_LINGER, 0); c.close(); sleep(20); o.p("reset", s.select(5000) + " " + k.isReadable()); try { d.read(ByteBuffer.allocate(1)); o.p("reading then", "no error"); } catch (IOException e) { o.p("reading then", "an error"); } d.close(); at.close(); s.close();
        // Registered before anything has come of it.
        Selector w = Selector.open(); ServerSocketChannel later = ServerSocketChannel.open(); later.configureBlocking(false); SelectionKey l = later.register(w, SelectionKey.OP_ACCEPT); o.p("not bound", w.selectNow() + " " + w.select(20)); later.bind(new InetSocketAddress(ME, 0)); SocketChannel e = SocketChannel.open(later.getLocalAddress()); o.p("bound later", w.select(5000) + " " + l.isAcceptable()); e.close(); later.close(); w.close();
        // While a thread waits already.
        Selector x = Selector.open(); ServerSocketChannel y = server(); FutureTask<String> f = new FutureTask<>(() -> { int m = x.select(5000); return m + " " + x.selectedKeys().size(); }); Thread th = new Thread(f); th.start(); sleep(40); SelectionKey z = y.register(x, 0); sleep(20); x.wakeup(); o.p("registered meanwhile", f.get()); z.interestOps(SelectionKey.OP_ACCEPT); SocketChannel q = SocketChannel.open(y.getLocalAddress()); o.p("then", x.select(5000) + " " + z.isAcceptable()); q.close(); y.close(); x.close();
    }
    static boolean until2(Selector s, SelectionKey k, int ops) throws IOException { for (int i = 0; i < 500 && k.readyOps() != ops; i++) { s.selectNow(); sleep(2); } return k.readyOps() == ops; }

    static void waking(Out o) throws Exception {
        Selector s = Selector.open(); o.p("before", s.wakeup() == s); long t = System.nanoTime(); o.p("at once", s.select() + " " + s.select(1)); s.wakeup(); s.wakeup(); o.p("only once", s.select() + " " + s.select(1)); s.wakeup(); s.selectNow(); o.p("used up", s.select(30)); o.p("time", (System.nanoTime() - t) / 1000000 < 3000);
        Thread th = new Thread(() -> { sleep(40); s.wakeup(); }); th.start(); o.p("meanwhile", s.select()); th.join(); t = System.nanoTime(); o.p("timeout", s.select(60) + " " + ((System.nanoTime() - t) / 1000000 >= 59)); kind(o, "negative", () -> s.select(-1));
        Thread me = Thread.currentThread(); new Thread(() -> { sleep(40); me.interrupt(); }).start(); o.p("interrupted", s.select() + " " + s.isOpen() + " " + Thread.interrupted()); me.interrupt(); o.p("interrupted before", s.select() + " " + s.select(5000) + " " + Thread.interrupted()); o.p("not any more", s.select(5));
        // Many threads wake it, and no call is lost.
        AtomicInteger n = new AtomicInteger(); AtomicInteger asked = new AtomicInteger(); Thread[] all = new Thread[5]; for (int i = 0; i < 5; i++) { all[i] = new Thread(() -> { for (int j = 0; j < 200; j++) { asked.incrementAndGet(); s.wakeup(); if (j % 20 == 0) sleep(1); } }); all[i].start(); } while (n.get() < 1000) { s.select(5000); n.set(asked.get()); } for (Thread x : all) x.join(); o.p("woken", n.get()); s.close();
    }

    static void cancelling(Out o) throws Exception {
        Selector s = Selector.open(); ServerSocketChannel at = server(); SelectionKey a = at.register(s, SelectionKey.OP_ACCEPT); SocketChannel c = SocketChannel.open(at.getLocalAddress()); s.select(); o.p("selected", s.selectedKeys().contains(a)); a.cancel(); o.p("still in both", s.selectedKeys().contains(a) + " " + s.keys().contains(a)); s.selectNow(); o.p("in none", s.selectedKeys().contains(a) + " " + s.keys().contains(a) + " " + at.isRegistered()); at.configureBlocking(true); o.p("blocking again", at.isBlocking()); at.accept().close(); c.close(); at.close();
        // By another thread, while one waits; closing the channel does the same.
        Pipe p = Pipe.open(); p.source().configureBlocking(false); SelectionKey k = p.source().register(s, SelectionKey.OP_READ); FutureTask<String> f = new FutureTask<>(() -> { int n = s.select(5000); return n + " " + k.isValid(); }); Thread t = new Thread(f); t.start(); sleep(40); k.cancel(); s.wakeup(); o.p("cancelled meanwhile", f.get()); p.source().configureBlocking(true); p.sink().write(text("x")); o.p("read", p.source().read(ByteBuffer.allocate(1)));
        p.source().configureBlocking(false); SelectionKey l = p.source().register(s, SelectionKey.OP_READ); f = new FutureTask<>(() -> { int n = s.select(5000); s.selectNow(); return n + " " + l.isValid() + " " + s.keys().size(); }); t = new Thread(f); t.start(); sleep(40); p.source().close(); s.wakeup(); o.p("closed meanwhile", f.get()); p.sink().close();
        // From within a loop over the selected keys.
        List<Pipe> pipes = new ArrayList<>(); for (int i = 0; i < 20; i++) { Pipe q = Pipe.open(); q.source().configureBlocking(false); q.source().register(s, SelectionKey.OP_READ, i); q.sink().write(text("" + (char) ('a' + i))); pipes.add(q); } int sum = 0, rounds = 0; while (!s.keys().isEmpty() && rounds++ < 100) { s.select(1000); Iterator<SelectionKey> it = s.selectedKeys().iterator(); while (it.hasNext()) { SelectionKey x = it.next(); it.remove(); ByteBuffer b = ByteBuffer.allocate(4); ((Pipe.SourceChannel) x.channel()).read(b); sum += b.get(0) * ((Integer) x.attachment() + 1); if (((Integer) x.attachment()) % 2 == 0) x.cancel(); else x.channel().close(); } s.selectNow(); } o.p("all of them", sum + " " + s.keys().size() + " " + s.selectedKeys().size()); for (Pipe q : pipes) { q.sink().close(); q.source().close(); } s.close();
    }

    static void consumers(Out o) throws Exception {
        Selector s = Selector.open(); Pipe p = Pipe.open(), q = Pipe.open(); p.source().configureBlocking(false); q.source().configureBlocking(false); p.source().register(s, SelectionKey.OP_READ, "p"); q.source().register(s, SelectionKey.OP_READ, "q"); List<Object> got = new ArrayList<>(); o.p("none", s.selectNow(k -> got.add(k.attachment())) + " " + s.select(k -> got.add(k.attachment()), 20) + " " + got); p.sink().write(text("x")); o.p("one", s.select(k -> got.add(k.attachment() + " " + k.readyOps())) + " " + got + " " + s.selectedKeys().size()); q.sink().write(text("x")); got.clear(); o.p("both", s.select(k -> got.add(k.attachment()), 5000) + " " + new TreeSet<>(Arrays.asList(got.toArray()))); kind(o, "null", () -> s.select(null)); kind(o, "negative", () -> s.select(k -> { }, -1)); kind(o, "throws", () -> s.select(k -> { throw new IllegalStateException(); })); kind(o, "closes", () -> s.select(k -> { try { s.close(); } catch (IOException e) { } })); o.p("open", s.isOpen()); p.sink().close(); q.sink().close(); p.source().close(); q.source().close();
    }

    static void closing(Out o) throws Exception {
        Selector s = Selector.open(); Pipe p = Pipe.open(); p.source().configureBlocking(false); SelectionKey k = p.source().register(s, SelectionKey.OP_READ); FutureTask<String> f = new FutureTask<>(() -> { try { return "" + s.select(); } catch (ClosedSelectorException e) { return "closed"; } }); Thread t = new Thread(f); t.start(); sleep(40); s.close(); s.close(); o.p("while it waits", f.get()); o.p("closed", s.isOpen() + " " + k.isValid() + " " + p.source().isRegistered() + " " + p.source().isOpen() + " " + (k.selector() == s)); kind(o, "select", () -> s.select()); kind(o, "selectNow", () -> s.selectNow()); kind(o, "select with a time", () -> s.select(5)); kind(o, "keys", () -> s.keys()); kind(o, "selected", () -> s.selectedKeys()); o.p("wakeup", s.wakeup() == s); k.cancel(); p.source().configureBlocking(true); p.source().close(); p.sink().close();
    }

    static void connecting(Out o) throws Exception {
        ServerSocketChannel at = server(); Selector s = Selector.open(); SocketChannel c = SocketChannel.open(); c.configureBlocking(false); SelectionKey k = c.register(s, SelectionKey.OP_CONNECT); c.connect(at.getLocalAddress()); int n = s.select(5000); o.p("connect", n + " " + k.isConnectable() + " " + k.readyOps() + " " + c.isConnectionPending()); o.p("finish", c.finishConnect() + " " + c.isConnected()); s.selectedKeys().clear(); k.interestOps(SelectionKey.OP_WRITE | SelectionKey.OP_READ); o.p("then", s.select(5000) + " " + k.readyOps()); c.close(); s.selectNow();
        // Registered after it was started, with all that there is.
        SocketChannel d = SocketChannel.open(); d.configureBlocking(false); d.connect(at.getLocalAddress()); SelectionKey l = d.register(s, SelectionKey.OP_CONNECT | SelectionKey.OP_READ | SelectionKey.OP_WRITE); o.p("all", s.select(5000) + " " + l.isConnectable()); o.p("finish", d.finishConnect()); s.selectedKeys().clear(); l.interestOps(SelectionKey.OP_WRITE); o.p("write", s.select(5000) + " " + l.isWritable() + " " + l.isConnectable()); d.close(); at.close(); s.selectNow();
        // Nobody there.
        SocketAddress dead = null; try (ServerSocketChannel x = ServerSocketChannel.open().bind(new InetSocketAddress(ME, 0))) { dead = x.getLocalAddress(); } SocketChannel e = SocketChannel.open(); e.configureBlocking(false); SelectionKey m = e.register(s, SelectionKey.OP_CONNECT); final SocketAddress to = dead; kind(o, "refused", () -> { e.connect(to); int r = s.select(5000); if (!m.isConnectable()) return "not ready " + r; e.finishConnect(); return "connected"; }); o.p("closed by that", e.isOpen() + " " + m.isValid()); s.close();
    }

    /** One thread serves everybody, as Java-WebSocket and others do it. */
    static final class Echo extends Thread {
        final Selector s = Selector.open(); final ServerSocketChannel at = server(); final Queue<Runnable> jobs = new ConcurrentLinkedQueue<>(); int served; volatile Throwable failed;
        Echo() throws IOException { at.register(s, SelectionKey.OP_ACCEPT); }
        @Override public void run() {
            try {
                while (true) {
                    s.select(); if (!s.isOpen()) return; for (Runnable r; (r = jobs.poll()) != null; ) r.run();
                    for (Iterator<SelectionKey> i = s.selectedKeys().iterator(); i.hasNext(); ) {
                        SelectionKey k = i.next(); i.remove(); if (!k.isValid()) continue;
                        if (k.isAcceptable()) { SocketChannel c; while ((c = at.accept()) != null) { c.configureBlocking(false); c.register(s, SelectionKey.OP_READ, new ArrayDeque<ByteBuffer>()); served++; } continue; }
                        SocketChannel c = (SocketChannel) k.channel(); @SuppressWarnings("unchecked") Deque<ByteBuffer> q = (Deque<ByteBuffer>) k.attachment();
                        if (k.isReadable()) { ByteBuffer b = ByteBuffer.allocate(777); int n = c.read(b); if (n < 0) { if (q.isEmpty()) c.close(); else k.interestOps(SelectionKey.OP_WRITE); continue; } b.flip(); q.add(b); }
                        while (!q.isEmpty()) { c.write(q.peek()); if (q.peek().hasRemaining()) break; q.poll(); } k.interestOps(q.isEmpty() ? SelectionKey.OP_READ : q.size() > 50 ? SelectionKey.OP_WRITE : SelectionKey.OP_READ | SelectionKey.OP_WRITE);
                    }
                }
            } catch (ClosedSelectorException e) { } catch (Throwable e) { failed = e; }
        }
    }

    static void echo(Out o) throws Exception {
        Echo e = new Echo(); e.start(); InetSocketAddress to = (InetSocketAddress) e.at.getLocalAddress();
        ExecutorService ex = Executors.newFixedThreadPool(6); List<Future<Boolean>> all = new ArrayList<>();
        for (int i = 0; i < 24; i++) { final int id = i; all.add(ex.submit(() -> { byte[] x = new byte[20000 + id * 1000]; new Random(id).nextBytes(x); try (Socket s = new Socket(to.getAddress(), to.getPort())) { Thread w = new Thread(() -> { try { s.getOutputStream().write(x); s.shutdownOutput(); } catch (IOException z) { } }); w.start(); byte[] y = new byte[x.length]; new DataInputStream(s.getInputStream()).readFully(y); w.join(); return Arrays.equals(x, y) && s.getInputStream().read() < 0; } })); }
        int good = 0; for (Future<Boolean> f : all) if (f.get(30, TimeUnit.SECONDS)) good++; o.p("echo", good + " " + e.served + " " + e.failed); ex.shutdown();
        CountDownLatch done = new CountDownLatch(50); for (int i = 0; i < 50; i++) { e.jobs.add(done::countDown); e.s.wakeup(); } o.p("jobs", done.await(5, TimeUnit.SECONDS)); e.s.close(); e.at.close(); e.join(5000); o.p("over", !e.isAlive() + " " + e.failed);
    }

    static void packets(Out o) throws Exception {
        Selector s = Selector.open(); DatagramChannel a = DatagramChannel.open().bind(new InetSocketAddress(ME, 0)), b = DatagramChannel.open().bind(new InetSocketAddress(ME, 0)); a.configureBlocking(false); SelectionKey k = a.register(s, SelectionKey.OP_READ); o.p("none", s.select(20)); b.send(text("satu"), a.getLocalAddress()); b.send(text("dua"), a.getLocalAddress()); int got = 0, bytes = 0; while (got < 2 && s.select(5000) > 0) { s.selectedKeys().clear(); ByteBuffer r = ByteBuffer.allocate(9); while (a.receive(r) != null) { got++; bytes += r.position(); r.clear(); } } o.p("two", got + " " + bytes); k.interestOps(SelectionKey.OP_WRITE); o.p("write", s.select(5000) + " " + k.isWritable()); a.close(); b.close(); s.close();
        Pipe p = Pipe.open(); Selector t = Selector.open(); p.sink().configureBlocking(false); SelectionKey w = p.sink().register(t, SelectionKey.OP_WRITE); o.p("sink", t.select(5000) + " " + w.isWritable()); t.selectedKeys().clear(); ByteBuffer big = ByteBuffer.allocate(40000); while (p.sink().write(big) > 0) big.clear(); o.p("full", t.selectNow() + " " + t.select(20)); p.source().close(); o.p("nobody reads", t.select(5000) + " " + w.isWritable()); p.sink().close(); t.close();
    }

    /** Many keys, of which few have news. */
    static void crowd(Out o) throws Exception {
        Selector s = Selector.open(); List<Pipe> all = new ArrayList<>(); for (int i = 0; i < 100; i++) { Pipe p = Pipe.open(); p.source().configureBlocking(false); p.source().register(s, SelectionKey.OP_READ, i); all.add(p); } int sum = 0; for (int i = 0; i < 300; i++) { int at = i * 37 % 100; all.get(at).sink().write(text("x")); while (s.select(5000) == 0) { } for (SelectionKey k : s.selectedKeys()) { ((Pipe.SourceChannel) k.channel()).read(ByteBuffer.allocate(3)); sum += (Integer) k.attachment() * (i + 1); } s.selectedKeys().clear(); } o.p("crowd", sum + " " + s.keys().size()); for (Pipe p : all) { p.sink().close(); p.source().close(); } o.p("all closed", s.selectNow() + " " + s.keys().size()); s.close();
    }
}
