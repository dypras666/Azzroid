package same;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** TCP between threads of the same program. */
class Sockets {
    static class Echo extends Thread {
        final ServerSocket at;
        Echo(ServerSocket s) { at = s; setDaemon(true); }
        public void run() {
            try { while (true) { Socket c = at.accept(); new Thread(() -> { try (Socket s = c) { InputStream in = s.getInputStream(); OutputStream out = s.getOutputStream(); byte[] b = new byte[5000]; int n; while ((n = in.read(b)) >= 0) out.write(b, 0, n); s.shutdownOutput(); } catch (IOException e) { } }).start(); } } catch (IOException e) { }
        }
    }
    static void run(Out o) throws Exception {
        InetAddress me = InetAddress.getByName("127.0.0.1");
        ServerSocket at = new ServerSocket(0, 50, me);
        o.p("server", at.isBound() + " " + at.isClosed() + " " + (at.getLocalPort() > 0) + " " + at.getInetAddress() + " " + at.getSoTimeout());
        new Echo(at).start();
        int port = at.getLocalPort();
        try (Socket s = new Socket(me, port)) {
            o.p("client", s.isConnected() + " " + s.isBound() + " " + s.isClosed() + " " + (s.getPort() == port) + " " + s.getInetAddress() + " " + s.getLocalAddress() + " " + s.getRemoteSocketAddress().equals(new InetSocketAddress(me, port)));
            s.setTcpNoDelay(true); s.setKeepAlive(true); s.setSoLinger(true, 7); s.setSoTimeout(4000);
            o.p("options", s.getTcpNoDelay() + " " + s.getKeepAlive() + " " + s.getSoLinger() + " " + s.getSoTimeout() + " " + (s.getReceiveBufferSize() > 0));
            s.setSoLinger(false, 0); o.p("linger off", s.getSoLinger());
            s.getOutputStream().write("halo".getBytes()); byte[] b = new byte[10]; int n = 0; while (n < 4) n += s.getInputStream().read(b, n, b.length - n); o.p("echo", new String(b, 0, n));
            o.p("nothing to read", s.getInputStream().read(b, 0, 0) + " " + s.getInputStream().available());
            // More than the buffers of both ends hold, sent and received at once.
            byte[] big = new byte[3_000_000]; new Random(1).nextBytes(big);
            Thread w = new Thread(() -> { try { s.getOutputStream().write(big); s.shutdownOutput(); } catch (IOException e) { o.p("writer", e); } }); w.start();
            ByteArrayOutputStream got = new ByteArrayOutputStream(); byte[] c = new byte[65536]; while ((n = s.getInputStream().read(c)) >= 0) got.write(c, 0, n); w.join();
            o.p("all of it", Arrays.equals(big, got.toByteArray()) + " " + s.isOutputShutdown() + " " + s.isInputShutdown());
            o.t("write after shutdown", () -> { s.getOutputStream(); return "no exception"; });
        }
        Socket s = new Socket(); o.p("new", s.isConnected() + " " + s.isBound() + " " + s.isClosed() + " " + s.getPort() + " " + s.getLocalPort() + " " + s.getInetAddress() + " " + s.getRemoteSocketAddress() + " " + s);
        o.t("no input yet", () -> s.getInputStream());
        s.connect(new InetSocketAddress(me, port), 2000); s.setSoTimeout(60);
        long t = System.nanoTime(); o.t("timeout", () -> s.getInputStream().read()); long ms = (System.nanoTime() - t) / 1000000; o.p("waited", ms >= 55 && ms < 1000);
        s.getOutputStream().write(65); o.p("goes on after a timeout", s.getInputStream().read());
        o.t("connected twice", () -> { s.connect(new InetSocketAddress(me, port)); return 0; });
        s.setSoTimeout(0); Thread closer = new Thread(() -> { try { Thread.sleep(50); s.close(); } catch (Exception e) { } }); closer.start();
        o.t("closed while reading", () -> s.getInputStream().read()); closer.join();
        o.t("read when closed", () -> s.getInputStream()); o.p("closed", s.isClosed() + " " + s.isConnected());
        ServerSocket none = new ServerSocket(0, 1, me); none.setSoTimeout(50); t = System.nanoTime();
        try { none.accept(); o.p("accept", "somebody"); } catch (SocketTimeoutException e) { o.p("accept", "nobody"); } ms = (System.nanoTime() - t) / 1000000; o.p("waited", ms >= 45 && ms < 1000);
        none.setSoTimeout(0); new Thread(() -> { try { Thread.sleep(50); none.close(); } catch (Exception e) { } }).start(); o.t("closed while accepting", () -> none.accept());
        int free = none.getLocalPort(); ServerSocket gone = new ServerSocket(0, 1, me); int dead = gone.getLocalPort(); gone.close();
        try { new Socket(me, dead); o.p("refused", "no"); } catch (ConnectException e) { o.p("refused", "yes"); }
        try { new Socket().connect(new InetSocketAddress(me, dead), 500); o.p("refused", "no"); } catch (ConnectException e) { o.p("refused", "yes"); }
        try { new ServerSocket(port, 1, me); o.p("in use", "no"); } catch (BindException e) { o.p("in use", "yes"); }
        o.t("no such host", () -> { try { new Socket("no-such-host.invalid", 80); return "found"; } catch (UnknownHostException e) { return e.getClass(); } });
        o.t("unresolved", () -> { new Socket().connect(InetSocketAddress.createUnresolved("nowhere", 1)); return 0; });
        o.t("port", () -> new Socket(me, 70000)); o.t("timeout < 0", () -> { new Socket().setSoTimeout(-1); return 0; });
        // Many at once.
        ExecutorService ex = Executors.newFixedThreadPool(20); List<Future<Integer>> all = new ArrayList<>();
        for (int i = 0; i < 60; i++) { final int k = i; all.add(ex.submit(() -> { try (Socket x = new Socket(me, port)) { DataOutputStream d = new DataOutputStream(x.getOutputStream()); DataInputStream in = new DataInputStream(x.getInputStream()); int sum = 0; for (int j = 0; j < 20; j++) { d.writeInt(k * 1000 + j); d.flush(); sum += in.readInt(); } return sum; } })); }
        long sum = 0; for (Future<Integer> f : all) sum += f.get(20, TimeUnit.SECONDS); o.p("many", sum); ex.shutdown();
        // An abrupt end.
        ServerSocket rude = new ServerSocket(0, 1, me); new Thread(() -> { try { Socket x = rude.accept(); x.getInputStream().read(); x.setSoLinger(true, 0); x.close(); } catch (IOException e) { } }).start();
        Socket r = new Socket(me, rude.getLocalPort()); r.getOutputStream().write(1); o.t("reset", () -> r.getInputStream().read());
        o.t("write to nobody", () -> { for (int i = 0; i < 50; i++) { r.getOutputStream().write(new byte[1000]); Thread.sleep(2); } return "never failed"; });
        at.close(); o.p("server closed", at.isClosed() + " " + at.isBound());
    }
}
