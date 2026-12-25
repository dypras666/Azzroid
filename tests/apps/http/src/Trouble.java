package id.azzura.test.http;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Servers that are slow, broken or hostile, and connections that are used again. */
class Trouble extends Checks {
    static final String OK = "HTTP/1.1 200 OK\r\n";

    static void failures() throws Exception {
        String at = "127.0.0.1:" + port("closed"); long t = now();
        eq("refused", "ConnectException: Failed to connect to /" + at, fails("http://" + at + "/")); eq("refused localhost", "ConnectException: Failed to connect to localhost/" + at, fails("http://localhost:" + port("closed") + "/")); took("refused", t, 0, 1000);
        HttpURLConnection c = open("http://" + at + "/"); String first = of(() -> { c.connect(); return 0; }); eq("the same again", first, of(() -> c.getInputStream())); eq("fields of nothing", "{} null null -1 null", c.getHeaderFields() + " " + c.getHeaderField("a") + " " + c.getHeaderField(0) + " " + c.getContentLength() + " " + c.getErrorStream());
        org.json.JSONArray no = ports.getJSONArray("nowhere"); HttpURLConnection n = open("http://" + no.getString(0) + ":" + no.getInt(1) + "/"); n.setConnectTimeout(150); t = now(); String s = of(() -> { n.connect(); return 0; }); took("connect timeout", t, 145, 1500); has("connect timeout", "SocketTimeoutException: failed to connect to /" + no.getString(0) + " (port " + no.getInt(1) + ")", s); has("connect timeout", " after 150ms", s);
        t = now(); HttpURLConnection r = open("http://127.0.0.1:" + port("silent") + "/"); r.setReadTimeout(150); eq("read timeout", "SocketTimeoutException: timeout", of(() -> r.getResponseCode())); took("read timeout", t, 145, 1500);
        t = now(); HttpURLConnection b = open("/slow-body?ms=3000"); b.setReadTimeout(150); InputStream in = b.getInputStream(); byte[] x = new byte[100]; eq("before the timeout", 4, in.read(x)); eq("body timeout", "SocketTimeoutException: timeout", of(() -> in.read())); eq("body timeout again", "SocketTimeoutException: timeout", of(() -> in.read())); in.close(); took("body timeout", t, 145, 1500);
        has("reset", "Exception", fails("http://127.0.0.1:" + port("reset") + "/")); has("unknown", "UnknownHostException", fails("http://" + new String(new char[64]).replace("\0", "a") + ".invalid/")); has("no host", "UnknownHostException", fails("http://a%20b/")); has("bad port", "Exception", fails("http://127.0.0.1:0/")); has("bad port 2", "Exception", fails("http://127.0.0.1:70000/"));
        eq("cut", "ProtocolException: unexpected end of stream", fails("/cut")); eq("cut chunk", "ProtocolException: unexpected end of stream", fails("/cut-chunk"));
        InputStream k = open("/cut?n=100&at=50").getInputStream(); int got = 0, v; while (got < 50 && (v = k.read()) >= 0) got++; eq("what came before the cut", 50, got); eq("then the cut", "ProtocolException: unexpected end of stream", of(() -> k.read())); k.close();
        // The server goes away at every single point of the exchange.
        int ends = 0, whole = 0; for (int i = 0; i <= 200; i++) { String e = fails("/at/" + i); if (e.contains("unexpected end of stream")) ends++; else if (e.equals("200 hello world")) { whole++; if (whole == 1) eq("whole at", 115, i); } else eq("cut at " + i, "an end", e); } eq("ends", "115 86", ends + " " + whole);
    }

    static void answers() throws Exception {
        String[][] all = {
            {OK + "Content-Length: 3\r\n\r\nabc", "200 abc"}, {OK + "Content-Length: 3\r\n\r\nabcdef", "200 abc"}, {OK + "\r\nabc", "200 abc"}, {"HTTP/1.1 200\r\nContent-Length: 1\r\n\r\na", "200 a"}, {"HTTP/1.1 200 \r\nContent-Length: 1\r\n\r\na", "200 a"}, {"HTTP/1.0 200 OK\nContent-Length: 1\n\na", "200 a"}, {"ICY 200 OK\r\n\r\nradio", "200 radio"},
            {"", "IOException: unexpected end of stream"}, {"\r\n", "ProtocolException: Unexpected status line: "}, {"HTTP/1.1 2000 OK\r\n\r\n", "ProtocolException: Unexpected status line: HTTP/1.1 2000 OK"}, {"HTTP/2 200 OK\r\n\r\n", "ProtocolException: Unexpected status line: HTTP/2 200 OK"}, {"HTTP/1.1 20x OK\r\n\r\n", "ProtocolException: Unexpected status line: HTTP/1.1 20x OK"}, {"HTTP/1.1 -20 OK\r\n\r\n", "ProtocolException: Unexpected status line"}, {"SSH-2.0-x\r\n", "ProtocolException: Unexpected status line: SSH-2.0-x"}, {"HTTP/1.1  200 OK\r\n\r\n", "ProtocolException: Unexpected status line"}, {"HTTP/1.1 20\r\n\r\n", "ProtocolException: Unexpected status line"}, {"\0\0\0\0", "unexpected end of stream"},
            {OK + "Content-Length: -5\r\n\r\nabc", "200 abc"}, {OK + "Content-Length: 99999999999999999999\r\n\r\nabc", "200 abc"}, {OK + "Content-Length: x\r\n\r\nabc", "200 abc"}, {OK + "Content-Length: +3\r\n\r\nabc", "200 abc"}, {OK + "Content-Length:\r\n\r\nabc", "200 abc"}, {OK + "Content-Length: 3\r\nContent-Length: 2\r\n\r\nabc", "ProtocolException: The answer has different Content-Lengths"}, {OK + "Content-Length: 3, 2\r\n\r\nabc", "ProtocolException: The answer has different Content-Lengths"}, {OK + "Content-Length: 3\r\ncontent-length: 3\r\n\r\nabc", "200 abc"}, {OK + "Content-Length: 9223372036854775807\r\n\r\nabc", "ProtocolException: unexpected end of stream|200 abc"},
            {OK + "Transfer-Encoding: chunked\r\nContent-Length: 2\r\n\r\n3\r\nabc\r\n0\r\n\r\n", "200 abc"}, {OK + "Transfer-Encoding: Chunked\r\n\r\n03;a=\"b;c\"\r\nabc\r\n000\r\nX: y\r\n\r\n", "200 abc"}, {OK + "Transfer-Encoding: chunked\r\n\r\n3 \r\nabc\r\n0\r\n\r\n", "200 abc"}, {OK + "Transfer-Encoding: chunked\r\n\r\nffffffffffffffff\r\nabc", "ProtocolException"}, {OK + "Transfer-Encoding: chunked\r\n\r\n7fffffffffffffff\r\nabc", "ProtocolException"}, {OK + "Transfer-Encoding: chunked\r\n\r\n10000000000000003\r\nabc\r\n0\r\n\r\n", "ProtocolException"}, {OK + "Transfer-Encoding: chunked\r\n\r\n-3\r\nabc\r\n0\r\n\r\n", "ProtocolException: expected chunk size and optional extensions but was \"-3\""}, {OK + "Transfer-Encoding: chunked\r\n\r\n\r\nabc", "ProtocolException: expected chunk size"}, {OK + "Transfer-Encoding: chunked\r\n\r\nxyz\r\n", "ProtocolException: expected chunk size and optional extensions but was \"xyz\""}, {OK + "Transfer-Encoding: chunked\r\n\r\n0x3\r\nabc", "ProtocolException"}, {OK + "Transfer-Encoding: chunked\r\n\r\n3\r\nabcdef\r\n0\r\n\r\n", "ProtocolException"}, {OK + "Transfer-Encoding: chunked\r\n\r\n3\r\nab", "ProtocolException: unexpected end of stream"}, {OK + "Transfer-Encoding: chunked\r\n\r\n3\r\nabc\r\n", "ProtocolException: unexpected end of stream"}, {OK + "Transfer-Encoding: chunked\r\n\r\n3\r\nabc\r\n0\r\n", "ProtocolException: unexpected end of stream"},
            {OK + "Transfer-Encoding: identity\r\nContent-Length: 2\r\n\r\nabc", "200 ab"}, {OK + "Transfer-Encoding: nosuch\r\n\r\nabc", "200 abc"}, {"HTTP/1.1 100 Continue\r\n\r\n" + OK + "Content-Length: 1\r\n\r\na", "200 a"}, {"HTTP/1.1 199 x\r\nA: b\r\n\r\nHTTP/1.1 150 y\r\n\r\n" + OK + "\r\nz", "200 z"}, {"HTTP/1.1 204 None\r\nContent-Length: 5\r\n\r\nhello", "204 "}, {"HTTP/1.1 304 Same\r\nContent-Length: 5\r\n\r\n", "304 "}, {"HTTP/1.1 205 Reset\r\nContent-Length: 0\r\n\r\n", "205 "}, {"HTTP/1.1 999 Odd\r\nContent-Length: 1\r\n\r\na", "999 a"}, {"HTTP/1.1 000 Odd\r\nContent-Length: 1\r\n\r\na", "0 a"}, {OK + "Content-Encoding: gzip\r\nContent-Length: 0\r\n\r\n", "200 "}, {OK + "Content-Encoding: gzip\r\nContent-Length: 3\r\n\r\nabc", "Exception"},
        };
        for (String[] a : all) { String r = fails(raw(a[0])); boolean fine = false; for (String w : a[1].split("\\|")) fine |= w.startsWith("2") || w.startsWith("3") || w.startsWith("9") || w.startsWith("0") ? r.equals(w) : r.contains(w) && !r.startsWith("Null") && !r.startsWith("Ill"); if (!fine) eq("answer " + a[0], a[1], r); else count++; }

        HttpURLConnection c = open(raw(OK + "A: 1\r\n  more\r\n\tand more\r\nno colon\r\n: empty\r\nB:x:y\r\nC : d\r\nA:\r\nN: a\0b\r\nU: \u00c3\u00bc\r\nContent-Length: 0\r\n\r\n")); eq("odd headers", "[1 more and more, ] [no colon, empty] x:y d", c.getHeaderFields().get("a") + " " + c.getHeaderFields().get("") + " " + c.getHeaderField("b") + " " + c.getHeaderField("c")); eq("nul", "a\0b", c.getHeaderField("n")); eq("utf-8", "\u00fc", c.getHeaderField("u"));
        for (String kind : new String[] {"headers", "line", "1xx", "extension", "trailers", "digits"}) { long t = now(); String r = fails("/endless/" + kind); has("endless " + kind, "ProtocolException", r); took("endless " + kind, t, 0, 3000); }
        for (String kind : new String[] {"body", "chunks"}) { long t = now(); InputStream s = open("/endless/" + kind).getInputStream(); byte[] b = new byte[10000]; int n = 0; while (n < 1000000) n += s.read(b); s.close(); took("endless " + kind, t, 0, 3000); }
        long t = now(); InputStream s = open("/bomb?mb=20").getInputStream(); byte[] b = new byte[65536]; long n = 0, zero = 0; for (int k; (k = s.read(b)) >= 0; ) { n += k; zero += b[0] | b[k - 1]; } eq("bomb", 20L << 20, n); eq("zeros", 0L, zero);
        eq("after all that", "200 hello", fails(raw(OK + "Content-Length: 5\r\n\r\nhello")));
    }

    /** A server that answers everybody with the same, and what the last one asked. */
    static String[] serve(String answer, String host, Part then) throws Exception {
        String[] r = new String[2];
        try (ServerSocket ss = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
            Thread t = new Thread(() -> { try { while (true) try (Socket s = ss.accept()) { StringBuilder b = new StringBuilder(); for (int c; b.indexOf("\r\n\r\n") < 0 && (c = s.getInputStream().read()) >= 0; ) b.append((char) c); if (b.length() > 0) r[1] = b.toString(); s.getOutputStream().write(answer.getBytes("ISO-8859-1")); } } catch (IOException e) { } });
            t.start(); r[0] = of(() -> then.with(new URL("http", host, ss.getLocalPort(), "/"))); ss.close(); t.join();
        }
        return r;
    }
    interface Part { Object with(URL u) throws Exception; }
    static void attacks() throws Exception {
        // Nothing gets into the head of a request by way of the address.
        Part code = u -> ((HttpURLConnection) u.openConnection()).getResponseCode();
        for (String h : new String[] {"[::ffff:127.0.0.1%25%0d%0aX: 1]", "::ffff:127.0.0.1%25\r\nX: 1", "[::ffff:127.0.0.1%25a b]", "[::ffff:127.0.0.1\r\nX: 1]", "[127.0.0.1]", "[x:y]", "127.0.0.1%0d%0aX: 1"}) { String[] r = serve(OK + "\r\n", h, code); has("host " + h, "UnknownHostException", r[0]); eq("nobody was asked for " + h, null, r[1]); }
        String[] zone = serve(OK + "\r\n", "[::ffff:127.0.0.1%25lo0]", code); eq("a zone", "200", zone[0]); has("is not sent", "\r\nHost: [::ffff:127.0.0.1]:", zone[1]);
        // Answers that are small but a lot of work.
        StringBuilder many = new StringBuilder(OK); for (int i = 0; i < 60000; i++) many.append("a:\n"); long t = now(); eq("60,000 headers", "60000", serve(many + "\r\n", "127.0.0.1", u -> u.openConnection().getHeaderFields().get("a").size())[0]); took("60,000 headers", t, 0, 3000);
        StringBuilder basic = new StringBuilder("HTTP/1.1 401 x\r\nWWW-Authenticate: x"); for (int i = 0; i < 40000; i++) basic.append(" basic"); Authenticator.setDefault(new Authenticator() { }); t = now(); eq("a long challenge", "401", serve(basic + "\r\n\r\n", "127.0.0.1", code)[0]); took("a long challenge", t, 0, 1000); Authenticator.setDefault(null);
        // The length of a name is a single byte for SOCKS.
        StringBuilder name = new StringBuilder("evil.example."); while (name.length() < 268) name.append('a'); Socket s = new Socket(new Proxy(Proxy.Type.SOCKS, new InetSocketAddress("127.0.0.1", port("socks")))); has("socks", "host name is too long", of(() -> { s.connect(InetSocketAddress.createUnresolved(name.toString(), 80), 5000); return "connected"; }));
    }

    /** The number of the connection. */
    static int link(String s) { return Integer.parseInt(s.split(" ")[1]); }
    static int seen(String path) throws IOException { return Integer.parseInt(get("/seen?path=" + path).split(" ")[1]); }
    static void pool() throws Exception {
        int a = link(get("/connection")); for (int i = 0; i < 5; i++) eq("the same connection", a, link(get("/connection"))); get("/chunked"); get("/gzip?chunked=1"); get("/status/404"); get("/status/204"); get("/cookies/set?a=b"); eq("after other answers", a, link(get("/connection")));
        HttpURLConnection h = open("/big?n=100000"); h.setRequestMethod("HEAD"); h.getResponseCode(); eq("after HEAD without reading", a, link(get("/connection")));
        InputStream one = open("/slow-body?ms=50").getInputStream(); int b = link(get("/connection")); yes("two at once", a != b); text(one); int c = link(get("/connection")); yes("one of the two", c == a || c == b);
        open("/big?n=50000").getInputStream().close(); int d = link(get("/connection")); yes("a small rest is drained", d == a || d == b); InputStream big = open("/big?n=50000000").getInputStream(); big.read(); long t = now(); big.close(); took("closing a big one", t, 0, 500); InputStream drip = open("/drip?n=100&ms=50").getInputStream(); drip.read(); t = now(); drip.close(); took("closing a slow one", t, 0, 400);
        eq("Connection: close", "200 until the end", get("/close")); HttpURLConnection own = open("/connection"); own.setRequestProperty("Connection", "close"); int e = link(result(own)); yes("not kept", e != link(get("/connection")));

        // The server has hung up in the meantime.
        for (int i = 0; i < 15; i++) { eq("stale", "200 stale", get("/stale")); if (i % 3 == 1) nap(5); if (i % 3 == 2) Thread.yield(); eq("after stale", "200 GET /echo?" + i + " HTTP/1.1", get("/echo?" + i).split("\n")[0]); }
        for (int i = 0; i < 6; i++) { get("/stale"); if (i % 2 == 0) nap(5); HttpURLConnection p = open("/echo?" + i); p.setDoOutput(true); p.getOutputStream().write("body".getBytes()); has("post after stale", "\n\nbody", result(p)); }
        for (int i = 0; i < 6; i++) { get("/stale"); if (i % 2 == 0) nap(5); HttpURLConnection p = open("/echo?" + i); p.setDoOutput(true); p.setFixedLengthStreamingMode(4); String r = of(() -> { p.getOutputStream().write("body".getBytes()); return result(p); }); yes("streamed after stale: " + r, r.contains("\n\nbody") || i % 2 == 1 && r.contains("Exception")); }
        // A second answer that nobody has asked for must not become the answer to the next request.
        String evil = OK + "Content-Length: 4\r\n\r\nevil"; for (int ms : new int[] {0, 30}) { eq("first", "200 good", get(raw(OK + "Content-Length: 4\r\n\r\ngood" + evil) + "&close=0&ms=" + ms)); nap(10); eq("not evil", "200 GET /echo HTTP/1.1", get("/echo").split("\n")[0]); }
        eq("body of 204", "204 ", get(raw("HTTP/1.1 204 x\r\n\r\n" + evil) + "&close=0")); eq("not evil 2", "200 GET /echo HTTP/1.1", get("/echo").split("\n")[0]);
        // An answer that never comes is not asked for twice, but one that a closed connection has swallowed is.
        eq("no answer", true, fails(raw("")).contains("unexpected end of stream")); get("/connection"); int before = seen("/at/0"); fails("/at/0"); yes("asked again only once", seen("/at/0") - before <= 2);
    }

    static void threads() throws Exception {
        // Whoever reads is woken by disconnect(), and by close() from another thread.
        for (int k = 0; k < 4; k++) { final int kind = k; HttpURLConnection c = open(k == 0 ? "http://127.0.0.1:" + port("silent") + "/" : k == 3 ? "/slow?ms=4000" : "/slow-body?ms=4000"); InputStream[] in = new InputStream[1]; if (k == 1 || k == 2) { in[0] = c.getInputStream(); in[0].read(new byte[4]); } String[] r = new String[1]; Thread t = new Thread(() -> r[0] = of(() -> kind == 0 || kind == 3 ? c.getResponseCode() : in[0].read())); t.start(); nap(60); long at = now(); if (k == 2) in[0].close(); else c.disconnect(); t.join(3000); took("ending a read " + k, at, 0, 500); has("ended " + k, "Exception", r[0]); }
        org.json.JSONArray no = ports.getJSONArray("nowhere"); HttpURLConnection n = open("http://" + no.getString(0) + ":" + no.getInt(1) + "/"); String[] r = new String[1]; Thread t = new Thread(() -> r[0] = of(() -> n.getResponseCode())); t.start(); nap(60); long at = now(); n.disconnect(); t.join(3000); took("ending a connect", at, 0, 500); has("ended connect", "Exception", r[0]);
        HttpURLConnection d = open("/connection"); int a = link(result(d)); d.disconnect(); eq("disconnect after the end keeps it", a, link(get("/connection"))); HttpURLConnection u = open("/connection"); u.disconnect(); eq("disconnect before", 200, u.getResponseCode()); HttpURLConnection half = open("/big?n=1000000"); InputStream hs = half.getInputStream(); hs.read(); half.disconnect(); has("read after disconnect", "Exception", of(() -> { byte[] x = new byte[8192]; int k = 0; while (k < 1000000) { int g = hs.read(x); if (g < 0) return "end"; k += g; } return k; }));

        AtomicInteger good = new AtomicInteger(); List<String> bad = Collections.synchronizedList(new ArrayList<>()); Thread[] ts = new Thread[16];
        for (int i = 0; i < ts.length; i++) { final int id = i; ts[i] = new Thread(() -> { for (int k = 0; k < 12; k++) { String want = id + "-" + k, s = of(() -> { if ((want.hashCode() & 3) == 0) { HttpURLConnection p = open("/echo?" + want); p.setDoOutput(true); p.getOutputStream().write(want.getBytes()); return result(p); } return get("/echo?" + want); }); if (s.startsWith("200 GET /echo?" + want + " ") || s.startsWith("200 POST /echo?" + want + " ") && s.endsWith("\n\n" + want)) good.incrementAndGet(); else bad.add(want + " " + s); } }); ts[i].start(); }
        for (Thread x : ts) x.join(); eq("side by side", "192 []", good + " " + bad);
        long big = now(); Thread[] bs = new Thread[6]; AtomicInteger fine = new AtomicInteger(); byte[] want = pattern(1000000); for (int i = 0; i < bs.length; i++) { final int id = i; bs[i] = new Thread(() -> { try { if (Arrays.equals(want, bytes(open("/big?n=1000000&chunked=" + id % 2).getInputStream()))) fine.incrementAndGet(); } catch (IOException e) { bad.add(e.toString()); } }); bs[i].start(); } for (Thread x : bs) x.join(); eq("big ones side by side", "6 []", fine + " " + bad); took("big ones", big, 0, 8000);
        // Cancelling a task ends its download.
        ExecutorService ex = Executors.newFixedThreadPool(4); String[] why = new String[1]; Future<?> f = ex.submit(() -> { why[0] = fails("/drip?n=100&ms=30"); }); nap(100); f.cancel(true); ex.shutdown(); yes("interrupted", ex.awaitTermination(1, TimeUnit.SECONDS)); eq("interrupted", "InterruptedIOException: thread interrupted", why[0]);
    }

    static void speed() throws Exception {
        long t = now(); for (int i = 0; i < 200; i++) if (!get("/connection").startsWith("200 ")) yes("small one", false); long small = now() - t;
        t = now(); InputStream s = open("/big?n=20000000").getInputStream(); byte[] b = new byte[16384]; long n = 0; for (int k; (k = s.read(b)) >= 0; ) n += k; long big = now() - t; eq("all of it", 20000000L, n);
        t = now(); HttpURLConnection u = open("/upload"); u.setDoOutput(true); u.setChunkedStreamingMode(16384); try (OutputStream o = u.getOutputStream()) { for (int i = 0; i < 640; i++) o.write(b); } has("sent", "10485760", result(u)); long up = now() - t;
        System.out.println("200 small ones " + small + " ms, 20 MB down " + big + " ms, 10 MB up " + up + " ms"); yes("small ones take " + small, small < 4000); yes("a big one takes " + big, big < 8000);
    }
}
