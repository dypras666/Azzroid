package javax.crypto;

import java.nio.ByteBuffer;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.spec.AlgorithmParameterSpec;

public abstract class MacSpi {
    protected abstract int engineGetMacLength();
    protected abstract void engineInit(Key key, AlgorithmParameterSpec params) throws InvalidKeyException, InvalidAlgorithmParameterException;
    protected abstract void engineUpdate(byte input);
    protected abstract void engineUpdate(byte[] input, int offset, int len);
    protected void engineUpdate(ByteBuffer input) {
        byte[] b = new byte[Math.min(input.remaining(), 8192)];
        for (int n = input.remaining(); n > 0; n = input.remaining()) { int k = Math.min(n, b.length); input.get(b, 0, k); engineUpdate(b, 0, k); }
    }
    protected abstract byte[] engineDoFinal();
    protected abstract void engineReset();
    @Override public Object clone() throws CloneNotSupportedException { if (this instanceof Cloneable) return super.clone(); throw new CloneNotSupportedException(); }
}
