package azz.tls;

import azz.Net;
import azz.Tls;
import java.io.FileDescriptor;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketException;
import java.net.SocketOption;
import java.net.SocketTimeoutException;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiFunction;
import javax.net.ssl.HandshakeCompletedEvent;
import javax.net.ssl.HandshakeCompletedListener;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;

/** TLS above any other socket: `under` carries the bytes, also if it is the app's own class or speaks TLS itself. */
public final class TlsSocket extends SSLSocket {
    private final Socket under;
    /** False if closing this one leaves the one below open. */
    private final boolean owner;
    final Party party;
    private final ReentrantLock shaking = new ReentrantLock(), reading = new ReentrantLock(), writing = new ReentrantLock();
    private final List<HandshakeCompletedListener> listeners = new CopyOnWriteArrayList<>();
    private volatile boolean ready, closed, inShut, outShut;
    /** What has come from below and could not be taken in yet. */
    private final byte[] came = new byte[16 << 10], goes = new byte[17 << 10];
    private int at, end;
    /** The socket below has nothing more. */
    private boolean over;
    /** Sending has failed in the middle, so nothing after that makes sense to the other side. */
    private boolean torn;
    private final In in = new In();
    private final Out out = new Out();

    TlsSocket(Context c, Wishes w, Socket under, boolean owner, String host, int port) {
        party = new Party(c, w);
        this.under = under; this.owner = owner;
        party.host = host;
        party.port = port;
    }
    /** What a session says about where it leads. */
    private String shown() { if (party.host != null) return party.host; InetAddress a = under.getInetAddress(); return a == null ? null : a.getHostAddress(); }

    // ---- the handshake ----------------------------------------------------------------------

    private void check() throws SocketException { if (isClosed()) throw new SocketException("Socket is closed"); }
    private void open() throws IOException { if (!ready) startHandshake(); else check(); }

    @Override public void startHandshake() throws IOException {
        List<HandshakeCompletedListener> tell;
        shaking.lock();
        try {
            check();
            if (ready) return;
            if (!isConnected()) throw new SocketException("Socket is not connected");
            if (party.port < 0) party.port = under.getPort();
            boolean good = false;
            try { shake(); good = true; } finally { if (!good) close(); }
            tell = new ArrayList<>(listeners);
        } finally { shaking.unlock(); }
        if (!tell.isEmpty()) { HandshakeCompletedEvent e = new HandshakeCompletedEvent(this, party.session); for (HandshakeCompletedListener l : tell) l.handshakeCompleted(e); }
    }
    private void shake() throws IOException {
        try {
            party.begin(this, null, shown());
            while (true) {
                if (closed) throw new SocketException("Socket closed");
                flush(true);
                int s = party.state();
                if ((s & Tls.ASKS) != 0) party.judge(this, null, shown());
                else if ((s & Tls.HANDSHAKING) != 0) { if (!fill()) throw new SSLHandshakeException("Connection closed by peer"); }
                else if ((s & Tls.OUTPUT) == 0) break;
            }
            party.done(shown());
            ready = true;
        } catch (SSLException e) {
            // The other side should know why.
            if (party.tls != null) try { flush(true); } catch (IOException x) { }
            throw e;
        } catch (SocketTimeoutException e) { SocketTimeoutException t = new SocketTimeoutException("SSL handshake timed out"); t.initCause(e); throw t; }
        catch (SocketException e) { if (closed) throw e; throw Party.because("SSL handshake aborted: I/O error during system call, " + e.getMessage(), e); }
    }

    // ---- moving bytes -----------------------------------------------------------------------

    /** Give the engine what comes from below. False if nothing comes any more. Only for the thread that reads or shakes hands. */
    private boolean fill() throws IOException {
        if (at == end) {
            if (over) return false;
            int n = under.getInputStream().read(came, 0, came.length);
            if (n < 0) { over = true; return false; }
            at = 0; end = n;
        }
        at += Tls.feed(party.tls, came, at, end - at);
        return true;
    }
    /** Send what waits. If another thread is just sending, it does that too, and only who has to waits for it. */
    private void flush(boolean wait) throws IOException {
        do {
            if (wait) writing.lock(); else if (!writing.tryLock()) return;
            try { drain(); } finally { writing.unlock(); }
        } while (!torn && (party.state() & Tls.OUTPUT) != 0);
    }
    private void drain() throws IOException {
        if (torn) return;
        for (int n; (n = Tls.take(party.tls, goes, 0, goes.length)) > 0; ) {
            boolean good = false;
            try { under.getOutputStream().write(goes, 0, n); good = true; } finally { if (!good) torn = true; }
        }
    }

    private final class In extends InputStream {
        @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 255; }
        @Override public int read(byte[] b, int from, int n) throws IOException {
            if ((from | n) < 0 || n > b.length - from) throw new ArrayIndexOutOfBoundsException("length=" + b.length + "; regionStart=" + from + "; regionLength=" + n);
            open();
            if (n == 0) return 0;
            reading.lock();
            try {
                while (true) {
                    check();
                    int k = Tls.read(party.tls, b, from, n);
                    if (k != 0) return k;
                    if ((party.state() & Tls.DEAD) != 0) throw new SSLException("Read error: the connection has failed");
                    try { if (!fill()) return -1; } catch (SSLException e) { answer(); throw e; }
                    // The engine may have an answer to what came, a new key for example.
                    answer();
                }
            } finally { reading.unlock(); }
        }
        /** Whether the other side still wants to hear something is not for the one who reads to find out. */
        private void answer() { if ((party.state() & Tls.OUTPUT) != 0) try { flush(false); } catch (IOException e) { } }
        @Override public int available() throws IOException { if (!ready) return 0; check(); return Tls.available(party.tls); }
        @Override public void close() throws IOException { TlsSocket.this.close(); }
    }
    private final class Out extends OutputStream {
        @Override public void write(int b) throws IOException { write(new byte[] {(byte) b}, 0, 1); }
        @Override public void write(byte[] b, int from, int n) throws IOException {
            if ((from | n) < 0 || n > b.length - from) throw new ArrayIndexOutOfBoundsException("length=" + b.length + "; regionStart=" + from + "; regionLength=" + n);
            open();
            writing.lock();
            try {
                while (n > 0) {
                    check();
                    if (outShut) throw new SocketException("Socket output is shutdown");
                    int k = torn ? 0 : Tls.write(party.tls, b, from, n);
                    if (k == 0 && (torn || (party.state() & Tls.OUTPUT) == 0)) throw new SSLException("Write error: the connection has failed");
                    from += k; n -= k;
                    drain();
                }
            } finally { writing.unlock(); }
            if (!torn && (party.state() & Tls.OUTPUT) != 0) TlsSocket.this.flush(false);
        }
        @Override public void flush() throws IOException { if (ready) check(); }
        @Override public void close() throws IOException { TlsSocket.this.close(); }
    }
    @Override public InputStream getInputStream() throws IOException { check(); if (!isConnected()) throw new SocketException("Socket is not connected"); if (isInputShutdown()) throw new SocketException("Socket input is shutdown"); return in; }
    @Override public OutputStream getOutputStream() throws IOException { check(); if (!isConnected()) throw new SocketException("Socket is not connected"); if (isOutputShutdown()) throw new SocketException("Socket output is shutdown"); return out; }

    /** Say goodbye if that is possible at once: somebody who does not listen must not keep us here. */
    private void goodbye() {
        if (party.tls == null || !writing.tryLock()) return;
        try {
            Tls.close(party.tls);
            if (torn) return;
            if (under.getClass() != Socket.class) { drain(); return; }
            FileDescriptor f = under.getFileDescriptor$();
            for (int n; (n = Tls.take(party.tls, goes, 0, goes.length)) > 0; ) for (int k = 0, m; k < n; k += m) if ((m = Net.write(f, goes, k, n - k, -1)) == 0) return;
        } catch (IOException | RuntimeException e) { }
        finally { torn = true; writing.unlock(); }
    }
    @Override public void close() throws IOException {
        synchronized (goes) { if (closed) return; closed = true; }
        goodbye();
        if (owner) under.close();
    }
    @Override public void shutdownInput() throws IOException { check(); inShut = true; under.shutdownInput(); }
    @Override public void shutdownOutput() throws IOException { check(); goodbye(); outShut = true; under.shutdownOutput(); }
    @Override public boolean isClosed() { return closed || under.isClosed(); }
    @Override public boolean isInputShutdown() { return inShut; }
    @Override public boolean isOutputShutdown() { return outShut; }

    // ---- what apps ask and say ---------------------------------------------------------------

    @Override public SSLSession getSession() {
        if (!ready) try { startHandshake(); } catch (IOException e) { }
        return party.session != null ? party.session : new Session(shown(), getPort());
    }
    @Override public SSLSession getHandshakeSession() { return party.half; }
    @Override public String getApplicationProtocol() { return party.application(); }
    @Override public String getHandshakeApplicationProtocol() { return party.half == null ? null : Tls.alpn(party.tls) != null ? Tls.alpn(party.tls) : ""; }
    @Override public void setHandshakeApplicationProtocolSelector(BiFunction<SSLSocket, List<String>, String> s) { if (s != null) throw new UnsupportedOperationException("choosing the application protocol by a function is not supported"); }
    @Override public BiFunction<SSLSocket, List<String>, String> getHandshakeApplicationProtocolSelector() { return null; }
    @Override public void addHandshakeCompletedListener(HandshakeCompletedListener l) { if (l == null) throw new IllegalArgumentException("Provided listener is null"); listeners.add(l); }
    @Override public void removeHandshakeCompletedListener(HandshakeCompletedListener l) { if (l == null) throw new IllegalArgumentException("Provided listener is null"); if (!listeners.remove(l)) throw new IllegalArgumentException("Provided listener is not registered"); }

    @Override public String[] getSupportedCipherSuites() { return Wishes.SUITES.clone(); }
    @Override public String[] getEnabledCipherSuites() { return party.wishes.suites.clone(); }
    @Override public void setEnabledCipherSuites(String[] s) { party.wishes.suites(s); }
    @Override public String[] getSupportedProtocols() { return Wishes.PROTOCOLS.clone(); }
    @Override public String[] getEnabledProtocols() { return party.wishes.protocols.clone(); }
    @Override public void setEnabledProtocols(String[] p) { party.wishes.protocols(p); }
    private void before() { if (party.tls != null) throw new IllegalArgumentException("Could not change the mode after the initial handshake has begun."); }
    @Override public void setUseClientMode(boolean on) { if (on != party.wishes.client) before(); party.wishes.client = on; }
    @Override public boolean getUseClientMode() { return party.wishes.client; }
    @Override public void setNeedClientAuth(boolean on) { party.wishes.need(on); }
    @Override public boolean getNeedClientAuth() { return party.wishes.need; }
    @Override public void setWantClientAuth(boolean on) { party.wishes.want(on); }
    @Override public boolean getWantClientAuth() { return party.wishes.want; }
    @Override public void setEnableSessionCreation(boolean on) { party.wishes.creation = on; }
    @Override public boolean getEnableSessionCreation() { return party.wishes.creation; }
    @Override public SSLParameters getSSLParameters() { SSLParameters p = party.wishes.show(); p.setServerNames(party.names()); return p; }
    @Override public void setSSLParameters(SSLParameters p) { party.wishes.set(p); }

    // Hidden on Android too, but libraries look for them by their names.
    public void setHostname(String host) { party.host = host; }
    public void setUseSessionTickets(boolean on) { }
    public void setAlpnProtocols(String[] p) { if (p == null) throw new IllegalArgumentException("alpnProtocols"); SSLParameters s = new SSLParameters(); s.setApplicationProtocols(p); party.wishes.applications = s.getApplicationProtocols(); }
    /** Each with its length before it. */
    public void setAlpnProtocols(byte[] p) {
        List<String> l = new ArrayList<>();
        if (p != null) for (int i = 0; i < p.length; ) { int n = p[i++] & 255; if (n == 0 || n > p.length - i) throw new IllegalArgumentException("Protocol has invalid length"); l.add(new String(p, i, n, StandardCharsets.ISO_8859_1)); i += n; }
        setAlpnProtocols(l.toArray(new String[0]));
    }
    public byte[] getAlpnSelectedProtocol() { String a = party.application(); return a == null || a.isEmpty() ? null : a.getBytes(StandardCharsets.ISO_8859_1); }

    // ---- everything else is done below ---------------------------------------------------------

    @Override public void connect(SocketAddress to) throws IOException { connect(to, 0); }
    @Override public void connect(SocketAddress to, int timeout) throws IOException {
        if (to instanceof InetSocketAddress) {
            InetSocketAddress a = (InetSocketAddress) to;
            String h = a.getHostString();
            if (party.host == null && h != null && Net.parse(h) == null) party.host = h;
            party.port = a.getPort();
        }
        under.connect(to, timeout);
    }
    @Override public void bind(SocketAddress to) throws IOException { under.bind(to); }
    @Override public boolean isConnected() { return under.isConnected(); }
    @Override public boolean isBound() { return under.isBound(); }
    @Override public InetAddress getInetAddress() { return under.getInetAddress(); }
    @Override public int getPort() { return under.getPort(); }
    @Override public SocketAddress getRemoteSocketAddress() { return under.getRemoteSocketAddress(); }
    @Override public InetAddress getLocalAddress() { return under.getLocalAddress(); }
    @Override public int getLocalPort() { return under.getLocalPort(); }
    @Override public SocketAddress getLocalSocketAddress() { return under.getLocalSocketAddress(); }
    @Override public SocketChannel getChannel() { return null; }
    @Override public FileDescriptor getFileDescriptor$() { return under.getFileDescriptor$(); }
    @Override public void setSoTimeout(int ms) throws SocketException { under.setSoTimeout(ms); }
    @Override public int getSoTimeout() throws SocketException { return under.getSoTimeout(); }
    @Override public void setTcpNoDelay(boolean on) throws SocketException { under.setTcpNoDelay(on); }
    @Override public boolean getTcpNoDelay() throws SocketException { return under.getTcpNoDelay(); }
    @Override public void setKeepAlive(boolean on) throws SocketException { under.setKeepAlive(on); }
    @Override public boolean getKeepAlive() throws SocketException { return under.getKeepAlive(); }
    @Override public void setReuseAddress(boolean on) throws SocketException { under.setReuseAddress(on); }
    @Override public boolean getReuseAddress() throws SocketException { return under.getReuseAddress(); }
    @Override public void setOOBInline(boolean on) throws SocketException { throw new SocketException("Method setOOBInline() is not supported."); }
    @Override public boolean getOOBInline() throws SocketException { return false; }
    @Override public void setSoLinger(boolean on, int seconds) throws SocketException { under.setSoLinger(on, seconds); }
    @Override public int getSoLinger() throws SocketException { return under.getSoLinger(); }
    @Override public void setSendBufferSize(int n) throws SocketException { under.setSendBufferSize(n); }
    @Override public int getSendBufferSize() throws SocketException { return under.getSendBufferSize(); }
    @Override public void setReceiveBufferSize(int n) throws SocketException { under.setReceiveBufferSize(n); }
    @Override public int getReceiveBufferSize() throws SocketException { return under.getReceiveBufferSize(); }
    @Override public void setTrafficClass(int tc) throws SocketException { under.setTrafficClass(tc); }
    @Override public int getTrafficClass() throws SocketException { return under.getTrafficClass(); }
    @Override public <T> Socket setOption(SocketOption<T> o, T value) throws IOException { under.setOption(o, value); return this; }
    @Override public <T> T getOption(SocketOption<T> o) throws IOException { return under.getOption(o); }
    @Override public Set<SocketOption<?>> supportedOptions() { return under.supportedOptions(); }
    @Override public void setPerformancePreferences(int connectionTime, int latency, int bandwidth) { under.setPerformancePreferences(connectionTime, latency, bandwidth); }
    @Override public void sendUrgentData(int b) throws IOException { throw new SocketException("Method sendUrgentData() is not supported."); }
    @Override public String toString() { return "SSL socket over " + under; }
}
