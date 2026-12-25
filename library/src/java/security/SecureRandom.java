package java.security;

import azz.Crypt;
import azz.tls.Engines;
import java.util.Random;

/** Random numbers that nobody can guess. All of them are made from the bytes of nextBytes, which a subclass may replace. */
public class SecureRandom extends Random {
    /** Null: the machine's own. */
    private SecureRandomSpi spi;
    private Provider provider;
    private String algorithm;
    private double spare = Double.NaN;

    public SecureRandom() { }
    /** A seed only adds to what the system has, so there is nothing to do with it. */
    public SecureRandom(byte[] seed) { if (seed == null) throw new NullPointerException("seed == null"); }
    protected SecureRandom(SecureRandomSpi spi, Provider provider) { this(spi, provider, null); }
    private SecureRandom(SecureRandomSpi spi, Provider provider, String algorithm) { this.spi = spi; this.provider = provider; this.algorithm = algorithm; }

    public static SecureRandom getInstance(String algorithm) throws NoSuchAlgorithmException { return of(Engines.find("SecureRandom", algorithm), algorithm); }
    public static SecureRandom getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException { return of(Engines.find("SecureRandom", algorithm, provider), algorithm); }
    public static SecureRandom getInstance(String algorithm, Provider provider) throws NoSuchAlgorithmException { return of(Engines.find("SecureRandom", algorithm, provider), algorithm); }
    private static SecureRandom of(Engines e, String algorithm) { return new SecureRandom((SecureRandomSpi) e.spi, e.provider, algorithm); }
    public static SecureRandom getInstanceStrong() throws NoSuchAlgorithmException { return getInstance("SHA1PRNG"); }

    public final Provider getProvider() { return provider == null && spi == null ? Security.getProvider("AndroidOpenSSL") : provider; }
    public String getAlgorithm() { return algorithm == null ? spi == null ? "SHA1PRNG" : "unknown" : algorithm; }
    @Override public String toString() { return getAlgorithm(); }
    public void setSeed(byte[] seed) { if (spi != null) spi.engineSetSeed(seed); else if (seed == null) throw new NullPointerException("seed == null"); }
    @Override public void setSeed(long seed) {
        // Random's constructor calls this before there is anything to seed.
        if (seed == 0 || spi == null) return;
        byte[] b = new byte[8];
        for (int i = 0; i < 8; i++) b[i] = (byte) (seed >> 8 * i);
        spi.engineSetSeed(b);
    }
    @Override public void nextBytes(byte[] bytes) { if (spi != null) spi.engineNextBytes(bytes); else Crypt.random(bytes, 0, bytes.length); }
    public byte[] generateSeed(int numBytes) {
        if (numBytes < 0) throw new IllegalArgumentException("numBytes cannot be negative");
        if (spi != null) return spi.engineGenerateSeed(numBytes);
        byte[] b = new byte[numBytes];
        Crypt.random(b, 0, numBytes);
        return b;
    }
    public static byte[] getSeed(int numBytes) { return new SecureRandom().generateSeed(numBytes); }
    public void reseed() { }

    @Override protected final int next(int numBits) {
        byte[] b = new byte[(numBits + 7) / 8];
        nextBytes(b);
        int v = 0;
        for (byte x : b) v = v << 8 | x & 0xff;
        return v >>> b.length * 8 - numBits;
    }
    @Override public int nextInt() { return next(32); }
    @Override public int nextInt(int bound) {
        if (bound <= 0) throw new IllegalArgumentException("bound must be positive");
        int bits, v;
        if ((bound & -bound) == bound) return (int) (bound * (long) next(31) >> 31);
        do { bits = next(31); v = bits % bound; } while (bits - v + (bound - 1) < 0);
        return v;
    }
    public int nextInt(int origin, int bound) {
        if (origin >= bound) throw new IllegalArgumentException("bound must be greater than origin");
        int n = bound - origin;
        if (n > 0) return nextInt(n) + origin;
        int v;
        do { v = nextInt(); } while (v < origin || v >= bound);
        return v;
    }
    @Override public long nextLong() { return ((long) next(32) << 32) + next(32); }
    @Override public boolean nextBoolean() { return next(1) != 0; }
    @Override public float nextFloat() { return next(24) / (float) (1 << 24); }
    @Override public double nextDouble() { return (((long) next(26) << 27) + next(27)) * 0x1.0p-53; }
    @Override public synchronized double nextGaussian() {
        double v = spare;
        spare = Double.NaN;
        if (v == v) return v;
        double x, y, s;
        do { x = 2 * nextDouble() - 1; y = 2 * nextDouble() - 1; s = x * x + y * y; } while (s >= 1 || s == 0);
        double m = Math.sqrt(-2 * Math.log(s) / s);
        spare = y * m;
        return x * m;
    }
}
