package azz.tls;

import azz.Crypt;
import java.security.NoSuchAlgorithmException;
import java.security.Provider;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** This system as a provider of algorithms. Android has several, and apps ask for them by name: here each of them can do everything. */
public final class Own extends Provider {
    /** The type, the name, and other names for the same. */
    private static final String[] ALL = {
        "MessageDigest MD5 1.2.840.113549.2.5", "MessageDigest SHA-1 SHA1 SHA 1.3.14.3.2.26", "MessageDigest SHA-224 SHA224 2.16.840.1.101.3.4.2.4",
        "MessageDigest SHA-256 SHA256 2.16.840.1.101.3.4.2.1", "MessageDigest SHA-384 SHA384 2.16.840.1.101.3.4.2.2", "MessageDigest SHA-512 SHA512 2.16.840.1.101.3.4.2.3",
        "Mac HmacMD5 HMAC-MD5 HMAC/MD5 1.3.6.1.5.5.8.1.1", "Mac HmacSHA1 HMAC-SHA1 HMAC/SHA1 1.2.840.113549.2.7 1.3.6.1.5.5.8.1.2", "Mac HmacSHA224 HMAC-SHA224 HMAC/SHA224 1.2.840.113549.2.8",
        "Mac HmacSHA256 HMAC-SHA256 HMAC/SHA256 1.2.840.113549.2.9", "Mac HmacSHA384 HMAC-SHA384 HMAC/SHA384 1.2.840.113549.2.10", "Mac HmacSHA512 HMAC-SHA512 HMAC/SHA512 1.2.840.113549.2.11",
        "SecureRandom SHA1PRNG",
        "SSLContext TLS SSL", "SSLContext TLSv1.3", "SSLContext TLSv1.2", "SSLContext TLSv1.1", "SSLContext TLSv1", "SSLContext Default",
        "TrustManagerFactory PKIX X509 X.509", "KeyManagerFactory PKIX X509 X.509", "CertificateFactory X509 X.509",
        "KeyFactory RSA 1.2.840.113549.1.1.1", "KeyFactory EC 1.2.840.10045.2.1", "KeyPairGenerator RSA 1.2.840.113549.1.1.1", "KeyPairGenerator EC 1.2.840.10045.2.1",
        "KeyStore BKS BouncyCastle", "KeyStore PKCS12 PKCS12-DEF", "KeyStore AndroidCAStore",
    };
    /** By type and name in capitals: the type, the name and its place among those of its type. */
    private static final Map<String, Object[]> BY_NAME = new HashMap<>();
    static {
        Map<String, Integer> n = new HashMap<>();
        for (String s : ALL) {
            String[] w = s.split(" ");
            Integer k = n.get(w[0]);
            Object[] v = {w[0], w[1], k == null ? 0 : k, Arrays.asList(w).subList(2, w.length)};
            n.put(w[0], (Integer) v[2] + 1);
            for (int i = 1; i < w.length; i++) BY_NAME.put(key(w[0], w[i]), v);
        }
        for (String[] w : Signer.ALL) { Object[] v = {"Signature", w[0], 0, Arrays.asList(w).subList(1, w.length)}; for (String x : w) BY_NAME.put(key("Signature", x), v); }
    }
    private static String key(String type, String name) { return (type + "." + name).toUpperCase(Locale.ENGLISH); }

    private Own(String name, String info) {
        super(name, 1.0, info);
        for (Object[] v : new LinkedHashMap<>(BY_NAME).values()) super.put(v[0] + "." + v[1], "azz.tls.Own");
    }
    public static Provider[] all() {
        return new Provider[] {
            new Own("AndroidNSSP", "Android Network Security Policy Provider"), new Own("AndroidOpenSSL", "Android's OpenSSL-backed security provider"), new Own("CertPathProvider", "Provider of CertPathBuilder and CertPathVerifier"),
            new Own("AndroidKeyStoreBCWorkaround", "Android KeyStore security provider to work around Bouncy Castle"), new Own("BC", "BouncyCastle Security Provider v1.68"), new Own("HarmonyJSSE", "Harmony JSSE Provider"), new Own("AndroidKeyStore", "Android KeyStore security provider"),
        };
    }

    @SuppressWarnings("unchecked")
    @Override public Service getService(String type, String algorithm) {
        Object[] v = BY_NAME.get(key(type, algorithm));
        return v == null ? super.getService(type, algorithm) : new Mine(this, v, algorithm);
    }
    private static final class Mine extends Service {
        private final Object[] v;
        private final String asked;
        @SuppressWarnings("unchecked")
        Mine(Provider p, Object[] v, String asked) { super(p, (String) v[0], (String) v[1], "azz.tls.Own", (List<String>) v[3], null); this.v = v; this.asked = asked; }
        @Override public Object newInstance(Object parameter) throws NoSuchAlgorithmException { return make((String) v[0], (String) v[1], (Integer) v[2], asked); }
    }
    /** `n` is the place in the list among those of the type. */
    private static Object make(String type, String name, int n, String asked) throws NoSuchAlgorithmException {
        switch (type) {
            case "MessageDigest": return new Digest(asked, n);
            case "Mac": return new Hmac(n);
            case "SecureRandom": return new Randoms();
            case "SSLContext": return new Context(name);
            case "TrustManagerFactory": return new Managers.Trusting();
            case "KeyManagerFactory": return new Managers.Showing();
            case "CertificateFactory": return new Certificates();
            case "KeyFactory": return new Keys.Factory(name);
            case "KeyPairGenerator": return new Keys.Maker(name);
            case "KeyStore": return new Store(name);
            case "Signature": return new Signer(name);
        }
        throw new NoSuchAlgorithmException(name);
    }
}
