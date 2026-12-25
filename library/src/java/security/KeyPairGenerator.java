package java.security;

import azz.tls.Engines;
import java.security.spec.AlgorithmParameterSpec;

public abstract class KeyPairGenerator extends KeyPairGeneratorSpi {
    private final String algorithm;
    private Provider provider;

    protected KeyPairGenerator(String algorithm) { this.algorithm = algorithm; }
    public static KeyPairGenerator getInstance(String algorithm) throws NoSuchAlgorithmException { return of(Engines.find("KeyPairGenerator", algorithm), algorithm); }
    public static KeyPairGenerator getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException { return of(Engines.find("KeyPairGenerator", algorithm, provider), algorithm); }
    public static KeyPairGenerator getInstance(String algorithm, Provider provider) throws NoSuchAlgorithmException { return of(Engines.find("KeyPairGenerator", algorithm, provider), algorithm); }
    private static KeyPairGenerator of(Engines e, String algorithm) {
        KeyPairGenerator g = e.spi instanceof KeyPairGenerator ? (KeyPairGenerator) e.spi : new Delegate((KeyPairGeneratorSpi) e.spi, algorithm);
        g.provider = e.provider;
        return g;
    }

    public String getAlgorithm() { return algorithm; }
    public final Provider getProvider() { return provider; }
    public void initialize(int keysize) { initialize(keysize, new SecureRandom()); }
    @Override public void initialize(int keysize, SecureRandom random) { }
    public void initialize(AlgorithmParameterSpec params) throws InvalidAlgorithmParameterException { initialize(params, new SecureRandom()); }
    @Override public void initialize(AlgorithmParameterSpec params, SecureRandom random) throws InvalidAlgorithmParameterException { }
    public final KeyPair genKeyPair() { return generateKeyPair(); }
    @Override public KeyPair generateKeyPair() { return null; }

    private static final class Delegate extends KeyPairGenerator {
        private final KeyPairGeneratorSpi spi;
        Delegate(KeyPairGeneratorSpi spi, String algorithm) { super(algorithm); this.spi = spi; }
        @Override public void initialize(int keysize, SecureRandom random) { spi.initialize(keysize, random); }
        @Override public void initialize(AlgorithmParameterSpec params, SecureRandom random) throws InvalidAlgorithmParameterException { spi.initialize(params, random); }
        @Override public KeyPair generateKeyPair() { return spi.generateKeyPair(); }
    }
}
