package azz;

import android.system.ErrnoException;
import java.io.FileDescriptor;
import java.io.IOException;

/**
 * Files as the machine has them; carried out by src/rt/files.rs. Paths are whole ones, as the app sees them: what lies outside
 * of its own folders is not there. Where an int says how it went, 0 is good and all else the number of the error on Linux.
 */
public final class Files {
    /** What to open a file for. */
    public static final int READ = 1, WRITE = 2, APPEND = 4, CREATE = 8, NEW = 16, TRUNCATE = 32, SYNC = 64, DSYNC = 128;
    public static native FileDescriptor open(String path, int how) throws ErrnoException;
    /** How many bytes came, or -1 at the end. `at` is a place in the file, or -1 for where it is, which then moves on. */
    public static native int read(FileDescriptor f, byte[] b, int from, int n, long at) throws IOException;
    /** How many bytes were taken: maybe not all by a pipe. */
    public static native int write(FileDescriptor f, byte[] b, int from, int n, long at) throws IOException;
    /** Go to a place counted from the beginning (0), from here (1) or from the end (2). Returns where that is. */
    public static native long seek(FileDescriptor f, long at, int from) throws IOException;
    public static native int available(FileDescriptor f) throws IOException;
    public static native void truncate(FileDescriptor f, long size) throws IOException;
    public static native void sync(FileDescriptor f) throws IOException;
    public static native FileDescriptor dup(FileDescriptor f) throws IOException;
    /** Out of the first comes what is written into the second, and the other way round, too, if it is to go both ways. */
    public static native FileDescriptor[] pipe(boolean both) throws IOException;

    /** Kind and rights, size, times of the last change, the last use and the beginning in nanoseconds, number, device, names, owner, group. */
    public static native int stat(String path, long[] to);
    public static native void stat(FileDescriptor f, long[] to) throws IOException;
    /** May it be read (4), written (2), run or entered (1), or is it just there (0)? */
    public static native int access(String path, int how);
    public static native String[] list(String path) throws ErrnoException;
    public static native int mkdir(String path);
    /** A file or an empty folder. */
    public static native int remove(String path);
    public static native int rename(String from, String to);
    public static native int chmod(String path, int mode);
    /** Set the times of the last use and the last change, in nanoseconds. Long.MIN_VALUE leaves one as it is. */
    public static native int touch(String path, long used, long changed);
    /** The size of the disk that this is on, what is free, and what is free for the app; null if there is no such file. */
    public static native long[] space(String path);
    /** The one name of a place that has no "." and "..". */
    public static native String canonical(String path);
    /** Say that something is not supported, as the machine does for missing methods. */
    public static native void report(String what);
}
