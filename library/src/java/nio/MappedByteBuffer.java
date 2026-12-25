package java.nio;

import azz.Memory;
import azz.files.OpenFile;
import java.io.FileDescriptor;
import java.io.IOException;
import java.io.UncheckedIOException;

/** What was in a part of a file when it was asked for. */
public class MappedByteBuffer extends ByteBuffer {
    private final FileDescriptor file;
    private final long at;
    private final byte[] before;

    /** With a file, changes go back to it by force(). Only FileChannel makes these. */
    public MappedByteBuffer(byte[] bytes, boolean fixed, FileDescriptor file, long at) {
        super(bytes, 0, 0, bytes.length, bytes.length, fixed, true);
        this.file = file; this.at = at; before = file == null ? null : bytes.clone();
    }
    private MappedByteBuffer(MappedByteBuffer of, int offset, int position, int limit, int capacity) {
        super(of.bytes, offset, position, limit, capacity, of.fixed, true);
        file = of.file; at = of.at; before = of.before;
    }
    @Override public MappedByteBuffer slice() { return new MappedByteBuffer(this, offset + position, 0, remaining(), remaining()); }
    @Override public MappedByteBuffer slice(int from, int n) { check(from, n, limit); return new MappedByteBuffer(this, offset + from, 0, n, n); }
    @Override public MappedByteBuffer duplicate() { MappedByteBuffer b = new MappedByteBuffer(this, offset, position, limit, capacity); b.mark = mark; return b; }
    @Override public MappedByteBuffer compact() { super.compact(); return this; }
    public final MappedByteBuffer load() { return this; }
    public final boolean isLoaded() { return true; }
    public final MappedByteBuffer force() { return force(0, capacity); }
    /** Only pages with changes are written, so that nothing is undone that came into the file in another way. */
    public final synchronized MappedByteBuffer force(int from, int n) {
        check(from, n, capacity);
        if (file == null) return this;
        from += offset;
        for (int i = from & -4096; i < from + n; i += 4096) {
            int k = Math.min(4096, bytes.length - i);
            if (Memory.mismatch(bytes, i, before, i, k) < 0) continue;
            System.arraycopy(bytes, i, before, i, k);
            try { OpenFile.write(file, before, i, k, at + i); } catch (IOException e) { throw new UncheckedIOException(e); }
        }
        return this;
    }

    @Override public MappedByteBuffer position(int p) { super.position(p); return this; }
    @Override public MappedByteBuffer limit(int l) { super.limit(l); return this; }
    @Override public MappedByteBuffer mark() { super.mark(); return this; }
    @Override public MappedByteBuffer reset() { super.reset(); return this; }
    @Override public MappedByteBuffer clear() { super.clear(); return this; }
    @Override public MappedByteBuffer flip() { super.flip(); return this; }
    @Override public MappedByteBuffer rewind() { super.rewind(); return this; }
}
