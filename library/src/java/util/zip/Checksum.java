package java.util.zip;

import azz.Memory;
import java.nio.ByteBuffer;

/** A sum over bytes, by which one sees whether they are still the same. */
public interface Checksum {
    void update(int b);
    default void update(byte[] b) { update(b, 0, b.length); }
    void update(byte[] b, int from, int n);
    default void update(ByteBuffer b) { update(Memory.array(b), Memory.offset(b) + b.position(), b.remaining()); b.position(b.limit()); }
    long getValue();
    void reset();
}
