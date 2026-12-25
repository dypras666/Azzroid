package java.util.concurrent;

import azz.Line;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Threads that do what others want done. "At once" is explained in azz.Line. */
public class ThreadPoolExecutor extends AbstractExecutorService {
    private static final int RUNNING = 0, SHUTDOWN = 1, STOP = 2, TIDYING = 3, TERMINATED = 4;

    private final BlockingQueue<Runnable> queue;
    private final HashSet<Worker> workers = new HashSet<>();
    private ThreadFactory factory;
    private RejectedExecutionHandler handler;
    private int core, max, largest;
    private long alive, completed;
    /** Threads of the core end, too, when they have nothing to do. */
    private boolean coreToo;
    private int state, $ticks;
    /** How many threads there are, with those that are being made. */
    private int size;

    private final class Worker implements Runnable {
        final Thread thread;
        Runnable first;
        boolean busy;
        long done;
        Worker(Runnable first) { this.first = first; thread = getThreadFactory().newThread(this); }
        public void run() { work(this); }
    }

    public ThreadPoolExecutor(int core, int max, long alive, TimeUnit unit, BlockingQueue<Runnable> queue) { this(core, max, alive, unit, queue, Executors.defaultThreadFactory(), new AbortPolicy()); }
    public ThreadPoolExecutor(int core, int max, long alive, TimeUnit unit, BlockingQueue<Runnable> queue, ThreadFactory f) { this(core, max, alive, unit, queue, f, new AbortPolicy()); }
    public ThreadPoolExecutor(int core, int max, long alive, TimeUnit unit, BlockingQueue<Runnable> queue, RejectedExecutionHandler h) { this(core, max, alive, unit, queue, Executors.defaultThreadFactory(), h); }
    public ThreadPoolExecutor(int core, int max, long alive, TimeUnit unit, BlockingQueue<Runnable> queue, ThreadFactory f, RejectedExecutionHandler h) {
        if (core < 0 || max <= 0 || max < core || alive < 0) throw new IllegalArgumentException();
        if (queue == null || f == null || h == null) throw new NullPointerException();
        this.core = core;
        this.max = max;
        this.queue = queue;
        this.alive = unit.toNanos(alive);
        factory = f;
        handler = h;
    }

    public void execute(Runnable r) {
        if (r == null) throw new NullPointerException();
        if (size < core && add(r, true)) return;
        if (state == RUNNING && queue.offer(r)) {
            if (state != RUNNING && remove(r)) reject(r);
            else if (size == 0) add(null, false);
        } else if (!add(r, false)) reject(r);
    }
    final void reject(Runnable r) { handler.rejectedExecution(r, this); }

    /** One more thread, if there may be one. `first` is what it begins with. */
    private boolean add(Runnable first, boolean ofCore) {
        boolean none = state != RUNNING && queue.isEmpty();
        // At once: the thread counts before it is there.
        if (state >= STOP || state == SHUTDOWN && (first != null || none) || size >= (ofCore ? core : max)) return false;
        size++;
        Worker w = null;
        boolean started = false;
        try {
            w = new Worker(first);
            Thread t = w.thread;
            if (t == null) return false;
            if (t.getState() != Thread.State.NEW) throw new IllegalThreadStateException();
            if (state >= STOP || state == SHUTDOWN && first != null) return false;
            workers.add(w);
            largest = Math.max(largest, workers.size());
            t.start();
            started = true;
            return true;
        } finally { if (!started) { if (w != null) workers.remove(w); size--; tidy(); } }
    }
    private void work(Worker w) {
        Thread me = Thread.currentThread();
        Runnable r = w.first;
        w.first = null;
        boolean died = true;
        try {
            while (r != null || (r = next()) != null) {
                w.busy = true;
                // An interrupt was not meant for this task, unless everything is to stop.
                Thread.interrupted();
                if (state >= STOP) me.interrupt();
                try {
                    beforeExecute(me, r);
                    Throwable why = null;
                    try { r.run(); } catch (Throwable e) { why = e; throw e; } finally { afterExecute(r, why); }
                } finally { r = null; w.done++; w.busy = false; }
            }
            died = false;
        } finally { gone(w, died); }
    }
    /** Wait for something to do. Null if the thread is not needed any more; then it does not count any more. */
    private Runnable next() {
        boolean late = false;
        for (;;) {
            boolean none = queue.isEmpty();
            // At once.
            boolean timed = coreToo || size > core;
            if (state >= STOP || state == SHUTDOWN && none || (size > max || timed && late) && (size > 1 || none)) { size--; return null; }
            try {
                Runnable r = timed ? queue.poll(alive, TimeUnit.NANOSECONDS) : queue.take();
                if (r != null) return r;
                late = true;
            } catch (InterruptedException e) { late = false; }
        }
    }
    /** A thread ends. Another one takes its place if it died of an exception or if too few are left. */
    private void gone(Worker w, boolean died) {
        if (died) size--;
        completed += w.done;
        workers.remove(w);
        tidy();
        if (state >= STOP) return;
        if (!died) {
            int least = coreToo ? 0 : core;
            if (least == 0 && !queue.isEmpty()) least = 1;
            if (size >= least) return;
        }
        add(null, false);
    }
    /** After shutdown: the end, if nothing is left to do. */
    final void tidy() {
        boolean none = state == SHUTDOWN && queue.isEmpty();
        // At once.
        if (state != STOP && !(state == SHUTDOWN && none)) return;
        if (size > 0) { interrupt(true); return; }
        state = TIDYING;
        try { terminated(); } finally { state = TERMINATED; $ticks++; Line.tellAll(this); }
    }
    private Worker[] workers() { return workers.toArray(new Worker[0]); }
    /** Let those who wait for something to do look at the state again. One is enough if it tells the next. */
    private void interrupt(boolean one) {
        for (Worker w : workers()) {
            if (!w.busy && !w.thread.isInterrupted()) w.thread.interrupt();
            if (one) return;
        }
    }

    public void shutdown() {
        if (state < SHUTDOWN) state = SHUTDOWN;
        interrupt(false);
        onShutdown();
        tidy();
    }
    void onShutdown() { }
    public List<Runnable> shutdownNow() {
        if (state < STOP) state = STOP;
        for (Worker w : workers()) w.thread.interrupt();
        ArrayList<Runnable> left = new ArrayList<>();
        queue.drainTo(left);
        // Some queues do not give everything at any time.
        if (!queue.isEmpty()) for (Runnable r : queue.toArray(new Runnable[0])) if (queue.remove(r)) left.add(r);
        tidy();
        return left;
    }
    public boolean isShutdown() { return state != RUNNING; }
    public boolean isTerminating() { return state != RUNNING && state != TERMINATED; }
    public boolean isTerminated() { return state == TERMINATED; }
    final boolean isStopped() { return state >= STOP; }
    public boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException {
        long end = System.nanoTime() + unit.toNanos(time);
        for (;;) {
            int t = $ticks;
            if (state == TERMINATED) return true;
            long left = end - System.nanoTime();
            if (left <= 0) return false;
            Line.await(this, t, left);
        }
    }

    protected void beforeExecute(Thread t, Runnable r) { }
    protected void afterExecute(Runnable r, Throwable e) { }
    protected void terminated() { }

    public void setThreadFactory(ThreadFactory f) { if (f == null) throw new NullPointerException(); factory = f; }
    public ThreadFactory getThreadFactory() { return factory; }
    public void setRejectedExecutionHandler(RejectedExecutionHandler h) { if (h == null) throw new NullPointerException(); handler = h; }
    public RejectedExecutionHandler getRejectedExecutionHandler() { return handler; }
    public void setCorePoolSize(int n) {
        if (n < 0 || max < n) throw new IllegalArgumentException();
        int more = n - core;
        core = n;
        if (size > n) interrupt(false);
        else for (int k = Math.min(more, queue.size()); k > 0 && add(null, true) && !queue.isEmpty(); k--) { }
    }
    public int getCorePoolSize() { return core; }
    public boolean prestartCoreThread() { return size < core && add(null, true); }
    public int prestartAllCoreThreads() { int n = 0; while (add(null, true)) n++; return n; }
    /** One thread at least, even without a core. */
    final void ensurePrestart() { if (size < core) add(null, true); else if (size == 0) add(null, false); }
    public boolean allowsCoreThreadTimeOut() { return coreToo; }
    public void allowCoreThreadTimeOut(boolean on) {
        if (on && alive <= 0) throw new IllegalArgumentException("Core threads must have nonzero keep alive times");
        if (on == coreToo) return;
        coreToo = on;
        if (on) interrupt(false);
    }
    public void setMaximumPoolSize(int n) {
        if (n <= 0 || n < core) throw new IllegalArgumentException();
        max = n;
        if (size > n) interrupt(false);
    }
    public int getMaximumPoolSize() { return max; }
    public void setKeepAliveTime(long time, TimeUnit unit) {
        if (time < 0) throw new IllegalArgumentException();
        if (time == 0 && coreToo) throw new IllegalArgumentException("Core threads must have nonzero keep alive times");
        long n = unit.toNanos(time);
        boolean less = n < alive;
        alive = n;
        if (less) interrupt(false);
    }
    public long getKeepAliveTime(TimeUnit unit) { return unit.convert(alive, TimeUnit.NANOSECONDS); }

    public BlockingQueue<Runnable> getQueue() { return queue; }
    public boolean remove(Runnable r) { boolean was = queue.remove(r); tidy(); return was; }
    public void purge() {
        for (Object r : queue.toArray()) if (r instanceof Future && ((Future<?>) r).isCancelled()) queue.remove(r);
        tidy();
    }
    public int getPoolSize() { return state >= TIDYING ? 0 : workers.size(); }
    public int getActiveCount() { int n = 0; for (Worker w : workers()) if (w.busy) n++; return n; }
    public int getLargestPoolSize() { return largest; }
    public long getCompletedTaskCount() { long n = completed; for (Worker w : workers()) n += w.done; return n; }
    public long getTaskCount() { return getCompletedTaskCount() + getActiveCount() + queue.size(); }
    public String toString() {
        return super.toString() + "[" + (state == RUNNING ? "Running" : state == TERMINATED ? "Terminated" : "Shutting down") + ", pool size = " + workers.size() + ", active threads = " + getActiveCount() + ", queued tasks = " + queue.size() + ", completed tasks = " + getCompletedTaskCount() + "]";
    }

    public static class CallerRunsPolicy implements RejectedExecutionHandler {
        public CallerRunsPolicy() { }
        public void rejectedExecution(Runnable r, ThreadPoolExecutor e) { if (!e.isShutdown()) r.run(); }
    }
    public static class AbortPolicy implements RejectedExecutionHandler {
        public AbortPolicy() { }
        public void rejectedExecution(Runnable r, ThreadPoolExecutor e) { throw new RejectedExecutionException("Task " + r + " rejected from " + e); }
    }
    public static class DiscardPolicy implements RejectedExecutionHandler {
        public DiscardPolicy() { }
        public void rejectedExecution(Runnable r, ThreadPoolExecutor e) { }
    }
    public static class DiscardOldestPolicy implements RejectedExecutionHandler {
        public DiscardOldestPolicy() { }
        public void rejectedExecution(Runnable r, ThreadPoolExecutor e) { if (!e.isShutdown()) { e.getQueue().poll(); e.execute(r); } }
    }
}
