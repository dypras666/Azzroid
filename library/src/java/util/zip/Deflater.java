package java.util.zip;

import azz.Memory;
import azz.Zlib;
import java.nio.ByteBuffer;
import java.nio.ReadOnlyBufferException;

/** Compresses. */
public class Deflater extends Coder {
    public static final int DEFLATED = 8;
    public static final int NO_COMPRESSION = 0, BEST_SPEED = 1, BEST_COMPRESSION = 9, DEFAULT_COMPRESSION = -1;
    public static final int DEFAULT_STRATEGY = 0, FILTERED = 1, HUFFMAN_ONLY = 2;
    public static final int NO_FLUSH = 0, SYNC_FLUSH = 2, FULL_FLUSH = 3;

    private int level, strategy;

    public Deflater() { this(DEFAULT_COMPRESSION, false); }
    public Deflater(int level) { this(level, false); }
    /** Without the header and the sum of zlib if `raw`, as in ZIP and gzip files. */
    public Deflater(int level, boolean raw) {
        if (level < -1 || level > 9) throw new IllegalArgumentException();
        this.level = level;
        Zlib.deflater(this, level, raw);
    }

    public void setLevel(int level) {
        if (level < -1 || level > 9) throw new IllegalArgumentException("invalid compression level");
        Zlib.level(this, this.level = level, strategy);
    }
    public void setStrategy(int strategy) {
        if (strategy < 0 || strategy > 2) throw new IllegalArgumentException();
        Zlib.level(this, level, this.strategy = strategy);
    }
    public void finish() { Zlib.finish(this); }

    public int deflate(byte[] b) { return deflate(b, 0, b.length, NO_FLUSH); }
    public int deflate(byte[] b, int from, int n) { return deflate(b, from, n, NO_FLUSH); }
    public int deflate(byte[] b, int from, int n, int flush) {
        if (flush != NO_FLUSH && flush != SYNC_FLUSH && flush != FULL_FLUSH) throw new IllegalArgumentException();
        if (buffer == null) return Zlib.deflate(this, input, b, from, n, flush);
        look();
        try { return Zlib.deflate(this, input, b, from, n, flush); } finally { move(); }
    }
    public int deflate(ByteBuffer to) { return deflate(to, NO_FLUSH); }
    public int deflate(ByteBuffer to, int flush) {
        if (to.isReadOnly()) throw new ReadOnlyBufferException();
        int n = deflate(Memory.array(to), Memory.offset(to) + to.position(), to.remaining(), flush);
        to.position(to.position() + n);
        return n;
    }
}
