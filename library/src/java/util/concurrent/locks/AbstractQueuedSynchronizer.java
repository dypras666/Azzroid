package java.util.concurrent.locks;

import java.util.Collection;

/** A base for locks and the like, whose state is an int. Classes built on it say what the state means. */
public abstract class AbstractQueuedSynchronizer extends Waiters {
    private volatile int state;
    protected AbstractQueuedSynchronizer() { }

    protected final int getState() { return state; }
    protected final void setState(int s) { state = s; }
    protected final boolean compareAndSetState(int expect, int update) { if (state != expect) return false; state = update; return true; }

    protected boolean tryAcquire(int arg) { throw new UnsupportedOperationException(); }
    protected boolean tryRelease(int arg) { throw new UnsupportedOperationException(); }
    protected int tryAcquireShared(int arg) { throw new UnsupportedOperationException(); }
    protected boolean tryReleaseShared(int arg) { throw new UnsupportedOperationException(); }
    protected boolean isHeldExclusively() { throw new UnsupportedOperationException(); }

    final long attempt(long arg, boolean shared) { return shared ? tryAcquireShared((int) arg) : tryAcquire((int) arg) ? 0 : -1; }
    final boolean free(long arg) { return tryRelease((int) arg); }
    final boolean mine() { return isHeldExclusively(); }
    final long now() { return state; }

    public final void acquire(int arg) { takeDeaf(arg, false); }
    public final void acquireInterruptibly(int arg) throws InterruptedException { take(arg, false, false, false, 0); }
    public final boolean tryAcquireNanos(int arg, long nanos) throws InterruptedException { return take(arg, false, false, true, nanos); }
    public final boolean release(int arg) { return give(arg); }
    public final void acquireShared(int arg) { takeDeaf(arg, true); }
    public final void acquireSharedInterruptibly(int arg) throws InterruptedException { take(arg, true, false, false, 0); }
    public final boolean tryAcquireSharedNanos(int arg, long nanos) throws InterruptedException { return take(arg, true, false, true, nanos); }
    public final boolean releaseShared(int arg) { return gave(tryReleaseShared(arg)); }

    public final boolean owns(ConditionObject c) { return c.of() == this; }
    public final boolean hasWaiters(ConditionObject c) { return own(c).hasWaiters(); }
    public final int getWaitQueueLength(ConditionObject c) { return own(c).getWaitQueueLength(); }
    public final Collection<Thread> getWaitingThreads(ConditionObject c) { return own(c).getWaitingThreads(); }

    public class ConditionObject extends Cond { public ConditionObject() { } }
}
