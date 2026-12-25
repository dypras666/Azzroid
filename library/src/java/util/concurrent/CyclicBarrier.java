package java.util.concurrent;

import azz.Line;

/** Threads wait until all of them are there, again and again. */
public class CyclicBarrier {
    /** One round. */
    private static final class Round { boolean over, broken; int $ticks; }
    private final int parties;
    private final Runnable action;
    private final Object lock = new Object();
    private int left;
    private Round round = new Round();

    public CyclicBarrier(int parties) { this(parties, null); }
    public CyclicBarrier(int parties, Runnable action) { if (parties <= 0) throw new IllegalArgumentException(); this.parties = left = parties; this.action = action; }

    /** Everybody goes on. If nothing went wrong, a new round begins. Only with the lock. */
    private void end(boolean broken) {
        Round r = round;
        left = parties;
        if (broken) r.broken = true; else { r.over = true; round = new Round(); }
        r.$ticks++;
        Line.tellAll(r);
    }
    public int await() throws InterruptedException, BrokenBarrierException {
        try { return await(false, 0); } catch (TimeoutException e) { throw new Error(e); }
    }
    public int await(long time, TimeUnit unit) throws InterruptedException, BrokenBarrierException, TimeoutException { return await(true, unit.toNanos(time)); }
    private int await(boolean timed, long nanos) throws InterruptedException, BrokenBarrierException, TimeoutException {
        long end = timed ? System.nanoTime() + nanos : 0;
        Round r;
        int place;
        synchronized (lock) {
            r = round;
            if (r.broken) throw new BrokenBarrierException();
            if (Thread.interrupted()) { end(true); throw new InterruptedException(); }
            place = --left;
            if (place == 0) {
                boolean ran = false;
                try { if (action != null) action.run(); ran = true; } finally { end(!ran); }
                return 0;
            }
        }
        for (;;) {
            int t = r.$ticks;
            if (r.broken) throw new BrokenBarrierException();
            if (r.over) return place;
            long wait = timed ? end - System.nanoTime() : -1;
            if (timed && wait <= 0) {
                synchronized (lock) { if (!r.over && !r.broken) { end(true); throw new TimeoutException(); } }
                continue;
            }
            try { Line.await(r, t, wait); }
            catch (InterruptedException e) {
                synchronized (lock) { if (!r.over && !r.broken) { end(true); throw e; } }
                // The round had come to its end before: the interrupt is for what comes next.
                Thread.currentThread().interrupt();
            }
        }
    }
    public int getParties() { return parties; }
    public boolean isBroken() { synchronized (lock) { return round.broken; } }
    public int getNumberWaiting() { synchronized (lock) { return parties - left; } }
    public void reset() { synchronized (lock) { end(true); round = new Round(); } }
}
