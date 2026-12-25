package azz.tls;

import azz.Tls;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.security.KeyManagementException;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContextSpi;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLServerSocketFactory;
import javax.net.ssl.SSLSessionContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509KeyManager;
import javax.net.ssl.X509TrustManager;

/** Whom to trust and what to show, for many connections. */
final class Context extends SSLContextSpi {
    private final boolean fixed;
    final int versions;
    private boolean ready;
    private X509KeyManager keys;
    /** Null if the app has given managers of which none knows certificates: then nobody is trusted. */
    X509TrustManager trust;
    final Sessions clients = new Sessions(10), servers = new Sessions(100);
    /** What the engine keeps for connections that want the same, so that they can resume each other's sessions. */
    private final Map<List<Object>, Object> settings = new LinkedHashMap<List<Object>, Object>(16, 0.75f, true) { @Override protected boolean removeEldestEntry(Map.Entry<List<Object>, Object> e) { return size() > 20; } };

    Context(String name) {
        // As on Android, only these names mean the newest version too.
        versions = name.equals("TLS") || name.equals("TLSv1.3") || name.equals("Default") ? Tls.V12 | Tls.V13 : Tls.V12;
        fixed = name.equals("Default");
        if (fixed) { trust = Managers.system(); ready = true; }
    }
    @Override protected void engineInit(KeyManager[] km, TrustManager[] tm, SecureRandom random) throws KeyManagementException {
        if (fixed) throw new KeyManagementException("Do not init() the default SSLContext ");
        keys = null;
        if (km != null) for (KeyManager k : km) if (k instanceof X509KeyManager) { keys = (X509KeyManager) k; break; }
        trust = tm == null ? Managers.system() : null;
        if (tm != null) for (TrustManager t : tm) if (t instanceof X509TrustManager) { trust = (X509TrustManager) t; break; }
        synchronized (settings) { settings.clear(); }
        ready = true;
    }
    private Context ready() { if (!ready) throw new IllegalStateException("SSLContext is not initialized."); return this; }
    @Override protected SSLSocketFactory engineGetSocketFactory() { return new Sockets(ready()); }
    @Override protected SSLServerSocketFactory engineGetServerSocketFactory() { return new ServerSockets(ready()); }
    @Override protected SSLEngine engineCreateSSLEngine() { return new Engine(ready(), null, -1); }
    @Override protected SSLEngine engineCreateSSLEngine(String host, int port) { return new Engine(ready(), host, port); }
    @Override protected SSLSessionContext engineGetServerSessionContext() { return servers; }
    @Override protected SSLSessionContext engineGetClientSessionContext() { return clients; }
    @Override protected SSLParameters engineGetDefaultSSLParameters() { return new Wishes(true, ready().versions).show(); }
    @Override protected SSLParameters engineGetSupportedSSLParameters() { return new SSLParameters(Wishes.SUITES, Wishes.PROTOCOLS); }

    /** A certificate to show and what the engine needs for it. */
    static final class Identity { X509Certificate[] chain; byte[] key; Object settings; }

    /**
     * What a new connection with these wishes needs. The app's key manager is asked now which certificate it has, not only when the other side
     * wants to see one: servers are shown it only then.
     */
    Identity prepare(Wishes w, Socket socket, SSLEngine engine) throws SSLException {
        Identity id = new Identity();
        if (w.versions() == 0) throw new SSLHandshakeException("No enabled protocol is supported: " + Arrays.toString(w.protocols));
        String alias = keys == null ? null : w.client ? client(socket, engine) : server(socket, engine);
        if (alias != null) {
            PrivateKey k = keys.getPrivateKey(alias);
            id.chain = keys.getCertificateChain(alias);
            id.key = k == null ? null : k.getEncoded();
            if (id.key == null || id.chain == null || id.chain.length == 0) { id.key = null; id.chain = null; }
        }
        if (id.key == null && !w.client) throw new SSLHandshakeException("The SSLContext has no certificate and key for a server");
        List<Object> same = new ArrayList<>(Arrays.asList(w.client, w.versions(), w.need, w.want, Arrays.asList(w.usable()), Arrays.asList(w.applications)));
        byte[][] chain = null;
        if (id.key != null) {
            try { chain = Certificate.ders(id.chain); } catch (CertificateException e) { throw new SSLException(e); }
            same.add(ByteBuffer.wrap(id.key));
            for (byte[] c : chain) same.add(ByteBuffer.wrap(c));
        }
        synchronized (settings) {
            id.settings = settings.get(same);
            if (id.settings == null) {
                id.settings = w.client ? Tls.client(w.versions(), w.usable(), w.applications, chain, id.key) : Tls.server(w.versions(), w.usable(), w.applications, chain, id.key, w.need ? 2 : w.want ? 1 : 0);
                settings.put(same, id.settings);
            }
        }
        return id;
    }
    private String client(Socket s, SSLEngine e) {
        String[] kinds = {"EC", "RSA"};
        return e != null && keys instanceof X509ExtendedKeyManager ? ((X509ExtendedKeyManager) keys).chooseEngineClientAlias(kinds, null, e) : keys.chooseClientAlias(kinds, null, s);
    }
    private String server(Socket s, SSLEngine e) {
        for (String kind : new String[] {"EC", "RSA"}) {
            String a = e != null && keys instanceof X509ExtendedKeyManager ? ((X509ExtendedKeyManager) keys).chooseEngineServerAlias(kind, null, e) : keys.chooseServerAlias(kind, null, s);
            if (a != null) return a;
        }
        return null;
    }
}
