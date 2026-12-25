package java.security.cert;

import java.io.Serializable;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.Provider;
import java.security.PublicKey;
import java.security.SignatureException;
import java.util.Arrays;

public abstract class Certificate implements Serializable {
    private final String type;
    private int hash;

    protected Certificate(String type) { this.type = type; }
    public final String getType() { return type; }
    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Certificate)) return false;
        try { return Arrays.equals(getEncoded(), ((Certificate) o).getEncoded()); } catch (CertificateException e) { return false; }
    }
    @Override public int hashCode() {
        if (hash == 0) try { hash = Arrays.hashCode(getEncoded()); } catch (CertificateException e) { }
        return hash;
    }
    public abstract byte[] getEncoded() throws CertificateEncodingException;
    public abstract void verify(PublicKey key) throws CertificateException, NoSuchAlgorithmException, InvalidKeyException, NoSuchProviderException, SignatureException;
    public abstract void verify(PublicKey key, String sigProvider) throws CertificateException, NoSuchAlgorithmException, InvalidKeyException, NoSuchProviderException, SignatureException;
    public void verify(PublicKey key, Provider sigProvider) throws CertificateException, NoSuchAlgorithmException, InvalidKeyException, SignatureException { throw new UnsupportedOperationException(); }
    @Override public abstract String toString();
    public abstract PublicKey getPublicKey();
}
