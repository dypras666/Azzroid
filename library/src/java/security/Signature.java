package java.security;

import azz.tls.Engines;
import java.nio.ByteBuffer;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Set;

public abstract class Signature extends SignatureSpi {
    protected static final int UNINITIALIZED = 0, SIGN = 2, VERIFY = 3;
    protected int state = UNINITIALIZED;
    private final String algorithm;
    private Provider provider;

    protected Signature(String algorithm) { this.algorithm = algorithm; }
    public static Signature getInstance(String algorithm) throws NoSuchAlgorithmException { return of(Engines.find("Signature", algorithm), algorithm); }
    public static Signature getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException { return of(Engines.find("Signature", algorithm, provider), algorithm); }
    public static Signature getInstance(String algorithm, Provider provider) throws NoSuchAlgorithmException { return of(Engines.find("Signature", algorithm, provider), algorithm); }
    private static Signature of(Engines e, String algorithm) {
        Signature s = e.spi instanceof Signature ? (Signature) e.spi : new Delegate((SignatureSpi) e.spi, algorithm);
        s.provider = e.provider;
        return s;
    }

    public final Provider getProvider() { return provider; }
    public final String getAlgorithm() { return algorithm; }
    public final void initVerify(PublicKey publicKey) throws InvalidKeyException { engineInitVerify(publicKey); state = VERIFY; }
    public final void initVerify(Certificate certificate) throws InvalidKeyException {
        if (certificate instanceof X509Certificate) {
            X509Certificate c = (X509Certificate) certificate;
            Set<String> critical = c.getCriticalExtensionOIDs();
            boolean[] usage = c.getKeyUsage();
            if (critical != null && critical.contains("2.5.29.15") && usage != null && !usage[0]) throw new InvalidKeyException("Wrong key usage");
        }
        initVerify(certificate.getPublicKey());
    }
    public final void initSign(PrivateKey privateKey) throws InvalidKeyException { engineInitSign(privateKey); state = SIGN; }
    public final void initSign(PrivateKey privateKey, SecureRandom random) throws InvalidKeyException { engineInitSign(privateKey, random); state = SIGN; }
    private void check(int wanted) throws SignatureException { if (state != wanted) throw new SignatureException(wanted == SIGN ? "object not initialized for signing" : "object not initialized for verification"); }
    public final byte[] sign() throws SignatureException { check(SIGN); return engineSign(); }
    public final int sign(byte[] outbuf, int offset, int len) throws SignatureException {
        if (outbuf == null) throw new IllegalArgumentException("No output buffer given");
        if (offset < 0 || len < 0) throw new IllegalArgumentException("offset or len is less than 0");
        if (outbuf.length - offset < len) throw new IllegalArgumentException("Output buffer too small for specified offset and length");
        check(SIGN);
        return engineSign(outbuf, offset, len);
    }
    public final boolean verify(byte[] signature) throws SignatureException { check(VERIFY); return engineVerify(signature); }
    public final boolean verify(byte[] signature, int offset, int length) throws SignatureException {
        check(VERIFY);
        if (signature == null) throw new IllegalArgumentException("signature is null");
        if (offset < 0 || length < 0) throw new IllegalArgumentException("offset or length is less than 0");
        if (signature.length - offset < length) throw new IllegalArgumentException("signature too small for specified offset and length");
        return engineVerify(signature, offset, length);
    }
    private void ready() throws SignatureException { if (state == UNINITIALIZED) throw new SignatureException("object not initialized for signature or verification"); }
    public final void update(byte b) throws SignatureException { ready(); engineUpdate(b); }
    public final void update(byte[] data) throws SignatureException { update(data, 0, data.length); }
    public final void update(byte[] data, int off, int len) throws SignatureException {
        ready();
        if (data == null) throw new IllegalArgumentException("data is null");
        if (off < 0 || len < 0) throw new IllegalArgumentException("off or len is less than 0");
        if (data.length - off < len) throw new IllegalArgumentException("data too small for specified offset and length");
        engineUpdate(data, off, len);
    }
    public final void update(ByteBuffer data) throws SignatureException { ready(); if (data == null) throw new NullPointerException("data == null"); engineUpdate(data); }
    @Deprecated public final void setParameter(String param, Object value) throws InvalidParameterException { engineSetParameter(param, value); }
    public final void setParameter(AlgorithmParameterSpec params) throws InvalidAlgorithmParameterException { engineSetParameter(params); }
    public final AlgorithmParameters getParameters() { return engineGetParameters(); }
    @Deprecated public final Object getParameter(String param) throws InvalidParameterException { return engineGetParameter(param); }
    @Override public String toString() { return "Signature object: " + algorithm + (state == SIGN ? "<initialized for signing>" : state == VERIFY ? "<initialized for verifying>" : "<not initialized>"); }

    @SuppressWarnings("deprecation")
    private static final class Delegate extends Signature {
        private final SignatureSpi spi;
        Delegate(SignatureSpi spi, String algorithm) { super(algorithm); this.spi = spi; }
        @Override protected void engineInitVerify(PublicKey k) throws InvalidKeyException { spi.engineInitVerify(k); }
        @Override protected void engineInitSign(PrivateKey k) throws InvalidKeyException { spi.engineInitSign(k); }
        @Override protected void engineInitSign(PrivateKey k, SecureRandom r) throws InvalidKeyException { spi.engineInitSign(k, r); }
        @Override protected void engineUpdate(byte b) throws SignatureException { spi.engineUpdate(b); }
        @Override protected void engineUpdate(byte[] b, int off, int len) throws SignatureException { spi.engineUpdate(b, off, len); }
        @Override protected void engineUpdate(ByteBuffer b) { spi.engineUpdate(b); }
        @Override protected byte[] engineSign() throws SignatureException { return spi.engineSign(); }
        @Override protected int engineSign(byte[] b, int off, int len) throws SignatureException { return spi.engineSign(b, off, len); }
        @Override protected boolean engineVerify(byte[] s) throws SignatureException { return spi.engineVerify(s); }
        @Override protected boolean engineVerify(byte[] s, int off, int len) throws SignatureException { return spi.engineVerify(s, off, len); }
        @Override protected void engineSetParameter(String p, Object v) { spi.engineSetParameter(p, v); }
        @Override protected void engineSetParameter(AlgorithmParameterSpec p) throws InvalidAlgorithmParameterException { spi.engineSetParameter(p); }
        @Override protected AlgorithmParameters engineGetParameters() { return spi.engineGetParameters(); }
        @Override protected Object engineGetParameter(String p) { return spi.engineGetParameter(p); }
        @Override public Object clone() throws CloneNotSupportedException {
            if (!(spi instanceof Cloneable)) throw new CloneNotSupportedException();
            Delegate d = new Delegate((SignatureSpi) spi.clone(), getAlgorithm());
            d.state = state;
            ((Signature) d).provider = getProvider();
            return d;
        }
    }
}
