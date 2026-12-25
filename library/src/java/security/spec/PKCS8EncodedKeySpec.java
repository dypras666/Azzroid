package java.security.spec;

public class PKCS8EncodedKeySpec extends EncodedKeySpec {
    public PKCS8EncodedKeySpec(byte[] encodedKey) { super(encodedKey); }
    public PKCS8EncodedKeySpec(byte[] encodedKey, String algorithm) { super(encodedKey, algorithm); }
    @Override public byte[] getEncoded() { return super.getEncoded(); }
    @Override public final String getFormat() { return "PKCS#8"; }
}
