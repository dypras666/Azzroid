package id.azzura.test.tls;

import static id.azzura.test.tls.Checks.*;

import android.app.Activity;
import android.net.http.X509TrustManagerExtensions;
import android.os.Bundle;
import android.security.NetworkSecurityPolicy;
import android.widget.TextView;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import java.security.cert.Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;
import org.json.JSONObject;

/** HTTPS against OpenSSL, and what the app's network security configuration says about it. */
public class MainActivity extends Activity {
    interface Work { void run() throws Exception; }
    private void part(String name, Work p) { try { p.run(); } catch (Throwable e) { wrong.append(name).append(" was stopped by ").append(e).append('\n'); e.printStackTrace(); } }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView view = new TextView(this);
        setContentView(view);
        view.setText("Working");
        new Thread(() -> {
            part("ports", () -> { try (InputStream s = new FileInputStream(new File(getFilesDir(), "ports.json"))) { ports = new JSONObject(text(s)); } });
            part("addresses", this::addresses);
            part("policy", this::policy);
            part("sockets", this::sockets);
            part("clients", this::clients);
            part("old ways", this::oldWays);
            part("much", this::much);
            String result = wrong.length() == 0 ? "ALL " + count + " CHECKS PASS" : wrong + "of " + count + " CHECKS";
            try (OutputStream s = new FileOutputStream(new File(getFilesDir(), "result.txt"))) { s.write(result.getBytes("UTF-8")); } catch (IOException e) { throw new RuntimeException(e); }
            runOnUiThread(() -> view.setText(wrong.length() == 0 ? result : result + "\nCHECKS PASS: no"));
        }).start();
    }
    private byte[] asset(String name) throws IOException { return bytes(getAssets().open(name)); }
    private X509Certificate certificate(String name) throws Exception { return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(getAssets().open(name)); }

    static HttpURLConnection open(String url) throws IOException { HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(); c.setReadTimeout(10000); c.setConnectTimeout(10000); return c; }
    static String get(String url) throws IOException { HttpURLConnection c = open(url); return c.getResponseCode() + " " + text(c.getInputStream()); }
    static String local(String port, String path) { return "https://localhost:" + port(port) + path; }
    static String fails(String url) { return of(() -> get(url)); }
    static String whole(Throwable t) { StringBuilder s = new StringBuilder(); for (; t != null; t = t.getCause()) s.append(t.getClass().getSimpleName()).append(": ").append(t.getMessage()).append(" | "); return s.toString(); }

    private void addresses() throws Exception {
        JSONObject j = new JSONObject(get(local("good", "/")).substring(4));
        eq("version", "TLSv1.3", j.getString("version"));
        eq("server name", "localhost", j.getString("sni"));
        eq("no protocol asked", "http/1.1".equals(j.optString("alpn")) || j.isNull("alpn"), true);
        eq("rsa", "TLSv1.3", new JSONObject(get(local("rsa", "/")).substring(4)).getString("version"));
        eq("1.2", "TLSv1.2", new JSONObject(get(local("tls12", "/")).substring(4)).getString("version"));
        eq("1.3", "TLSv1.3", new JSONObject(get(local("tls13", "/")).substring(4)).getString("version"));
        HttpsURLConnection c = (HttpsURLConnection) open(local("good", "/bytes/5"));
        eq("code", 200, c.getResponseCode());
        yes("suite " + c.getCipherSuite(), c.getCipherSuite().startsWith("TLS_"));
        eq("certificates", 2, c.getServerCertificates().length);
        eq("principal", "CN=localhost", c.getPeerPrincipal().getName());
        eq("cut", "ProtocolException: unexpected end of stream", fails(local("good", "/cut")).replaceAll("IOException|EOFException", "ProtocolException"));

        String unknown = "SSLHandshakeException: java.security.cert.CertPathValidatorException: Trust anchor for certification path not found.";
        eq("own certificate", unknown, fails(local("own", "/")));
        eq("only the system's authorities", unknown, fails("https://127.0.0.1:" + port("good") + "/"));
        has("wrong host", "SSLPeerUnverifiedException: Hostname localhost not verified", fails(local("other", "/")));
        eq("expired", "SSLHandshakeException: Chain validation failed", fails(local("expired", "/")));
        try { get(local("expired", "/")); } catch (IOException e) { has("why", "CertPathValidatorException: timestamp check failed | CertificateExpiredException: Certificate expired at Wed Jan 01 ", whole(e)); }
        has("only old ciphers", "SSLHandshakeException: ", fails(local("cbc", "/")));
        has("no TLS at all", "SSLHandshakeException: ", fails(local("plain", "/")));
        has("nobody there any more", "SSLHandshakeException: ", fails(local("gone", "/")));
        long t = now();
        HttpURLConnection s = open(local("silent", "/"));
        s.setReadTimeout(400);
        has("silence", "SocketTimeoutException: ", of(() -> s.getResponseCode()));
        took("silence", t, 350, 3000);

        // An app that has its own ideas about names and trust.
        HttpsURLConnection o = (HttpsURLConnection) open(local("other", "/bytes/2"));
        List<String> asked = new ArrayList<>();
        o.setHostnameVerifier((h, x) -> { asked.add(h + " " + x.getPeerHost()); return true; });
        eq("own verifier", 200, o.getResponseCode());
        eq("verifier was asked", "[localhost localhost]", asked.toString());
        HttpsURLConnection a = (HttpsURLConnection) open("https://127.0.0.1:" + port("own") + "/bytes/2");
        SSLContext all = SSLContext.getInstance("TLS");
        all.init(null, new TrustManager[] {new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] c, String k) { }
            @Override public void checkServerTrusted(X509Certificate[] c, String k) { asked.add(c.length + " " + c[0].getSubjectDN() + " " + k); }
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        }}, new SecureRandom());
        a.setSSLSocketFactory(all.getSocketFactory());
        a.setHostnameVerifier((h, x) -> true);
        eq("trusts everybody", 200, a.getResponseCode());
        eq("was asked", "1 CN=localhost GENERIC", asked.get(1));
    }

    private static SSLSocket socket(String port, String host) throws IOException { SSLSocket s = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(new Socket("127.0.0.1", port(port)), host, 443, true); s.setSoTimeout(10000); return s; }
    /** What the server says about the connection, or why there is none. */
    private static String ask(SSLSocket s) throws IOException {
        try (SSLSocket c = s) {
            c.getOutputStream().write("GET / HTTP/1.1\r\nConnection: close\r\n\r\n".getBytes());
            String r = text(c.getInputStream());
            return r.substring(r.indexOf("\r\n\r\n") + 4);
        }
    }
    private static String trusted(String host) { return of(() -> { ask(socket("good", host)); return "yes"; }); }

    private void policy() throws Exception {
        NetworkSecurityPolicy p = NetworkSecurityPolicy.getInstance();
        eq("cleartext", "false true true true true false false", p.isCleartextTrafficPermitted() + " " + p.isCleartextTrafficPermitted("localhost") + " " + p.isCleartextTrafficPermitted("LocalHost") + " " + p.isCleartextTrafficPermitted("a.wild.test") + " " + p.isCleartextTrafficPermitted("pinned.wild.test") + " " + p.isCleartextTrafficPermitted("wrong.wild.test") + " " + p.isCleartextTrafficPermitted("a.localhost"));
        eq("allowed", "200 plain", get("http://localhost:" + port("plain") + "/"));
        eq("not allowed", "IOException: Cleartext HTTP traffic to 127.0.0.1 not permitted", fails("http://127.0.0.1:" + port("plain") + "/"));
        String unknown = "SSLHandshakeException: java.security.cert.CertPathValidatorException: Trust anchor for certification path not found.", pins = "SSLHandshakeException: Pin verification failed";
        eq("a subdomain", "yes", trusted("a.wild.test"));
        eq("the right pin", "yes", trusted("pinned.wild.test"));
        eq("the wrong pin", pins, trusted("wrong.wild.test"));
        eq("an old pin", "yes", trusted("old.wild.test"));
        eq("an authority that needs no pin", "yes", trusted("free.wild.test"));
        eq("another host", unknown, trusted("elsewhere.test"));
        eq("no subdomain", unknown, trusted("a.localhost"));

        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init((KeyStore) null);
        X509TrustManager t = (X509TrustManager) f.getTrustManagers()[0];
        X509Certificate[] chain;
        try (SSLSocket s = socket("good", "localhost")) { chain = Arrays.copyOf(s.getSession().getPeerCertificates(), 2, X509Certificate[].class); }
        has("needs a host", "Domain specific configurations require", of(() -> { t.checkServerTrusted(chain, "RSA"); return "good"; }));
        X509TrustManagerExtensions x = new X509TrustManagerExtensions(t);
        List<X509Certificate> path = x.checkServerTrusted(chain, "GENERIC", "localhost");
        eq("the way to the authority", "[CN=localhost, CN=Test middle, O=Azzroid tests, C=ID, CN=Test authority, O=Azzroid tests, C=ID]", names(path));
        has("pins there too", "Pin verification failed", of(() -> x.checkServerTrusted(chain, "GENERIC", "wrong.wild.test")));
        eq("same", "true false", x.isSameTrustConfiguration("a.wild.test", "localhost") + " " + x.isSameTrustConfiguration("a.wild.test", "pinned.wild.test"));
        yes("many authorities", t.getAcceptedIssuers().length > 50);
        KeyStore k = KeyStore.getInstance("AndroidCAStore");
        k.load(null, null);
        yes("as many in the store", k.size() == t.getAcceptedIssuers().length);
    }
    private static String names(List<X509Certificate> l) { List<String> r = new ArrayList<>(); for (X509Certificate c : l) r.add(c.getSubjectX500Principal().toString()); return r.toString(); }

    private void sockets() throws Exception {
        SSLSocket s = socket("good", "a.wild.test");
        SSLParameters p = s.getSSLParameters();
        eq("names", "[type=host_name (0), value=a.wild.test]", String.valueOf(p.getServerNames()));
        p.setApplicationProtocols(new String[] {"h2", "http/1.1"});
        p.setEndpointIdentificationAlgorithm("HTTPS");
        s.setSSLParameters(p);
        eq("supported", true, android.net.ssl.SSLSockets.isSupportedSocket(s));
        android.net.ssl.SSLSockets.setUseSessionTickets(s, true);
        eq("before", null, s.getApplicationProtocol());
        s.startHandshake();
        eq("h2", "h2", s.getApplicationProtocol());
        JSONObject j = new JSONObject(ask(s));
        eq("server's h2", "h2", j.getString("alpn"));
        eq("server's name", "a.wild.test", j.getString("sni"));
        SSLSocket w = socket("other", "a.wild.test");
        p = w.getSSLParameters(); p.setEndpointIdentificationAlgorithm("HTTPS"); w.setSSLParameters(p);
        has("name in the handshake", "SSLHandshakeException: ", of(() -> { w.startHandshake(); return "good"; }));
        // Sessions are resumed within a context.
        for (String port : new String[] {"tls12", "tls13"}) {
            ask(socket(port, "localhost"));
            eq(port + " resumed", true, new JSONObject(ask(socket(port, "localhost"))).getBoolean("resumed"));
        }
        SSLSocket v = socket("good", "localhost");
        v.setEnabledProtocols(new String[] {"TLSv1.2"});
        v.setEnabledCipherSuites(new String[] {"TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256", "TLS_RSA_WITH_AES_128_CBC_SHA"});
        eq("chosen suite", "ECDHE-ECDSA-CHACHA20-POLY1305", new JSONObject(ask(v)).getString("cipher"));
        SSLSocket late = (SSLSocket) SSLContext.getDefault().getSocketFactory().createSocket();
        late.connect(new InetSocketAddress(InetAddress.getByAddress("localhost", new byte[] {127, 0, 0, 1}), port("good")), 5000);
        late.setSoTimeout(10000);
        eq("connected later", "localhost", new JSONObject(ask(late)).getString("sni"));
        // TLS in TLS is a socket like any other.
        eq("closed", true, late.isClosed());
    }
    private void clients() throws Exception {
        KeyStore k = KeyStore.getInstance(KeyStore.getDefaultType());
        k.load(null);
        k.setKeyEntry("me", KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(asset("client.key.der"))), null, new Certificate[] {certificate("client.pem")});
        k.setCertificateEntry("ca", certificate("ca.pem"));
        KeyManagerFactory f = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        f.init(k, null);
        TrustManagerFactory t = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        t.init(k);
        SSLContext c = SSLContext.getInstance("TLS"), none = SSLContext.getInstance("TLS");
        c.init(f.getKeyManagers(), t.getTrustManagers(), null);
        none.init(null, t.getTrustManagers(), null);
        for (String port : new String[] {"want", "need", "need12"}) {
            HttpsURLConnection u = (HttpsURLConnection) open(local(port, "/"));
            u.setSSLSocketFactory(c.getSocketFactory());
            eq(port, "A client", new JSONObject(text(u.getInputStream())).getString("client"));
            HttpsURLConnection v = (HttpsURLConnection) open(local(port, "/"));
            v.setSSLSocketFactory(none.getSocketFactory());
            String r = of(() -> text(v.getInputStream()));
            if (port.equals("want")) yes("without one " + r, r.contains("\"client\": null")); else yes("refused: " + r, r.contains("Exception"));
        }
    }
    @SuppressWarnings("deprecation")
    private void oldWays() throws Exception {
        SSLSocketFactory f = android.net.SSLCertificateSocketFactory.getDefault(3000, null);
        eq("old factory", "yes", of(() -> { f.createSocket("localhost", port("good")).close(); return "yes"; }));
        has("old factory, wrong host", "SSLPeerUnverifiedException: Cannot verify hostname: localhost", of(() -> f.createSocket("localhost", port("other"))));
    }
    private void much() throws Exception {
        byte[] b = pattern(3000000);
        HttpURLConnection c = open(local("good", "/upload"));
        c.setDoOutput(true);
        c.setFixedLengthStreamingMode(b.length);
        c.getOutputStream().write(b);
        StringBuilder h = new StringBuilder();
        for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) h.append(String.format("%02x", x));
        eq("upload", h.toString(), text(c.getInputStream()));
        eq("download", 4000000, bytes(open(local("tls12", "/bytes/4000000")).getInputStream()).length);
        long t = now();
        ExecutorService pool = Executors.newFixedThreadPool(16);
        List<Future<String>> all = new ArrayList<>();
        for (int i = 0; i < 60; i++) { int n = i; all.add(pool.submit(() -> get(local(n % 2 == 0 ? "good" : "rsa", "/bytes/" + n * 100)).length() + "")); }
        for (int i = 0; i < 60; i++) eq("one of many " + i, String.valueOf(4 + i * 100), all.get(i).get());
        pool.shutdown();
        android.util.Log.i("tls", "60 in " + (now() - t) + " ms");
    }
}
