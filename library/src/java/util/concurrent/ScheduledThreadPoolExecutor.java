package java.util.concurrent;

import static java.util.concurrent.TimeUnit.NANOSECONDS;

/** Threads that do things later, or again and again. What has to wait is in a DelayQueue. */
public class ScheduledThreadPoolExecutor extends ThreadPoolExecutor implements ScheduledExecutorService {
    /** Things for the same time are done in the order in which they came. Not private: Task counts with it at once. */
    static long numbers;
    /** What still happens after shutdown(), and whether what is cancelled leaves the queue. */
    private boolean periodicAfter, delayedAfter = true, cut;

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockingQueue<Runnable> delays() { return (BlockingQueue) new DelayQueue(); }
    public ScheduledThreadPoolExecutor(int core) { super(core, Integer.MAX_VALUE, 10, TimeUnit.MILLISECONDS, delays()); }
    public ScheduledThreadPoolExecutor(int core, ThreadFactory f) { super(core, Integer.MAX_VALUE, 10, TimeUnit.MILLISECONDS, delays(), f); }
    public ScheduledThreadPoolExecutor(int core, RejectedExecutionHandler h) { super(core, Integer.MAX_VALUE, 10, TimeUnit.MILLISECONDS, delays(), h); }
    public ScheduledThreadPoolExecutor(int core, ThreadFactory f, RejectedExecutionHandler h) { super(core, Integer.MAX_VALUE, 10, TimeUnit.MILLISECONDS, delays(), f, h); }

    private final class Task<V> extends FutureTask<V> implements RunnableScheduledFuture<V> {
        private long time;
        /** Above 0 from one beginning to the next, below 0 from the end to the next beginning, 0 for once. */
        private final long period, number = numbers++;
        /** What is in the queue: this, or what decorateTask made of it. */
        RunnableScheduledFuture<V> outer = this;
        Task(Callable<V> c, long time, long period) { super(c); this.time = time; this.period = period; }

        public long getDelay(TimeUnit unit) { return unit.convert(time - System.nanoTime(), NANOSECONDS); }
        public int compareTo(Delayed o) {
            if (o == this) return 0;
            if (!(o instanceof Task)) return Long.compare(getDelay(NANOSECONDS), o.getDelay(NANOSECONDS));
            Task<?> t = (Task<?>) o;
            long d = time - t.time;
            return d != 0 ? Long.signum(d) : Long.compare(number, t.number);
        }
        public boolean isPeriodic() { return period != 0; }
        public boolean cancel(boolean interrupt) {
            boolean was = super.cancel(interrupt);
            if (was && cut) ScheduledThreadPoolExecutor.this.remove(outer);
            return was;
        }
        public void run() {
            if (!may(this)) { cancel(false); return; }
            if (period == 0) { super.run(); return; }
            if (!super.runAndReset()) return;
            time = period > 0 ? time + period : at(-period);
            enter(outer);
        }
    }
    private static long at(long delay) { return System.nanoTime() + Math.max(0, Math.min(delay, Long.MAX_VALUE >> 1)); }

    private boolean may(RunnableScheduledFuture<?> t) {
        if (!isShutdown()) return true;
        if (isStopped()) return false;
        return t.isPeriodic() ? periodicAfter : delayedAfter || t.getDelay(NANOSECONDS) <= 0;
    }
    private void enter(RunnableScheduledFuture<?> t) {
        if (may(t)) {
            super.getQueue().add(t);
            if (may(t) || !remove(t)) { ensurePrestart(); return; }
        }
        t.cancel(false);
    }
    private <V> ScheduledFuture<V> begin(Task<V> t, RunnableScheduledFuture<V> decorated) {
        t.outer = decorated;
        if (isShutdown()) reject(decorated); else enter(decorated);
        return decorated;
    }
    protected <V> RunnableScheduledFuture<V> decorateTask(Runnable r, RunnableScheduledFuture<V> t) { return t; }
    protected <V> RunnableScheduledFuture<V> decorateTask(Callable<V> c, RunnableScheduledFuture<V> t) { return t; }

    private static <T> T some(T x, TimeUnit unit) { if (x == null || unit == null) throw new NullPointerException(); return x; }
    public ScheduledFuture<?> schedule(Runnable r, long delay, TimeUnit unit) {
        Task<Void> t = new Task<>(Executors.callable(some(r, unit), (Void) null), at(unit.toNanos(delay)), 0);
        return begin(t, decorateTask(r, t));
    }
    public <V> ScheduledFuture<V> schedule(Callable<V> c, long delay, TimeUnit unit) {
        Task<V> t = new Task<>(some(c, unit), at(unit.toNanos(delay)), 0);
        return begin(t, decorateTask(c, t));
    }
    private ScheduledFuture<?> repeat(Runnable r, long delay, long period, TimeUnit unit, int way) {
        some(r, unit);
        if (period <= 0) throw new IllegalArgumentException();
        Task<Void> t = new Task<>(Executors.callable(r, (Void) null), at(unit.toNanos(delay)), way * unit.toNanos(period));
        return begin(t, decorateTask(r, t));
    }
    public ScheduledFuture<?> scheduleAtFixedRate(Runnable r, long delay, long period, TimeUnit unit) { return repeat(r, delay, period, unit, 1); }
    public ScheduledFuture<?> scheduleWithFixedDelay(Runnable r, long delay, long pause, TimeUnit unit) { return repeat(r, delay, pause, unit, -1); }

    public void execute(Runnable r) { schedule(r, 0, NANOSECONDS); }
    public Future<?> submit(Runnable r) { return schedule(r, 0, NANOSECONDS); }
    public <T> Future<T> submit(Runnable r, T result) { return schedule(Executors.callable(r, result), 0, NANOSECONDS); }
    public <T> Future<T> submit(Callable<T> c) { return schedule(c, 0, NANOSECONDS); }

    void onShutdown() {
        for (Object o : super.getQueue().toArray()) {
            if (!(o instanceof RunnableScheduledFuture)) continue;
            RunnableScheduledFuture<?> t = (RunnableScheduledFuture<?>) o;
            boolean stays = t.isPeriodic() ? periodicAfter : delayedAfter || t.getDelay(NANOSECONDS) <= 0;
            if ((!stays || t.isCancelled()) && super.getQueue().remove(t)) t.cancel(false);
        }
        tidy();
    }
    public void setContinueExistingPeriodicTasksAfterShutdownPolicy(boolean on) { periodicAfter = on; if (!on && isShutdown()) onShutdown(); }
    public boolean getContinueExistingPeriodicTasksAfterShutdownPolicy() { return periodicAfter; }
    public void setExecuteExistingDelayedTasksAfterShutdownPolicy(boolean on) { delayedAfter = on; if (!on && isShutdown()) onShutdown(); }
    public boolean getExecuteExistingDelayedTasksAfterShutdownPolicy() { return delayedAfter; }
    public void setRemoveOnCancelPolicy(boolean on) { cut = on; }
    public boolean getRemoveOnCancelPolicy() { return cut; }
}
