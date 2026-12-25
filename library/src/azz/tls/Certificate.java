package azz.tls;

import azz.X509;
import java.math.BigInteger;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.Provider;
import java.security.PublicKey;
import java.security.SignatureException;
import java.security.cert.CertificateException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.CertificateParsingException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.security.auth.x500.X500Principal;

/** A certificate that the machine has read. */
public final class Certificate extends X509Certificate {
    /** These have a meaning here; others that are critical do not. */
    private static final Set<String> KNOWN = Set.of("2.5.29.15", "2.5.29.17", "2.5.29.19", "2.5.29.30", "2.5.29.32", "2.5.29.33", "2.5.29.36", "2.5.29.37", "2.5.29.54");
    private final Object c;
    private PublicKey key;

    public Certificate(byte[] der) throws CertificateException {
        c = X509.read(der);
        if (c == null) throw new CertificateParsingException("Error parsing certificate");
    }
    static Certificate[] all(byte[][] ders) throws CertificateException { Certificate[] r = new Certificate[ders.length]; for (int i = 0; i < r.length; i++) r[i] = new Certificate(ders[i]); return r; }
    static byte[][] ders(java.security.cert.Certificate[] all) throws CertificateException { byte[][] r = new byte[all.length][]; for (int i = 0; i < r.length; i++) r[i] = all[i].getEncoded(); return r; }

    @Override public void checkValidity() throws CertificateExpiredException, CertificateNotYetValidException { checkValidity(new Date()); }
    @Override public void checkValidity(Date d) throws CertificateExpiredException, CertificateNotYetValidException {
        if (d.before(getNotBefore())) throw new CertificateNotYetValidException("Certificate not valid until " + getNotBefore() + " (compared to " + d + ")");
        if (d.after(getNotAfter())) throw new CertificateExpiredException("Certificate expired at " + getNotAfter() + " (compared to " + d + ")");
    }
    @Override public int getVersion() { return (int) X509.number(c, X509.VERSION); }
    @Override public BigInteger getSerialNumber() { return new BigInteger(X509.part(c, X509.SERIAL)); }
    @Override public X500Principal getIssuerDN() { return getIssuerX500Principal(); }
    @Override public X500Principal getIssuerX500Principal() { return new X500Principal(X509.part(c, X509.ISSUER)); }
    @Override public X500Principal getSubjectDN() { return getSubjectX500Principal(); }
    @Override public X500Principal getSubjectX500Principal() { return new X500Principal(X509.part(c, X509.SUBJECT)); }
    @Override public Date getNotBefore() { return new Date(X509.number(c, X509.FROM)); }
    @Override public Date getNotAfter() { return new Date(X509.number(c, X509.UNTIL)); }
    @Override public byte[] getTBSCertificate() { return X509.part(c, X509.SIGNED); }
    @Override public byte[] getSignature() { return X509.part(c, X509.SIGNATURE); }
    @Override public String getSigAlgName() { return Signer.name(getSigAlgOID()); }
    @Override public String getSigAlgOID() { return X509.algorithm(c); }
    @Override public byte[] getSigAlgParams() { byte[] p = X509.part(c, X509.PARAMETERS); return p == null || p.length == 2 && p[0] == 5 ? null : p; }
    private static boolean[] bits(byte[] b) { if (b == null) return null; boolean[] r = new boolean[b.length * 8]; for (int i = 0; i < r.length; i++) r[i] = (b[i >> 3] >> 7 - (i & 7) & 1) != 0; return r; }
    @Override public boolean[] getIssuerUniqueID() { return bits(X509.part(c, X509.ISSUER_ID)); }
    @Override public boolean[] getSubjectUniqueID() { return bits(X509.part(c, X509.SUBJECT_ID)); }
    @Override public boolean[] getKeyUsage() { return X509.usage(c); }
    @Override public List<String> getExtendedKeyUsage() throws CertificateParsingException { String[] p = X509.purposes(c); return p == null ? null : Collections.unmodifiableList(Arrays.asList(p)); }
    @Override public int getBasicConstraints() { return (int) X509.number(c, X509.PATH); }
    @Override public Collection<List<?>> getSubjectAlternativeNames() throws CertificateParsingException { return names(false); }
    @Override public Collection<List<?>> getIssuerAlternativeNames() throws CertificateParsingException { return names(true); }
    private Collection<List<?>> names(boolean issuer) {
        Object[] n = X509.names(c, issuer);
        if (n == null) return null;
        List<List<?>> r = new ArrayList<>();
        for (int i = 0; i < n.length; i += 2) r.add(Collections.unmodifiableList(Arrays.asList(n[i], n[i + 1])));
        return Collections.unmodifiableList(r);
    }

    private Set<String> extensions(boolean critical) { return getVersion() < 3 ? null : new HashSet<>(Arrays.asList(X509.extensions(c, critical))); }
    @Override public Set<String> getCriticalExtensionOIDs() { return extensions(true); }
    @Override public Set<String> getNonCriticalExtensionOIDs() { return extensions(false); }
    @Override public boolean hasUnsupportedCriticalExtension() { for (String s : X509.extensions(c, true)) if (!KNOWN.contains(s)) return true; return false; }
    @Override public byte[] getExtensionValue(String oid) { return X509.extension(c, oid); }

    @Override public byte[] getEncoded() { return X509.part(c, X509.WHOLE); }
    @Override public synchronized PublicKey getPublicKey() { if (key == null) key = Keys.show(X509.part(c, X509.KEY)); return key; }
    @Override public void verify(PublicKey k) throws CertificateException, NoSuchAlgorithmException, InvalidKeyException, SignatureException {
        byte[] b = k.getEncoded();
        if (b == null) throw new InvalidKeyException("Key encoding == null");
        switch (X509.vouches(c, b)) {
            case 1: return;
            case 0: throw new SignatureException("Signature does not match.");
            case -1: throw new NoSuchAlgorithmException(getSigAlgOID());
            default: throw new InvalidKeyException("Supplied key (" + k.getClass().getName() + ") is not a key for " + getSigAlgName());
        }
    }
    @Override public void verify(PublicKey k, String provider) throws CertificateException, NoSuchAlgorithmException, InvalidKeyException, SignatureException { verify(k); }
    @Override public void verify(PublicKey k, Provider provider) throws CertificateException, NoSuchAlgorithmException, InvalidKeyException, SignatureException { verify(k); }

    @Override public String toString() {
        return "[\n[\n  Version: V" + getVersion() + "\n  Subject: " + getSubjectX500Principal() + "\n  Signature Algorithm: " + getSigAlgName() + ", OID = " + getSigAlgOID() + "\n\n  Key:  " + getPublicKey()
            + "\n  Validity: [From: " + getNotBefore() + ",\n               To: " + getNotAfter() + "]\n  Issuer: " + getIssuerX500Principal() + "\n  SerialNumber: [    " + getSerialNumber().toString(16) + "]\n\n]\n]";
    }
}
