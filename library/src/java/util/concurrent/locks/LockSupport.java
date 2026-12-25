package java.util.concurrent.locks;

/** Let a thread wait, and let another go on. */
public final class LockSupport {
    private LockSupport() { }
    public static native void park();
    public static native void park(Object blocker);
    public static native void parkNanos(long nanos);
    public static native void parkNanos(Object blocker, long nanos);
    public static native void parkUntil(long deadline);
    public static native void parkUntil(Object blocker, long deadline);
    public static native void unpark(Thread t);
    public static native Object getBlocker(Thread t);
    public static native void setCurrentBlocker(Object blocker);
}
