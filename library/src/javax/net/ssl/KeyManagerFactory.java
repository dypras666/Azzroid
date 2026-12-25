package javax.net.ssl;

import azz.tls.Engines;
import java.security.InvalidAlgorithmParameterException;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.Provider;
import java.security.UnrecoverableKeyException;

public class KeyManagerFactory {
    private final KeyManagerFactorySpi spi;
    private final Provider provider;
    private final String algorithm;
    protected KeyManagerFactory(KeyManagerFactorySpi factorySpi, Provider provider, String algorithm) { spi = factorySpi; this.provider = provider; this.algorithm = algorithm; }
    public static final String getDefaultAlgorithm() { return "PKIX"; }
    public static final KeyManagerFactory getInstance(String algorithm) throws NoSuchAlgorithmException { return of(Engines.find("KeyManagerFactory", algorithm), algorithm); }
    public static final KeyManagerFactory getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException { return of(Engines.find("KeyManagerFactory", algorithm, provider), algorithm); }
    public static final KeyManagerFactory getInstance(String algorithm, Provider provider) throws NoSuchAlgorithmException { return of(Engines.find("KeyManagerFactory", algorithm, provider), algorithm); }
    private static KeyManagerFactory of(Engines e, String algorithm) { return new KeyManagerFactory((KeyManagerFactorySpi) e.spi, e.provider, algorithm); }
    public final String getAlgorithm() { return algorithm; }
    public final Provider getProvider() { return provider; }
    public final void init(KeyStore ks, char[] password) throws KeyStoreException, NoSuchAlgorithmException, UnrecoverableKeyException { spi.engineInit(ks, password); }
    public final void init(ManagerFactoryParameters spec) throws InvalidAlgorithmParameterException { spi.engineInit(spec); }
    public final KeyManager[] getKeyManagers() { return spi.engineGetKeyManagers(); }
}
