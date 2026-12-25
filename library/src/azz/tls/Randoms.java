package azz.tls;

import azz.Crypt;
import java.security.SecureRandomSpi;

/** The system's random numbers. Seeds that an app has make them no better, and must not make them worse. */
final class Randoms extends SecureRandomSpi {
    @Override protected void engineSetSeed(byte[] seed) { if (seed == null) throw new NullPointerException("seed == null"); }
    @Override protected void engineNextBytes(byte[] b) { Crypt.random(b, 0, b.length); }
    @Override protected byte[] engineGenerateSeed(int n) { byte[] b = new byte[n]; Crypt.random(b, 0, n); return b; }
}
