package java.security;

import azz.Crypt;
import azz.tls.Engines;
import java.nio.ByteBuffer;

public abstract class MessageDigest extends MessageDigestSpi {
    private final String algorithm;
    private Provider provider;
    private boolean begun;

    protected MessageDigest(String algorithm) { this.algorithm = algorithm; }
    public static MessageDigest getInstance(String algorithm) throws NoSuchAlgorithmException { return of(Engines.find("MessageDigest", algorithm), algorithm); }
    public static MessageDigest getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException { return of(Engines.find("MessageDigest", algorithm, provider), algorithm); }
    public static MessageDigest getInstance(String algorithm, Provider provider) throws NoSuchAlgorithmException { return of(Engines.find("MessageDigest", algorithm, provider), algorithm); }
    private static MessageDigest of(Engines e, String algorithm) {
        MessageDigest d = e.spi instanceof MessageDigest ? (MessageDigest) e.spi : e.spi instanceof Cloneable ? new CloneableDelegate((MessageDigestSpi) e.spi, algorithm) : new Delegate((MessageDigestSpi) e.spi, algorithm);
        d.provider = e.provider;
        return d;
    }

    public final Provider getProvider() { return provider; }
    public final String getAlgorithm() { return algorithm; }
    public final int getDigestLength() {
        int n = engineGetDigestLength();
        if (n == 0) { try { return ((MessageDigest) clone()).digest().length; } catch (CloneNotSupportedException e) { return 0; } }
        return n;
    }
    public void update(byte input) { engineUpdate(input); begun = true; }
    public void update(byte[] input, int offset, int len) {
        if (input == null) throw new IllegalArgumentException("No input buffer given");
        if (input.length - offset < len) throw new IllegalArgumentException("Input buffer too short");
        engineUpdate(input, offset, len);
        begun = true;
    }
    public void update(byte[] input) { engineUpdate(input, 0, input.length); begun = true; }
    public final void update(ByteBuffer input) { if (input == null) throw new NullPointerException(); engineUpdate(input); begun = true; }
    public byte[] digest() { byte[] d = engineDigest(); begun = false; return d; }
    public int digest(byte[] buf, int offset, int len) throws DigestException {
        if (buf == null) throw new IllegalArgumentException("No output buffer given");
        if (buf.length - offset < len) throw new IllegalArgumentException("Output buffer too small for specified offset and length");
        int n = engineDigest(buf, offset, len);
        begun = false;
        return n;
    }
    public byte[] digest(byte[] input) { update(input); return digest(); }
    public void reset() { engineReset(); begun = false; }
    public static boolean isEqual(byte[] a, byte[] b) { return a == b || a != null && b != null && Crypt.same(a, b); }
    @Override public Object clone() throws CloneNotSupportedException { return super.clone(); }
    @Override public String toString() { return algorithm + " Message Digest from " + (provider == null ? "(no provider)" : provider.getName()) + ", " + (begun ? "<in progress>" : "<initialized>") + "\n"; }

    /** What a provider offers that is no MessageDigest itself. */
    private static class Delegate extends MessageDigest {
        private MessageDigestSpi spi;
        Delegate(MessageDigestSpi spi, String algorithm) { super(algorithm); this.spi = spi; }
        @Override protected int engineGetDigestLength() { return spi.engineGetDigestLength(); }
        @Override protected void engineUpdate(byte input) { spi.engineUpdate(input); }
        @Override protected void engineUpdate(byte[] input, int offset, int len) { spi.engineUpdate(input, offset, len); }
        @Override protected void engineUpdate(ByteBuffer input) { spi.engineUpdate(input); }
        @Override protected byte[] engineDigest() { return spi.engineDigest(); }
        @Override protected int engineDigest(byte[] buf, int offset, int len) throws DigestException { return spi.engineDigest(buf, offset, len); }
        @Override protected void engineReset() { spi.engineReset(); }
        @Override public Object clone() throws CloneNotSupportedException { Delegate d = (Delegate) super.clone(); d.spi = (MessageDigestSpi) spi.clone(); return d; }
    }
    private static final class CloneableDelegate extends Delegate implements Cloneable {
        CloneableDelegate(MessageDigestSpi spi, String algorithm) { super(spi, algorithm); }
    }
}
