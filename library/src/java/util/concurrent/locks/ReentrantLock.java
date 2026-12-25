package java.util.concurrent.locks;

import java.util.Arrays;
import java.util.Collection;
import java.util.concurrent.TimeUnit;

/** A lock that a thread may take several times. Who has it and who waits is known to the machine: see src/threads.rs. */
public class ReentrantLock implements Lock, java.io.Serializable {
    public ReentrantLock() { }
    public ReentrantLock(boolean fair) { if (fair) setFair(true); }

    private native void setFair(boolean fair);
    public native void lock();
    public native void lockInterruptibly() throws InterruptedException;
    public native boolean tryLock();
    public native boolean tryLock(long time, TimeUnit unit) throws InterruptedException;
    public native void unlock();
    public Condition newCondition() { return new azz.Condition(this); }

    public native int getHoldCount();
    public native boolean isHeldByCurrentThread();
    public native boolean isLocked();
    public final native boolean isFair();
    protected native Thread getOwner();
    public final native int getQueueLength();
    private native Thread[] queued();
    private native Thread[] waiting(Condition c);
    public final boolean hasQueuedThreads() { return getQueueLength() > 0; }
    public final boolean hasQueuedThread(Thread t) { if (t == null) throw new NullPointerException(); return getQueuedThreads().contains(t); }
    protected Collection<Thread> getQueuedThreads() { return Arrays.asList(queued()); }
    public boolean hasWaiters(Condition c) { return waiting(c).length > 0; }
    public int getWaitQueueLength(Condition c) { return waiting(c).length; }
    protected Collection<Thread> getWaitingThreads(Condition c) { return Arrays.asList(waiting(c)); }

    public String toString() { Thread t = getOwner(); return super.toString() + (t == null ? "[Unlocked]" : "[Locked by thread " + t.getName() + "]"); }
}
