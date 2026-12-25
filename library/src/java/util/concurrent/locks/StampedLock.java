package java.util.concurrent.locks;

import azz.Line;
import java.util.concurrent.TimeUnit;

/**
 * A lock for reading and writing that is not reentrant, with a third way: read without a lock and ask afterwards whether
 * somebody has written meanwhile. "At once" is explained in azz.Line.
 */
public class StampedLock implements java.io.Serializable {
    // The state and the stamps: a version above, one bit for the writer, and below how many read.
    private static final long WRITER = 128, READERS = 127, MOST = 126;
    private long state = 256;
    /** Readers that do not fit into the state; writers that wait: new readers let them go first. */
    private int more, writers, $ticks;
    private ReadView reader;
    private WriteView writer;
    private BothView both;

    public StampedLock() { }

    // At once, all of these.
    private long write() { return (state & (WRITER | READERS)) == 0 ? state += WRITER : 0; }
    private long read(boolean now) { if ((state & WRITER) != 0 || writers > 0 && !now) return 0; if ((state & READERS) < MOST) return ++state; more++; return state; }
    /** The writer goes. `any`: whatever his stamp was. */
    private boolean written(long stamp, boolean any) {
        if ((state & WRITER) == 0 || !any && state != stamp) return false;
        if ((state += WRITER) == 0) state = 256;
        $ticks++;
        return true;
    }
    private boolean gone(long stamp, boolean any) {
        if ((state & READERS) == 0 || !any && ((stamp & READERS) == 0 || (stamp & ~READERS) != (state & ~READERS))) return false;
        if (more > 0) more--; else state--;
        $ticks++;
        return true;
    }

    private long wait(boolean write, boolean deaf, boolean timed, long nanos) throws InterruptedException {
        if (!deaf) Line.check();
        long s = write ? write() : read(false);
        if (s != 0 || timed && nanos <= 0) return s;
        long end = timed ? System.nanoTime() + nanos : 0;
        if (write) writers++;
        try {
            for (;;) {
                int t = $ticks;
                s = write ? write() : read(false);
                if (s != 0) return s;
                long left = timed ? end - System.nanoTime() : -1;
                if (timed && left <= 0) return 0;
                if (deaf) Line.awaitDeaf(this, t, left); else Line.await(this, t, left);
            }
        } finally { if (write) { writers--; $ticks++; if (s == 0) Line.tellAll(this); } }
    }
    private long waitDeaf(boolean write) { try { return wait(write, true, false, 0); } catch (InterruptedException e) { throw new AssertionError(e); } }

    public long writeLock() { return waitDeaf(true); }
    public long tryWriteLock() { return write(); }
    public long tryWriteLock(long time, TimeUnit unit) throws InterruptedException { return wait(true, false, true, unit.toNanos(time)); }
    public long writeLockInterruptibly() throws InterruptedException { return wait(true, false, false, 0); }
    public long readLock() { return waitDeaf(false); }
    public long tryReadLock() { return read(true); }
    public long tryReadLock(long time, TimeUnit unit) throws InterruptedException { return wait(false, false, true, unit.toNanos(time)); }
    public long readLockInterruptibly() throws InterruptedException { return wait(false, false, false, 0); }
    public long tryOptimisticRead() { return (state & WRITER) == 0 ? state & ~READERS : 0; }
    public boolean validate(long stamp) { return (stamp & ~READERS) == (state & ~READERS); }

    private boolean told(boolean ok) { if (ok) Line.tellAll(this); return ok; }
    private static void need(boolean ok) { if (!ok) throw new IllegalMonitorStateException(); }
    public void unlockWrite(long stamp) { need(told(written(stamp, false))); }
    public void unlockRead(long stamp) { need(told(gone(stamp, false))); }
    public void unlock(long stamp) { if ((stamp & WRITER) != 0) unlockWrite(stamp); else unlockRead(stamp); }
    public boolean tryUnlockWrite() { return told(written(0, true)); }
    public boolean tryUnlockRead() { return told(gone(0, true)); }

    // At once, but for telling others at the end.
    public long tryConvertToWriteLock(long stamp) {
        long s = state, a = stamp & (WRITER | READERS);
        if ((stamp & ~READERS) != (s & ~READERS)) return 0;
        if ((s & (WRITER | READERS)) == 0) return a == 0 ? state += WRITER : 0;
        if (a == WRITER) return s == stamp ? s : 0;
        return a != 0 && (s & READERS) == 1 && more == 0 ? state = s - 1 + WRITER : 0;
    }
    public long tryConvertToReadLock(long stamp) {
        long a = stamp & (WRITER | READERS);
        if ((stamp & ~READERS) != (state & ~READERS)) return 0;
        if (a == 0) { if ((state & READERS) < MOST) return ++state; more++; return state; }
        if (a != WRITER) return (state & READERS) != 0 ? stamp : 0;
        if (!written(stamp, false)) return 0;
        long s = ++state;
        Line.tellAll(this);
        return s;
    }
    public long tryConvertToOptimisticRead(long stamp) {
        long a = stamp & (WRITER | READERS);
        if ((stamp & ~READERS) != (state & ~READERS)) return 0;
        if (a == 0) return stamp;
        if (!(a == WRITER ? written(stamp, false) : gone(stamp, false))) return 0;
        long s = state & ~READERS;
        Line.tellAll(this);
        return s;
    }

    public boolean isWriteLocked() { return (state & WRITER) != 0; }
    public boolean isReadLocked() { return (state & READERS) != 0; }
    public int getReadLockCount() { return (int) (state & READERS) + more; }
    public static boolean isWriteLockStamp(long stamp) { return (stamp & (WRITER | READERS)) == WRITER; }
    public static boolean isReadLockStamp(long stamp) { return (stamp & READERS) != 0; }
    public static boolean isLockStamp(long stamp) { return (stamp & (WRITER | READERS)) != 0; }
    public static boolean isOptimisticReadStamp(long stamp) { return (stamp & (WRITER | READERS)) == 0 && stamp != 0; }
    public String toString() { return super.toString() + (isWriteLocked() ? "[Write-locked]" : isReadLocked() ? "[Read-locks:" + getReadLockCount() + "]" : "[Unlocked]"); }

    public Lock asReadLock() { ReadView v = reader; return v != null ? v : (reader = new ReadView()); }
    public Lock asWriteLock() { WriteView v = writer; return v != null ? v : (writer = new WriteView()); }
    public ReadWriteLock asReadWriteLock() { BothView v = both; return v != null ? v : (both = new BothView()); }
    private final class ReadView implements Lock {
        public void lock() { readLock(); }
        public void lockInterruptibly() throws InterruptedException { readLockInterruptibly(); }
        public boolean tryLock() { return tryReadLock() != 0; }
        public boolean tryLock(long time, TimeUnit unit) throws InterruptedException { return tryReadLock(time, unit) != 0; }
        public void unlock() { need(tryUnlockRead()); }
        public Condition newCondition() { throw new UnsupportedOperationException(); }
    }
    private final class WriteView implements Lock {
        public void lock() { writeLock(); }
        public void lockInterruptibly() throws InterruptedException { writeLockInterruptibly(); }
        public boolean tryLock() { return tryWriteLock() != 0; }
        public boolean tryLock(long time, TimeUnit unit) throws InterruptedException { return tryWriteLock(time, unit) != 0; }
        public void unlock() { need(tryUnlockWrite()); }
        public Condition newCondition() { throw new UnsupportedOperationException(); }
    }
    private final class BothView implements ReadWriteLock {
        public Lock readLock() { return asReadLock(); }
        public Lock writeLock() { return asWriteLock(); }
    }
}
