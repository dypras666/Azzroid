package azz;

import java.util.regex.PatternSyntaxException;

/** Regular expressions; carried out by src/rt/patterns.rs. */
public final class Regex {
    /** Something that stands for the pattern in the other calls. */
    public static native Object compile(String pattern, int flags) throws PatternSyntaxException;
    /** The flags, with those that the pattern itself sets for all of it. */
    public static native int flags(Object re);
    public static native int groups(Object re);
    /** The name and the number of each group that has a name, in turns. */
    public static native Object[] names(Object re);

    public static final int FIND = 0, HERE = 1, WHOLE = 2;
    /** Anchors match at the ends of the region; look-around and word boundaries see what is behind them. */
    public static final int ANCHORING = 1, TRANSPARENT = 2;
    public static final int FOUND = 1, HIT_END = 2, REQUIRE_END = 4;
    /** Look at text[from .. to), beginning at `at`. `previous` is where the last match has ended. `groups` gets the two ends of the match and of every group, or -1. */
    public static native int match(Object re, String text, int how, int at, int from, int to, int previous, int bounds, int[] groups);
    public static native String[] split(Object re, String text, int limit);
}
