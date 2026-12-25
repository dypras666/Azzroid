package azz;

/** Digests, codes, random numbers and base-64; carried out by src/rt/codec.rs. */
public final class Crypt {
    /** Digests by number. */
    public static final int MD5 = 0, SHA1 = 1, SHA224 = 2, SHA256 = 3, SHA384 = 4, SHA512 = 5;
    /** Something to hash with, and the same with a key. */
    public static native Object hash(int digest);
    public static native Object mac(int digest, byte[] key);
    public static native Object copy(Object state);
    public static native void update(Object state, byte[] b, int from, int n);
    /** The result; the state is then as new. */
    public static native byte[] finish(Object state);
    public static native void reset(Object state);
    /** The system's random numbers. */
    public static native void random(byte[] b, int from, int n);
    /** Takes the same time wherever the difference is. */
    public static native boolean same(byte[] a, byte[] b);
    /** `how`: 1 no padding, 2 the letters for URLs. `line` letters (a multiple of 4) make a line, unless it is 0. */
    public static native byte[] encode64(byte[] b, int from, int n, int how, int line, byte[] separator);
    /** As java.util.Base64 reads it: 0 basic, 1 for URLs, 2 MIME. */
    public static native byte[] decode64(byte[] b, int from, int n, int how);
    /** As android.util.Base64 reads it. */
    public static native byte[] skim64(byte[] b, int from, int n, boolean url);
}
