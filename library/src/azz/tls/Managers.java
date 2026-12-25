package azz.tls;

import azz.X509;
import java.net.Socket;
import java.security.InvalidAlgorithmParameterException;
import java.security.Key;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.UnrecoverableKeyException;
import java.security.cert.Certificate;
import java.security.cert.CertificateEncodingException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactorySpi;
import javax.net.ssl.ManagerFactoryParameters;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactorySpi;
import javax.net.ssl.X509ExtendedKeyManager;

/** Managers made from key stores, and the one that apps get when they bring none. */
final class Managers {
    private static final Trust SYSTEM = new Trust(null);
    static Trust system() { return SYSTEM; }

    static final class Trusting extends TrustManagerFactorySpi {
        private Trust made;
        @Override protected void engineInit(KeyStore ks) throws KeyStoreException {
            if (ks == null) { made = SYSTEM; return; }
            List<byte[]> all = new ArrayList<>();
            try { for (String a : Collections.list(ks.aliases())) { Certificate c = ks.getCertificate(a); if (c != null) all.add(c.getEncoded()); } } catch (CertificateEncodingException e) { throw new KeyStoreException(e); }
            made = new Trust(X509.trust(all.toArray(new byte[0][])));
        }
        @Override protected void engineInit(ManagerFactoryParameters p) throws InvalidAlgorithmParameterException { throw new InvalidAlgorithmParameterException("ManagerFactoryParameters not supported"); }
        @Override protected TrustManager[] engineGetTrustManagers() { if (made == null) throw new IllegalStateException("TrustManagerFactory is not initialized"); return new TrustManager[] {made}; }
    }

    static final class Showing extends KeyManagerFactorySpi {
        private Shown made;
        @Override protected void engineInit(KeyStore ks, char[] password) throws KeyStoreException, NoSuchAlgorithmException, UnrecoverableKeyException {
            Shown m = new Shown();
            if (ks != null) for (String a : Collections.list(ks.aliases())) {
                if (!ks.isKeyEntry(a)) continue;
                Key k = ks.getKey(a, password);
                Certificate[] c = ks.getCertificateChain(a);
                if (k instanceof PrivateKey && c != null && c.length > 0 && c[0] instanceof X509Certificate) { m.keys.put(a, (PrivateKey) k); m.chains.put(a, Arrays.copyOf(c, c.length, X509Certificate[].class)); }
            }
            made = m;
        }
        @Override protected void engineInit(ManagerFactoryParameters p) throws InvalidAlgorithmParameterException { throw new InvalidAlgorithmParameterException("ManagerFactoryParameters not supported"); }
        @Override protected KeyManager[] engineGetKeyManagers() { if (made == null) throw new IllegalStateException("KeyManagerFactory is not initialized"); return new KeyManager[] {made}; }
    }

    private static final class Shown extends X509ExtendedKeyManager {
        final Map<String, PrivateKey> keys = new LinkedHashMap<>();
        final Map<String, X509Certificate[]> chains = new LinkedHashMap<>();

        private String[] fitting(String[] kinds, Principal[] issuers) {
            List<String> r = new ArrayList<>();
            for (String kind : kinds) {
                if (kind == null) continue;
                // "EC_RSA" is a key for curves in a certificate signed with RSA.
                int n = kind.indexOf('_');
                String key = n < 0 ? kind : kind.substring(0, n), by = n < 0 ? null : kind.substring(n + 1);
                for (Map.Entry<String, X509Certificate[]> e : chains.entrySet()) {
                    X509Certificate c = e.getValue()[0];
                    if (!c.getPublicKey().getAlgorithm().equals(key) || by != null && !c.getSigAlgName().toUpperCase(java.util.Locale.US).contains(by) || r.contains(e.getKey())) continue;
                    boolean known = issuers == null || issuers.length == 0;
                    if (!known) for (X509Certificate x : e.getValue()) if (Arrays.asList(issuers).contains(x.getIssuerX500Principal())) known = true;
                    if (known) r.add(e.getKey());
                }
            }
            return r.isEmpty() ? null : r.toArray(new String[0]);
        }
        private String first(String[] kinds, Principal[] issuers) { String[] r = kinds == null ? null : fitting(kinds, issuers); return r == null ? null : r[0]; }
        @Override public String[] getClientAliases(String kind, Principal[] issuers) { return kind == null ? null : fitting(new String[] {kind}, issuers); }
        @Override public String[] getServerAliases(String kind, Principal[] issuers) { return kind == null ? null : fitting(new String[] {kind}, issuers); }
        @Override public String chooseClientAlias(String[] kinds, Principal[] issuers, Socket s) { return first(kinds, issuers); }
        @Override public String chooseServerAlias(String kind, Principal[] issuers, Socket s) { return first(new String[] {kind}, issuers); }
        @Override public String chooseEngineClientAlias(String[] kinds, Principal[] issuers, SSLEngine e) { return first(kinds, issuers); }
        @Override public String chooseEngineServerAlias(String kind, Principal[] issuers, SSLEngine e) { return first(new String[] {kind}, issuers); }
        @Override public X509Certificate[] getCertificateChain(String alias) { X509Certificate[] c = alias == null ? null : chains.get(alias); return c == null ? null : c.clone(); }
        @Override public PrivateKey getPrivateKey(String alias) { return alias == null ? null : keys.get(alias); }
    }
}
