package java.security;

import azz.tls.Engines;
import java.io.IOException;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.InvalidParameterSpecException;

public class AlgorithmParameters {
    private final AlgorithmParametersSpi spi;
    private final Provider provider;
    private final String algorithm;
    private boolean ready;

    protected AlgorithmParameters(AlgorithmParametersSpi paramSpi, Provider provider, String algorithm) { spi = paramSpi; this.provider = provider; this.algorithm = algorithm; }
    public static AlgorithmParameters getInstance(String algorithm) throws NoSuchAlgorithmException { return of(Engines.find("AlgorithmParameters", algorithm), algorithm); }
    public static AlgorithmParameters getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException { return of(Engines.find("AlgorithmParameters", algorithm, provider), algorithm); }
    public static AlgorithmParameters getInstance(String algorithm, Provider provider) throws NoSuchAlgorithmException { return of(Engines.find("AlgorithmParameters", algorithm, provider), algorithm); }
    private static AlgorithmParameters of(Engines e, String algorithm) { return new AlgorithmParameters((AlgorithmParametersSpi) e.spi, e.provider, algorithm); }

    public final String getAlgorithm() { return algorithm; }
    public final Provider getProvider() { return provider; }
    private void fresh() throws InvalidParameterSpecException { if (ready) throw new InvalidParameterSpecException("already initialized"); }
    public final void init(AlgorithmParameterSpec paramSpec) throws InvalidParameterSpecException { fresh(); spi.engineInit(paramSpec); ready = true; }
    public final void init(byte[] params) throws IOException { if (ready) throw new IOException("already initialized"); spi.engineInit(params); ready = true; }
    public final void init(byte[] params, String format) throws IOException { if (ready) throw new IOException("already initialized"); spi.engineInit(params, format); ready = true; }
    public final <T extends AlgorithmParameterSpec> T getParameterSpec(Class<T> paramSpec) throws InvalidParameterSpecException { if (!ready) throw new InvalidParameterSpecException("not initialized"); return spi.engineGetParameterSpec(paramSpec); }
    public final byte[] getEncoded() throws IOException { if (!ready) throw new IOException("not initialized"); return spi.engineGetEncoded(); }
    public final byte[] getEncoded(String format) throws IOException { if (!ready) throw new IOException("not initialized"); return spi.engineGetEncoded(format); }
    @Override public final String toString() { return ready ? spi.engineToString() : null; }
}
