package azz.tls;

import azz.X509;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.cert.CRL;
import java.security.cert.CRLException;
import java.security.cert.CertPath;
import java.security.cert.CertificateEncodingException;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactorySpi;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/** Reads certificates: DER, or PEM with any text around it. */
final class Certificates extends CertificateFactorySpi {
    /** The next one of a stream, which stays where it ends. Null if there is none. */
    private static byte[] next(InputStream in) throws IOException {
        int c;
        do c = in.read(); while (c == ' ' || c == '\n' || c == '\r' || c == '\t');
        if (c < 0) return null;
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(c);
        if (c == 0x30) {
            int n = in.read();
            if (n < 0) throw new IOException("too short");
            b.write(n);
            if (n > 127) { int k = n & 127; n = 0; if (k == 0 || k > 3) throw new IOException("bad length"); for (; k > 0; k--) { c = in.read(); if (c < 0) throw new IOException("too short"); b.write(c); n = n << 8 | c; } }
            byte[] rest = in.readNBytes(n);
            if (rest.length < n) throw new IOException("too short");
            b.write(rest);
            return b.toByteArray();
        }
        // Text: up to the line that ends it.
        StringBuilder line = new StringBuilder().append((char) c);
        boolean inside = false;
        while (true) {
            if (c == '\n' || c < 0) {
                String l = line.toString().trim();
                if (l.startsWith("-----BEGIN ")) inside = true;
                if (inside && l.startsWith("-----END ")) return b.toByteArray();
                if (c < 0) { if (!inside) return null; throw new IOException("no end"); }
                line.setLength(0);
            }
            c = in.read();
            if (c >= 0) { b.write(c); line.append((char) c); if (line.length() > 10000) line.setLength(100); }
        }
    }
    private static X509Certificate read(InputStream in) throws CertificateException {
        byte[] b;
        try { b = next(in); } catch (IOException e) { throw new CertificateException(e); }
        if (b == null) return null;
        byte[][] v = X509.split(b);
        if (v == null || v.length == 0) throw new CertificateException("Unable to parse certificate");
        return new Certificate(v[0]);
    }
    @Override public java.security.cert.Certificate engineGenerateCertificate(InputStream in) throws CertificateException {
        if (in == null) throw new CertificateException("inStream == null");
        X509Certificate c = read(in);
        if (c == null) throw new CertificateException("No certificate data found");
        return c;
    }
    @Override public Collection<? extends java.security.cert.Certificate> engineGenerateCertificates(InputStream in) throws CertificateException {
        if (in == null) throw new CertificateException("inStream == null");
        List<X509Certificate> r = new ArrayList<>();
        for (X509Certificate c; (c = read(in)) != null; ) r.add(c);
        return r;
    }
    @Override public CRL engineGenerateCRL(InputStream in) throws CRLException { throw new CRLException("lists of revoked certificates are not supported"); }
    @Override public Collection<? extends CRL> engineGenerateCRLs(InputStream in) throws CRLException { throw new CRLException("lists of revoked certificates are not supported"); }

    /** Certificates in a row, from that of somebody to the one below his authority. */
    static final class Path extends CertPath {
        private final List<java.security.cert.Certificate> certs;
        Path(List<? extends java.security.cert.Certificate> certs) { super("X.509"); this.certs = Collections.unmodifiableList(new ArrayList<>(certs)); }
        @Override public Iterator<String> getEncodings() { return Collections.<String>emptyIterator(); }
        @Override public byte[] getEncoded() throws CertificateEncodingException { throw new CertificateEncodingException("unsupported encoding"); }
        @Override public byte[] getEncoded(String encoding) throws CertificateEncodingException { throw new CertificateEncodingException("unsupported encoding: " + encoding); }
        @Override public List<java.security.cert.Certificate> getCertificates() { return certs; }
    }
    @Override public CertPath engineGenerateCertPath(List<? extends java.security.cert.Certificate> certs) throws CertificateException {
        for (java.security.cert.Certificate c : certs) if (!(c instanceof X509Certificate)) throw new CertificateException("Not a X.509 certificate");
        return new Path(certs);
    }
}
