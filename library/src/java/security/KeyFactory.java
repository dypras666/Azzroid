package java.security;

import azz.tls.Engines;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.KeySpec;

public class KeyFactory {
    private final String algorithm;
    private final Provider provider;
    private final KeyFactorySpi spi;

    protected KeyFactory(KeyFactorySpi keyFacSpi, Provider provider, String algorithm) { spi = keyFacSpi; this.provider = provider; this.algorithm = algorithm; }
    public static KeyFactory getInstance(String algorithm) throws NoSuchAlgorithmException { return of(Engines.find("KeyFactory", algorithm), algorithm); }
    public static KeyFactory getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException { return of(Engines.find("KeyFactory", algorithm, provider), algorithm); }
    public static KeyFactory getInstance(String algorithm, Provider provider) throws NoSuchAlgorithmException { return of(Engines.find("KeyFactory", algorithm, provider), algorithm); }
    private static KeyFactory of(Engines e, String algorithm) { return new KeyFactory((KeyFactorySpi) e.spi, e.provider, algorithm); }

    public final Provider getProvider() { return provider; }
    public final String getAlgorithm() { return algorithm; }
    public final PublicKey generatePublic(KeySpec keySpec) throws InvalidKeySpecException { return spi.engineGeneratePublic(keySpec); }
    public final PrivateKey generatePrivate(KeySpec keySpec) throws InvalidKeySpecException { return spi.engineGeneratePrivate(keySpec); }
    public final <T extends KeySpec> T getKeySpec(Key key, Class<T> keySpec) throws InvalidKeySpecException { return spi.engineGetKeySpec(key, keySpec); }
    public final Key translateKey(Key key) throws InvalidKeyException { return spi.engineTranslateKey(key); }
}
