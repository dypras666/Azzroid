package azz;

import java.io.UTFDataFormatException;
import java.util.regex.Pattern;

/** Characters to bytes and back, in bulk, and what readers and Scanner look for; carried out by src/rt/charset.rs. */
public final class Text {
    /** What decode and encode say: everything is used, or there is no room for more. Otherwise n * 4 + BAD or UNKNOWN for n units that are wrong or that the charset does not have. */
    public static final int USED = 0, FULL = 1, BAD = 2, UNKNOWN = 3;
    /**
     * Decodes b[s[0] .. end) into c[s[1] .. to) and moves both on. s[2] is the number of the charset, which changes when a byte order mark
     * says more. With `fix` U+FFFD stands for what is wrong. A character whose end is still missing stays in b.
     */
    public static native int decode(int[] s, byte[] b, int end, char[] c, int to, boolean fix);
    /** The other way round, from a char[], String or StringBuilder. With `fix` "?" or the like stands for what the charset does not have. */
    public static native int encode(int[] s, Object text, int end, byte[] b, int to, boolean fix);
    /** The number of a charset, -1 if none has this name. */
    public static native int charset(String name);
    /** Its names with spaces between them, the proper one first; null after the last charset. */
    public static native String names(int charset);
    /** What scan looks for: a line feed or carriage return, any line end of Unicode, white space, anything else than white space. */
    public static final int LINE = 0, ANY_LINE = 1, SPACE = 2, WORD = 3;
    /** Where the first of these is in c[from .. to), or `to`. */
    public static native int scan(int what, char[] c, int from, int to);
    /** For find: the pattern has to match all of c[from .. to), and sees only that; the groups are wanted, too; more text may come; the match has to begin at `from`; and see find. */
    public static final int ALL = 1, GROUPS = 2, MORE = 4, HERE = 8, SURE = 16;
    /**
     * Where the pattern matches at or behind `from`, with a view of c[0 .. to): the two ends of the match and those of the groups; null
     * if it does not. With MORE an empty array if the match touches the end and could be another one with one character more.
     * With SURE there is one number more: 1 if there may be no match any more when more text comes.
     */
    public static native int[] find(Pattern p, char[] c, int from, int to, int how);
    /** The kinds of number. */
    public static final int INTEGER = 0, DECIMAL = 1, FLOAT = 2;
    /** The number that c[from .. to) is for a Scanner, in Java's own form: without group separators, with a full stop. Null if it is none. */
    public static native String number(int kind, char[] c, int from, int to, int radix, char point, char group);
    /** What writeUTF writes, with the length in front. */
    public static native byte[] modified(String s) throws UTFDataFormatException;
    /** What readUTF makes of the first n bytes. */
    public static native String modified(byte[] b, int n) throws UTFDataFormatException;
    /** The low byte of each character. */
    public static native byte[] low(String s);
    /** Writes to this program's own error output. */
    public static native void console(byte[] b, int from, int n);
}
