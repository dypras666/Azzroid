package java.util.concurrent;

import azz.Line;

/**
 * A barrier with phases whose number of parties may change. Phasers can form a tree: one with parties of its own is one
 * party of its parent. All of a tree share the lock of the root.
 */
public class Phaser {
    private static final int MOST = 0xffff;
    /** An answer that is no phase. */
    private static final long WAIT = Long.MIN_VALUE;
    private final Phaser parent, root;
    private int phase, parties, left;
    /** Counts the ends of phases: whoever waits, waits for the root. */
    private int $ticks;

    public Phaser() { this(null, 0); }
    public Phaser(int parties) { this(null, parties); }
    public Phaser(Phaser parent) { this(parent, 0); }
    public Phaser(Phaser parent, int parties) {
        if (parties < 0 || parties > MOST) throw new IllegalArgumentException("Illegal number of parties");
        this.parent = parent;
        root = parent == null ? this : parent.root;
        this.parties = left = parties;
        if (parent != null && parties > 0) phase = parent.join(1);
    }

    /** The phase of the root, which may have gone on since this one was last asked. */
    private int now() {
        int p = root.phase;
        if (phase != p) { phase = p; if (p >= 0) left = parties; }
        return p;
    }
    /** Let `n` more in, or answer WAIT: everybody is there, but the phase has not come to its end. Only with the lock. */
    private long enter(int n) {
        int p = now();
        if (n > MOST - parties) throw new IllegalStateException("Attempt to register more than " + MOST + " parties for " + this);
        if (p < 0 || n == 0) return p;
        if (parties > 0 && left == 0) return WAIT;
        if (parties == 0 && parent != null && parent.enter(1) == WAIT) return WAIT;
        parties += n;
        left += n;
        return p;
    }
    private int join(int n) {
        if (n < 0) throw new IllegalArgumentException();
        for (;;) {
            long p;
            int now;
            synchronized (root) { p = enter(n); now = root.phase; }
            if (p != WAIT) return (int) p;
            awaitAdvance(now);
        }
    }
    public int register() { return join(1); }
    public int bulkRegister(int n) { return join(n); }

    /** One party is there, and maybe goes away for good. */
    private int arrive(boolean go) {
        synchronized (root) {
            int p = now();
            if (p < 0) return p;
            if (left <= 0) throw new IllegalStateException("Attempted arrival of unregistered party for " + this);
            if (go) parties--;
            if (--left > 0) return p;
            if (parent != null) parent.arrive(parties == 0);
            else {
                boolean end = onAdvance(p, parties);
                // onAdvance may have ended it all.
                if (phase >= 0) phase = p + 1 & Integer.MAX_VALUE | (end ? Integer.MIN_VALUE : 0);
                left = parties;
                $ticks++;
                Line.tellAll(this);
            }
            now();
            return p;
        }
    }
    public int arrive() { return arrive(false); }
    public int arriveAndDeregister() { return arrive(true); }
    public int arriveAndAwaitAdvance() { int p = arrive(false); return p < 0 ? p : awaitAdvance(p); }

    public int awaitAdvance(int phase) {
        try { return await(phase, true, false, 0); } catch (InterruptedException e) { throw new AssertionError(e); }
    }
    public int awaitAdvanceInterruptibly(int phase) throws InterruptedException { return await(phase, false, false, 0); }
    public int awaitAdvanceInterruptibly(int phase, long time, TimeUnit unit) throws InterruptedException, TimeoutException {
        int p = await(phase, false, true, unit.toNanos(time));
        if (p == phase && p >= 0) throw new TimeoutException();
        return p;
    }
    private int await(int old, boolean deaf, boolean timed, long nanos) throws InterruptedException {
        if (old < 0) return old;
        long end = timed ? System.nanoTime() + nanos : 0;
        Phaser r = root;
        for (;;) {
            int t = r.$ticks, p = r.phase;
            if (p != old) return p;
            if (!deaf) Line.check();
            long wait = timed ? end - System.nanoTime() : -1;
            if (timed && wait <= 0) return r.phase;
            if (deaf) Line.awaitDeaf(r, t, wait); else Line.await(r, t, wait);
        }
    }

    public void forceTermination() { synchronized (root) { root.phase |= Integer.MIN_VALUE; root.$ticks++; } Line.tellAll(root); }
    public final int getPhase() { return root.phase; }
    public int getRegisteredParties() { return parties; }
    public int getUnarrivedParties() { now(); return left; }
    public int getArrivedParties() { now(); return parties - left; }
    public Phaser getParent() { return parent; }
    public Phaser getRoot() { return root; }
    public boolean isTerminated() { return root.phase < 0; }
    protected boolean onAdvance(int phase, int registeredParties) { return registeredParties == 0; }
    public String toString() { now(); return super.toString() + "[phase = " + getPhase() + " parties = " + parties + " arrived = " + (parties - left) + "]"; }
}
