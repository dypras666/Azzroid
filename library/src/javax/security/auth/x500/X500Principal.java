package javax.security.auth.x500;

import azz.X509;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.security.Principal;
import java.util.Map;

/** The name of somebody who has a certificate, or who makes them. */
public final class X500Principal implements Principal, Serializable {
    public static final String RFC1779 = "RFC1779", RFC2253 = "RFC2253", CANONICAL = "CANONICAL";
    private final byte[] der;

    public X500Principal(String name) { this(name, Map.of()); }
    public X500Principal(String name, Map<String, String> keywords) {
        if (name == null) throw new NullPointerException("provided.null.name");
        if (keywords == null) throw new NullPointerException("provided.null.keyword.map");
        der = X509.encode(name, pairs(keywords));
        if (der == null) throw new IllegalArgumentException("improperly specified input name: " + name);
    }
    public X500Principal(byte[] name) {
        if (name == null) throw new IllegalArgumentException("improperly specified input name");
        if (X509.name(name, X509.RFC2253, null) == null) throw new IllegalArgumentException("improperly specified input name");
        der = name.clone();
    }
    public X500Principal(InputStream in) {
        if (in == null) throw new NullPointerException("provided null input stream");
        try {
            // Only this one item: more may follow in the stream.
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            int tag = in.read(), n = in.read();
            if (tag != 0x30 || n < 0) throw new IOException("not a name");
            b.write(tag); b.write(n);
            if (n > 127) { int k = n & 127; n = 0; if (k == 0 || k > 3) throw new IOException("bad length"); for (; k > 0; k--) { int c = in.read(); if (c < 0) throw new IOException("too short"); b.write(c); n = n << 8 | c; } }
            byte[] rest = in.readNBytes(n);
            if (rest.length < n) throw new IOException("too short");
            b.write(rest);
            if (X509.name(b.toByteArray(), X509.RFC2253, null) == null) throw new IOException("not a name");
            der = b.toByteArray();
        } catch (IOException e) { IllegalArgumentException x = new IllegalArgumentException("improperly specified input stream"); x.initCause(e); throw x; }
    }
    private static String[] pairs(Map<String, String> m) {
        String[] r = new String[m.size() * 2];
        int i = 0;
        for (Map.Entry<String, String> e : m.entrySet()) { r[i++] = e.getKey(); r[i++] = e.getValue(); }
        return r;
    }
    @Override public String getName() { return getName(RFC2253); }
    public String getName(String format) { return getName(format, null); }
    public String getName(String format, Map<String, String> oidMap) {
        if (format == null) throw new NullPointerException("provided.null.OID.map");
        String[] w = oidMap == null ? null : pairs(oidMap);
        if (format.equalsIgnoreCase(RFC2253)) return X509.name(der, X509.RFC2253, w);
        if (format.equalsIgnoreCase(RFC1779)) return X509.name(der, X509.RFC1779, w);
        if (format.equalsIgnoreCase(CANONICAL) && oidMap == null) return X509.name(der, X509.CANONICAL, null);
        throw new IllegalArgumentException("invalid format specified");
    }
    public byte[] getEncoded() { return der.clone(); }
    @Override public String toString() { return X509.name(der, X509.LONG, null); }
    @Override public boolean equals(Object o) { return this == o || o instanceof X500Principal && getName(CANONICAL).equals(((X500Principal) o).getName(CANONICAL)); }
    @Override public int hashCode() { return getName(CANONICAL).hashCode(); }
}
