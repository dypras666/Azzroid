package java.nio.channels;

import azz.files.OpenFile;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.spi.AbstractInterruptibleChannel;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** An open file as a channel. Those that this library makes are azz.files.OpenFile. */
public abstract class FileChannel extends AbstractInterruptibleChannel implements SeekableByteChannel, GatheringByteChannel, ScatteringByteChannel {
    public static class MapMode {
        public static final MapMode READ_ONLY = new MapMode("READ_ONLY"), READ_WRITE = new MapMode("READ_WRITE"), PRIVATE = new MapMode("PRIVATE");
        private final String name;
        private MapMode(String name) { this.name = name; }
        @Override public String toString() { return name; }
    }

    protected FileChannel() { }
    public static FileChannel open(Path path, Set<? extends OpenOption> options, FileAttribute<?>... rights) throws IOException { return OpenFile.open(path, options); }
    public static FileChannel open(Path path, OpenOption... options) throws IOException { return OpenFile.open(path, new HashSet<>(Arrays.asList(options))); }

    @Override public abstract int read(ByteBuffer to) throws IOException;
    @Override public abstract long read(ByteBuffer[] to, int from, int n) throws IOException;
    @Override public final long read(ByteBuffer[] to) throws IOException { return read(to, 0, to.length); }
    @Override public abstract int write(ByteBuffer from) throws IOException;
    @Override public abstract long write(ByteBuffer[] from, int at, int n) throws IOException;
    @Override public final long write(ByteBuffer[] from) throws IOException { return write(from, 0, from.length); }
    @Override public abstract long position() throws IOException;
    @Override public abstract FileChannel position(long at) throws IOException;
    @Override public abstract long size() throws IOException;
    @Override public abstract FileChannel truncate(long size) throws IOException;
    public abstract void force(boolean everything) throws IOException;
    public abstract long transferTo(long at, long n, WritableByteChannel to) throws IOException;
    public abstract long transferFrom(ReadableByteChannel from, long at, long n) throws IOException;
    public abstract int read(ByteBuffer to, long at) throws IOException;
    public abstract int write(ByteBuffer from, long at) throws IOException;
    public abstract MappedByteBuffer map(MapMode mode, long at, long size) throws IOException;
    public abstract FileLock lock(long at, long size, boolean shared) throws IOException;
    public final FileLock lock() throws IOException { return lock(0, Long.MAX_VALUE, false); }
    public abstract FileLock tryLock(long at, long size, boolean shared) throws IOException;
    public final FileLock tryLock() throws IOException { return tryLock(0, Long.MAX_VALUE, false); }
}
