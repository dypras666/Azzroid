package java.util;

/** Does things later, one after the other in one thread. */
public class Timer {
    private static int timers;
    private final PriorityQueue<TimerTask> queue = new PriorityQueue<>((a, b) -> a.next != b.next ? Long.compare(a.next, b.next) : Long.compare(a.number, b.number));
    private long number;
    private boolean open = true;

    public Timer() { this(false); }
    public Timer(boolean daemon) { this("Timer-" + timers++, daemon); }
    public Timer(String name) { this(name, false); }
    public Timer(String name, boolean daemon) { Thread t = new Thread(this::work, name); t.setDaemon(daemon); t.start(); }

    public void schedule(TimerTask t, long delay) { enter(t, after(delay), 0); }
    public void schedule(TimerTask t, Date when) { enter(t, when.getTime(), 0); }
    public void schedule(TimerTask t, long delay, long period) { long at = after(delay); enter(t, at, -some(period)); }
    public void schedule(TimerTask t, Date first, long period) { enter(t, first.getTime(), -some(period)); }
    public void scheduleAtFixedRate(TimerTask t, long delay, long period) { long at = after(delay); enter(t, at, some(period)); }
    public void scheduleAtFixedRate(TimerTask t, Date first, long period) { enter(t, first.getTime(), some(period)); }
    private static long after(long delay) { if (delay < 0) throw new IllegalArgumentException("Negative delay."); return System.currentTimeMillis() + delay; }
    private static long some(long period) { if (period <= 0) throw new IllegalArgumentException("Non-positive period."); return Math.min(period, Long.MAX_VALUE >> 1); }
    private void enter(TimerTask t, long at, long period) {
        if (at < 0) throw new IllegalArgumentException("Illegal execution time.");
        synchronized (queue) {
            if (!open) throw new IllegalStateException("Timer already cancelled.");
            if (t.state != TimerTask.NEW) throw new IllegalStateException("Task already scheduled or cancelled");
            t.next = at;
            t.period = period;
            t.number = number++;
            t.state = TimerTask.WAITS;
            queue.add(t);
            if (queue.peek() == t) queue.notify();
        }
    }
    public void cancel() { synchronized (queue) { open = false; queue.clear(); queue.notify(); } }
    public int purge() {
        synchronized (queue) {
            int n = 0;
            for (Iterator<TimerTask> i = queue.iterator(); i.hasNext(); ) if (i.next().state == TimerTask.CANCELLED) { i.remove(); n++; }
            return n;
        }
    }
    /** An exception of a task ends it all. */
    private void work() { try { for (TimerTask t; (t = next()) != null; ) t.run(); } finally { cancel(); } }
    private TimerTask next() {
        synchronized (queue) {
            while (open) {
                TimerTask t = queue.peek();
                long now = System.currentTimeMillis();
                try {
                    if (t == null) { queue.wait(); continue; }
                    if (t.state != TimerTask.CANCELLED && t.next > now) { queue.wait(t.next - now); continue; }
                } catch (InterruptedException e) { continue; }
                queue.poll();
                if (t.state == TimerTask.CANCELLED) continue;
                if (t.period == 0) t.state = TimerTask.DONE;
                else { t.next = t.period < 0 ? now - t.period : t.next + t.period; queue.add(t); }
                return t;
            }
            return null;
        }
    }
}
