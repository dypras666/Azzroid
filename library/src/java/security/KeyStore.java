package java.security;

import azz.tls.Engines;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.util.Arrays;
import java.util.Date;
import java.util.Enumeration;
import javax.crypto.SecretKey;
import javax.security.auth.Destroyable;

public class KeyStore {
    public interface LoadStoreParameter { ProtectionParameter getProtectionParameter(); }
    public interface ProtectionParameter { }
    public interface Entry { }
    public static class PasswordProtection implements ProtectionParameter, Destroyable {
        private char[] password;
        private boolean gone;
        public PasswordProtection(char[] password) { this.password = password == null ? null : password.clone(); }
        public synchronized char[] getPassword() { if (gone) throw new IllegalStateException("password has been cleared"); return password; }
        @Override public synchronized void destroy() { gone = true; if (password != null) Arrays.fill(password, ' '); }
        @Override public synchronized boolean isDestroyed() { return gone; }
    }
    public static final class PrivateKeyEntry implements Entry {
        private final PrivateKey key;
        private final Certificate[] chain;
        public PrivateKeyEntry(PrivateKey privateKey, Certificate[] chain) {
            if (privateKey == null || chain == null) throw new NullPointerException("invalid null input");
            if (chain.length == 0) throw new IllegalArgumentException("invalid zero-length input chain");
            if (!privateKey.getAlgorithm().equals(chain[0].getPublicKey().getAlgorithm())) throw new IllegalArgumentException("private key algorithm does not match algorithm of public key in end entity certificate (at index 0)");
            key = privateKey; this.chain = chain.clone();
        }
        public PrivateKey getPrivateKey() { return key; }
        public Certificate[] getCertificateChain() { return chain.clone(); }
        public Certificate getCertificate() { return chain[0]; }
        @Override public String toString() { return "Private key entry and certificate chain with " + chain.length + " elements"; }
    }
    public static final class SecretKeyEntry implements Entry {
        private final SecretKey key;
        public SecretKeyEntry(SecretKey secretKey) { if (secretKey == null) throw new NullPointerException("invalid null input"); key = secretKey; }
        public SecretKey getSecretKey() { return key; }
        @Override public String toString() { return "Secret key entry with algorithm " + key.getAlgorithm(); }
    }
    public static final class TrustedCertificateEntry implements Entry {
        private final Certificate cert;
        public TrustedCertificateEntry(Certificate trustedCert) { if (trustedCert == null) throw new NullPointerException("invalid null input"); cert = trustedCert; }
        public Certificate getTrustedCertificate() { return cert; }
        @Override public String toString() { return "Trusted certificate entry:\n" + cert; }
    }

    private final KeyStoreSpi spi;
    private final Provider provider;
    private final String type;
    private boolean ready;

    protected KeyStore(KeyStoreSpi keyStoreSpi, Provider provider, String type) { spi = keyStoreSpi; this.provider = provider; this.type = type; }
    public static KeyStore getInstance(String type) throws KeyStoreException { try { return of(Engines.find("KeyStore", type), type); } catch (NoSuchAlgorithmException e) { throw new KeyStoreException(type + " not found", e); } }
    public static KeyStore getInstance(String type, String provider) throws KeyStoreException, NoSuchProviderException { try { return of(Engines.find("KeyStore", type, provider), type); } catch (NoSuchAlgorithmException e) { throw new KeyStoreException(type + " not found", e); } }
    public static KeyStore getInstance(String type, Provider provider) throws KeyStoreException { try { return of(Engines.find("KeyStore", type, provider), type); } catch (NoSuchAlgorithmException e) { throw new KeyStoreException(type + " not found", e); } }
    private static KeyStore of(Engines e, String type) { return new KeyStore((KeyStoreSpi) e.spi, e.provider, type); }
    public static final String getDefaultType() { return "BKS"; }

    private void ready() throws KeyStoreException { if (!ready) throw new KeyStoreException("Uninitialized keystore"); }
    public final Provider getProvider() { return provider; }
    public final String getType() { return type; }
    public final Key getKey(String alias, char[] password) throws KeyStoreException, NoSuchAlgorithmException, UnrecoverableKeyException { ready(); return spi.engineGetKey(alias, password); }
    public final Certificate[] getCertificateChain(String alias) throws KeyStoreException { ready(); return spi.engineGetCertificateChain(alias); }
    public final Certificate getCertificate(String alias) throws KeyStoreException { ready(); return spi.engineGetCertificate(alias); }
    public final Date getCreationDate(String alias) throws KeyStoreException { ready(); return spi.engineGetCreationDate(alias); }
    public final void setKeyEntry(String alias, Key key, char[] password, Certificate[] chain) throws KeyStoreException { ready(); if (key instanceof PrivateKey && (chain == null || chain.length == 0)) throw new IllegalArgumentException("Private key must be accompanied by certificate chain"); spi.engineSetKeyEntry(alias, key, password, chain); }
    public final void setKeyEntry(String alias, byte[] key, Certificate[] chain) throws KeyStoreException { ready(); spi.engineSetKeyEntry(alias, key, chain); }
    public final void setCertificateEntry(String alias, Certificate cert) throws KeyStoreException { ready(); spi.engineSetCertificateEntry(alias, cert); }
    public final void deleteEntry(String alias) throws KeyStoreException { ready(); spi.engineDeleteEntry(alias); }
    public final Enumeration<String> aliases() throws KeyStoreException { ready(); return spi.engineAliases(); }
    public final boolean containsAlias(String alias) throws KeyStoreException { ready(); return spi.engineContainsAlias(alias); }
    public final int size() throws KeyStoreException { ready(); return spi.engineSize(); }
    public final boolean isKeyEntry(String alias) throws KeyStoreException { ready(); return spi.engineIsKeyEntry(alias); }
    public final boolean isCertificateEntry(String alias) throws KeyStoreException { ready(); return spi.engineIsCertificateEntry(alias); }
    public final String getCertificateAlias(Certificate cert) throws KeyStoreException { ready(); return spi.engineGetCertificateAlias(cert); }
    public final void store(OutputStream stream, char[] password) throws KeyStoreException, IOException, NoSuchAlgorithmException, CertificateException { ready(); spi.engineStore(stream, password); }
    public final void load(InputStream stream, char[] password) throws IOException, NoSuchAlgorithmException, CertificateException { spi.engineLoad(stream, password); ready = true; }
    public final void load(LoadStoreParameter param) throws IOException, NoSuchAlgorithmException, CertificateException { spi.engineLoad(param); ready = true; }
    public final Entry getEntry(String alias, ProtectionParameter p) throws NoSuchAlgorithmException, UnrecoverableEntryException, KeyStoreException {
        if (alias == null) throw new NullPointerException("invalid null input");
        ready();
        if (!containsAlias(alias)) return null;
        if (isCertificateEntry(alias)) return new TrustedCertificateEntry(getCertificate(alias));
        Key k = getKey(alias, p instanceof PasswordProtection ? ((PasswordProtection) p).getPassword() : null);
        return k instanceof PrivateKey ? new PrivateKeyEntry((PrivateKey) k, getCertificateChain(alias)) : new SecretKeyEntry((SecretKey) k);
    }
    public final void setEntry(String alias, Entry e, ProtectionParameter p) throws KeyStoreException {
        if (alias == null || e == null) throw new NullPointerException("invalid null input");
        char[] w = p instanceof PasswordProtection ? ((PasswordProtection) p).getPassword() : null;
        if (e instanceof TrustedCertificateEntry) setCertificateEntry(alias, ((TrustedCertificateEntry) e).getTrustedCertificate());
        else if (e instanceof PrivateKeyEntry) setKeyEntry(alias, ((PrivateKeyEntry) e).getPrivateKey(), w, ((PrivateKeyEntry) e).getCertificateChain());
        else if (e instanceof SecretKeyEntry) setKeyEntry(alias, ((SecretKeyEntry) e).getSecretKey(), w, null);
        else throw new KeyStoreException("unsupported entry type: " + e.getClass().getName());
    }
    public final boolean entryInstanceOf(String alias, Class<? extends Entry> c) throws KeyStoreException {
        if (isCertificateEntry(alias)) return c == TrustedCertificateEntry.class;
        if (!isKeyEntry(alias)) return false;
        return c == (getCertificate(alias) != null ? PrivateKeyEntry.class : SecretKeyEntry.class);
    }
}
