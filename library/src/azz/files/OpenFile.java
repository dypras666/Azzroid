package azz.files;

import android.system.ErrnoException;
import azz.Fd;
import azz.Files;
import java.io.Closeable;
import java.io.FileDescriptor;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.ClosedByInterruptException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.NonReadableChannelException;
import java.nio.channels.NonWritableChannelException;
import java.nio.channels.OverlappingFileLockException;
import java.nio.channels.ReadableByteChannel;
import java.nio.channels.WritableByteChannel;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Set;

/** The channel of a file: opened as one, or belonging to a stream, which is then closed together with it. */
public final class OpenFile extends FileChannel {
    private final FileDescriptor fd;
    private final boolean readable, writable, append;
    private final Closeable owner;
    /** To be deleted when it is closed. */
    private String temporary;
    /** What the app may have changed without calling force(). */
    private final ArrayList<MappedByteBuffer> maps = new ArrayList<>();

    public OpenFile(FileDescriptor fd, boolean readable, boolean writable, boolean append, Closeable owner) {
        this.fd = fd; this.readable = readable; this.writable = writable; this.append = append; this.owner = owner;
    }

    public static OpenFile open(Path path, Set<? extends OpenOption> options) throws IOException {
        int how = 0;
        boolean temporary = false;
        for (OpenOption o : options) {
            if (o == null) throw new NullPointerException();
            if (o == LinkOption.NOFOLLOW_LINKS) continue;
            if (!(o instanceof StandardOpenOption)) throw new UnsupportedOperationException(o + " not supported");
            switch ((StandardOpenOption) o) {
                case READ: how |= Files.READ; break;
                case WRITE: how |= Files.WRITE; break;
                case APPEND: how |= Files.WRITE | Files.APPEND; break;
                case TRUNCATE_EXISTING: how |= Files.TRUNCATE; break;
                case CREATE: how |= Files.CREATE; break;
                case CREATE_NEW: how |= Files.NEW; break;
                case DELETE_ON_CLOSE: temporary = true; break;
                case SYNC: how |= Files.SYNC; break;
                case DSYNC: how |= Files.DSYNC; break;
                default: break;
            }
        }
        if ((how & (Files.READ | Files.APPEND)) == (Files.READ | Files.APPEND)) throw new IllegalArgumentException("READ + APPEND not allowed");
        if ((how & (Files.TRUNCATE | Files.APPEND)) == (Files.TRUNCATE | Files.APPEND)) throw new IllegalArgumentException("APPEND + TRUNCATE_EXISTING not allowed");
        // Making and emptying files is only for those who write.
        if ((how & Files.WRITE) == 0) how = Files.READ;
        String name = AppPath.of(path).whole();
        FileDescriptor fd;
        try { fd = Files.open(name, how); } catch (ErrnoException e) { throw AppPath.failed(e.errno, path, null); }
        OpenFile f = new OpenFile(fd, (how & Files.READ) != 0, (how & Files.WRITE) != 0, (how & Files.APPEND) != 0, null);
        if (temporary) f.temporary = name;
        return f;
    }

    /** Write all of it, however little a pipe takes at a time. */
    public static void write(FileDescriptor fd, byte[] b, int from, int n, long at) throws IOException {
        do {
            int k = Files.write(fd, b, from, n, at);
            from += k; n -= k;
            if (at >= 0) at += k;
        } while (n > 0);
    }

    private void check(boolean read, boolean write) throws IOException {
        if (!isOpen()) throw new ClosedChannelException();
        if (read && !readable) throw new NonReadableChannelException();
        if (write && !writable) throw new NonWritableChannelException();
        if ((read || write) && Thread.currentThread().isInterrupted()) { close(); throw new ClosedByInterruptException(); }
    }
    @Override protected void implCloseChannel() throws IOException {
        synchronized (locks) { for (int i = locks.size() - 1; i >= 0; i--) if (locks.get(i).channel() == this) locks.remove(i); }
        synchronized (maps) { for (MappedByteBuffer m : maps) m.force(); }
        if (owner != null) owner.close(); else Fd.close(fd);
        if (temporary != null) Files.remove(temporary);
    }

    private int get(ByteBuffer to, long at) throws IOException {
        if (to.isReadOnly()) throw new IllegalArgumentException("Read-only buffer");
        if (!to.hasRemaining()) return 0;
        int k = Files.read(fd, to.array(), to.arrayOffset() + to.position(), to.remaining(), at);
        if (k > 0) to.position(to.position() + k);
        return k;
    }
    private int put(ByteBuffer from, long at) throws IOException {
        int n = from.remaining();
        if (n > 0 && from.hasArray()) {
            write(fd, from.array(), from.arrayOffset() + from.position(), n, at);
            from.position(from.limit());
        } else if (n > 0) {
            byte[] b = new byte[Math.min(n, 65536)];
            for (int k; (k = Math.min(b.length, from.remaining())) > 0; ) {
                from.duplicate().get(b, 0, k);
                write(fd, b, 0, k, at);
                from.position(from.position() + k);
                if (at >= 0) at += k;
            }
        }
        return n;
    }

    @Override public int read(ByteBuffer to) throws IOException { check(true, false); return get(to, -1); }
    @Override public int read(ByteBuffer to, long at) throws IOException {
        if (at < 0) throw new IllegalArgumentException("Negative position");
        check(true, false);
        return get(to, at);
    }
    @Override public long read(ByteBuffer[] to, int from, int n) throws IOException {
        if (from < 0 || n < 0 || from > to.length - n) throw new IndexOutOfBoundsException();
        check(true, false);
        long all = 0;
        for (int i = from; i < from + n; i++) {
            if (!to[i].hasRemaining()) continue;
            int k = get(to[i], -1);
            if (k < 0) return all == 0 ? -1 : all;
            all += k;
            if (to[i].hasRemaining()) break;
        }
        return all;
    }
    @Override public int write(ByteBuffer from) throws IOException { check(false, true); return put(from, -1); }
    @Override public int write(ByteBuffer from, long at) throws IOException {
        if (at < 0) throw new IllegalArgumentException("Negative position");
        check(false, true);
        return put(from, at);
    }
    @Override public long write(ByteBuffer[] from, int at, int n) throws IOException {
        if (at < 0 || n < 0 || at > from.length - n) throw new IndexOutOfBoundsException();
        check(false, true);
        long all = 0;
        for (int i = at; i < at + n; i++) all += put(from[i], -1);
        return all;
    }

    @Override public long position() throws IOException { check(false, false); return append ? size() : Files.seek(fd, 0, 1); }
    @Override public FileChannel position(long at) throws IOException {
        check(false, false);
        if (at < 0) throw new IllegalArgumentException();
        if (!append) Files.seek(fd, at, 0);
        return this;
    }
    @Override public long size() throws IOException { check(false, false); long[] a = new long[10]; Files.stat(fd, a); return a[1]; }
    @Override public FileChannel truncate(long size) throws IOException {
        check(false, false);
        if (size < 0) throw new IllegalArgumentException("Negative size");
        check(false, true);
        if (size < size()) Files.truncate(fd, size);
        if (!append && position() > size) position(size);
        return this;
    }
    @Override public void force(boolean everything) throws IOException { check(false, false); Files.sync(fd); }

    @Override public long transferTo(long at, long n, WritableByteChannel to) throws IOException {
        check(false, false);
        if (!to.isOpen()) throw new ClosedChannelException();
        check(true, false);
        if (to instanceof OpenFile) ((OpenFile) to).check(false, true);
        if (at < 0 || n < 0) throw new IllegalArgumentException();
        ByteBuffer b = ByteBuffer.allocate((int) Math.min(65536, Math.max(0, Math.min(n, size() - at))));
        long done = 0;
        while (done < n && b.capacity() > 0) {
            b.clear();
            if (n - done < b.capacity()) b.limit((int) (n - done));
            if (get(b, at + done) <= 0) break;
            b.flip();
            int k = to.write(b);
            done += k;
            if (b.hasRemaining()) break;
        }
        return done;
    }
    @Override public long transferFrom(ReadableByteChannel from, long at, long n) throws IOException {
        check(false, false);
        if (!from.isOpen()) throw new ClosedChannelException();
        check(false, true);
        if (from instanceof OpenFile) ((OpenFile) from).check(true, false);
        if (at < 0 || n < 0) throw new IllegalArgumentException();
        if (at > size()) return 0;
        ByteBuffer b = ByteBuffer.allocate((int) Math.min(65536, n));
        long done = 0;
        while (done < n) {
            b.clear();
            if (n - done < b.capacity()) b.limit((int) (n - done));
            if (from.read(b) <= 0) break;
            b.flip();
            done += put(b, append ? -1 : at + done);
        }
        return done;
    }

    /** What is in the file now. Changes of a shared one reach the file when the app calls force() or closes the channel. */
    @Override public MappedByteBuffer map(MapMode mode, long at, long size) throws IOException {
        check(false, false);
        if (mode == null) throw new NullPointerException("Mode is null");
        if (at < 0) throw new IllegalArgumentException("Negative position");
        if (size < 0) throw new IllegalArgumentException("Negative size");
        if (at + size < 0) throw new IllegalArgumentException("Position + size overflow");
        if (size > Integer.MAX_VALUE) throw new IllegalArgumentException("Size exceeds Integer.MAX_VALUE");
        check(true, mode != MapMode.READ_ONLY);
        if (size() < at + size) {
            if (!writable) throw new IOException("Channel not open for writing - cannot extend file to required size");
            Files.truncate(fd, at + size);
        }
        byte[] b = new byte[(int) size];
        for (int n = 0, k; n < b.length && (k = Files.read(fd, b, n, b.length - n, at + n)) > 0; ) n += k;
        if (mode != MapMode.READ_WRITE) return new MappedByteBuffer(b, mode == MapMode.READ_ONLY, null, at);
        Files.report("FileChannel.map(READ_WRITE): changes reach the file with force() or close()");
        MappedByteBuffer m = new MappedByteBuffer(b, false, Files.dup(fd), at);
        synchronized (maps) { maps.add(m); }
        return m;
    }

    // Other programs do not come near the files of an app, so locks only have to be told from each other here.
    private static final ArrayList<Lock> locks = new ArrayList<>();
    private static final class Lock extends FileLock {
        private final long file, device;
        Lock(OpenFile f, long at, long size, boolean shared, long[] a) { super(f, at, size, shared); file = a[5]; device = a[6]; }
        @Override public boolean isValid() { synchronized (locks) { return locks.contains(this); } }
        @Override public void release() throws IOException {
            if (!channel().isOpen()) throw new ClosedChannelException();
            synchronized (locks) { locks.remove(this); }
        }
    }
    @Override public FileLock tryLock(long at, long size, boolean shared) throws IOException {
        check(shared, !shared);
        long[] a = new long[10];
        Files.stat(fd, a);
        Lock l = new Lock(this, at, size, shared, a);
        synchronized (locks) {
            for (Lock o : locks) if (o.file == l.file && o.device == l.device && o.overlaps(at, size)) throw new OverlappingFileLockException();
            locks.add(l);
        }
        return l;
    }
    @Override public FileLock lock(long at, long size, boolean shared) throws IOException { return tryLock(at, size, shared); }
}
