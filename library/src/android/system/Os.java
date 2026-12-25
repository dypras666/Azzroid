package android.system;

import azz.Fd;
import azz.Files;
import azz.Net;
import java.io.File;
import java.io.FileDescriptor;
import java.io.IOException;
import java.nio.ByteBuffer;

/** The system's own calls, as far as they are about files. What is not here says so when an app calls it. */
public final class Os {
    private Os() { }

    private static ErrnoException why(String call, IOException e) {
        for (Throwable t = e; t != null; t = t.getCause()) if (t instanceof ErrnoException) return new ErrnoException(call, ((ErrnoException) t).errno, e);
        return new ErrnoException(call, OsConstants.EIO, e);
    }
    private static void open(FileDescriptor f, String call) throws ErrnoException { if (f == null || !f.valid()) throw new ErrnoException(call, OsConstants.EBADF); }
    private static void check(int error, String call) throws ErrnoException { if (error != 0) throw new ErrnoException(call, error); }
    private static String path(String p) { if (p == null) throw new NullPointerException("path == null"); return p.isEmpty() ? p : new File(p).getAbsolutePath(); }
    private static void range(byte[] b, int from, int n) { if ((from | n) < 0 || from > b.length || b.length - from < n) throw new ArrayIndexOutOfBoundsException("length=" + b.length + "; regionStart=" + from + "; regionLength=" + n); }

    public static FileDescriptor open(String path, int flags, int mode) throws ErrnoException {
        int way = flags & OsConstants.O_ACCMODE, how = way == OsConstants.O_RDONLY ? Files.READ : way == OsConstants.O_WRONLY ? Files.WRITE : Files.READ | Files.WRITE;
        if ((flags & OsConstants.O_APPEND) != 0) how |= Files.APPEND;
        if ((flags & OsConstants.O_CREAT) != 0) how |= (flags & OsConstants.O_EXCL) != 0 ? Files.NEW : Files.CREATE;
        if ((flags & OsConstants.O_TRUNC) != 0) how |= Files.TRUNCATE;
        if ((flags & OsConstants.O_SYNC) == OsConstants.O_SYNC) how |= Files.SYNC;
        return Files.open(path(path), how);
    }
    public static void close(FileDescriptor f) throws ErrnoException { open(f, "close"); Fd.close(f); }
    public static FileDescriptor dup(FileDescriptor f) throws ErrnoException { open(f, "dup"); try { return Files.dup(f); } catch (IOException e) { throw why("dup", e); } }
    public static FileDescriptor[] pipe() throws ErrnoException { try { return Files.pipe(false); } catch (IOException e) { throw why("pipe", e); } }

    /** 0 is the end here, not -1. */
    private static int read(FileDescriptor f, byte[] b, int from, int n, long at, String call) throws ErrnoException {
        open(f, call); range(b, from, n);
        if (n == 0) return 0;
        try { return Math.max(0, Files.read(f, b, from, n, at)); } catch (IOException e) { throw why(call, e); }
    }
    private static int write(FileDescriptor f, byte[] b, int from, int n, long at, String call) throws ErrnoException {
        open(f, call); range(b, from, n);
        try { return n == 0 ? 0 : Files.write(f, b, from, n, at); } catch (IOException e) { throw why(call, e); }
    }
    private static int read(FileDescriptor f, ByteBuffer b, long at, String call) throws ErrnoException {
        byte[] t = new byte[Math.min(b.remaining(), 1 << 16)];
        int n = read(f, t, 0, t.length, at, call);
        b.put(t, 0, n);
        return n;
    }
    private static int write(FileDescriptor f, ByteBuffer b, long at, String call) throws ErrnoException {
        byte[] t = new byte[Math.min(b.remaining(), 1 << 16)];
        b.duplicate().get(t);
        int n = write(f, t, 0, t.length, at, call);
        b.position(b.position() + n);
        return n;
    }
    public static int read(FileDescriptor f, byte[] b, int from, int n) throws ErrnoException { return read(f, b, from, n, -1, "read"); }
    public static int read(FileDescriptor f, ByteBuffer b) throws ErrnoException { return read(f, b, -1, "read"); }
    public static int pread(FileDescriptor f, byte[] b, int from, int n, long at) throws ErrnoException { place(at, "pread"); return read(f, b, from, n, at, "pread"); }
    public static int pread(FileDescriptor f, ByteBuffer b, long at) throws ErrnoException { place(at, "pread"); return read(f, b, at, "pread"); }
    public static int write(FileDescriptor f, byte[] b, int from, int n) throws ErrnoException { return write(f, b, from, n, -1, "write"); }
    public static int write(FileDescriptor f, ByteBuffer b) throws ErrnoException { return write(f, b, -1, "write"); }
    public static int pwrite(FileDescriptor f, byte[] b, int from, int n, long at) throws ErrnoException { place(at, "pwrite"); return write(f, b, from, n, at, "pwrite"); }
    public static int pwrite(FileDescriptor f, ByteBuffer b, long at) throws ErrnoException { place(at, "pwrite"); return write(f, b, at, "pwrite"); }
    private static void place(long at, String call) throws ErrnoException { if (at < 0) throw new ErrnoException(call, OsConstants.EINVAL); }

    public static long lseek(FileDescriptor f, long at, int whence) throws ErrnoException {
        open(f, "lseek");
        if (whence < 0 || whence > 2) throw new ErrnoException("lseek", OsConstants.EINVAL);
        try { return Files.seek(f, at, whence); } catch (IOException e) { throw why("lseek", e); }
    }
    public static void ftruncate(FileDescriptor f, long size) throws ErrnoException { open(f, "ftruncate"); try { Files.truncate(f, size); } catch (IOException e) { throw why("ftruncate", e); } }
    public static void fsync(FileDescriptor f) throws ErrnoException { open(f, "fsync"); try { Files.sync(f); } catch (IOException e) { throw why("fsync", e); } }
    public static void fdatasync(FileDescriptor f) throws ErrnoException { open(f, "fdatasync"); try { Files.sync(f); } catch (IOException e) { throw why("fdatasync", e); } }

    private static StructTimespec time(long ns) { return new StructTimespec(Math.floorDiv(ns, 1_000_000_000L), Math.floorMod(ns, 1_000_000_000L)); }
    private static StructStat known(long[] s) { return new StructStat(s[6], s[5], (int) s[0], s[7], (int) s[8], (int) s[9], 0, s[1], time(s[3]), time(s[2]), time(s[2]), 4096, (s[1] + 511) / 512); }
    public static StructStat stat(String path) throws ErrnoException { long[] s = new long[10]; check(Files.stat(path(path), s), "stat"); return known(s); }
    public static StructStat fstat(FileDescriptor f) throws ErrnoException { open(f, "fstat"); long[] s = new long[10]; try { Files.stat(f, s); } catch (IOException e) { throw why("fstat", e); } return known(s); }
    public static boolean access(String path, int mode) throws ErrnoException { check(Files.access(path(path), mode), "access"); return true; }
    public static void mkdir(String path, int mode) throws ErrnoException { check(Files.mkdir(path(path)), "mkdir"); }
    public static void remove(String path) throws ErrnoException { check(Files.remove(path(path)), "remove"); }
    public static void rename(String from, String to) throws ErrnoException { check(Files.rename(path(from), path(to)), "rename"); }
    public static void chmod(String path, int mode) throws ErrnoException { check(Files.chmod(path(path), mode), "chmod"); }

    public static String strerror(int errno) { return Net.error(errno, false); }
    public static String getenv(String name) { if (name == null) throw new NullPointerException("name == null"); return System.getenv(name); }
    public static int getpid() { return android.os.Process.myPid(); }
    public static int gettid() { return android.os.Process.myTid(); }
    public static int getuid() { return android.os.Process.myUid(); }
    public static int geteuid() { return getuid(); }
    public static int getgid() { return getuid(); }
    public static int getegid() { return getuid(); }
    public static long sysconf(int name) {
        if (name == OsConstants._SC_PAGESIZE || name == OsConstants._SC_PAGE_SIZE) return 4096;
        if (name == OsConstants._SC_NPROCESSORS_CONF || name == OsConstants._SC_NPROCESSORS_ONLN) return Runtime.getRuntime().availableProcessors();
        if (name == OsConstants._SC_CLK_TCK) return 100;
        return -1;
    }
}
