package java.nio.channels;

import java.io.IOException;

public abstract class FileLock implements AutoCloseable {
    private final FileChannel channel;
    private final long at, size;
    private final boolean shared;

    protected FileLock(FileChannel channel, long at, long size, boolean shared) {
        if (channel == null) throw new NullPointerException("Null channel");
        if (at < 0) throw new IllegalArgumentException("Negative position");
        if (size < 0) throw new IllegalArgumentException("Negative size");
        if (at + size < 0) throw new IllegalArgumentException("Negative position + size");
        this.channel = channel; this.at = at; this.size = size; this.shared = shared;
    }
    public final FileChannel channel() { return channel; }
    public Channel acquiredBy() { return channel; }
    public final long position() { return at; }
    public final long size() { return size; }
    public final boolean isShared() { return shared; }
    public final boolean overlaps(long at, long size) { return at + size > this.at && this.at + this.size > at; }
    public abstract boolean isValid();
    public abstract void release() throws IOException;
    @Override public final void close() throws IOException { release(); }
    @Override public final String toString() { return getClass().getName() + "[" + at + ":" + size + " " + (shared ? "shared" : "exclusive") + " " + (isValid() ? "valid" : "invalid") + "]"; }
}
