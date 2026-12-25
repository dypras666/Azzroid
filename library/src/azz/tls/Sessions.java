package azz.tls;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSessionContext;

/** The latest sessions of a context. What is needed to resume them is in the engine; here is what apps can see of them. */
final class Sessions implements SSLSessionContext {
    private int most, seconds = 8 * 3600;
    private final Map<ByteBuffer, Session> all = new LinkedHashMap<>();
    Sessions(int most) { this.most = most; }

    boolean fresh(Session s) { return seconds == 0 || System.currentTimeMillis() - s.made < seconds * 1000L; }
    synchronized void add(Session s) { s.of = this; all.put(ByteBuffer.wrap(s.id), s); trim(); }
    synchronized void remove(Session s) { all.remove(ByteBuffer.wrap(s.id)); }
    private void trim() { for (Iterator<Session> i = all.values().iterator(); i.hasNext(); ) { Session s = i.next(); if (!fresh(s) || most > 0 && all.size() > most) i.remove(); } }

    @Override public synchronized SSLSession getSession(byte[] id) { if (id == null) throw new NullPointerException("sessionId"); Session s = all.get(ByteBuffer.wrap(id)); return s != null && s.isValid() ? s : null; }
    @Override public synchronized Enumeration<byte[]> getIds() { trim(); List<byte[]> l = new ArrayList<>(); for (Session s : all.values()) l.add(s.getId()); return Collections.enumeration(l); }
    @Override public synchronized void setSessionTimeout(int s) { if (s < 0) throw new IllegalArgumentException("seconds < 0"); seconds = s; trim(); }
    @Override public int getSessionTimeout() { return seconds; }
    @Override public synchronized void setSessionCacheSize(int n) { if (n < 0) throw new IllegalArgumentException("size < 0"); most = n; trim(); }
    @Override public int getSessionCacheSize() { return most; }
}
