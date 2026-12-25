package azz.tls;

import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.Provider;
import java.security.Security;

/** What does the work behind a `getInstance`: this system's own code, or that of a provider which the app has added. */
public final class Engines {
    public final Object spi;
    public final Provider provider;
    private Engines(Provider.Service s) throws NoSuchAlgorithmException { spi = s.newInstance(null); provider = s.getProvider(); }

    public static Engines find(String type, String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        for (Provider p : Security.getProviders()) { Provider.Service s = p.getService(type, algorithm); if (s != null) return new Engines(s); }
        throw new NoSuchAlgorithmException(algorithm + " " + type + " not available");
    }
    public static Engines find(String type, String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException {
        if (provider == null || provider.isEmpty()) throw new IllegalArgumentException("missing provider");
        Provider p = Security.getProvider(provider);
        if (p == null) throw new NoSuchProviderException("no such provider: " + provider);
        return find(type, algorithm, p);
    }
    public static Engines find(String type, String algorithm, Provider p) throws NoSuchAlgorithmException {
        if (p == null) throw new IllegalArgumentException("missing provider");
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        Provider.Service s = p.getService(type, algorithm);
        if (s == null) throw new NoSuchAlgorithmException("no such algorithm: " + algorithm + " for provider " + p.getName());
        return new Engines(s);
    }
}
