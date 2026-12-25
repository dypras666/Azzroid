package java.util.zip;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Sums up what is read through it. */
public class CheckedInputStream extends FilterInputStream {
    private final Checksum sum;

    public CheckedInputStream(InputStream in, Checksum sum) { super(in); this.sum = sum; }

    @Override public int read() throws IOException {
        int b = in.read();
        if (b >= 0) sum.update(b);
        return b;
    }
    @Override public int read(byte[] b, int from, int n) throws IOException {
        n = in.read(b, from, n);
        if (n > 0) sum.update(b, from, n);
        return n;
    }
    @Override public long skip(long n) throws IOException {
        byte[] b = new byte[512];
        long all = 0;
        for (int k; all < n && (k = read(b, 0, (int) Math.min(b.length, n - all))) >= 0; ) all += k;
        return all;
    }
    public Checksum getChecksum() { return sum; }
}
