package same;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

/** TLS between two threads of this program: who is trusted, what is agreed on, and what happens when something goes wrong. */
class Handshakes {
    static final String[] MODERN = {"TLSv1.2", "TLSv1.3"};
    static KeyManager[] shown(String cert, String key) throws Exception {
        if (cert == null) return null;
        KeyStore k = KeyStore.getInstance("PKCS12");
        k.load(null, null);
        k.setKeyEntry("me", Certs.key(key), "pw".toCharArray(), Certs.read(cert));
        KeyManagerFactory f = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        f.init(k, "pw".toCharArray());
        return f.getKeyManagers();
    }
    static TrustManager[] trusting(String... certs) throws Exception {
        KeyStore k = KeyStore.getInstance(KeyStore.getDefaultType());
        k.load(null, null);
        int n = 0;
        for (String c : certs) k.setCertificateEntry("ca" + n++, Certs.read(c)[0]);
        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init(k);
        return f.getTrustManagers();
    }
    static SSLContext context(KeyManager[] k, TrustManager[] t) throws Exception { SSLContext c = SSLContext.getInstance("TLSv1.3"); c.init(k, t, null); return c; }
    /** The kinds of a fault and of what caused it, without those that only this JDK or only Android has. */
    static String cause(Throwable t) {
        StringBuilder s = new StringBuilder();
        for (; t != null; t = t.getCause()) { String n = t.getClass().getName(); if (!n.startsWith("sun.") && !n.endsWith(".CertificateException") && !n.endsWith(".CertPathValidatorException")) s.append(s.length() == 0 ? "" : " < ").append(n); }
        return s.toString();
    }

    interface Talk { Object with(SSLSocket s) throws Exception; }
    static final ExecutorService POOL = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r); t.setDaemon(true); return t; });
    /** A server for one caller. */
    static Future<Object> serve(SSLServerSocket s, Talk t) { return POOL.submit(() -> { try (SSLSocket c = (SSLSocket) s.accept()) { c.setSoTimeout(10000); return t.with(c); } finally { s.close(); } }); }
    static SSLServerSocket listen(SSLContext c) throws Exception { return (SSLServerSocket) c.getServerSocketFactory().createServerSocket(0, 5, InetAddress.getByName("127.0.0.1")); }
    static SSLSocket call(SSLContext c, SSLServerSocket s, String host) throws Exception { SSLSocket k = (SSLSocket) c.getSocketFactory().createSocket(new Socket("127.0.0.1", s.getLocalPort()), host, s.getLocalPort(), true); k.setSoTimeout(10000); k.setEnabledProtocols(MODERN); return k; }
    static Object echo(SSLSocket s) throws Exception { InputStream in = s.getInputStream(); OutputStream out = s.getOutputStream(); byte[] b = new byte[7000]; int all = 0; for (int n; (n = in.read(b)) > 0; all += n) out.write(b, 0, n); return all; }
    static String line(InputStream in) throws IOException { StringBuilder s = new StringBuilder(); for (int c; (c = in.read()) >= 0 && c != '\n'; ) s.append((char) c); return s.toString(); }
    static String hello(SSLSocket s) throws IOException { s.getOutputStream().write("hello\n".getBytes()); return line(s.getInputStream()); }
    static String end(Future<Object> f) { try { return String.valueOf(f.get(30, TimeUnit.SECONDS)); } catch (ExecutionException e) { return cause(e.getCause()); } catch (Exception e) { return e.toString(); } }

    static void run(Out o) throws Exception {
        SSLContext server = context(shown(Pems.SERVER, Pems.SERVER_KEY), trusting(Pems.CA)), client = context(null, trusting(Pems.CA));
        for (String p : MODERN) for (String cert : new String[] {"ec", "rsa"}) {
            SSLServerSocket s = listen(cert.equals("ec") ? server : context(shown(Pems.RSA, Pems.RSA_KEY), null));
            s.setEnabledProtocols(new String[] {p});
            Future<Object> f = serve(s, Handshakes::echo);
            SSLSocket c = call(client, s, "localhost");
            List<String> heard = Collections.synchronizedList(new ArrayList<>());
            CountDownLatch done = new CountDownLatch(1);
            c.addHandshakeCompletedListener(e -> { heard.add(e.getSession().getProtocol() + (e.getSocket() == c)); done.countDown(); });
            o.p(p + cert + " before", c.getHandshakeSession() + " " + c.isConnected() + " " + c.getUseClientMode() + " " + c.getApplicationProtocol());
            c.startHandshake();
            SSLSession x = c.getSession();
            o.p(p + cert, x.getProtocol() + " " + (p.equals("TLSv1.3") || x.getCipherSuite().startsWith("TLS_ECDHE_" + (cert.equals("ec") ? "ECDSA" : "RSA") + "_WITH_")) + " " + x.isValid() + " " + x.getPeerHost() + " " + (x.getPeerPort() == s.getLocalPort()) + " " + x.getPeerPrincipal() + " " + x.getLocalPrincipal() + " " + x.getLocalCertificates());
            o.p(p + cert + " chain", x.getPeerCertificates().length + " " + x.getPeerCertificates()[0].equals(Certs.read(cert.equals("ec") ? Pems.SERVER : Pems.RSA)[0]));
            o.p(p + cert + " hello", hello(c));
            done.await(5, TimeUnit.SECONDS);
            o.p(p + cert + " heard", heard);
            x.putValue("a", 1); x.putValue("b", "two");
            o.p(p + cert + " values", x.getValue("a") + " " + x.getValue("c") + " " + new TreeSet<>(Arrays.asList(x.getValueNames())));
            o.p(p + cert + " protocol", c.getApplicationProtocol());
            c.close();
            o.p(p + cert + " closed", c.isClosed() + " " + end(f));
            o.e(p + cert + " after that", () -> c.getInputStream());
            o.e(p + cert + " again", () -> { c.startHandshake(); return "good"; });
        }
        trust(o, server, client);
        names(o, client);
        clients(o, client);
        agreements(o, server, client);
        trouble(o, server, client);
        much(o, server, client);
        engines(o, server, client);
        settings(o, client);
    }

    /** What a client makes of a server. */
    static String meet(SSLContext server, SSLContext client, String host, String check, boolean twelve) throws Exception {
        SSLServerSocket s = listen(server);
        Future<Object> f = serve(s, Handshakes::echo);
        String r;
        try (SSLSocket c = call(client, s, host)) {
            if (twelve) c.setEnabledProtocols(new String[] {"TLSv1.2"});
            SSLParameters p = c.getSSLParameters();
            p.setEndpointIdentificationAlgorithm(check);
            c.setSSLParameters(p);
            try { c.startHandshake(); r = "good, " + hello(c); }
            catch (SSLException e) { r = cause(e) + ", closed " + c.isClosed() + ", session " + c.getSession().isValid() + " " + c.getSession().getCipherSuite(); }
        }
        // How the server hears of it differs, but no data must have come.
        String e = end(f);
        return r + (r.startsWith("good") ? " " + e : e.startsWith("javax.net.ssl.SSL") || e.equals("0") || e.startsWith("java.net.SocketException") ? "" : " but the server has " + e);
    }
    static final class Watcher implements X509TrustManager {
        final List<String> seen = new ArrayList<>();
        final Exception fault;
        Watcher(Exception fault) { this.fault = fault; }
        private void look(String what, X509Certificate[] c, String kind) throws CertificateException { seen.add(what + c.length + " " + c[0].getSubjectX500Principal() + " " + (kind.length() > 0)); if (fault instanceof CertificateException) throw (CertificateException) fault; if (fault != null) throw (RuntimeException) fault; }
        @Override public void checkClientTrusted(X509Certificate[] c, String kind) throws CertificateException { look("client ", c, kind); }
        @Override public void checkServerTrusted(X509Certificate[] c, String kind) throws CertificateException { look("server ", c, kind); }
        @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
    }
    static void trust(Out o, SSLContext server, SSLContext client) throws Exception {
        for (boolean twelve : new boolean[] {true, false}) {
            String n = twelve ? "1.2 " : "1.3 ";
            o.p(n + "good", meet(server, client, "localhost", null, twelve));
            o.p(n + "good host", meet(server, client, "localhost", "HTTPS", twelve));
            o.p(n + "good address", meet(server, client, "127.0.0.1", "HTTPS", twelve));
            o.p(n + "one label", meet(server, client, "a.wild.test", "HTTPS", twelve));
            o.p(n + "unknown authority", meet(server, context(null, trusting(Pems.OWN)), "localhost", null, twelve));
            o.p(n + "own certificate", meet(context(shown(Pems.OWN, Pems.OWN_KEY), null), client, "localhost", null, twelve));
            o.p(n + "own certificate, trusted", meet(context(shown(Pems.OWN, Pems.OWN_KEY), null), context(null, trusting(Pems.OWN)), "localhost", "HTTPS", twelve));
            o.p(n + "expired", meet(context(shown(Pems.EXPIRED, Pems.EXPIRED_KEY), null), client, "localhost", null, twelve));
            o.p(n + "wrong host, unchecked", meet(context(shown(Pems.OTHER, Pems.OTHER_KEY), null), client, "localhost", null, twelve));
            o.p(n + "wrong host", meet(context(shown(Pems.OTHER, Pems.OTHER_KEY), null), client, "localhost", "HTTPS", twelve));
            o.p(n + "a client's certificate", meet(context(shown(Pems.CLIENT, Pems.CLIENT_KEY), null), client, "localhost", null, twelve));
            o.p(n + "signed by one who may not", meet(context(shown(Pems.STRAY, Pems.STRAY_KEY), null), client, "localhost", null, twelve));
            o.p(n + "a key that may not sign", meet(context(shown(Pems.MUTE, Pems.MUTE_KEY), null), client, "localhost", null, twelve));
            o.p(n + "the middle is missing", meet(context(shown(Pems.SERVER.substring(0, Pems.SERVER.indexOf("-----END") + 26), Pems.SERVER_KEY), null), client, "localhost", null, twelve));
            Watcher all = new Watcher(null), none = new Watcher(new CertificateException("no")), odd = new Watcher(new IllegalStateException("odd"));
            o.p(n + "everybody", meet(context(shown(Pems.EXPIRED, Pems.EXPIRED_KEY), null), context(null, new TrustManager[] {all}), "nobody.test", null, twelve) + " " + all.seen);
            o.p(n + "nobody", meet(server, context(null, new TrustManager[] {none}), "localhost", null, twelve).replaceAll(" <.*?,", ",") + " " + none.seen);
            o.p(n + "odd", meet(server, context(null, new TrustManager[] {odd}), "localhost", null, twelve).startsWith("good") + " " + odd.seen);
        }
    }
    static void names(Out o, SSLContext client) throws Exception {
        for (String h : new String[] {"localhost", "LOCALHOST", "a.wild.test", "A.Wild.Test", "a.b.wild.test", "wild.test", "x.test", "127.0.0.1", "127.0.0.2", "::1"})
            o.p("name " + h, meet(context(shown(Pems.SERVER, Pems.SERVER_KEY), null), client, h, "HTTPS", false).startsWith("good"));
    }
    static void clients(Out o, SSLContext client) throws Exception {
        for (String p : MODERN) for (int need = 0; need < 3; need++) for (int who = 0; who < 3; who++) {
            if (need == 1 && who == 2) continue; // Azzroid shows it, though it is of no use to the server.
            SSLServerSocket s = listen(context(shown(Pems.SERVER, Pems.SERVER_KEY), trusting(Pems.CA)));
            s.setEnabledProtocols(new String[] {p});
            if (need == 1) s.setWantClientAuth(true); else if (need == 2) s.setNeedClientAuth(true);
            Future<Object> f = serve(s, c -> { String l = line(c.getInputStream()); c.getOutputStream().write((l + "\n").getBytes()); try { return l + " " + c.getSession().getPeerPrincipal(); } catch (SSLPeerUnverifiedException e) { return l + " nobody"; } });
            SSLContext k = who == 0 ? client : who == 1 ? context(shown(Pems.CLIENT, Pems.CLIENT_KEY), trusting(Pems.CA)) : context(shown(Pems.OWN, Pems.OWN_KEY), trusting(Pems.CA));
            String r;
            try (SSLSocket c = call(k, s, "localhost")) { r = hello(c); if (r.isEmpty()) r = "failed"; } catch (IOException e) { r = "failed"; }
            String e = end(f);
            o.p(p + " need " + need + " who " + who, r + " | " + (e.contains("Exception") ? "failed" : e));
        }
    }
    static void agreements(Out o, SSLContext server, SSLContext client) throws Exception {
        String[][] lists = {{}, {"h2", "http/1.1"}, {"http/1.1"}, {"x"}};
        for (String[] a : lists) for (String[] b : lists) {
            SSLServerSocket s = listen(server);
            SSLParameters p = s.getSSLParameters(); p.setApplicationProtocols(a); s.setSSLParameters(p);
            Future<Object> f = serve(s, c -> { c.startHandshake(); return c.getApplicationProtocol() + echo(c); });
            try (SSLSocket c = call(client, s, "localhost")) {
                SSLParameters q = c.getSSLParameters(); q.setApplicationProtocols(b); c.setSSLParameters(q);
                String r; try { c.startHandshake(); r = "[" + c.getApplicationProtocol() + "] " + hello(c); } catch (SSLException e) { r = "none"; }
                c.close();
                String e = end(f);
                o.p("protocols " + Arrays.toString(a) + Arrays.toString(b), r + " " + (r.equals("none") ? "" : e));
            }
        }
        for (String h : new String[] {"a.wild.test", "127.0.0.1", null}) {
            SSLServerSocket s = listen(server);
            Future<Object> f = serve(s, c -> { c.startHandshake(); Object n = ((ExtendedSSLSession) c.getSession()).getRequestedServerNames(); echo(c); return n; });
            try (SSLSocket c = call(client, s, h == null ? "localhost" : h)) {
                if (h == null) { SSLParameters p = c.getSSLParameters(); p.setServerNames(Collections.singletonList(new SNIHostName("said.test"))); c.setSSLParameters(p); }
                hello(c);
            }
            o.p("server sees " + h, end(f));
        }
        for (String suite : new String[] {"TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384", "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256", "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256", "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256"}) {
            SSLServerSocket s = listen(server);
            Future<Object> f = serve(s, Handshakes::echo);
            try (SSLSocket c = call(client, s, "localhost")) {
                c.setEnabledProtocols(new String[] {"TLSv1.2"}); c.setEnabledCipherSuites(new String[] {suite});
                String r; try { r = hello(c) + " " + c.getSession().getCipherSuite(); } catch (SSLException e) { r = "none"; }
                o.p(suite, r);
            }
            end(f);
        }
        SSLServerSocket s = listen(server);
        s.setEnabledProtocols(new String[] {"TLSv1.3"});
        Future<Object> f = serve(s, Handshakes::echo);
        try (SSLSocket c = call(client, s, "localhost")) { c.setEnabledProtocols(new String[] {"TLSv1.2"}); o.e("no common version", () -> hello(c)); }
        end(f);
    }
    /** Servers that do not do what they should. */
    static void trouble(Out o, SSLContext server, SSLContext client) throws Exception {
        for (String what : new String[] {"silence", "nothing", "garbage", "half", "HTTP"}) {
            ServerSocket s = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"));
            Future<Object> f = POOL.submit(() -> { try (Socket c = s.accept()) {
                byte[] b = new byte[5000];
                if (!what.equals("nothing")) c.getInputStream().read(b);
                if (what.equals("silence")) while (c.getInputStream().read(b) >= 0) { }
                if (what.equals("garbage")) { new Random(1).nextBytes(b); b[0] = 99; c.getOutputStream().write(b); }
                if (what.equals("half")) c.getOutputStream().write(new byte[] {22, 3, 3, 0, 80, 2, 0});
                if (what.equals("HTTP")) c.getOutputStream().write("HTTP/1.1 400 Bad Request\r\n\r\n".getBytes());
                return null;
            } });
            SSLSocket c = (SSLSocket) client.getSocketFactory().createSocket("127.0.0.1", s.getLocalPort());
            c.setSoTimeout(300);
            String r; try { c.startHandshake(); r = "good"; } catch (SocketTimeoutException e) { r = "timeout"; } catch (IOException e) { r = "failed"; }
            o.p(what, r + " " + (what.equals("silence") || c.isClosed()) + " " + c.getSession().isValid());
            c.close();
            end(f);
            s.close();
        }
        // A server that says goodbye, one that just goes, and a timeout in between.
        for (String p : MODERN) for (boolean polite : new boolean[] {true, false}) {
            ServerSocket raw = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"));
            CountDownLatch slow = new CountDownLatch(1);
            Future<Object> f = POOL.submit(() -> { Socket u = raw.accept(); SSLSocket c = (SSLSocket) server.getSocketFactory().createSocket(u, "x", 1, true); c.setUseClientMode(false); c.setEnabledProtocols(new String[] {p}); line(c.getInputStream()); slow.await(); c.getOutputStream().write("later\n".getBytes()); if (polite) c.close(); else u.close(); return "sent"; });
            SSLSocket c = (SSLSocket) client.getSocketFactory().createSocket(new Socket("127.0.0.1", raw.getLocalPort()), "localhost", raw.getLocalPort(), true);
            c.getOutputStream().write("hello\n".getBytes());
            c.setSoTimeout(100);
            InputStream in = c.getInputStream();
            o.e(p + polite + " timeout", () -> in.read());
            o.e(p + polite + " and again", () -> in.read());
            c.setSoTimeout(10000);
            slow.countDown();
            o.p(p + polite + " then", line(in) + " " + in.read() + " " + in.read());
            c.close();
            o.p(p + polite + " server", end(f));
            raw.close();
        }
        // Closing wakes who reads.
        SSLServerSocket s = listen(server);
        Future<Object> f = serve(s, Handshakes::echo);
        SSLSocket c = call(client, s, "localhost");
        hello(c);
        Future<Object> r = POOL.submit(() -> { try { return c.getInputStream().read(); } catch (SocketException e) { return "woken"; } });
        Thread.sleep(200);
        c.close();
        o.p("close", end(r) + " " + end(f));
        o.e("not connected", () -> { ((SSLSocket) client.getSocketFactory().createSocket()).startHandshake(); return "good"; });
        o.e("not connected, layered", () -> client.getSocketFactory().createSocket(new Socket(), "localhost", 1, true));
    }
    static void much(Out o, SSLContext server, SSLContext client) throws Exception {
        byte[] data = new byte[3 << 20];
        new Random(5).nextBytes(data);
        for (String p : MODERN) {
            SSLServerSocket s = listen(server);
            s.setEnabledProtocols(new String[] {p});
            Future<Object> f = serve(s, c -> { Future<Object> w = POOL.submit(() -> { c.getOutputStream().write(data); return "sent"; }); byte[] b = new byte[data.length]; new DataInputStream(c.getInputStream()).readFully(b); return w.get() + " " + Arrays.equals(b, data); });
            try (SSLSocket c = call(client, s, "localhost")) {
                Future<Object> w = POOL.submit(() -> { OutputStream out = c.getOutputStream(); for (int i = 0; i < data.length; i += 10007) out.write(data, i, Math.min(10007, data.length - i)); return "sent"; });
                byte[] b = new byte[data.length];
                new DataInputStream(c.getInputStream()).readFully(b);
                o.p(p + " both ways", end(w) + " " + Arrays.equals(b, data) + " | " + end(f));
            }
        }
        List<Future<Object>> all = new ArrayList<>();
        SSLServerSocket s = (SSLServerSocket) server.getServerSocketFactory().createServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        POOL.submit(() -> { while (true) { SSLSocket c = (SSLSocket) s.accept(); POOL.submit(() -> { try { return echo(c); } finally { c.close(); } }); } });
        for (int i = 0; i < 20; i++) all.add(POOL.submit(() -> { try (SSLSocket c = call(client, s, "localhost")) { return hello(c) + c.getSession().isValid(); } }));
        Map<String, Integer> r = new TreeMap<>();
        for (Future<Object> f : all) r.merge(end(f), 1, Integer::sum);
        o.p("many", r);
        s.close();
    }

    // ---- engines ----------------------------------------------------------------------------

    static String pump(SSLEngine a, SSLEngine b, byte[] data, int room, List<String> seen) throws Exception {
        ByteBuffer ab = ByteBuffer.allocate(40000), ba = ByteBuffer.allocate(40000), got = ByteBuffer.allocate(data.length + room + 40000), none = ByteBuffer.allocate(20000), src = ByteBuffer.wrap(data);
        boolean fa = false, fb = false;
        for (int i = 0; i < 2000 && got.position() < data.length; i++) {
            SSLEngineResult x = a.wrap(src, ab);
            if (x.getHandshakeStatus() == SSLEngineResult.HandshakeStatus.FINISHED) fa = true;
            task(a);
            ab.flip(); int before = ab.remaining(); x = b.unwrap(ab, got); if (x.bytesConsumed() != before - ab.remaining()) seen.add("wrong count"); if (x.getHandshakeStatus() == SSLEngineResult.HandshakeStatus.FINISHED) fb = true; ab.compact();
            task(b);
            x = b.wrap(none.duplicate().limit(0), ba); if (x.getHandshakeStatus() == SSLEngineResult.HandshakeStatus.FINISHED) fb = true;
            ba.flip(); x = a.unwrap(ba, none); if (x.getHandshakeStatus() == SSLEngineResult.HandshakeStatus.FINISHED) fa = true; ba.compact(); none.clear();
            task(a);
        }
        got.flip();
        byte[] r = new byte[got.remaining()];
        got.get(r);
        return Arrays.equals(r, data) + " " + fa + " " + fb;
    }
    static void task(SSLEngine e) { for (Runnable r; (r = e.getDelegatedTask()) != null; ) r.run(); }
    static void engines(Out o, SSLContext server, SSLContext client) throws Exception {
        byte[] data = new byte[100000];
        new Random(3).nextBytes(data);
        for (String p : MODERN) {
            SSLEngine c = client.createSSLEngine("localhost", 443), s = server.createSSLEngine();
            c.setUseClientMode(true); s.setUseClientMode(false);
            c.setEnabledProtocols(new String[] {p}); s.setEnabledProtocols(MODERN);
            SSLParameters q = c.getSSLParameters(); q.setApplicationProtocols(new String[] {"h2"}); q.setEndpointIdentificationAlgorithm("HTTPS"); c.setSSLParameters(q);
            q = s.getSSLParameters(); q.setApplicationProtocols(new String[] {"h2"}); s.setSSLParameters(q);
            o.p(p + " engine before", c.getHandshakeStatus() + " " + c.getPeerHost() + " " + c.getPeerPort() + " " + s.getPeerHost() + " " + c.getSession().getCipherSuite());
            List<String> seen = new ArrayList<>();
            o.p(p + " engine", pump(c, s, data, 0, seen) + " " + seen + " " + c.getSession().getProtocol() + " " + c.getApplicationProtocol() + " " + s.getApplicationProtocol() + " " + c.getSession().getPeerPrincipal() + " " + c.getHandshakeStatus() + " " + s.getHandshakeStatus());
            o.p(p + " engine back", pump(s, c, data, 0, seen).startsWith("true") + " " + seen);
            // Too little of a record, and too little room.
            ByteBuffer net = ByteBuffer.allocate(20000), app = ByteBuffer.allocate(20000);
            c.wrap(ByteBuffer.wrap("hello".getBytes()), net);
            net.flip();
            int all = net.remaining();
            SSLEngineResult r = s.unwrap(net.duplicate().limit(4), app);
            o.p(p + " underflow", r.getStatus() + " " + r.bytesConsumed());
            r = s.unwrap(net.duplicate().limit(all - 1), app);
            o.p(p + " underflow of one", r.getStatus() + " " + r.bytesConsumed());
            r = s.unwrap(net, app);
            o.p(p + " enough", r.getStatus() + " " + (r.bytesConsumed() == all) + " " + r.bytesProduced());
            r = c.wrap(ByteBuffer.wrap("hello".getBytes()), ByteBuffer.allocate(10));
            o.p(p + " overflow", r.getStatus() + " " + r.bytesConsumed() + " " + r.bytesProduced());
            net.clear();
            c.closeOutbound();
            r = c.wrap(ByteBuffer.allocate(0), net);
            o.p(p + " goodbye", r.getStatus() + " " + (r.bytesProduced() > 0) + " " + c.isOutboundDone());
            net.flip();
            r = s.unwrap(net, app);
            o.p(p + " heard", r.getStatus() + " " + s.isInboundDone());
        }
        SSLEngine c = context(null, trusting(Pems.OWN)).createSSLEngine("localhost", 443), s = server.createSSLEngine();
        c.setUseClientMode(true); s.setUseClientMode(false);
        o.p("engine, unknown authority", cause(assertFails(() -> pump(c, s, data, 0, new ArrayList<>()))));
    }
    static Throwable assertFails(Callable<Object> c) { try { return new Error("good: " + c.call()); } catch (Throwable t) { return t; } }

    static void settings(Out o, SSLContext client) throws Exception {
        SSLSocket s = (SSLSocket) client.getSocketFactory().createSocket();
        o.p("modes", s.getUseClientMode() + " " + s.getNeedClientAuth() + " " + s.getWantClientAuth() + " " + s.getEnableSessionCreation() + " " + s.isConnected() + " " + s.isClosed());
        s.setWantClientAuth(true); o.p("want", s.getNeedClientAuth() + " " + s.getWantClientAuth());
        s.setNeedClientAuth(true); o.p("need", s.getNeedClientAuth() + " " + s.getWantClientAuth());
        o.e("unknown protocol", () -> { s.setEnabledProtocols(new String[] {"TLSv9"}); return "good"; });
        o.e("no protocols", () -> { s.setEnabledProtocols(null); return "good"; });
        o.e("unknown suite", () -> { s.setEnabledCipherSuites(new String[] {"nothing"}); return "good"; });
        o.e("no suites", () -> { s.setEnabledCipherSuites(null); return "good"; });
        s.setEnabledProtocols(new String[] {"TLSv1.2"});
        o.p("protocols", s.getEnabledProtocols());
        o.e("no listener", () -> { s.addHandshakeCompletedListener(null); return "good"; });
        o.e("unknown listener", () -> { s.removeHandshakeCompletedListener(e -> { }); return "good"; });
        o.e("context before init", () -> SSLContext.getInstance("TLS").getSocketFactory());
        o.e("unknown context", () -> SSLContext.getInstance("nothing"));
        o.p("context", client.getProtocol() + " " + SSLContext.getInstance("TLS").getProtocol() + " " + SSLContext.getDefault().getProtocol());
        o.e("default context again", () -> { SSLContext.getDefault().init(null, null, null); return "good"; });
        o.e("trust without a store", () -> TrustManagerFactory.getInstance("PKIX").getTrustManagers());
        o.e("keys without a store", () -> KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).getKeyManagers());
        TrustManagerFactory f = TrustManagerFactory.getInstance("PKIX"); f.init((KeyStore) null);
        o.p("the system's", f.getTrustManagers().length + " " + (f.getTrustManagers()[0] instanceof X509ExtendedTrustManager) + " " + (((X509TrustManager) f.getTrustManagers()[0]).getAcceptedIssuers().length > 50));
        o.t("the system and a test", () -> { try { ((X509TrustManager) f.getTrustManagers()[0]).checkServerTrusted(Certs.read(Pems.SERVER), "ECDHE_ECDSA"); return "good"; } catch (CertificateException e) { return "not trusted"; } });
        X509TrustManager t = (X509TrustManager) trusting(Pems.CA)[0];
        o.e("a chain", () -> { t.checkServerTrusted(Certs.read(Pems.SERVER), "ECDHE_ECDSA"); return "good"; });
        o.e("a chain of a client", () -> { t.checkClientTrusted(Certs.read(Pems.CLIENT), "ECDSA"); return "good"; });
        o.t("a server as a client", () -> { try { t.checkClientTrusted(Certs.read(Pems.SERVER), "ECDSA"); return "good"; } catch (CertificateException e) { return "not trusted"; } });
        o.e("no chain", () -> { t.checkServerTrusted(new X509Certificate[0], "ECDHE_ECDSA"); return "good"; });
        o.e("null", () -> { t.checkServerTrusted(null, "ECDHE_ECDSA"); return "good"; });
        o.e("no kind", () -> { t.checkServerTrusted(Certs.read(Pems.SERVER), ""); return "good"; });
        o.p("issuers", t.getAcceptedIssuers().length + " " + t.getAcceptedIssuers()[0].getSubjectX500Principal());
        X509KeyManager k = (X509KeyManager) shown(Pems.SERVER, Pems.SERVER_KEY)[0];
        o.p("key manager", (k.chooseServerAlias("EC", null, null) != null) + " " + k.chooseServerAlias("RSA", null, null) + " " + k.getCertificateChain("nobody") + " " + k.getPrivateKey("nobody"));
        for (String h : new String[] {"a.b", "", "a.", "a..b", "a b", "xn--bcher-kva.example", "b\u00fccher.example", "a_b.c"}) o.e("sni " + h, () -> new SNIHostName(h));
        o.p("sni equal", new SNIHostName("a.b").equals(new SNIHostName("A.B")) + " " + SNIHostName.createSNIMatcher("a\\.(b|c)").matches(new SNIHostName("a.c")));
        SSLParameters p = new SSLParameters();
        o.p("parameters", p.getCipherSuites() + " " + p.getProtocols() + " " + p.getServerNames() + " " + p.getSNIMatchers() + " " + p.getApplicationProtocols().length + " " + p.getEndpointIdentificationAlgorithm() + " " + p.getNeedClientAuth() + p.getWantClientAuth() + p.getUseCipherSuitesOrder());
        o.e("two names", () -> { p.setServerNames(Arrays.asList(new SNIHostName("a.b"), new SNIHostName("c.d"))); return "good"; });
        o.e("empty protocol", () -> { p.setApplicationProtocols(new String[] {""}); return "good"; });
    }
}
