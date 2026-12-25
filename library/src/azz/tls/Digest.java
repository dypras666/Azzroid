package azz.tls;

import azz.Crypt;
import java.security.MessageDigest;

/** The digests that the machine has. */
final class Digest extends MessageDigest implements Cloneable {
    private static final int[] LENGTH = {16, 20, 28, 32, 48, 64};
    private final int kind;
    private Object state;
    private byte[] one;

    Digest(String name, int kind) { super(name); this.kind = kind; state = Crypt.hash(kind); }
    @Override protected int engineGetDigestLength() { return LENGTH[kind]; }
    @Override protected void engineUpdate(byte b) { if (one == null) one = new byte[1]; one[0] = b; Crypt.update(state, one, 0, 1); }
    @Override protected void engineUpdate(byte[] b, int from, int n) { Crypt.update(state, b, from, n); }
    @Override protected byte[] engineDigest() { return Crypt.finish(state); }
    @Override protected void engineReset() { Crypt.reset(state); }
    @Override public Object clone() throws CloneNotSupportedException { Digest d = (Digest) super.clone(); d.state = Crypt.copy(state); d.one = null; return d; }
}
