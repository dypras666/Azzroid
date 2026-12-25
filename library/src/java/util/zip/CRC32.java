package java.util.zip;

import azz.Zlib;
import java.nio.ByteBuffer;

/** The sum of ZIP and gzip files. */
public class CRC32 implements Checksum {
    private int sum;

    @Override public void update(int b) { sum = Zlib.crc32(sum, new byte[] {(byte) b}, 0, 1); }
    @Override public void update(byte[] b, int from, int n) { sum = Zlib.crc32(sum, b, from, n); }
    @Override public void update(byte[] b) { sum = Zlib.crc32(sum, b, 0, b.length); }
    @Override public void update(ByteBuffer b) { Checksum.super.update(b); }
    @Override public long getValue() { return sum & 0xFFFFFFFFL; }
    @Override public void reset() { sum = 0; }
}
