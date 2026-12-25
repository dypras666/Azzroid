package java.util.concurrent.locks;

import java.util.Arrays;
import java.util.Collection;
import java.util.concurrent.TimeUnit;

/** A lock that either one thread has to write or many have to read. Who has it is known to the machine: see src/threads.rs. */
public class ReentrantReadWriteLock implements ReadWriteLock, java.io.Serializable {
    private final ReadLock reader = new ReadLock(this);
    private final WriteLock writer = new WriteLock(this);

    public ReentrantReadWriteLock() { }
    public ReentrantReadWriteLock(boolean fair) { if (fair) setFair(true); }
    public ReadLock readLock() { return reader; }
    public WriteLock writeLock() { return writer; }

    private native void setFair(boolean fair);
    public final native boolean isFair();
    protected native Thread getOwner();
    public native int getReadLockCount();
    public native int getReadHoldCount();
    public native int getWriteHoldCount();
    public native boolean isWriteLocked();
    public boolean isWriteLockedByCurrentThread() { return getWriteHoldCount() > 0; }
    public final native int getQueueLength();
    /** Those who wait to write (1), to read (2) or for either (3). */
    private native Thread[] queued(int which);
    private native Thread[] waiting(Condition c);
    public final boolean hasQueuedThreads() { return getQueueLength() > 0; }
    public final boolean hasQueuedThread(Thread t) { if (t == null) throw new NullPointerException(); return getQueuedThreads().contains(t); }
    protected Collection<Thread> getQueuedThreads() { return Arrays.asList(queued(3)); }
    protected Collection<Thread> getQueuedReaderThreads() { return Arrays.asList(queued(2)); }
    protected Collection<Thread> getQueuedWriterThreads() { return Arrays.asList(queued(1)); }
    public boolean hasWaiters(Condition c) { return waiting(c).length > 0; }
    public int getWaitQueueLength(Condition c) { return waiting(c).length; }
    protected Collection<Thread> getWaitingThreads(Condition c) { return Arrays.asList(waiting(c)); }

    public String toString() { return super.toString() + "[Write locks = " + (isWriteLocked() ? getOwner() == Thread.currentThread() ? getWriteHoldCount() : 1 : 0) + ", Read locks = " + getReadLockCount() + "]"; }

    public static class ReadLock implements Lock, java.io.Serializable {
        private final ReentrantReadWriteLock lock;
        protected ReadLock(ReentrantReadWriteLock lock) { this.lock = lock; }
        public native void lock();
        public native void lockInterruptibly() throws InterruptedException;
        public native boolean tryLock();
        public native boolean tryLock(long time, TimeUnit unit) throws InterruptedException;
        public native void unlock();
        public Condition newCondition() { throw new UnsupportedOperationException(); }
        public String toString() { return super.toString() + "[Read locks = " + lock.getReadLockCount() + "]"; }
    }
    public static class WriteLock implements Lock, java.io.Serializable {
        private final ReentrantReadWriteLock lock;
        protected WriteLock(ReentrantReadWriteLock lock) { this.lock = lock; }
        public native void lock();
        public native void lockInterruptibly() throws InterruptedException;
        public native boolean tryLock();
        public native boolean tryLock(long time, TimeUnit unit) throws InterruptedException;
        public native void unlock();
        public Condition newCondition() { return new azz.Condition(lock); }
        public boolean isHeldByCurrentThread() { return lock.isWriteLockedByCurrentThread(); }
        public int getHoldCount() { return lock.getWriteHoldCount(); }
        public String toString() { Thread t = lock.getOwner(); return super.toString() + (t == null ? "[Unlocked]" : "[Locked by thread " + t.getName() + "]"); }
    }
}
