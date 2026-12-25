package java.security.cert;

import java.security.PublicKey;
import javax.security.auth.x500.X500Principal;

/** An authority: a certificate, or only its name and key. */
public class TrustAnchor {
    private final X509Certificate cert;
    private final X500Principal ca;
    private final PublicKey key;
    private final byte[] constraints;

    public TrustAnchor(X509Certificate trustedCert, byte[] nameConstraints) {
        if (trustedCert == null) throw new NullPointerException("the trustedCert parameter must be non-null");
        cert = trustedCert; ca = null; key = null; constraints = nameConstraints == null ? null : nameConstraints.clone();
    }
    public TrustAnchor(X500Principal caPrincipal, PublicKey pubKey, byte[] nameConstraints) {
        if (caPrincipal == null || pubKey == null) throw new NullPointerException();
        cert = null; ca = caPrincipal; key = pubKey; constraints = nameConstraints == null ? null : nameConstraints.clone();
    }
    public TrustAnchor(String caName, PublicKey pubKey, byte[] nameConstraints) {
        if (pubKey == null) throw new NullPointerException("the pubKey parameter must be non-null");
        if (caName == null) throw new NullPointerException("the caName parameter must be non-null");
        if (caName.isEmpty()) throw new IllegalArgumentException("the caName parameter must be a non-empty String");
        cert = null; ca = new X500Principal(caName); key = pubKey; constraints = nameConstraints == null ? null : nameConstraints.clone();
    }
    public final X509Certificate getTrustedCert() { return cert; }
    public final X500Principal getCA() { return ca; }
    public final String getCAName() { return ca == null ? null : ca.getName(); }
    public final PublicKey getCAPublicKey() { return key; }
    public final byte[] getNameConstraints() { return constraints == null ? null : constraints.clone(); }
    @Override public String toString() { return "[\n" + (key != null ? "  Trusted CA Public Key: " + key + "\n  Trusted CA Issuer Name: " + ca + "\n" : "  Trusted CA cert: " + cert + "\n"); }
}
