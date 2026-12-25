package java.util.concurrent.locks;

import java.util.Collection;

/** A base for locks and the like, whose state is a long. Classes built on it say what the state means. */
public abstract class AbstractQueuedLongSynchronizer extends Waiters {
    private volatile long state;
    protected AbstractQueuedLongSynchronizer() { }

    protected final long getState() { return state; }
    protected final void setState(long s) { state = s; }
    protected final boolean compareAndSetState(long expect, long update) { if (state != expect) return false; state = update; return true; }

    protected boolean tryAcquire(long arg) { throw new UnsupportedOperationException(); }
    protected boolean tryRelease(long arg) { throw new UnsupportedOperationException(); }
    protected long tryAcquireShared(long arg) { throw new UnsupportedOperationException(); }
    protected boolean tryReleaseShared(long arg) { throw new UnsupportedOperationException(); }
    protected boolean isHeldExclusively() { throw new UnsupportedOperationException(); }

    final long attempt(long arg, boolean shared) { return shared ? tryAcquireShared(arg) : tryAcquire(arg) ? 0 : -1; }
    final boolean free(long arg) { return tryRelease(arg); }
    final boolean mine() { return isHeldExclusively(); }
    final long now() { return state; }

    public final void acquire(long arg) { takeDeaf(arg, false); }
    public final void acquireInterruptibly(long arg) throws InterruptedException { take(arg, false, false, false, 0); }
    public final boolean tryAcquireNanos(long arg, long nanos) throws InterruptedException { return take(arg, false, false, true, nanos); }
    public final boolean release(long arg) { return give(arg); }
    public final void acquireShared(long arg) { takeDeaf(arg, true); }
    public final void acquireSharedInterruptibly(long arg) throws InterruptedException { take(arg, true, false, false, 0); }
    public final boolean tryAcquireSharedNanos(long arg, long nanos) throws InterruptedException { return take(arg, true, false, true, nanos); }
    public final boolean releaseShared(long arg) { return gave(tryReleaseShared(arg)); }

    public final boolean owns(ConditionObject c) { return c.of() == this; }
    public final boolean hasWaiters(ConditionObject c) { return own(c).hasWaiters(); }
    public final int getWaitQueueLength(ConditionObject c) { return own(c).getWaitQueueLength(); }
    public final Collection<Thread> getWaitingThreads(ConditionObject c) { return own(c).getWaitingThreads(); }

    public class ConditionObject extends Cond { public ConditionObject() { } }
}
