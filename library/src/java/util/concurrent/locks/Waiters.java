package java.util.concurrent.locks;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * What AbstractQueuedSynchronizer and AbstractQueuedLongSynchronizer have in common: the line of the threads that wait, and
 * conditions. Only the first in the line tries to get what it wants. "At once" is explained in azz.Line.
 */
abstract class Waiters extends AbstractOwnableSynchronizer {
    private static final class Node {
        final Thread thread = Thread.currentThread();
        final boolean shared;
        Node before, after;
        /** The condition that it still waits for. */
        Cond at;
        Node(boolean shared) { this.shared = shared; }
    }
    private static class Row {
        Node first, last;
        // Both at once.
        final void add(Node n) { n.before = last; n.after = null; if (last == null) first = n; else last.after = n; last = n; }
        final void remove(Node n) { if (n.before == null) first = n.after; else n.before.after = n.after; if (n.after == null) last = n.before; else n.after.before = n.before; }
        final List<Thread> threads() { ArrayList<Thread> l = new ArrayList<>(); for (Node n = first; n != null; n = n.after) l.add(n.thread); return l; }
    }
    /** Not private, or Cond would need a method to read it. */
    final Row row = new Row();
    private boolean contended;

    /** tryAcquireShared, or tryAcquire with 0 for true and -1 for false. */
    abstract long attempt(long arg, boolean shared);
    /** tryRelease */
    abstract boolean free(long arg);
    /** isHeldExclusively */
    abstract boolean mine();
    /** getState */
    abstract long now();

    private void wake() { Node n = row.first; if (n != null) LockSupport.unpark(n.thread); }

    /** Get it or wait for it. `deaf`: an interrupt is only remembered. `nanos` below 0 is for ever. False when the time is over. */
    final boolean take(long arg, boolean shared, boolean deaf, boolean timed, long nanos) throws InterruptedException {
        if (!deaf && Thread.interrupted()) throw new InterruptedException();
        if (attempt(arg, shared) >= 0) return true;
        if (timed && nanos <= 0) return false;
        Node n = new Node(shared);
        row.add(n);
        contended = true;
        return stay(n, arg, deaf, timed, timed ? System.nanoTime() + nanos : 0);
    }
    private boolean stay(Node n, long arg, boolean deaf, boolean timed, long end) throws InterruptedException {
        boolean cut = false, got = false;
        try {
            for (;;) {
                if (row.first == n && attempt(arg, n.shared) >= 0) {
                    got = true;
                    row.remove(n);
                    // Others who share it can come, too.
                    if (n.shared && n.after != null && n.after.shared) wake();
                    return true;
                }
                if (timed) {
                    long left = end - System.nanoTime();
                    if (left <= 0) return false;
                    LockSupport.parkNanos(this, left);
                } else LockSupport.park(this);
                if (Thread.interrupted()) { if (!deaf) throw new InterruptedException(); cut = true; }
            }
        } finally {
            if (!got) { row.remove(n); wake(); }
            if (cut) n.thread.interrupt();
        }
    }
    final void takeDeaf(long arg, boolean shared) { try { take(arg, shared, true, false, 0); } catch (InterruptedException e) { throw new AssertionError(e); } }
    final boolean give(long arg) { if (!free(arg)) return false; wake(); return true; }
    final boolean gave(boolean freed) { if (freed) wake(); return freed; }

    public final boolean hasQueuedThreads() { return row.first != null; }
    public final boolean hasContended() { return contended; }
    public final Thread getFirstQueuedThread() { Node n = row.first; return n == null ? null : n.thread; }
    public final boolean isQueued(Thread t) { if (t == null) throw new NullPointerException(); return row.threads().contains(t); }
    public final boolean hasQueuedPredecessors() { Node n = row.first; return n != null && n.thread != Thread.currentThread(); }
    public final int getQueueLength() { return row.threads().size(); }
    public final java.util.Collection<Thread> getQueuedThreads() { return row.threads(); }
    public final java.util.Collection<Thread> getExclusiveQueuedThreads() { return queued(false); }
    public final java.util.Collection<Thread> getSharedQueuedThreads() { return queued(true); }
    private List<Thread> queued(boolean shared) { ArrayList<Thread> l = new ArrayList<>(); for (Node n = row.first; n != null; n = n.after) if (n.shared == shared) l.add(n.thread); return l; }
    public String toString() { return super.toString() + "[State = " + now() + ", " + (hasQueuedThreads() ? "non" : "") + "empty queue]"; }

    final Cond own(Cond c) { if (c.of() != this) throw new IllegalArgumentException("Not owner"); return c; }

    /** A condition: threads that wait here go back to the line when they are told. */
    class Cond extends Row implements Condition, java.io.Serializable {
        Waiters of() { return Waiters.this; }
        private void check() { if (!mine()) throw new IllegalMonitorStateException(); }
        /** False when the time was over before anybody has told. */
        private boolean stop(boolean deaf, boolean timed, long end) throws InterruptedException {
            if (!deaf && Thread.interrupted()) throw new InterruptedException();
            Node n = new Node(false);
            long had = now();
            n.at = this;
            add(n);
            boolean freed = false;
            try { freed = give(had); } finally { if (!freed) { n.at = null; remove(n); } }
            if (!freed) throw new IllegalMonitorStateException();
            boolean late = false, cut = false, again = false;
            while (n.at != null) {
                long left = timed ? end - System.nanoTime() : 1;
                if (left <= 0) late = back(n);
                else {
                    if (timed) LockSupport.parkNanos(Waiters.this, left); else LockSupport.park(Waiters.this);
                    if (Thread.interrupted()) { if (deaf || !(cut = back(n))) again = true; }
                }
            }
            // An interrupt while the lock is taken back stays for later, unless there was one before.
            stay(n, had, true, false, 0);
            if (cut) { Thread.interrupted(); throw new InterruptedException(); }
            if (again) n.thread.interrupt();
            return !late;
        }
        /** From the condition to the line of the lock. False if somebody else was quicker. All of it at once, or a signal could go to one who has just given up. */
        private boolean back(Node n) {
            if (n.at == null) return false;
            n.at = null;
            if (n.before == null) first = n.after; else n.before.after = n.after;
            if (n.after == null) last = n.before; else n.after.before = n.before;
            Row to = row;
            n.after = null;
            n.before = to.last;
            if (to.last == null) to.first = n; else to.last.after = n;
            to.last = n;
            return true;
        }

        public final void await() throws InterruptedException { stop(false, false, 0); }
        public final void awaitUninterruptibly() { try { stop(true, false, 0); } catch (InterruptedException e) { throw new AssertionError(e); } }
        public final long awaitNanos(long nanos) throws InterruptedException { long end = System.nanoTime() + Math.max(nanos, 0); stop(false, true, end); return end - System.nanoTime(); }
        public final boolean await(long time, TimeUnit unit) throws InterruptedException { return stop(false, true, System.nanoTime() + Math.max(unit.toNanos(time), 0)); }
        public final boolean awaitUntil(Date d) throws InterruptedException { return await(d.getTime() - System.currentTimeMillis(), TimeUnit.MILLISECONDS); }
        public final void signal() { check(); for (Node n; (n = first) != null; ) if (back(n)) return; }
        public final void signalAll() { check(); for (Node n = first; n != null; n = first) back(n); }
        protected final boolean hasWaiters() { check(); return first != null; }
        protected final int getWaitQueueLength() { check(); return threads().size(); }
        protected final java.util.Collection<Thread> getWaitingThreads() { check(); return threads(); }
    }
}
