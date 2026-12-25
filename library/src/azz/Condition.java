package azz;

import java.util.Date;
import java.util.concurrent.TimeUnit;

/** A condition of a ReentrantLock or of the write lock of a ReentrantReadWriteLock; carried out by src/rt/conc.rs. */
public final class Condition implements java.util.concurrent.locks.Condition, java.io.Serializable {
    /** What has the lock. */
    private final Object lock;
    public Condition(Object lock) { this.lock = lock; }

    public native void await() throws InterruptedException;
    public native void awaitUninterruptibly();
    public native long awaitNanos(long nanos) throws InterruptedException;
    public native boolean await(long time, TimeUnit unit) throws InterruptedException;
    public boolean awaitUntil(Date deadline) throws InterruptedException { return until(deadline.getTime()); }
    private native boolean until(long time) throws InterruptedException;
    public native void signal();
    public native void signalAll();
}
