package azz;

/** What the readers of XML and JSON look for in runs of characters; carried out by src/rt/xml.rs. */
public final class Scan {
    /** Where the first character of a set is in b[from .. to), or `to`. The set has a bit for each of the characters 0 to 63 (lo) and 64 to 127 (hi), and all others or none of them. */
    public static native int find(char[] b, int from, int to, long lo, long hi, boolean others);
    public static native int find(String s, int from, int to, long lo, long hi, boolean others);
    /** b[from .. to) as a String. */
    public static native String text(char[] b, int from, int to);
    /** The slot of the name b[from .. to) in a table whose length is a power of two; ~slot if it was put there just now, maybe in place of another one. */
    public static native int name(char[] b, int from, int to, String[] table);
    /** Whether b[from .. to) starts with s. */
    public static native boolean starts(char[] b, int from, int to, String s);
    /** Makes the line ends \r\n and \r of b[from .. to) to \n and returns the new end. With `strict` it stops at a character that XML does not have, and returns ~index of it. */
    public static native int settle(char[] b, int from, int to, boolean strict);
    /** The number of line feeds in b[from .. to) << 32 | the number of characters behind the last one. */
    public static native long lines(char[] b, int from, int to);
}
