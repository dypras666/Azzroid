package java.security;

import java.nio.ByteBuffer;

public abstract class MessageDigestSpi {
    protected int engineGetDigestLength() { return 0; }
    protected abstract void engineUpdate(byte input);
    protected abstract void engineUpdate(byte[] input, int offset, int len);
    protected void engineUpdate(ByteBuffer input) {
        int n = input.remaining();
        if (n == 0) return;
        if (input.hasArray()) {
            engineUpdate(input.array(), input.arrayOffset() + input.position(), n);
            input.position(input.limit());
            return;
        }
        byte[] b = new byte[Math.min(n, 8192)];
        for (; n > 0; n = input.remaining()) { int k = Math.min(n, b.length); input.get(b, 0, k); engineUpdate(b, 0, k); }
    }
    protected abstract byte[] engineDigest();
    protected int engineDigest(byte[] buf, int offset, int len) throws DigestException {
        byte[] d = engineDigest();
        if (len < d.length) throw new DigestException("partial digests not returned");
        if (buf.length - offset < d.length) throw new DigestException("insufficient space in the output buffer to store the digest");
        System.arraycopy(d, 0, buf, offset, d.length);
        return d.length;
    }
    protected abstract void engineReset();
    @Override public Object clone() throws CloneNotSupportedException {
        if (this instanceof Cloneable) return super.clone();
        throw new CloneNotSupportedException();
    }
}
