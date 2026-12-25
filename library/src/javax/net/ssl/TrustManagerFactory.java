package javax.net.ssl;

import azz.tls.Engines;
import java.security.InvalidAlgorithmParameterException;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.Provider;

public class TrustManagerFactory {
    private final TrustManagerFactorySpi spi;
    private final Provider provider;
    private final String algorithm;
    protected TrustManagerFactory(TrustManagerFactorySpi factorySpi, Provider provider, String algorithm) { spi = factorySpi; this.provider = provider; this.algorithm = algorithm; }
    public static final String getDefaultAlgorithm() { return "PKIX"; }
    public static final TrustManagerFactory getInstance(String algorithm) throws NoSuchAlgorithmException { return of(Engines.find("TrustManagerFactory", algorithm), algorithm); }
    public static final TrustManagerFactory getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException { return of(Engines.find("TrustManagerFactory", algorithm, provider), algorithm); }
    public static final TrustManagerFactory getInstance(String algorithm, Provider provider) throws NoSuchAlgorithmException { return of(Engines.find("TrustManagerFactory", algorithm, provider), algorithm); }
    private static TrustManagerFactory of(Engines e, String algorithm) { return new TrustManagerFactory((TrustManagerFactorySpi) e.spi, e.provider, algorithm); }
    public final String getAlgorithm() { return algorithm; }
    public final Provider getProvider() { return provider; }
    public final void init(KeyStore ks) throws KeyStoreException { spi.engineInit(ks); }
    public final void init(ManagerFactoryParameters spec) throws InvalidAlgorithmParameterException { spi.engineInit(spec); }
    public final TrustManager[] getTrustManagers() { return spi.engineGetTrustManagers(); }
}
