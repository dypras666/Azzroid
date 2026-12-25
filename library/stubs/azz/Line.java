package azz;

/**
 * Where threads wait for something that happens to an object of Java; carried out by src/rt/conc.rs.
 *
 * A thread hands over to another one only where it calls something, jumps backwards or waits. So in the classes of
 * java.util.concurrent a few lines with nothing but fields, arrays and tests need no lock: nobody can come in between.
 * They are marked "at once". What a loop leaves behind after every round has to be in order, too.
 *
 * The object has a field `int $ticks`, which counts what has happened to it; no class of an app has a field of that name. Whoever wants to wait looks at the state and at
 * `$ticks` at once, and nothing gets lost: if it has another number than `ticks` when he comes to wait, he does not wait.
 */
public final class Line {
    /** Wait until somebody tells `at`, at most so many nanoseconds, or for ever if that is negative. False when the time is over. */
    public static native boolean await(Object at, int ticks, long nanos) throws InterruptedException;
    /** The same for those who cannot be interrupted. */
    public static native boolean awaitDeaf(Object at, int ticks, long nanos);
    /** Let the first of those who wait go on. That is his turn: he does not lose it by being interrupted. */
    public static native void tell(Object at);
    public static native void tellAll(Object at);
    /** How many wait. */
    public static native int length(Object at);
    /** An exception that a blocking method throws first of all. */
    public static native void check() throws InterruptedException;
    /** Nobody has caught this. The app ends. */
    public static native void stop(Throwable e);
}
