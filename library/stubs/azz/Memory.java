package azz;

import java.nio.ByteBuffer;

/** Numbers in the bytes of arrays; carried out by src/rt/files.rs. Offsets and lengths are in bytes, whatever kind of array it is. */
public final class Memory {
    /** A number of 2, 4 or 8 bytes, with its sign. */
    public static native long get(byte[] b, int at, int size, boolean little);
    public static native void put(byte[] b, int at, int size, boolean little, long v);
    /** Copy bytes between arrays of numbers, and then turn round every group of so many of them; 0 for none. */
    public static native void copy(Object from, int at, Object to, int start, int n, int group);
    /** How many bytes are the same before two arrays begin to differ, or -1. */
    public static native int mismatch(byte[] a, int at, byte[] b, int start, int n);
    /** What a buffer lies on, also one that is only to be read, and where it begins there. */
    public static native byte[] array(ByteBuffer b);
    public static native int offset(ByteBuffer b);
}
