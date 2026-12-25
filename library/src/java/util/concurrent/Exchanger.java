package java.util.concurrent;

import azz.Line;

/** Two threads meet and exchange something. "At once" is explained in azz.Line. */
public class Exchanger<V> {
    private static final class Offer { final Object mine; Object other; boolean met; int $ticks; Offer(Object o) { mine = o; } }
    /** The one who waits. */
    private Offer waiting;
    public Exchanger() { }

    public V exchange(V x) throws InterruptedException { return exchange(x, -1); }
    public V exchange(V x, long time, TimeUnit unit) throws InterruptedException, TimeoutException {
        V v = exchange(x, Math.max(unit.toNanos(time), 0));
        if (v == LATE) throw new TimeoutException();
        return v;
    }
    private static final Object LATE = new Object();
    @SuppressWarnings("unchecked")
    private V exchange(V x, long nanos) throws InterruptedException {
        Offer o = new Offer(x);
        Line.check();
        long end = nanos >= 0 ? System.nanoTime() + nanos : 0;
        // At once.
        Offer w = waiting;
        if (w != null) { waiting = null; w.other = x; w.met = true; w.$ticks++; Line.tell(w); return (V) w.mine; }
        waiting = o;
        try {
            for (;;) {
                int t = o.$ticks;
                if (o.met) return (V) o.other;
                long wait = nanos >= 0 ? end - System.nanoTime() : -1;
                if (nanos >= 0 && wait <= 0) { if (o.met) return (V) o.other; return (V) LATE; }
                Line.await(o, t, wait);
            }
        } catch (InterruptedException e) {
            // Somebody has his part of the deal already.
            if (!o.met) throw e;
            Thread.currentThread().interrupt();
            return (V) o.other;
        } finally { if (waiting == o) waiting = null; }
    }
}
