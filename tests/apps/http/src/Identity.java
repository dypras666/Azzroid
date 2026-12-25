package id.azzura.test.http;

import java.io.*;
import java.net.*;
import java.util.*;

/** Who is asking: passwords, proxies and cookies. */
class Identity extends Checks {
    static class Known extends Authenticator {
        final String user, password; final List<String> asked = new ArrayList<>(); Known(String u, String p) { user = u; password = p; }
        @Override protected PasswordAuthentication getPasswordAuthentication() { asked.add(getRequestorType() + " " + getRequestingHost() + ":" + getRequestingPort() + " " + getRequestingSite() + " " + getRequestingProtocol() + " " + getRequestingPrompt() + " " + getRequestingScheme() + " " + getRequestingURL()); return user == null ? null : new PasswordAuthentication(user, password.toCharArray()); }
    }
    static void passwords() throws Exception {
        String u = url("/basic-auth/user/pass"); eq("nobody knows", "401 who are you?", get("/basic-auth/user/pass"));
        try {
            Known k = new Known("user", "pass"); Authenticator.setDefault(k); eq("known", "200 welcome user", get("/basic-auth/user/pass")); eq("asked", "[SERVER 127.0.0.1:" + port("http") + " /127.0.0.1 http test realm Basic " + u + "]", k.asked.toString());
            Known w = new Known("user", "wrong"); Authenticator.setDefault(w); eq("wrong", "401 who are you?", get("/basic-auth/user/pass")); yes("asked " + w.asked.size() + " times", w.asked.size() <= 3); Authenticator.setDefault(new Known(null, null)); eq("no answer", "401 who are you?", get("/basic-auth/user/pass"));
            Authenticator.setDefault(k); HttpURLConnection c = open("/basic-auth/user/pass"); c.setDoOutput(true); c.getOutputStream().write("abc".getBytes()); eq("post", "200 welcome user", result(c)); HttpURLConnection s = open("/basic-auth/user/pass"); s.setDoOutput(true); s.setFixedLengthStreamingMode(3); s.getOutputStream().write("abc".getBytes()); eq("streamed", "HttpRetryException: Cannot retry streamed HTTP body", of(() -> s.getResponseCode())); HttpURLConnection m = open("/basic-auth/user/pass"); m.setRequestProperty("Authorization", "Basic dXNlcjpwYXNz"); Authenticator.setDefault(null); eq("by hand", "200 welcome user", result(m));
            eq("407 without a proxy", "ProtocolException: Received HTTP_PROXY_AUTH (407) code while not using proxy", fails("/proxy-auth"));
        } finally { Authenticator.setDefault(null); }
    }

    static Proxy at(Proxy.Type t, String name) { return new Proxy(t, InetSocketAddress.createUnresolved("127.0.0.1", port(name))); }
    static HttpURLConnection via(Proxy p, String path) throws IOException { HttpURLConnection c = (HttpURLConnection) new URL(path.contains("://") ? path : url(path)).openConnection(p); c.setReadTimeout(20000); return c; }
    static void proxies() throws Exception {
        Proxy http = at(Proxy.Type.HTTP, "proxy"), auth = at(Proxy.Type.HTTP, "proxyauth"), socks = at(Proxy.Type.SOCKS, "socks"), none = at(Proxy.Type.HTTP, "closed");
        HttpURLConnection c = via(http, "/echo?a"); String r = result(c); eq("through a proxy", "200 GET /echo?a HTTP/1.1", r.split("\n")[0]); eq("via", "1.1 test", header(r, "Via")); eq("usingProxy", true, c.usingProxy()); eq("host", "127.0.0.1:" + port("http"), header(r, "Host")); HttpURLConnection d = via(Proxy.NO_PROXY, "/echo"); eq("direct", "", header(result(d), "Via")); eq("not usingProxy", false, d.usingProxy()); eq("usingProxy before", true, via(http, "/echo").usingProxy());
        String far = "http://server.invalid:" + port("http"); eq("the proxy finds the name", "1.1 test server.invalid:" + port("http"), of(() -> { String x = result(via(http, far + "/echo")); return header(x, "Via") + " " + header(x, "Host"); }));
        HttpURLConnection s = via(socks, "/echo"); eq("socks", "200 GET /echo HTTP/1.1", result(s).split("\n")[0]); eq("socks usingProxy", true, s.usingProxy()); eq("socks finds the name", "server.invalid:" + port("http"), of(() -> header(result(via(socks, far + "/echo")), "Host")));
        eq("proxy is not there", "ConnectException: Failed to connect to /127.0.0.1:" + port("closed"), of(() -> result(via(none, "/echo")))); eq("proxy refuses", "502", of(() -> via(http, "http://example.com/").getResponseCode())); eq("null", "IllegalArgumentException", of(() -> new URL(url("/")).openConnection(null)).split(":")[0]);
        HttpURLConnection p = via(http, "/echo"); p.setDoOutput(true); p.getOutputStream().write("abc".getBytes()); has("post", "\n\nabc", result(p)); eq("redirect", "200 GET /echo HTTP/1.1", result(via(http, "/redirect/2")).split("\n")[0]);
        eq("no password", "407 who?\n", result(via(auth, "/echo"))); HttpURLConnection own = via(auth, "/echo"); own.setRequestProperty("Proxy-Authorization", "Basic dXNlcjpzZWNyZXQ="); String o = result(own); eq("by hand", "200 GET /echo HTTP/1.1", o.split("\n")[0]); eq("not told to the server", "", header(o, "Proxy-Authorization"));
        try {
            Identity.Known k = new Known("user", "secret"); Authenticator.setDefault(k); eq("proxy password", "200 GET /echo HTTP/1.1", result(via(auth, "/echo")).split("\n")[0]); eq("asked", "[PROXY 127.0.0.1:" + port("proxyauth") + " null http proxy Basic " + url("/echo") + "]", k.asked.toString()); Authenticator.setDefault(new Known("user", "wrong")); eq("wrong proxy password", 407, via(auth, "/echo").getResponseCode());
        } finally { Authenticator.setDefault(null); }

        ProxySelector old = ProxySelector.getDefault(); List<String> log = new ArrayList<>();
        try {
            ProxySelector.setDefault(new ProxySelector() { @Override public List<Proxy> select(URI u) { log.add("select " + u); return Arrays.asList(none, http); } @Override public void connectFailed(URI u, SocketAddress a, IOException e) { log.add("failed " + u + " " + ((InetSocketAddress) a).getPort() + " " + (e instanceof ConnectException)); } });
            HttpURLConnection x = open("/echo?q=%20#f"); eq("selected", "1.1 test", header(result(x), "Via")); eq("selected usingProxy", true, x.usingProxy()); eq("the selector's log", "[select " + url("/echo?q=%20") + ", failed " + url("/echo?q=%20") + " " + port("closed") + " true]", log.toString());
            ProxySelector.setDefault(new ProxySelector() { @Override public List<Proxy> select(URI u) { return Arrays.asList(none); } @Override public void connectFailed(URI u, SocketAddress a, IOException e) { } }); eq("and at last without", "200 ", get("/echo").substring(0, 4)); ProxySelector.setDefault(null); eq("no selector", "200 ", get("/echo").substring(0, 4));
        } finally { ProxySelector.setDefault(old); }
    }

    static void cookies() throws Exception {
        CookieManager m = new CookieManager(); CookieHandler.setDefault(m);
        try {
            eq("none", "200 ", get("/cookies")); get("/cookies/set?a=1&b=2"); eq("both", "200 a=1; b=2", get("/cookies")); get("/cookies/set?a=3"); String s = get("/cookies"); yes("changed " + s, s.equals("200 a=3; b=2") || s.equals("200 b=2; a=3"));
            HttpURLConnection c = open("/cookies"); c.setRequestProperty("Cookie", "own=1"); String both = result(c); yes("own ones too: " + both, both.contains("own=1") && both.contains("a=3")); m.getCookieStore().removeAll(); eq("removed", "200 ", get("/cookies"));
            get("/cookies/raw?c=" + URLEncoder.encode("p=1; Path=/cookies/x", "UTF-8") + "&c=" + URLEncoder.encode("q=2; Domain=example.com; Path=/", "UTF-8") + "&c=" + URLEncoder.encode("s=3; Secure; Path=/", "UTF-8") + "&c=" + URLEncoder.encode("h=4; HttpOnly; SameSite=Lax; Path=/; Max-Age=100", "UTF-8") + "&c=" + URLEncoder.encode("e=5; Path=/; Expires=Thu, 01 Jan 1970 00:00:00 GMT", "UTF-8") + "&c=nonsense"); eq("only what fits", "$Version=\"1\"; h=\"4\";$Path=\"/\";$Domain=\"127.0.0.1\"|h=4", get("/cookies").substring(4) + "|h=4"); m.getCookieStore().removeAll();
            m.setCookiePolicy(CookiePolicy.ACCEPT_NONE); get("/cookies/set?a=1"); eq("policy", 0, m.getCookieStore().getCookies().size()); m.setCookiePolicy(CookiePolicy.ACCEPT_ALL);
            CookieHandler.setDefault(new CookieHandler() { @Override public Map<String, List<String>> get(URI u, Map<String, List<String>> h) { Map<String, List<String>> r = new HashMap<>(); r.put("Cookie", Arrays.asList("x=1", "evil\r\nX: 1", "y=2")); r.put("X-Other", Arrays.asList("z")); if (!h.containsKey("Host")) r.put("Cookie", Arrays.asList("no host")); return r; } @Override public void put(URI u, Map<String, List<String>> h) { if (!h.containsKey("Content-Type")) throw new IllegalStateException("no headers"); } }); String e = get("/echo"); eq("a handler of the app", "x=1; y=2|", header(e, "Cookie") + "|" + header(e, "X-Other") + header(e, "X"));
        } finally { CookieHandler.setDefault(null); }
        eq("without", "200 ", get("/cookies"));
    }
}
