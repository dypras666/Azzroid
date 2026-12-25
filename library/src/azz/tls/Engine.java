package azz.tls;

import azz.Tls;
import java.nio.ByteBuffer;
import java.nio.ReadOnlyBufferException;
import java.util.List;
import java.util.function.BiFunction;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.SSLEngineResult.HandshakeStatus;
import javax.net.ssl.SSLEngineResult.Status;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;

/** TLS for apps that move the bytes themselves. As on Android, certificates are looked at in between: there are no tasks for other threads. */
public final class Engine extends SSLEngine {
    /** What a record has besides its data, at most. */
    private static final int MORE = 64, RECORD = 16384;
    private final Party party;
    private final byte[] buf = new byte[RECORD + 2048 + 5];
    /** The end of the handshake has been told. */
    private boolean told;
    private boolean inClosed, outClosed;
    /** This much of what comes next has already been taken in: there was no room for what was in it. */
    private int held;

    Engine(Context c, String host, int port) { super(host, port); party = new Party(c, new Wishes(false, c.versions)); party.host = host; party.port = port; }

    private boolean dead() { return party.tls != null && (party.state() & Tls.DEAD) != 0; }
    @Override public synchronized void beginHandshake() throws SSLException {
        if (party.tls != null) { if (outClosed || dead()) throw new SSLHandshakeException("Engine has already been closed"); return; }
        if (outClosed || inClosed) throw new SSLHandshakeException("Engine has already been closed");
        party.begin(null, this, null);
    }
    /** Do what can be done without the other side. */
    private void step() throws SSLException {
        if (!told && (party.state() & Tls.ASKS) != 0) party.judge(null, this, getPeerHost());
        if (party.session == null && (party.state() & (Tls.ASKS | Tls.HANDSHAKING | Tls.DEAD)) == 0) party.done(getPeerHost());
    }
    private HandshakeStatus status(boolean telling) {
        if (party.tls == null) return HandshakeStatus.NOT_HANDSHAKING;
        int s = party.state();
        if ((s & Tls.OUTPUT) != 0) return HandshakeStatus.NEED_WRAP;
        if ((s & Tls.DEAD) != 0) return HandshakeStatus.NOT_HANDSHAKING;
        if ((s & Tls.HANDSHAKING) != 0) return outClosed ? HandshakeStatus.NOT_HANDSHAKING : HandshakeStatus.NEED_UNWRAP;
        if (telling && !told) { told = true; return HandshakeStatus.FINISHED; }
        return outClosed && !inClosed && (s & Tls.ENDED) == 0 ? HandshakeStatus.NEED_UNWRAP : HandshakeStatus.NOT_HANDSHAKING;
    }
    @Override public synchronized HandshakeStatus getHandshakeStatus() { return status(false); }
    private SSLEngineResult result(Status s, int consumed, int produced) { return new SSLEngineResult(s, status(s == Status.OK), consumed, produced); }

    @Override public synchronized SSLEngineResult wrap(ByteBuffer[] src, int from, int n, ByteBuffer dst) throws SSLException {
        if (src == null) throw new IllegalArgumentException("srcs == null");
        if (dst == null) throw new IllegalArgumentException("dst == null");
        if ((from | n) < 0 || n > src.length - from) throw new IndexOutOfBoundsException();
        for (int i = from; i < from + n; i++) if (src[i] == null) throw new IllegalArgumentException("srcs[" + i + "] == null");
        if (dst.isReadOnly()) throw new ReadOnlyBufferException();
        if (party.tls == null) { if (outClosed) return result(Status.CLOSED, 0, 0); beginHandshake(); }
        step();
        int s = party.state();
        if ((s & Tls.OUTPUT) != 0) {
            if (!dst.hasRemaining()) return result(Status.BUFFER_OVERFLOW, 0, 0);
            int k = give(dst);
            step();
            return result(outClosed && (party.state() & Tls.OUTPUT) == 0 ? Status.CLOSED : Status.OK, 0, k);
        }
        if (outClosed || (s & Tls.DEAD) != 0) return result(Status.CLOSED, 0, 0);
        if ((s & Tls.HANDSHAKING) != 0) return result(Status.OK, 0, 0);
        long all = 0;
        for (int i = from; i < from + n; i++) all += src[i].remaining();
        if (all == 0) return result(Status.OK, 0, 0);
        int room = dst.remaining() - MORE;
        if (room < Math.min(all, RECORD) && room < 512) return result(Status.BUFFER_OVERFLOW, 0, 0);
        int want = (int) Math.min(Math.min(all, RECORD), room), got = 0;
        for (int i = from; got < want; i++) { int k = Math.min(want - got, src[i].remaining()); src[i].get(buf, got, k); got += k; }
        if (Tls.write(party.tls, buf, 0, got) < got) throw new SSLException("Write error: the connection has failed");
        return result(Status.OK, got, give(dst));
    }
    private int give(ByteBuffer dst) {
        int all = 0;
        for (int k; dst.hasRemaining() && (k = Tls.take(party.tls, buf, 0, Math.min(buf.length, dst.remaining()))) > 0; all += k) dst.put(buf, 0, k);
        return all;
    }

    @Override public synchronized SSLEngineResult unwrap(ByteBuffer src, ByteBuffer[] dst, int from, int n) throws SSLException {
        if (src == null) throw new IllegalArgumentException("src == null");
        if (dst == null) throw new IllegalArgumentException("dsts == null");
        if ((from | n) < 0 || n > dst.length - from) throw new IndexOutOfBoundsException();
        long room = 0;
        for (int i = from; i < from + n; i++) { if (dst[i] == null) throw new IllegalArgumentException("dsts[" + i + "] == null"); if (dst[i].isReadOnly()) throw new ReadOnlyBufferException(); room += dst[i].remaining(); }
        if (party.tls == null) { if (inClosed) return result(Status.CLOSED, 0, 0); beginHandshake(); }
        step();
        int s = party.state();
        if (inClosed || (s & Tls.DEAD) != 0) return result(Status.CLOSED, 0, 0);
        if ((s & Tls.HANDSHAKING) != 0 && (s & Tls.OUTPUT) != 0) return result(Status.OK, 0, 0);
        int used = held;
        if (used == 0) {
            if ((s & Tls.ENDED) != 0) { inClosed = true; closed(); return result(Status.CLOSED, 0, 0); }
            int at = src.position(), left = src.remaining();
            int size = left < 5 ? 5 : 5 + ((src.get(at + 3) & 255) << 8 | src.get(at + 4) & 255);
            // Something that is no TLS at all has to be looked at to find that out.
            if (left >= 5 && size > buf.length || left > 0 && (src.get(at) < 20 || src.get(at) > 24)) size = Math.min(left, buf.length);
            if (left < size) return result(Status.BUFFER_UNDERFLOW, 0, 0);
            src.duplicate().get(buf, 0, size);
            for (int k = 0; k < size; ) {
                int m = Tls.feed(party.tls, buf, k, size - k);
                k += m;
                if (k < size) { if ((party.state() & Tls.ASKS) == 0) throw new SSLException("Read error: a record does not end where it says"); step(); }
            }
            used = size;
            step();
        }
        if (Tls.available(party.tls) > room) { held = used; return result(Status.BUFFER_OVERFLOW, 0, 0); }
        held = 0;
        src.position(src.position() + used);
        int all = 0;
        for (int i = from; i < from + n; i++) for (int k; dst[i].hasRemaining() && (k = Tls.read(party.tls, buf, 0, Math.min(buf.length, dst[i].remaining()))) > 0; all += k) dst[i].put(buf, 0, k);
        if ((party.state() & Tls.ENDED) != 0) { inClosed = true; closed(); return result(Status.CLOSED, used, all); }
        return result(Status.OK, used, all);
    }
    /** Who hears that nothing more comes, says it too. */
    private void closed() { if (!outClosed) { outClosed = true; Tls.close(party.tls); } }

    @Override public Runnable getDelegatedTask() { return null; }
    @Override public synchronized void closeInbound() throws SSLException {
        if (inClosed) return;
        inClosed = true;
        boolean early = party.tls != null && told && (party.state() & (Tls.ENDED | Tls.DEAD)) == 0;
        if (party.tls != null) closed();
        if (early) throw new SSLException("Closed SSLEngine inbound before receiving peer's close_notify");
    }
    @Override public boolean isInboundDone() { return inClosed || dead(); }
    @Override public synchronized void closeOutbound() { if (!outClosed) { outClosed = true; if (party.tls != null) Tls.close(party.tls); } }
    @Override public synchronized boolean isOutboundDone() { return (outClosed || dead()) && (party.tls == null || (party.state() & Tls.OUTPUT) == 0); }

    @Override public SSLSession getSession() { return party.session != null ? party.session : new Session(getPeerHost(), getPeerPort()); }
    @Override public SSLSession getHandshakeSession() { return party.half; }
    @Override public String getApplicationProtocol() { return party.application(); }
    @Override public String getHandshakeApplicationProtocol() { if (party.half == null) return null; String a = Tls.alpn(party.tls); return a == null ? "" : a; }
    @Override public void setHandshakeApplicationProtocolSelector(BiFunction<SSLEngine, List<String>, String> s) { if (s != null) throw new UnsupportedOperationException("choosing the application protocol by a function is not supported"); }
    @Override public BiFunction<SSLEngine, List<String>, String> getHandshakeApplicationProtocolSelector() { return null; }
    @Override public String[] getSupportedCipherSuites() { return Wishes.SUITES.clone(); }
    @Override public String[] getEnabledCipherSuites() { return party.wishes.suites.clone(); }
    @Override public void setEnabledCipherSuites(String[] s) { party.wishes.suites(s); }
    @Override public String[] getSupportedProtocols() { return Wishes.PROTOCOLS.clone(); }
    @Override public String[] getEnabledProtocols() { return party.wishes.protocols.clone(); }
    @Override public void setEnabledProtocols(String[] p) { party.wishes.protocols(p); }
    @Override public void setUseClientMode(boolean on) { if (party.tls != null && on != party.wishes.client) throw new IllegalArgumentException("Can not change mode after handshake"); party.wishes.client = on; }
    @Override public boolean getUseClientMode() { return party.wishes.client; }
    @Override public void setNeedClientAuth(boolean on) { party.wishes.need(on); }
    @Override public boolean getNeedClientAuth() { return party.wishes.need; }
    @Override public void setWantClientAuth(boolean on) { party.wishes.want(on); }
    @Override public boolean getWantClientAuth() { return party.wishes.want; }
    @Override public void setEnableSessionCreation(boolean on) { party.wishes.creation = on; }
    @Override public boolean getEnableSessionCreation() { return party.wishes.creation; }
    @Override public SSLParameters getSSLParameters() { SSLParameters p = party.wishes.show(); p.setServerNames(party.names()); return p; }
    @Override public void setSSLParameters(SSLParameters p) { party.wishes.set(p); }
}
