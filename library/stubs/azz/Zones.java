package azz;

/** Time zones; carried out by src/rt/zones.rs. */
public final class Zones {
    public static native String[] names();
    /** The zone that this computer is in. */
    public static native String own();
    /** The number of a zone, or -1. */
    public static native int find(String name);
    /** Milliseconds that standard time is ahead of UTC at a moment, in the upper half, and what summer time adds in the lower. */
    public static native long at(int zone, long ms);
    /** The next change after a moment, or Long.MAX_VALUE. */
    public static native long next(int zone, long ms);
    /** The last change up to a moment, or Long.MIN_VALUE. */
    public static native long last(int zone, long ms);
    /** Standard time as it is now, and what summer time adds to it in the years to come. */
    public static native int raw(int zone);
    public static native int savings(int zone);
}
