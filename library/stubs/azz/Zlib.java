package azz;

import java.io.FileDescriptor;
import java.io.IOException;
import java.util.zip.DataFormatException;

/** Compression, checksums and the directories of ZIP files; carried out by src/rt/zlib.rs, which keeps what it knows with the object z. */
public final class Zlib {
    public static native int crc32(int sum, byte[] b, int from, int n);
    public static native int crc32c(int sum, byte[] b, int from, int n);
    public static native int adler32(int sum, byte[] b, int from, int n);

    /** Make z an Inflater or a Deflater. */
    public static native void inflater(Object z, boolean raw);
    public static native void deflater(Object z, int level, boolean raw);
    public static native void level(Object z, int level, int strategy);
    /** The input is this part of the array that comes with the next calls. */
    public static native void input(Object z, int from, int to);
    public static native int inflate(Object z, byte[] in, byte[] out, int from, int n) throws DataFormatException;
    public static native int deflate(Object z, byte[] in, byte[] out, int from, int n, int flush);
    public static native void finish(Object z);
    public static native void dictionary(Object z, byte[] b, int from, int n);
    /** What tell() is asked for: how much input is left, is it at its end (1), is a dictionary missing (1), the sum, all that came in and went out. */
    public static final int LEFT = 0, OVER = 1, WANTS = 2, SUM = 3, IN = 4, OUT = 5;
    public static native long tell(Object z, int what);
    public static native void reset(Object z);
    public static native void end(Object z);

    /** Read the directory of a ZIP file and keep it with z. How many entries there are. */
    public static native int index(Object z, FileDescriptor f) throws IOException;
    /** The number of an entry, or -1. */
    public static native int find(Object z, byte[] name);
    /** Flags, method, time, sum, size in the file, real size, place in the file. */
    public static native void facts(Object z, int entry, long[] to);
    public static final int NAME = 0, EXTRA = 1, COMMENT = 2;
    /** Null if there is none. Entry -1 is the file itself. */
    public static native byte[] part(Object z, int entry, int what);
    /** Time as it is in ZIP files, or -1 if the year is not possible there. */
    public static native long toDos(long ms);
    public static native long fromDos(long time);
}
