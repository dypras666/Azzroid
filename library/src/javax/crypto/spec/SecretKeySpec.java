package javax.crypto.spec;

import azz.Crypt;
import java.security.spec.KeySpec;
import java.util.Arrays;
import java.util.Locale;
import javax.crypto.SecretKey;

/** A key that is just bytes. */
public class SecretKeySpec implements KeySpec, SecretKey {
    private static final long serialVersionUID = 6577238317307289933L;
    private final byte[] key;
    private final String algorithm;

    public SecretKeySpec(byte[] key, String algorithm) {
        if (key == null || algorithm == null) throw new IllegalArgumentException("Missing argument");
        if (key.length == 0) throw new IllegalArgumentException("Empty key");
        this.key = key.clone();
        this.algorithm = algorithm;
    }
    public SecretKeySpec(byte[] key, int offset, int len, String algorithm) {
        if (key == null || algorithm == null) throw new IllegalArgumentException("Missing argument");
        if (key.length == 0) throw new IllegalArgumentException("Empty key");
        if (key.length - offset < len) throw new IllegalArgumentException("Invalid offset/length combination");
        if (len < 0) throw new ArrayIndexOutOfBoundsException("len is negative");
        this.key = Arrays.copyOfRange(key, offset, offset + len);
        this.algorithm = algorithm;
    }
    @Override public String getAlgorithm() { return algorithm; }
    @Override public String getFormat() { return "RAW"; }
    @Override public byte[] getEncoded() { return key.clone(); }
    @Override public int hashCode() { return Arrays.hashCode(key) ^ algorithm.toLowerCase(Locale.ENGLISH).hashCode(); }
    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SecretKey) || !algorithm.equalsIgnoreCase(((SecretKey) o).getAlgorithm())) return false;
        byte[] k = ((SecretKey) o).getEncoded();
        return k != null && Crypt.same(key, k);
    }
}
