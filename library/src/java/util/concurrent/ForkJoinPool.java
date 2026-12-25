package java.util.concurrent;

import azz.Line;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * Threads for tasks that divide themselves. Whoever waits for a task of his pool that nobody has begun with does it himself,
 * and while he waits for another one there may be one thread more. "At once" is explained in azz.Line.
 */
public class ForkJoinPool extends AbstractExecutorService {
    public interface ForkJoinWorkerThreadFactory { ForkJoinWorkerThread newThread(ForkJoinPool pool); }
    public interface ManagedBlocker { boolean block() throws InterruptedException; boolean isReleasable(); }

    private static final int RUNNING = 0, SHUTDOWN = 1, STOP = 2, TERMINATED = 3, MOST = 0x7fff;
    public static final ForkJoinWorkerThreadFactory defaultForkJoinWorkerThreadFactory = p -> new ForkJoinWorkerThread(p);
    private static int pools;
    private static final class Common {
        static final ForkJoinPool POOL = new ForkJoinPool(threads(), defaultForkJoinWorkerThreadFactory, null, false, 60_000_000_000L, "ForkJoinPool.commonPool-worker-");
        private static int threads() {
            try { return Math.min(MOST, Math.max(1, Integer.parseInt(System.getProperty("java.util.concurrent.ForkJoinPool.common.parallelism")))); }
            catch (RuntimeException e) { return Math.max(1, Runtime.getRuntime().availableProcessors() - 1); }
        }
    }

    private final int parallelism;
    private final ForkJoinWorkerThreadFactory factory;
    private final Thread.UncaughtExceptionHandler handler;
    private final boolean async, common;
    private final long alive;
    private final String name;
    /** What came from outside. */
    private final ConcurrentLinkedDeque<ForkJoinTask<?>> outside = new ConcurrentLinkedDeque<>();
    private final Object lock = new Object();
    /** Never changed, only replaced. */
    private ForkJoinWorkerThread[] workers = { };
    /** How many threads there are with those that are being made, how many have nothing to do, wait for others, or wait until nobody has anything to do. */
    private int size, resting, waiting, helping;
    /** Those that have nothing to do; the last one gets up first. */
    private ForkJoinWorkerThread top;
    /** `$ticks` is for those who wait for the end or for a rest. */
    private int state, pushes, names, indexes, $ticks;
    private long steals;

    public ForkJoinPool() { this(Math.min(MOST, Runtime.getRuntime().availableProcessors())); }
    public ForkJoinPool(int parallelism) { this(parallelism, defaultForkJoinWorkerThreadFactory, null, false); }
    public ForkJoinPool(int parallelism, ForkJoinWorkerThreadFactory f, Thread.UncaughtExceptionHandler h, boolean async) { this(parallelism, f, h, async, 60_000_000_000L, null); }
    public ForkJoinPool(int parallelism, ForkJoinWorkerThreadFactory f, Thread.UncaughtExceptionHandler h, boolean async, int core, int max, int least, Predicate<? super ForkJoinPool> full, long alive, TimeUnit unit) {
        this(parallelism, f, h, async, unit.toNanos(alive), null);
        if (max < parallelism || alive <= 0) throw new IllegalArgumentException();
    }
    private ForkJoinPool(int parallelism, ForkJoinWorkerThreadFactory f, Thread.UncaughtExceptionHandler h, boolean async, long alive, String name) {
        if (f == null) throw new NullPointerException();
        if (parallelism <= 0 || parallelism > MOST) throw new IllegalArgumentException();
        this.parallelism = parallelism;
        factory = f;
        handler = h;
        this.async = async;
        this.alive = alive;
        common = name != null;
        this.name = common ? name : "ForkJoinPool-" + ++pools + "-worker-";
    }
    public static ForkJoinPool commonPool() { return Common.POOL; }
    public static int getCommonPoolParallelism() { return Common.POOL.parallelism; }
    final String nextName() { return name + ++names; }
    final int nextIndex() { return indexes++; }

    /** This thread, if it is one of a pool. */
    static ForkJoinWorkerThread worker() { Thread t = Thread.currentThread(); return t instanceof ForkJoinWorkerThread ? (ForkJoinWorkerThread) t : null; }
    static ForkJoinPool here() { ForkJoinWorkerThread w = worker(); return w == null ? null : w.pool; }

    /** Let `t` be done. A worker keeps what it brings itself. */
    final <T extends ForkJoinTask<?>> T push(T t) {
        if (t == null) throw new NullPointerException();
        ForkJoinWorkerThread w = worker();
        if (w != null && w.pool == this) { t.lies(this); w.tasks.offerLast(t); }
        else {
            if (state != RUNNING) throw new RejectedExecutionException();
            t.lies(this);
            outside.offerLast(t);
            // It may have come to its end in the meantime.
            if (state >= STOP && t.take(this)) throw new RejectedExecutionException();
        }
        signal();
        return t;
    }
    private void signal() {
        // At once until the call: one that has nothing to do gets up, or a new one comes if not all are busy.
        pushes++;
        ForkJoinWorkerThread w = top;
        if (w != null) {
            top = w.below;
            if (top != null) top.above = null;
            w.idle = false;
            resting--;
            w.$ticks++;
            Line.tell(w);
        } else if (state < STOP && size - waiting < parallelism) { size++; add(); }
        if (helping > 0) { $ticks++; Line.tellAll(this); }
    }
    /** One thread more, which counts already. */
    private void add() {
        ForkJoinWorkerThread w = null;
        boolean ok = false;
        try {
            w = factory.newThread(this);
            if (w == null) return;
            enroll(w, true);
            w.start();
            ok = true;
        } finally { if (!ok) { if (w != null) gone(w); else { size--; tidy(); } } }
    }
    private void enroll(ForkJoinWorkerThread w, boolean in) {
        synchronized (lock) {
            ForkJoinWorkerThread[] old = workers;
            int n = old.length, k = 0;
            if (in) { old = Arrays.copyOf(old, n + 1); old[n] = w; workers = old; return; }
            while (k < n && old[k] != w) k++;
            if (k == n) return;
            ForkJoinWorkerThread[] now = Arrays.copyOf(old, n - 1);
            if (k < n - 1) now[k] = old[n - 1];
            workers = now;
        }
    }

    /** Something to do for `w`: its own, what others have forked, or what came from outside. Null if there is nothing now. */
    private ForkJoinTask<?> look(ForkJoinWorkerThread w) {
        ForkJoinTask<?> t = local(w);
        if (t != null) return t;
        for (ForkJoinWorkerThread o : workers) if (o != w) while ((t = o.tasks.pollFirst()) != null) if (t.take(this)) { steals++; return t; }
        return submission();
    }
    final ForkJoinTask<?> local(ForkJoinWorkerThread w) {
        for (ForkJoinTask<?> t; (t = async ? w.tasks.pollFirst() : w.tasks.pollLast()) != null; ) if (t.take(this)) return t;
        return null;
    }
    private ForkJoinTask<?> submission() {
        for (ForkJoinTask<?> t; (t = outside.pollFirst()) != null; ) if (t.take(this)) { steals++; return t; }
        return null;
    }
    final ForkJoinTask<?> any(ForkJoinWorkerThread w) { return look(w); }
    private boolean queued() {
        if (!outside.isEmpty()) return true;
        for (ForkJoinWorkerThread w : workers) if (!w.tasks.isEmpty()) return true;
        return false;
    }

    /** The life of a worker. */
    final void work(ForkJoinWorkerThread w) {
        for (;;) {
            int p = pushes;
            ForkJoinTask<?> t = state < STOP ? look(w) : null;
            if (t != null) { t.go(); continue; }
            if (state >= STOP) return;
            Thread.interrupted();
            int k = w.$ticks;
            // At once: nothing has come since the look, and whoever brings something from now on finds this one in the list.
            if (pushes != p || state >= STOP) continue;
            w.above = null;
            w.below = top;
            if (top != null) top.above = w;
            top = w;
            w.idle = true;
            if (++resting + helping == size) { $ticks++; Line.tellAll(this); tidy(); }
            if (Line.awaitDeaf(w, k, alive)) continue;
            // At once: the time is over, unless somebody has just woken it.
            if (!w.idle) continue;
            if (w.above == null) top = w.below; else w.above.below = w.below;
            if (w.below != null) w.below.above = w.above;
            w.idle = w.counts = false;
            resting--;
            size--;
            return;
        }
    }
    final void gone(ForkJoinWorkerThread w) {
        if (w.counts) { w.counts = false; size--; }
        enroll(w, false);
        for (ForkJoinTask<?> t; (t = w.tasks.pollFirst()) != null; ) if (t.take(this)) t.cancel(false);
        tidy();
        if (state < STOP && queued()) signal();
    }
    /** After shutdown: the end, if nothing is left to do. */
    private void tidy() {
        boolean none = state == SHUTDOWN && !queued();
        if (none && resting + helping == size) state = STOP;
        if (state != STOP) return;
        for (ForkJoinWorkerThread w; (w = top) != null; ) {
            top = w.below;
            if (top != null) top.above = null;
            w.idle = false;
            resting--;
            w.$ticks++;
            Line.tell(w);
        }
        if (size == 0 && state == STOP) { state = TERMINATED; $ticks++; Line.tellAll(this); }
    }
    /** A worker begins (1) to wait for something that others do, or has waited (-1). */
    final void waits(int n) { waiting += n; if (n > 0 && queued()) signal(); }
    public static void managedBlock(ManagedBlocker b) throws InterruptedException {
        if (b == null) throw new NullPointerException();
        ForkJoinPool p = here();
        if (p != null) p.waits(1);
        try { while (!b.isReleasable() && !b.block()) { } } finally { if (p != null) p.waits(-1); }
    }

    /** Wait until nobody has anything to do. A worker does what there is itself. */
    final boolean quiesce(ForkJoinWorkerThread w, boolean timed, long nanos) {
        long end = timed ? System.nanoTime() + nanos : 0;
        int mine = w == null ? 0 : 1;
        for (;;) {
            int p = pushes;
            ForkJoinTask<?> x = w == null ? null : look(w);
            if (x != null) { x.go(); continue; }
            boolean none = !queued();
            long left = timed ? end - System.nanoTime() : -1;
            int t = $ticks;
            // At once.
            if (none && pushes == p && resting + helping + mine == size) { if (helping > 0) { $ticks++; Line.tellAll(this); } return true; }
            if (timed && left <= 0) return false;
            if (pushes != p) continue;
            helping += mine;
            Line.awaitDeaf(this, t, left);
            helping -= mine;
        }
    }
    public boolean awaitQuiescence(long time, TimeUnit unit) { ForkJoinWorkerThread w = worker(); return quiesce(w != null && w.pool == this ? w : null, true, unit.toNanos(time)); }
    public boolean isQuiescent() { return !queued() && resting + helping == size; }

    /** What was given to execute(): nobody asks for its exception, so the thread's handler gets it. */
    private static final class Plain extends ForkJoinTask<Void> {
        private final Runnable work;
        Plain(Runnable work) { if (work == null) throw new NullPointerException(); this.work = work; }
        public Void getRawResult() { return null; }
        protected void setRawResult(Void v) { }
        protected boolean exec() { work.run(); return true; }
        boolean fail(Throwable e) {
            if (!super.fail(e)) return false;
            Thread t = Thread.currentThread();
            t.getUncaughtExceptionHandler().uncaughtException(t, e);
            return true;
        }
    }
    public void execute(Runnable r) { push(r instanceof ForkJoinTask ? (ForkJoinTask<?>) r : new Plain(r)); }
    public void execute(ForkJoinTask<?> t) { push(t); }
    public <T> T invoke(ForkJoinTask<T> t) { return push(t).join(); }
    public <T> ForkJoinTask<T> submit(ForkJoinTask<T> t) { return push(t); }
    public <T> ForkJoinTask<T> submit(Callable<T> c) { return push(ForkJoinTask.adapt(c)); }
    public <T> ForkJoinTask<T> submit(Runnable r, T result) { return push(ForkJoinTask.adapt(r, result)); }
    public ForkJoinTask<?> submit(Runnable r) { return push(r instanceof ForkJoinTask ? (ForkJoinTask<?>) r : ForkJoinTask.adapt(r)); }
    protected <T> RunnableFuture<T> newTaskFor(Runnable r, T value) { return new ForkJoinTask.Adapted<>(null, r, value); }
    protected <T> RunnableFuture<T> newTaskFor(Callable<T> c) { return new ForkJoinTask.Adapted<>(c, null, null); }
    public <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> tasks) {
        ArrayList<Future<T>> all = new ArrayList<>(tasks.size());
        boolean ok = false;
        try {
            for (Callable<T> c : tasks) { ForkJoinTask<T> t = ForkJoinTask.adapt(c); all.add(t); push(t); }
            for (Future<T> f : all) ((ForkJoinTask<T>) f).quietlyJoin();
            ok = true;
            return all;
        } finally { if (!ok) for (Future<T> f : all) f.cancel(false); }
    }

    public ForkJoinWorkerThreadFactory getFactory() { return factory; }
    public Thread.UncaughtExceptionHandler getUncaughtExceptionHandler() { return handler; }
    public int getParallelism() { return parallelism; }
    public int getPoolSize() { return size; }
    public boolean getAsyncMode() { return async; }
    public int getRunningThreadCount() { return Math.max(0, size - resting - waiting - helping); }
    public int getActiveThreadCount() { return Math.max(0, size - resting); }
    public long getStealCount() { return steals; }
    public long getQueuedTaskCount() { long n = 0; for (ForkJoinWorkerThread w : workers) n += w.tasks.size(); return n; }
    public int getQueuedSubmissionCount() { return outside.size(); }
    public boolean hasQueuedSubmissions() { return !outside.isEmpty(); }
    protected ForkJoinTask<?> pollSubmission() { return submission(); }
    protected int drainTasksTo(Collection<? super ForkJoinTask<?>> c) {
        int n = 0;
        for (ForkJoinTask<?> t; (t = submission()) != null; n++) c.add(t);
        for (ForkJoinWorkerThread w : workers) for (ForkJoinTask<?> t; (t = w.tasks.pollFirst()) != null; ) if (t.take(this)) { c.add(t); n++; }
        return n;
    }
    /** How many more tasks a worker has than there are others who could take them. */
    final int surplus(ForkJoinWorkerThread w) { return w.tasks.size() - resting; }

    public void shutdown() { if (common) return; if (state < SHUTDOWN) state = SHUTDOWN; tidy(); }
    public List<Runnable> shutdownNow() {
        if (common) return Collections.emptyList();
        if (state < STOP) state = STOP;
        for (ForkJoinTask<?> t; (t = submission()) != null; ) t.cancel(false);
        for (ForkJoinWorkerThread w : workers) {
            for (ForkJoinTask<?> t; (t = w.tasks.pollFirst()) != null; ) if (t.take(this)) t.cancel(false);
            w.interrupt();
        }
        tidy();
        return Collections.emptyList();
    }
    /** The common pool cannot be closed. */
    public void close() { if (!common) super.close(); }
    public boolean isShutdown() { return state != RUNNING; }
    public boolean isTerminating() { return state == STOP; }
    public boolean isTerminated() { return state == TERMINATED; }
    public boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException {
        Line.check();
        if (common) { awaitQuiescence(time, unit); return false; }
        long end = System.nanoTime() + unit.toNanos(time);
        for (;;) {
            int t = $ticks;
            if (state == TERMINATED) return true;
            long left = end - System.nanoTime();
            if (left <= 0) return false;
            Line.await(this, t, left);
        }
    }
    public String toString() {
        return super.toString() + "[" + (state == TERMINATED ? "Terminated" : state == STOP ? "Terminating" : state == SHUTDOWN ? "Shutting down" : "Running") + ", parallelism = " + parallelism + ", size = " + size + ", active = " + getActiveThreadCount() + ", running = " + getRunningThreadCount() + ", steals = " + steals + ", tasks = " + getQueuedTaskCount() + ", submissions = " + outside.size() + "]";
    }
}
