package azz.tls;

import azz.Crypt;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.spec.AlgorithmParameterSpec;
import javax.crypto.MacSpi;
import javax.crypto.SecretKey;

/** The authentication codes that the machine has. */
final class Hmac extends MacSpi implements Cloneable {
    private static final int[] LENGTH = {16, 20, 28, 32, 48, 64};
    private final int kind;
    private Object state;
    private byte[] one;

    Hmac(int kind) { this.kind = kind; }
    @Override protected int engineGetMacLength() { return LENGTH[kind]; }
    @Override protected void engineInit(Key key, AlgorithmParameterSpec params) throws InvalidKeyException, InvalidAlgorithmParameterException {
        if (!(key instanceof SecretKey)) throw new InvalidKeyException("key must be a SecretKey");
        if (params != null) throw new InvalidAlgorithmParameterException("unknown parameter type");
        byte[] k = key.getEncoded();
        if (k == null) throw new InvalidKeyException("key cannot be encoded");
        state = Crypt.mac(kind, k);
    }
    @Override protected void engineUpdate(byte b) { if (one == null) one = new byte[1]; one[0] = b; Crypt.update(state, one, 0, 1); }
    @Override protected void engineUpdate(byte[] b, int from, int n) { Crypt.update(state, b, from, n); }
    @Override protected byte[] engineDoFinal() { return Crypt.finish(state); }
    @Override protected void engineReset() { if (state != null) Crypt.reset(state); }
    @Override public Object clone() throws CloneNotSupportedException { Hmac h = (Hmac) super.clone(); h.one = null; if (state != null) h.state = Crypt.copy(state); return h; }
}
