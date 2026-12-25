package azz.http;

import azz.Policy;
import java.io.EOFException;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.Authenticator;
import java.net.ConnectException;
import java.net.CookieHandler;
import java.net.HttpRetryException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MalformedURLException;
import java.net.PasswordAuthentication;
import java.net.ProtocolException;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** What URL.openConnection() gives for http:, with the habits that it has on Android: the same headers, redirects, errors and texts. https: is the same with encryption, see HttpsConnection. */
public final class HttpConnection extends HttpURLConnection {
    private static final int FOLLOWED = 20;
    private static final List<String> METHODS = Arrays.asList("OPTIONS", "GET", "HEAD", "POST", "PUT", "DELETE", "TRACE", "PATCH");
    /** Methods whose requests may have a body. */
    private static final List<String> SENDING = Arrays.asList("POST", "PUT", "PATCH", "DELETE", "OPTIONS");

    /** The one that the app wants, or null to ask the selector. */
    private final Proxy proxy;
    SSLSocketFactory factory;
    HostnameVerifier verifier;
    /** Not for the app itself, see HttpHandler.own. */
    boolean own;
    private final Headers asked = new Headers();

    // The request that is under way. A redirect makes a new one of the same object.
    private Site site;
    private URI uri;
    private Headers headers;
    private boolean unzips;
    private Upload upload;
    private Link link;
    private Proxy used;
    private String proxyAuth;
    private long sent;
    SSLSession session;

    // The answer to the last one. What went wrong instead stays wrong.
    private Headers answer;
    private String status;
    private Body body;
    private InputStream stream;
    private boolean silent;
    private Exception failure;

    /** The socket that disconnect() may close, as long as it belongs to this request. */
    private final Object lock = new Object();
    private Socket cuttable;
    private boolean cut;

    HttpConnection(URL u, Proxy p) { super(u); proxy = p; }

    // What the app says before.

    private static int time(int ms) { if (ms < 0) throw new IllegalArgumentException("timeout < 0"); return ms; }
    @Override public void setConnectTimeout(int ms) { super.setConnectTimeout(time(ms)); }
    @Override public void setReadTimeout(int ms) { super.setReadTimeout(time(ms)); }
    @Override public void setRequestMethod(String m) throws ProtocolException {
        if (!METHODS.contains(m)) throw new ProtocolException("Expected one of " + METHODS + " but was " + m);
        method = m;
    }
    @Override public void setFixedLengthStreamingMode(int n) { setFixedLengthStreamingMode((long) n); }
    @Override public void setFixedLengthStreamingMode(long n) {
        if (connected) throw new IllegalStateException("Already connected");
        if (chunkLength > 0) throw new IllegalStateException("Already in chunked mode");
        if (n < 0) throw new IllegalArgumentException("contentLength < 0");
        fixedContentLengthLong = n;
        fixedContentLength = (int) Math.min(n, Integer.MAX_VALUE);
    }
    @Override public void setIfModifiedSince(long ms) {
        super.setIfModifiedSince(ms);
        if (ms != 0) asked.set("If-Modified-Since", Dates.format(ms)); else asked.remove("If-Modified-Since");
    }
    private void property(String name, String value, boolean more) {
        if (connected) throw new IllegalStateException("Cannot " + (more ? "add" : "set") + " request property after connection is made");
        if (name == null) throw new NullPointerException("field == null");
        if (value == null) return;
        Headers.check(name, value);
        if (more) asked.add(name, value.trim()); else asked.set(name, value.trim());
    }
    @Override public void setRequestProperty(String name, String value) { property(name, value, false); }
    @Override public void addRequestProperty(String name, String value) { property(name, value, true); }
    @Override public String getRequestProperty(String name) { return name == null ? null : asked.get(name); }
    @Override public Map<String, List<String>> getRequestProperties() {
        if (connected) throw new IllegalStateException("Cannot access request header fields after connection is set");
        return asked.map(null);
    }

    // The request.

    /** Do this, and if it fails remember why: whoever asks again gets the same exception. */
    private interface Step { void run() throws IOException; }
    private void attempt(Step s) throws IOException {
        if (failure instanceof IOException) throw (IOException) failure;
        if (failure != null) throw (RuntimeException) failure;
        try { s.run(); } catch (IOException | RuntimeException e) { failure = e; drop(); throw e; }
    }
    private void drop() { Link l = link; link = null; if (l != null) l.done(false); }
    private boolean cut() { synchronized (lock) { return cut; } }

    @Override public void connect() throws IOException { attempt(this::start); }
    private void start() throws IOException {
        if (connected) return;
        connected = true;
        if (doOutput) {
            if (method.equals("GET")) method = "POST";
            else if (!SENDING.contains(method)) throw new ProtocolException(method + " does not support writing");
        }
        site = new Site(url);
        link(false);
        if (!SENDING.contains(method)) return;
        if (!pieces() && fixedContentLengthLong < 0) { upload = new Upload.Kept(length(asked.get("Content-Length"))); return; }
        // The body goes out while the app writes it, so the head has to go first. A server that hung up long ago may be noticed here.
        try { sendHead(); } catch (IOException e) {
            if (!link.used || cut()) throw e;
            drop();
            link(true);
            sendHead();
        }
        upload = pieces() ? new Upload.Chunked(link.sink, chunkLength > 0 ? chunkLength : 1024) : new Upload.Fixed(link.sink, fixedContentLengthLong);
    }
    private boolean pieces() { return chunkLength > 0 || fixedContentLengthLong < 0 && "chunked".equalsIgnoreCase(asked.get("Transfer-Encoding")); }
    private void sendHead() throws IOException {
        if (headers == null) headers = headers();
        boolean whole = used.type() == Proxy.Type.HTTP && !site.secure;
        StringBuilder b = new StringBuilder(512).append(method).append(' ').append(whole ? "http://" + site : "").append(Site.target(url)).append(" HTTP/1.1\r\n");
        for (int i = 0; i < headers.size(); i++) b.append(headers.name(i)).append(": ").append(headers.value(i)).append("\r\n");
        if (whole && proxyAuth != null) b.append("Proxy-Authorization: ").append(proxyAuth).append("\r\n");
        link.source.head();
        sent = System.currentTimeMillis();
        link.sink.write(b.append("\r\n").toString().getBytes(StandardCharsets.UTF_8));
        if (!(upload instanceof Upload.Kept)) link.sink.flush();
    }
    /** What the app wants, what it has not said, and the cookies. */
    private Headers headers() throws IOException {
        Headers h = asked.copy();
        // One of these two and never both, and none without a body: two servers in a row could see different ends.
        h.remove("Content-Length");
        h.remove("Transfer-Encoding");
        if (SENDING.contains(method)) {
            if (pieces()) h.add("Transfer-Encoding", "chunked"); else h.add("Content-Length", Long.toString(upload instanceof Upload.Kept ? ((Upload.Kept) upload).size() : fixedContentLengthLong));
            if (h.get("Content-Type") == null) h.add("Content-Type", "application/x-www-form-urlencoded");
        }
        if (h.get("User-Agent") == null) h.add("User-Agent", agent());
        if (h.get("Host") == null) h.add("Host", site.toString());
        if (h.get("Connection") == null) h.add("Connection", "Keep-Alive");
        unzips = h.get("Accept-Encoding") == null;
        if (unzips) h.add("Accept-Encoding", "gzip");
        // This is for the proxy and not for the server behind it.
        if (site.secure && used.type() == Proxy.Type.HTTP) h.remove("Proxy-Authorization");
        CookieHandler jar = own ? null : CookieHandler.getDefault();
        Map<String, List<String>> cookies = jar == null ? null : jar.get(uri(), h.map(null));
        if (cookies != null) for (Map.Entry<String, List<String>> e : cookies.entrySet()) {
            if (!"Cookie".equalsIgnoreCase(e.getKey()) && !"Cookie2".equalsIgnoreCase(e.getKey()) || e.getValue() == null) continue;
            // They came from a server. One that would end the line does not go back.
            List<String> good = new ArrayList<>();
            for (String c : e.getValue()) if (c != null && Headers.bad(c) < 0) good.add(c);
            if (!good.isEmpty()) h.add(e.getKey(), String.join("; ", good));
        }
        return h;
    }
    private URI uri() { return uri == null ? uri = Site.uri(url, site) : uri; }
    private static String agent() {
        StringBuilder b = new StringBuilder(System.getProperty("http.agent", "Dalvik"));
        for (int i = 0; i < b.length(); i++) if (b.charAt(i) < 32 || b.charAt(i) > 126) b.setCharAt(i, '?');
        return b.toString();
    }
    /** What Content-Length says, or -1 if it is not there or makes no sense. */
    private static long length(String s) {
        if (s == null || s.isEmpty() || s.length() > 18) return -1;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) < '0' || s.charAt(i) > '9') return -1;
        return Long.parseLong(s);
    }

    // The connection.

    /** Take one that rests, unless it has to be a fresh one, or make one: through each proxy in turn, and last without any. */
    private void link(boolean fresh) throws IOException {
        if (!site.secure && !Policy.cleartext(site.host)) throw new IOException("Cleartext HTTP traffic to " + site.host + " not permitted");
        ProxySelector selector = proxy == null ? ProxySelector.getDefault() : null;
        List<Proxy> all = new ArrayList<>(), found = selector == null ? null : selector.select(uri());
        if (found != null) for (Proxy p : found) if (p != null && p.type() != Proxy.Type.DIRECT) all.add(p);
        all.add(proxy == null ? Proxy.NO_PROXY : proxy);
        for (int i = 0; ; i++) {
            Proxy p = all.get(i);
            Link.Key key = new Link.Key(site, p, factory, verifier);
            Link l = fresh ? null : Pool.take(key);
            if (l == null) try { l = open(key); } catch (IOException e) {
                if (p.type() != Proxy.Type.DIRECT && selector != null) selector.connectFailed(uri(), p.address(), e);
                if (i == all.size() - 1 || cut() || !elsewhere(e)) throw e;
                continue;
            }
            link = l;
            used = p;
            session = l.session;
            l.begin(this, getReadTimeout());
            belongs(l.tcp);
            return;
        }
    }
    /** Could it work with another address or another proxy? */
    private static boolean elsewhere(IOException e) {
        return !(e instanceof ProtocolException || e instanceof InterruptedIOException && !(e instanceof SocketTimeoutException) || e instanceof SSLPeerUnverifiedException || e instanceof SSLHandshakeException && e.getCause() instanceof CertificateException);
    }
    private void belongs(Socket s) throws IOException {
        synchronized (lock) { if (!cut) { cuttable = s; return; } }
        s.close();
        throw new IOException("Canceled");
    }
    /** The connection is not used by this request any more. True if disconnect() has cut it before. */
    boolean release(Socket s) { synchronized (lock) { if (cuttable == s) cuttable = null; return cut; } }

    private Link open(Link.Key k) throws IOException {
        InetSocketAddress via = (InetSocketAddress) k.proxy.address();
        // A SOCKS proxy finds out the address itself.
        if (k.proxy.type() == Proxy.Type.SOCKS) return open(k, InetSocketAddress.createUnresolved(site.host, site.port));
        InetAddress[] all = via != null && !via.isUnresolved() ? new InetAddress[] {via.getAddress()} : InetAddress.getAllByName(via == null ? site.host : via.getHostString());
        for (int i = 0; ; i++) try { return open(k, new InetSocketAddress(all[i], via == null ? site.port : via.getPort())); } catch (IOException e) { if (i == all.length - 1 || cut() || !elsewhere(e)) throw e; }
    }
    private Link open(Link.Key k, InetSocketAddress to) throws IOException {
        Socket tcp = k.proxy.type() == Proxy.Type.SOCKS ? new Socket(k.proxy) : new Socket(), s = tcp;
        belongs(tcp);
        try {
            try { tcp.connect(to, getConnectTimeout()); } catch (ConnectException e) {
                ConnectException c = new ConnectException("Failed to connect to " + to);
                c.initCause(e);
                throw c;
            }
            tcp.setTcpNoDelay(true);
            tcp.setSoTimeout(getReadTimeout());
            if (!site.secure) return new Link(k, tcp, tcp, null);
            if (k.proxy.type() == Proxy.Type.HTTP && !tunnel(k, tcp)) { tcp.close(); return open(k, to); }
            s = factory.createSocket(tcp, site.host, site.port, true);
            if (!(s instanceof SSLSocket)) return new Link(k, tcp, s, null);
            ((SSLSocket) s).startHandshake();
            SSLSession session = ((SSLSocket) s).getSession();
            if (!verifier.verify(site.host, session)) throw new SSLPeerUnverifiedException("Hostname " + site.host + " not verified:" + names(session));
            return new Link(k, tcp, s, session);
        } catch (IOException | RuntimeException e) { release(tcp); Link.close(s); Link.close(tcp); throw e; }
    }
    /** Whom the certificate is for. */
    private static String names(SSLSession s) {
        try {
            X509Certificate c = (X509Certificate) s.getPeerCertificates()[0];
            List<String> all = new ArrayList<>();
            if (c.getSubjectAlternativeNames() != null) for (List<?> n : c.getSubjectAlternativeNames()) all.add(String.valueOf(n.get(1)));
            return "\n    DN: " + c.getSubjectDN().getName() + "\n    subjectAltNames: " + all;
        } catch (IOException | CertificateException | RuntimeException e) { return " it has shown no certificate"; }
    }
    /** Ask a proxy to let an encrypted connection through. False if it wants a password, which is known now: then it is asked once more. */
    private boolean tunnel(Link.Key k, Socket tcp) throws IOException {
        Source in = new Source(tcp.getInputStream());
        Sink out = new Sink(tcp.getOutputStream());
        String auth = proxyAuth == null ? asked.get("Proxy-Authorization") : proxyAuth;
        out.write(("CONNECT " + site.hostAndPort() + " HTTP/1.1\r\nHost: " + site.hostAndPort() + "\r\n" + (auth == null ? "" : "Proxy-Authorization: " + auth + "\r\n") + "User-Agent: " + agent() + "\r\nProxy-Connection: Keep-Alive\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
        in.head();
        Headers h = readHead(in);
        if (responseCode == HTTP_PROXY_AUTH) {
            String s = credentials(h, k.proxy);
            if (s == null || s.equals(auth)) throw new IOException("Failed to authenticate with proxy");
            proxyAuth = s;
            return false;
        }
        if (responseCode / 100 != 2) throw new IOException("Unexpected response code for CONNECT: " + responseCode);
        if (!in.empty()) throw new IOException("TLS tunnel buffered too many bytes!");
        return true;
    }

    // The answer.

    private void answer() throws IOException { if (answer == null) attempt(this::exchange); }
    private boolean answered() { try { answer(); return true; } catch (IOException e) { return false; } }

    private void exchange() throws IOException {
        start();
        if (upload != null) upload.close();
        for (int n = 1; ; n++) {
            Headers h = once();
            if (!follow(h)) {
                h.add("X-Android-Sent-Millis", Long.toString(sent));
                h.add("X-Android-Received-Millis", Long.toString(System.currentTimeMillis()));
                h.add("X-Android-Selected-Protocol", status.startsWith("HTTP/1.0") ? "http/1.0" : "http/1.1");
                h.add("X-Android-Response-Source", "NETWORK " + responseCode);
                answer = h;
                return;
            }
            if (n > FOLLOWED) throw new ProtocolException("Too many follow-up requests: " + n);
        }
    }
    /** One request and the head of its answer. */
    private Headers once() throws IOException {
        boolean whole = upload == null || upload instanceof Upload.Kept;
        for (boolean fresh = false; ; fresh = true) {
            if (link == null) link(fresh);
            try {
                if (whole) sendHead();
                if (upload instanceof Upload.Kept) { ((Upload.Kept) upload).send(link.sink); link.sink.flush(); }
                Headers h = readHead(link.source);
                body(h);
                return h;
            } catch (IOException e) {
                // The server had closed a connection that was kept, and nobody has seen this request. On a new one it is worth another try.
                if (!whole || fresh || !link.used || link.source.heard || cut() || e instanceof InterruptedIOException || e instanceof ProtocolException) throw e;
                drop();
            }
        }
    }
    private Headers readHead(Source s) throws IOException {
        try {
            while (true) {
                status(s.line());
                Headers h = new Headers();
                String name = null;
                StringBuilder value = null;
                while (true) {
                    String l = s.line();
                    // A line that begins with a space belongs to the one before it.
                    if (!l.isEmpty() && l.charAt(0) <= ' ' && name != null) { value.append(' ').append(l.trim()); continue; }
                    if (name != null) h.add(name, value.toString().trim());
                    if (l.isEmpty()) break;
                    int colon = l.indexOf(':', 1);
                    name = colon < 0 ? "" : l.substring(0, colon).trim();
                    value = new StringBuilder(colon >= 0 ? l.substring(colon + 1).trim() : l.charAt(0) == ':' ? l.substring(1) : l);
                }
                // "100 Continue" and the like: the answer is still to come.
                if (responseCode >= 200 || responseCode < 100 || responseCode == 101) return h;
            }
        } catch (EOFException e) {
            IOException x = new IOException("unexpected end of stream on " + site.hostAndPort());
            x.initCause(e);
            throw x;
        }
    }
    /** "HTTP/1.1 200 OK", or "ICY 200 OK" from radio stations. */
    private void status(String s) throws ProtocolException {
        boolean icy = s.startsWith("ICY ");
        int at = icy ? 4 : 9, c = 0;
        boolean fine = s.length() >= at + 3 && (icy || s.startsWith("HTTP/1.") && (s.charAt(7) == '0' || s.charAt(7) == '1') && s.charAt(8) == ' ') && (s.length() == at + 3 || s.charAt(at + 3) == ' ');
        for (int i = at; fine && i < at + 3; i++) { fine = s.charAt(i) >= '0' && s.charAt(i) <= '9'; c = c * 10 + s.charAt(i) - '0'; }
        if (!fine) throw new ProtocolException("Unexpected status line: " + s);
        responseCode = c;
        responseMessage = s.length() > at + 4 ? s.substring(at + 4) : "";
        status = (icy || s.charAt(7) == '0' ? "HTTP/1.0 " : "HTTP/1.1 ") + s.substring(at);
    }
    private static boolean says(Headers h, String name, String word) {
        for (int i = 0; i < h.size(); i++) if (name.equalsIgnoreCase(h.name(i))) for (String w : h.value(i).split(",")) if (w.trim().equalsIgnoreCase(word)) return true;
        return false;
    }
    /** The end of the body follows from the head. If servers in between could see it elsewhere, the connection is not used again. */
    private void body(Headers h) throws IOException {
        CookieHandler jar = own ? null : CookieHandler.getDefault();
        if (jar != null) jar.put(uri(), h.map(null));
        String coding = h.get("Transfer-Encoding");
        long n = -1;
        boolean several = false, odd = false;
        for (int i = 0; i < h.size(); i++) if ("Content-Length".equalsIgnoreCase(h.name(i))) for (String s : h.value(i).split(",")) {
            long v = length(s.trim());
            if (several && v != n) throw new ProtocolException("The answer has different Content-Lengths");
            several = true;
            n = v;
            odd = v < 0;
        }
        silent = method.equals("HEAD") || responseCode == HTTP_NO_CONTENT || responseCode == HTTP_NOT_MODIFIED || responseCode == 101;
        boolean chunked = coding != null && coding.toLowerCase(Locale.ROOT).endsWith("chunked"), plain = coding == null || coding.equalsIgnoreCase("identity");
        boolean lasts = !says(h, "Connection", "close") && !says(headers, "Connection", "close") && (!status.startsWith("HTTP/1.0") || says(h, "Connection", "keep-alive"));
        link.lasts(lasts && responseCode != 101 && !odd && (silent || (chunked ? n < 0 : plain && n >= 0)));
        Link l = link;
        link = null;
        body = silent ? new Body.Fixed(l, 0) : chunked ? new Body.Chunked(l) : plain && n >= 0 ? new Body.Fixed(l, n) : new Body.Rest(l);
        stream = body;
        if (unzips && !silent && "gzip".equalsIgnoreCase(h.get("Content-Encoding"))) {
            stream = new Gunzip(body);
            h.remove("Content-Encoding");
            h.remove("Content-Length");
        }
    }

    /** Does the answer send us elsewhere, or want a password that is known? Then everything is made ready for the next request. */
    private boolean follow(Headers h) throws IOException {
        URL to = url;
        switch (responseCode) {
            case HTTP_PROXY_AUTH: case HTTP_UNAUTHORIZED: {
                boolean byProxy = responseCode == HTTP_PROXY_AUTH;
                if (byProxy && used.type() != Proxy.Type.HTTP) throw new ProtocolException("Received HTTP_PROXY_AUTH (407) code while not using proxy");
                String s = credentials(h, byProxy ? used : null);
                // The same password once more would not help.
                if (s == null || s.equals(byProxy ? proxyAuth : asked.get("Authorization"))) return false;
                if (upload != null && !(upload instanceof Upload.Kept)) throw new HttpRetryException("Cannot retry streamed HTTP body", responseCode);
                if (byProxy) proxyAuth = s; else asked.set("Authorization", s);
                break;
            }
            case 307: case 308:
                if (!method.equals("GET") && !method.equals("HEAD")) return false;
            case HTTP_MULT_CHOICE: case HTTP_MOVED_PERM: case HTTP_MOVED_TEMP: case HTTP_SEE_OTHER:
                String place = h.get("Location");
                if (!instanceFollowRedirects || place == null) return false;
                try { to = new URL(url, place); } catch (MalformedURLException e) { return false; }
                if (!to.getProtocol().equals(url.getProtocol())) return false;
                if (SENDING.contains(method)) {
                    method = "GET";
                    upload = null;
                    chunkLength = fixedContentLength = -1;
                    fixedContentLengthLong = -1;
                    for (String s : new String[] {"Transfer-Encoding", "Content-Length", "Content-Type"}) asked.remove(s);
                }
                break;
            default: return false;
        }
        body.close();
        Site next = new Site(to);
        if (!next.same(site)) { asked.remove("Authorization"); asked.remove("Host"); }
        site = next;
        url = to;
        uri = null;
        headers = null;
        return true;
    }
    /** The name and the password that the app's Authenticator knows, as the header wants them; null if it knows none. Only Basic is understood, as on Android. */
    private String credentials(Headers h, Proxy by) throws IOException {
        if (own && by == null) return null;
        for (int i = 0; i < h.size(); i++) {
            String realm = (by == null ? "WWW-Authenticate" : "Proxy-Authenticate").equalsIgnoreCase(h.name(i)) ? basic(h.value(i)) : null;
            if (realm == null) continue;
            InetSocketAddress p = by == null ? null : (InetSocketAddress) by.address();
            InetAddress at = p != null ? p.getAddress() : used == null || used.type() == Proxy.Type.DIRECT ? InetAddress.getByName(site.host) : null;
            PasswordAuthentication a = Authenticator.requestPasswordAuthentication(p == null ? site.host : p.getHostString(), at, p == null ? site.port : p.getPort(), url.getProtocol(), realm, "Basic", url, p == null ? Authenticator.RequestorType.SERVER : Authenticator.RequestorType.PROXY);
            if (a != null) return basic(a.getUserName(), new String(a.getPassword()));
        }
        return null;
    }
    public static String basic(String user, String password) { return "Basic " + Base64.getEncoder().encodeToString((user + ":" + password).getBytes(StandardCharsets.ISO_8859_1)); }
    /** The realm if Basic is among what is offered, else null. */
    public static String basic(String s) {
        String low = s.toLowerCase(Locale.ROOT);
        for (int i = low.indexOf("basic"); i >= 0; i = low.indexOf("basic", i + 1)) {
            int before = i;
            while (before > 0 && low.charAt(before - 1) <= ' ') before--;
            if (before > 0 && low.charAt(before - 1) != ',' || i + 5 < low.length() && low.charAt(i + 5) != ' ') continue;
            int from = low.indexOf("realm=", i + 5);
            if (from < 0) return "";
            from += 6;
            boolean quoted = s.startsWith("\"", from);
            int end = s.indexOf(quoted ? '"' : ',', quoted ? ++from : from);
            return s.substring(from, end < 0 ? s.length() : end).trim();
        }
        return null;
    }

    // What the app asks for afterwards.

    @Override public int getResponseCode() throws IOException { answer(); return responseCode; }
    @Override public String getResponseMessage() throws IOException { answer(); return responseMessage; }
    @Override public String getHeaderField(String name) { return !answered() ? null : name == null ? status : answer.get(name); }
    @Override public String getHeaderField(int n) { return answered() ? answer.value(n) : null; }
    @Override public String getHeaderFieldKey(int n) { return answered() ? answer.name(n) : null; }
    @Override public Map<String, List<String>> getHeaderFields() { return answered() ? answer.map(status) : Collections.emptyMap(); }
    @Override public long getContentLengthLong() { return Math.max(super.getContentLengthLong(), -1); }
    @Override public InputStream getInputStream() throws IOException {
        if (!doInput) throw new ProtocolException("This protocol does not support input");
        answer();
        if (responseCode >= HTTP_BAD_REQUEST) throw new FileNotFoundException(url.toString());
        return stream;
    }
    @Override public InputStream getErrorStream() { return answered() && responseCode >= HTTP_BAD_REQUEST && !silent ? stream : null; }
    @Override public OutputStream getOutputStream() throws IOException {
        connect();
        if (upload == null) throw new ProtocolException("method does not support a request body: " + method);
        if (answer != null) throw new ProtocolException("cannot write request body after response has been read");
        return upload;
    }
    @Override public boolean usingProxy() { Proxy p = used == null ? proxy : used; return p != null && p.type() != Proxy.Type.DIRECT; }
    /** Whoever waits for this request gets an exception. A connection that was read to the end is not touched. */
    @Override public void disconnect() {
        if (!connected) return;
        Socket s;
        synchronized (lock) { cut = true; s = cuttable; cuttable = null; }
        if (s != null) try { s.close(); } catch (IOException e) { }
    }
}
