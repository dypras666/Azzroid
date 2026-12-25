package java.security;

public abstract class SecureRandomSpi implements java.io.Serializable {
    public SecureRandomSpi() { }
    protected abstract void engineSetSeed(byte[] seed);
    protected abstract void engineNextBytes(byte[] bytes);
    protected abstract byte[] engineGenerateSeed(int numBytes);
}
