package java.util.zip;

import azz.Memory;
import azz.Zlib;
import java.nio.ByteBuffer;
import java.nio.ReadOnlyBufferException;

/** Decompresses. It never makes more than there is room for, whatever the data says. */
public class Inflater extends Coder {
    public Inflater() { this(false); }
    /** Without the header and the sum of zlib if `raw`, as in ZIP and gzip files. */
    public Inflater(boolean raw) { Zlib.inflater(this, raw); }

    public int getRemaining() { return buffer != null ? buffer.remaining() : (int) Zlib.tell(this, Zlib.LEFT); }
    public boolean needsDictionary() { return Zlib.tell(this, Zlib.WANTS) != 0; }

    public int inflate(byte[] b) throws DataFormatException { return inflate(b, 0, b.length); }
    public int inflate(byte[] b, int from, int n) throws DataFormatException {
        if (buffer == null) return Zlib.inflate(this, input, b, from, n);
        look();
        try { return Zlib.inflate(this, input, b, from, n); } finally { move(); }
    }
    public int inflate(ByteBuffer to) throws DataFormatException {
        if (to.isReadOnly()) throw new ReadOnlyBufferException();
        int n = inflate(Memory.array(to), Memory.offset(to) + to.position(), to.remaining());
        to.position(to.position() + n);
        return n;
    }
}
