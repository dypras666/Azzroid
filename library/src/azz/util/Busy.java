package azz.util;

/** The keys whose values threads are working out right now. Whoever wants to do the same for one of them waits. */
public final class Busy {
    private static Busy all;
    private final Object map, key;
    private final Thread by = Thread.currentThread();
    private Busy next;
    private Busy(Object map, Object key) { this.map = map; this.key = key; }

    public static Busy enter(Object map, Object key) {
        Busy me = new Busy(map, key);
        boolean told = false;
        synchronized (Busy.class) {
            for (Busy b; (b = find(map, key)) != null; ) {
                if (b.by == me.by) throw new IllegalStateException("Recursive update");
                try { Busy.class.wait(); } catch (InterruptedException e) { told = true; }
            }
            me.next = all;
            all = me;
        }
        if (told) me.by.interrupt();
        return me;
    }
    private static Busy find(Object map, Object key) { for (Busy b = all; b != null; b = b.next) if (b.map == map && b.key.equals(key)) return b; return null; }
    public void leave() {
        synchronized (Busy.class) {
            if (all == this) all = next; else for (Busy b = all; b != null; b = b.next) if (b.next == this) b.next = next;
            Busy.class.notifyAll();
        }
    }
}
