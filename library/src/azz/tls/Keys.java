package azz.tls;

import azz.X509;
import java.math.BigInteger;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.InvalidParameterException;
import java.security.Key;
import java.security.KeyFactorySpi;
import java.security.KeyPair;
import java.security.KeyPairGeneratorSpi;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.ECFieldFp;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.EllipticCurve;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.KeySpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAKeyGenParameterSpec;
import java.security.spec.RSAPrivateCrtKeySpec;
import java.security.spec.RSAPrivateKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Public and private keys: RSA, and those on elliptic curves. Others are kept as they are written. */
public final class Keys {
    static final String RSA = "1.2.840.113549.1.1.1", EC = "1.2.840.10045.2.1";
    private static final Map<String, String> NAMES = Map.of(RSA, "RSA", "1.2.840.113549.1.1.10", "RSASSA-PSS", EC, "EC", "1.2.840.10040.4.1", "DSA", "1.3.101.112", "Ed25519", "1.3.101.113", "Ed448", "1.3.101.110", "X25519", "1.2.840.113549.1.3.1", "DH");
    private Keys() { }

    private static BigInteger number(Object b) { return new BigInteger(1, (byte[]) b); }
    /** A key that a certificate or an app shows; null if nobody can make sense of it. */
    static PublicKey show(byte[] der) {
        Object[] k = X509.publicKey(der);
        if (k == null) return null;
        switch ((String) k[0]) {
            case RSA: return new RsaPublic(der, number(k[1]), number(k[2]));
            case EC: return new EcPublic(der, curve((String) k[1]), new ECPoint(number(k[2]), number(k[3])));
            default: return new OtherPublic(der, NAMES.getOrDefault(k[0], (String) k[0]));
        }
    }
    static PrivateKey open(byte[] der) {
        Object[] k = X509.privateKey(der);
        if (k == null) return null;
        switch ((String) k[0]) {
            case RSA: { BigInteger[] n = new BigInteger[8]; for (int i = 0; i < 8; i++) n[i] = number(k[i + 1]); return new RsaPrivate(der, n); }
            case EC: return new EcPrivate(der, curve((String) k[1]), number(k[2]));
            default: return new OtherPrivate(der, NAMES.getOrDefault(k[0], (String) k[0]));
        }
    }

    // ---- curves ---------------------------------------------------------------------------

    /** The curves that the machine knows. */
    private static final Map<String, Curve> CURVES = new HashMap<>();
    static { String[] c = X509.curves(); for (int i = 0; i < c.length; i += 2) CURVES.put(c[i], new Curve(c[i], c[i + 1], X509.curve(c[i]))); }
    static final class Curve extends ECParameterSpec {
        final String oid, name;
        private Curve(String oid, String name, byte[][] n) {
            super(new EllipticCurve(new ECFieldFp(number(n[0])), number(n[1]), number(n[2])), new ECPoint(number(n[3]), number(n[4])), number(n[5]), 1);
            this.oid = oid; this.name = name;
        }
        @Override public String toString() { return name + " (" + oid + ")"; }
    }
    static Curve curve(String oid) { return CURVES.get(oid); }
    /** The one with these numbers; an app may have written them down itself. */
    private static Curve same(ECParameterSpec p) {
        if (p instanceof Curve) return (Curve) p;
        if (p != null) for (Curve c : CURVES.values()) if (c.getCurve().equals(p.getCurve()) && c.getOrder().equals(p.getOrder()) && c.getGenerator().equals(p.getGenerator())) return c;
        return null;
    }
    private static Curve named(String name) {
        String n = name.equalsIgnoreCase("prime256v1") ? "secp256r1" : name.replace("P-", "secp") + (name.startsWith("P-") ? "r1" : "");
        for (Curve c : CURVES.values()) if (c.name.equalsIgnoreCase(n) || c.oid.equals(name)) return c;
        return null;
    }

    // ---- keys -----------------------------------------------------------------------------

    private abstract static class Written implements Key {
        final byte[] der;
        Written(byte[] der) { this.der = der; }
        @Override public byte[] getEncoded() { return der.clone(); }
        @Override public String getFormat() { return this instanceof PublicKey ? "X.509" : "PKCS#8"; }
        @Override public boolean equals(Object o) { return this == o || o instanceof Key && (o instanceof PublicKey) == (this instanceof PublicKey) && Arrays.equals(der, ((Key) o).getEncoded()); }
        @Override public int hashCode() { return Arrays.hashCode(der); }
    }
    private static final class RsaPublic extends Written implements RSAPublicKey {
        private final BigInteger n, e;
        RsaPublic(byte[] der, BigInteger n, BigInteger e) { super(der); this.n = n; this.e = e; }
        @Override public String getAlgorithm() { return "RSA"; }
        @Override public BigInteger getModulus() { return n; }
        @Override public BigInteger getPublicExponent() { return e; }
        @Override public String toString() { return "OpenSSLRSAPublicKey{modulus=" + n.toString(16) + ",publicExponent=" + e.toString(16) + "}"; }
    }
    private static final class RsaPrivate extends Written implements RSAPrivateCrtKey {
        private final BigInteger[] n;
        RsaPrivate(byte[] der, BigInteger[] n) { super(der); this.n = n; }
        @Override public String getAlgorithm() { return "RSA"; }
        @Override public BigInteger getModulus() { return n[0]; }
        @Override public BigInteger getPublicExponent() { return n[1]; }
        @Override public BigInteger getPrivateExponent() { return n[2]; }
        @Override public BigInteger getPrimeP() { return n[3]; }
        @Override public BigInteger getPrimeQ() { return n[4]; }
        @Override public BigInteger getPrimeExponentP() { return n[5]; }
        @Override public BigInteger getPrimeExponentQ() { return n[6]; }
        @Override public BigInteger getCrtCoefficient() { return n[7]; }
        @Override public String toString() { return "OpenSSLRSAPrivateCrtKey{modulus=" + n[0].toString(16) + ",publicExponent=" + n[1].toString(16) + "}"; }
    }
    private static final class EcPublic extends Written implements ECPublicKey {
        private final Curve c;
        private final ECPoint w;
        EcPublic(byte[] der, Curve c, ECPoint w) { super(der); this.c = c; this.w = w; }
        @Override public String getAlgorithm() { return "EC"; }
        @Override public ECParameterSpec getParams() { return c; }
        @Override public ECPoint getW() { return w; }
        @Override public String toString() { return "Public-Key: (" + c.getCurve().getField().getFieldSize() + " bit)\nx: " + w.getAffineX().toString(16) + "\ny: " + w.getAffineY().toString(16) + "\ncurve: " + c.name + "\n"; }
    }
    private static final class EcPrivate extends Written implements ECPrivateKey {
        private final Curve c;
        private final BigInteger s;
        EcPrivate(byte[] der, Curve c, BigInteger s) { super(der); this.c = c; this.s = s; }
        @Override public String getAlgorithm() { return "EC"; }
        @Override public ECParameterSpec getParams() { return c; }
        @Override public BigInteger getS() { return s; }
        @Override public String toString() { return "OpenSSLECPrivateKey{curve=" + c.name + "}"; }
    }
    private static final class OtherPublic extends Written implements PublicKey {
        private final String algorithm;
        OtherPublic(byte[] der, String algorithm) { super(der); this.algorithm = algorithm; }
        @Override public String getAlgorithm() { return algorithm; }
        @Override public String toString() { return algorithm + " public key"; }
    }
    private static final class OtherPrivate extends Written implements PrivateKey {
        private final String algorithm;
        OtherPrivate(byte[] der, String algorithm) { super(der); this.algorithm = algorithm; }
        @Override public String getAlgorithm() { return algorithm; }
        @Override public String toString() { return algorithm + " private key"; }
    }

    // ---- making them ----------------------------------------------------------------------

    static final class Factory extends KeyFactorySpi {
        private final String kind;
        Factory(String kind) { this.kind = kind; }
        private <K extends Key> K checked(K k) throws InvalidKeySpecException {
            if (k == null) throw new InvalidKeySpecException("Unable to read the key");
            if (!k.getAlgorithm().equals(kind)) throw new InvalidKeySpecException("Not a key for " + kind + ": " + k.getAlgorithm());
            return k;
        }
        @Override protected PublicKey engineGeneratePublic(KeySpec s) throws InvalidKeySpecException {
            if (s == null) throw new InvalidKeySpecException("keySpec == null");
            if (s instanceof X509EncodedKeySpec) return checked(show(((X509EncodedKeySpec) s).getEncoded()));
            if (kind.equals("RSA") && s instanceof RSAPublicKeySpec) { RSAPublicKeySpec k = (RSAPublicKeySpec) s; return checked(show(X509.writeRsa(new byte[][] {k.getModulus().toByteArray(), k.getPublicExponent().toByteArray()}))); }
            if (kind.equals("EC") && s instanceof ECPublicKeySpec) {
                ECPublicKeySpec k = (ECPublicKeySpec) s;
                Curve c = same(k.getParams());
                if (c == null) throw new InvalidKeySpecException("unknown curve");
                byte[] b = X509.writeEc(c.oid, new byte[][] {k.getW().getAffineX().toByteArray(), k.getW().getAffineY().toByteArray()});
                if (b == null) throw new InvalidKeySpecException("the point is not on the curve");
                return checked(show(b));
            }
            throw new InvalidKeySpecException("Must use " + (kind.equals("RSA") ? "RSAPublicKeySpec" : "ECPublicKeySpec") + " or X509EncodedKeySpec; was " + s.getClass().getName());
        }
        @Override protected PrivateKey engineGeneratePrivate(KeySpec s) throws InvalidKeySpecException {
            if (s == null) throw new InvalidKeySpecException("keySpec == null");
            if (s instanceof PKCS8EncodedKeySpec) return checked(open(((PKCS8EncodedKeySpec) s).getEncoded()));
            if (kind.equals("RSA") && s instanceof RSAPrivateCrtKeySpec) {
                RSAPrivateCrtKeySpec k = (RSAPrivateCrtKeySpec) s;
                BigInteger[] n = {k.getModulus(), k.getPublicExponent(), k.getPrivateExponent(), k.getPrimeP(), k.getPrimeQ(), k.getPrimeExponentP(), k.getPrimeExponentQ(), k.getCrtCoefficient()};
                byte[][] b = new byte[8][];
                for (int i = 0; i < 8; i++) { if (n[i] == null) throw new InvalidKeySpecException("a number is missing"); b[i] = n[i].toByteArray(); }
                return checked(open(X509.writeRsa(b)));
            }
            if (kind.equals("RSA") && s instanceof RSAPrivateKeySpec) throw new InvalidKeySpecException("a private key needs its primes here");
            if (kind.equals("EC") && s instanceof ECPrivateKeySpec) {
                ECPrivateKeySpec k = (ECPrivateKeySpec) s;
                Curve c = same(k.getParams());
                if (c == null) throw new InvalidKeySpecException("unknown curve");
                byte[] b = X509.writeEc(c.oid, new byte[][] {k.getS().toByteArray()});
                if (b == null) throw new InvalidKeySpecException("not a secret for this curve");
                return checked(open(b));
            }
            throw new InvalidKeySpecException("Must use " + (kind.equals("RSA") ? "RSAPrivateCrtKeySpec" : "ECPrivateKeySpec") + " or PKCS8EncodedKeySpec; was " + s.getClass().getName());
        }
        @Override protected <T extends KeySpec> T engineGetKeySpec(Key key, Class<T> type) throws InvalidKeySpecException {
            if (key == null) throw new InvalidKeySpecException("key == null");
            if (type == null) throw new InvalidKeySpecException("keySpec == null");
            KeySpec r = null;
            if (key instanceof PublicKey && type.isAssignableFrom(X509EncodedKeySpec.class)) r = new X509EncodedKeySpec(key.getEncoded());
            else if (key instanceof PrivateKey && type.isAssignableFrom(PKCS8EncodedKeySpec.class)) r = new PKCS8EncodedKeySpec(key.getEncoded());
            else if (key instanceof RSAPublicKey && type == RSAPublicKeySpec.class) r = new RSAPublicKeySpec(((RSAPublicKey) key).getModulus(), ((RSAPublicKey) key).getPublicExponent());
            else if (key instanceof RSAPrivateCrtKey && type.isAssignableFrom(RSAPrivateCrtKeySpec.class)) {
                RSAPrivateCrtKey k = (RSAPrivateCrtKey) key;
                r = new RSAPrivateCrtKeySpec(k.getModulus(), k.getPublicExponent(), k.getPrivateExponent(), k.getPrimeP(), k.getPrimeQ(), k.getPrimeExponentP(), k.getPrimeExponentQ(), k.getCrtCoefficient());
            }
            else if (key instanceof ECPublicKey && type == ECPublicKeySpec.class) r = new ECPublicKeySpec(((ECPublicKey) key).getW(), ((ECPublicKey) key).getParams());
            else if (key instanceof ECPrivateKey && type == ECPrivateKeySpec.class) r = new ECPrivateKeySpec(((ECPrivateKey) key).getS(), ((ECPrivateKey) key).getParams());
            if (r == null) throw new InvalidKeySpecException("Unsupported key type and key spec combination; key=" + key.getClass().getName() + ", keySpec=" + type.getName());
            return type.cast(r);
        }
        @Override protected Key engineTranslateKey(Key key) throws InvalidKeyException {
            if (key == null) throw new InvalidKeyException("key == null");
            if (key instanceof Written) return key;
            byte[] b = key.getEncoded();
            if (b == null) throw new InvalidKeyException("Key does not support encoding");
            try { return key instanceof PublicKey ? checked(show(b)) : checked(open(b)); } catch (InvalidKeySpecException e) { throw new InvalidKeyException(e); }
        }
    }

    static final class Maker extends KeyPairGeneratorSpi {
        private final boolean rsa;
        private int bits = 2048;
        private BigInteger e = RSAKeyGenParameterSpec.F4;
        private Curve curve = named("secp256r1");
        private SecureRandom random = new SecureRandom();
        Maker(String kind) { rsa = kind.equals("RSA"); }
        @Override public void initialize(int size, SecureRandom r) {
            if (r != null) random = r;
            if (rsa) { if (size < 512 || size > 8192) throw new InvalidParameterException("bad key size: " + size); bits = size; return; }
            Curve c = named("secp" + size + "r1");
            if (c == null) throw new InvalidParameterException("unknown key size " + size);
            curve = c;
        }
        @Override public void initialize(AlgorithmParameterSpec p, SecureRandom r) throws InvalidAlgorithmParameterException {
            if (r != null) random = r;
            if (rsa && p instanceof RSAKeyGenParameterSpec) { bits = ((RSAKeyGenParameterSpec) p).getKeysize(); if (((RSAKeyGenParameterSpec) p).getPublicExponent() != null) e = ((RSAKeyGenParameterSpec) p).getPublicExponent(); return; }
            Curve c = rsa ? null : p instanceof ECGenParameterSpec ? named(((ECGenParameterSpec) p).getName()) : p instanceof ECParameterSpec ? same((ECParameterSpec) p) : null;
            if (c == null) throw new InvalidAlgorithmParameterException(rsa ? "Only RSAKeyGenParameterSpec supported" : "unknown curve or parameters");
            curve = c;
        }
        @Override public KeyPair generateKeyPair() {
            byte[] der;
            if (rsa) {
                BigInteger one = BigInteger.ONE, p, q, n, phi;
                do {
                    p = new BigInteger((bits + 1) / 2, 100, random);
                    q = new BigInteger(bits / 2, 100, random);
                    n = p.multiply(q);
                    phi = p.subtract(one).multiply(q.subtract(one));
                } while (n.bitLength() != bits || p.equals(q) || !phi.gcd(e).equals(one));
                if (p.compareTo(q) < 0) { BigInteger t = p; p = q; q = t; }
                BigInteger d = e.modInverse(phi);
                BigInteger[] v = {n, e, d, p, q, d.mod(p.subtract(one)), d.mod(q.subtract(one)), q.modInverse(p)};
                byte[][] b = new byte[8][];
                for (int i = 0; i < 8; i++) b[i] = v[i].toByteArray();
                der = X509.writeRsa(b);
            } else {
                BigInteger s;
                do s = new BigInteger(curve.getOrder().bitLength(), random); while (s.signum() == 0 || s.compareTo(curve.getOrder()) >= 0);
                der = X509.writeEc(curve.oid, new byte[][] {s.toByteArray()});
            }
            return new KeyPair(show(X509.publicHalf(der)), open(der));
        }
    }
}
