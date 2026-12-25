package java.util.concurrent;

import java.util.Arrays;
import java.util.Collection;

/** A number of permits that threads take and give back. The native methods are in src/rt/conc.rs. */
public class Semaphore implements java.io.Serializable {
    /** The machine knows these two by their places. */
    private int count;
    private final boolean fair;
    public Semaphore(int permits) { this(permits, false); }
    public Semaphore(int permits, boolean fair) { count = permits; this.fair = fair; }

    private native void take(int n, boolean deaf);
    private native boolean takeNow(int n);
    private native boolean takeWithin(int n, long nanos);
    private native void give(int n);
    private native Thread[] queued();
    private static int some(int n) { if (n < 0) throw new IllegalArgumentException(); return n; }

    public void acquire() throws InterruptedException { take(1, false); }
    public void acquire(int n) throws InterruptedException { take(some(n), false); }
    public void acquireUninterruptibly() { take(1, true); }
    public void acquireUninterruptibly(int n) { take(some(n), true); }
    public boolean tryAcquire() { return takeNow(1); }
    public boolean tryAcquire(int n) { return takeNow(some(n)); }
    public boolean tryAcquire(long time, TimeUnit unit) throws InterruptedException { return takeWithin(1, unit.toNanos(time)); }
    public boolean tryAcquire(int n, long time, TimeUnit unit) throws InterruptedException { return takeWithin(some(n), unit.toNanos(time)); }
    public void release() { give(1); }
    public void release(int n) { give(some(n)); }
    public int availablePermits() { return count; }
    public int drainPermits() { int n = count; count = 0; return n; }
    protected void reducePermits(int n) { some(n); int left = count - n; if (left > count) throw new Error("Permit count underflow"); count = left; }
    public boolean isFair() { return fair; }
    public final boolean hasQueuedThreads() { return queued().length > 0; }
    public final int getQueueLength() { return queued().length; }
    protected Collection<Thread> getQueuedThreads() { return Arrays.asList(queued()); }
    public String toString() { return super.toString() + "[Permits = " + count + "]"; }
}
