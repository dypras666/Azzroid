package azz.http;

import azz.tls.HostNames;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Authenticator;
import java.net.ProtocolException;
import java.net.Proxy;
import java.net.URL;
import java.security.Principal;
import java.security.cert.Certificate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocketFactory;

/** What URL.openConnection() gives for https:. Java wants a class of its own here, so this one hands everything on to an HttpConnection, which knows how to encrypt. */
public final class HttpsConnection extends HttpsURLConnection {
    private final HttpConnection c;
    HttpsConnection(URL u, Proxy p) { super(u); c = new HttpConnection(u, p); c.factory = getSSLSocketFactory(); c.verifier = getHostnameVerifier(); }
    /** See HttpHandler.own. */
    HttpsConnection(URL u) { this(u, null); c.own = true; setSSLSocketFactory((SSLSocketFactory) SSLSocketFactory.getDefault()); setHostnameVerifier(HostNames.INSTANCE); }

    @Override public void setSSLSocketFactory(SSLSocketFactory f) { super.setSSLSocketFactory(f); c.factory = f; }
    @Override public void setHostnameVerifier(HostnameVerifier v) { super.setHostnameVerifier(v); c.verifier = v; }
    private SSLSession session() { if (c.session == null) throw new IllegalStateException("Connection has not yet been established"); return c.session; }
    @Override public Optional<SSLSession> getSSLSession() { return Optional.ofNullable(c.session); }
    @Override public String getCipherSuite() { return session().getCipherSuite(); }
    @Override public Certificate[] getLocalCertificates() { return session().getLocalCertificates(); }
    @Override public Certificate[] getServerCertificates() throws SSLPeerUnverifiedException { return session().getPeerCertificates(); }
    @Override public Principal getPeerPrincipal() throws SSLPeerUnverifiedException { return session().getPeerPrincipal(); }
    @Override public Principal getLocalPrincipal() { return session().getLocalPrincipal(); }

    @Override public void connect() throws IOException { connected = true; c.connect(); }
    @Override public void disconnect() { c.disconnect(); }
    @Override public boolean usingProxy() { return c.usingProxy(); }
    @Override public URL getURL() { return c.getURL(); }
    @Override public String getRequestMethod() { return c.getRequestMethod(); }
    @Override public void setRequestMethod(String m) throws ProtocolException { c.setRequestMethod(m); }
    @Override public void setAuthenticator(Authenticator a) { c.setAuthenticator(a); }
    @Override public void setFixedLengthStreamingMode(int n) { c.setFixedLengthStreamingMode(n); }
    @Override public void setFixedLengthStreamingMode(long n) { c.setFixedLengthStreamingMode(n); }
    @Override public void setChunkedStreamingMode(int n) { c.setChunkedStreamingMode(n); }
    @Override public void setInstanceFollowRedirects(boolean on) { c.setInstanceFollowRedirects(on); }
    @Override public boolean getInstanceFollowRedirects() { return c.getInstanceFollowRedirects(); }
    @Override public void setRequestProperty(String name, String value) { c.setRequestProperty(name, value); }
    @Override public void addRequestProperty(String name, String value) { c.addRequestProperty(name, value); }
    @Override public String getRequestProperty(String name) { return c.getRequestProperty(name); }
    @Override public Map<String, List<String>> getRequestProperties() { return c.getRequestProperties(); }
    @Override public void setConnectTimeout(int ms) { c.setConnectTimeout(ms); }
    @Override public int getConnectTimeout() { return c.getConnectTimeout(); }
    @Override public void setReadTimeout(int ms) { c.setReadTimeout(ms); }
    @Override public int getReadTimeout() { return c.getReadTimeout(); }
    @Override public void setDoInput(boolean on) { c.setDoInput(on); }
    @Override public boolean getDoInput() { return c.getDoInput(); }
    @Override public void setDoOutput(boolean on) { c.setDoOutput(on); }
    @Override public boolean getDoOutput() { return c.getDoOutput(); }
    @Override public void setAllowUserInteraction(boolean on) { c.setAllowUserInteraction(on); }
    @Override public boolean getAllowUserInteraction() { return c.getAllowUserInteraction(); }
    @Override public void setUseCaches(boolean on) { c.setUseCaches(on); }
    @Override public boolean getUseCaches() { return c.getUseCaches(); }
    @Override public void setDefaultUseCaches(boolean on) { c.setDefaultUseCaches(on); }
    @Override public boolean getDefaultUseCaches() { return c.getDefaultUseCaches(); }
    @Override public void setIfModifiedSince(long ms) { c.setIfModifiedSince(ms); }
    @Override public long getIfModifiedSince() { return c.getIfModifiedSince(); }
    @Override public int getResponseCode() throws IOException { return c.getResponseCode(); }
    @Override public String getResponseMessage() throws IOException { return c.getResponseMessage(); }
    @Override public String getHeaderField(String name) { return c.getHeaderField(name); }
    @Override public String getHeaderField(int n) { return c.getHeaderField(n); }
    @Override public String getHeaderFieldKey(int n) { return c.getHeaderFieldKey(n); }
    @Override public Map<String, List<String>> getHeaderFields() { return c.getHeaderFields(); }
    @Override public long getContentLengthLong() { return c.getContentLengthLong(); }
    @Override public InputStream getInputStream() throws IOException { return c.getInputStream(); }
    @Override public InputStream getErrorStream() { return c.getErrorStream(); }
    @Override public OutputStream getOutputStream() throws IOException { return c.getOutputStream(); }
}
