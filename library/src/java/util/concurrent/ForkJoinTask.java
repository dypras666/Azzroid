package java.util.concurrent;

import azz.Line;
import java.util.Collection;
import java.util.List;
import java.util.RandomAccess;

/** Something for a ForkJoinPool to do. "At once" is explained in azz.Line. */
public abstract class ForkJoinTask<V> implements Future<V>, java.io.Serializable {
    private static final int NEW = 0, DONE = 1, FAILED = 2, CANCELLED = 3;
    private int state, $ticks;
    private short tag;
    private Throwable why;
    /** The pool in one of whose queues it lies, if nobody has begun with it. Whoever does takes this away; the queue may keep it for a while. */
    private ForkJoinPool lies;

    public ForkJoinTask() { }
    public abstract V getRawResult();
    protected abstract void setRawResult(V v);
    protected abstract boolean exec();

    // At once, all of them until a call.
    final void lies(ForkJoinPool p) { lies = p; }
    final boolean take(ForkJoinPool p) { if (lies != p) return false; lies = null; return true; }
    private boolean end(int s, Throwable e) { if (state != NEW) return false; why = e; state = s; $ticks++; Line.tellAll(this); return true; }
    /** It has thrown something. */
    boolean fail(Throwable e) { return end(FAILED, e); }
    /** Do it here and now. */
    final void go() {
        if (state != NEW) return;
        boolean done;
        try { done = exec(); } catch (Throwable e) { fail(e); return; }
        if (done) end(DONE, null);
    }
    @SuppressWarnings("unchecked")
    static <T extends Throwable> void raise(Throwable e) throws T { throw (T) e; }

    public final ForkJoinTask<V> fork() { ForkJoinPool p = ForkJoinPool.here(); (p != null ? p : ForkJoinPool.commonPool()).push(this); return this; }
    /** Do it if it lies in this thread's pool and nobody has begun with it, or wait for it. False when the time is over. */
    private boolean await(boolean deaf, boolean timed, long nanos) throws InterruptedException {
        if (state != NEW) return true;
        if (!deaf) Line.check();
        long end = timed ? System.nanoTime() + nanos : 0;
        ForkJoinPool p = ForkJoinPool.here();
        if (p != null) {
            if (take(p)) go();
            if (state != NEW) return true;
            p.waits(1);
        }
        try {
            for (;;) {
                int t = $ticks;
                if (state != NEW) return true;
                long left = timed ? end - System.nanoTime() : -1;
                if (timed && left <= 0) return state != NEW;
                if (deaf) Line.awaitDeaf(this, t, left); else Line.await(this, t, left);
            }
        } finally { if (p != null) p.waits(-1); }
    }
    private V report() {
        if (state == CANCELLED) throw new CancellationException();
        if (state == FAILED) ForkJoinTask.<RuntimeException>raise(why);
        return getRawResult();
    }
    private V reportGet() throws ExecutionException {
        if (state == CANCELLED) throw new CancellationException();
        if (state == FAILED) throw new ExecutionException(why);
        return getRawResult();
    }
    public final void quietlyJoin() { try { await(true, false, 0); } catch (InterruptedException e) { throw new AssertionError(e); } }
    public final void quietlyInvoke() { go(); quietlyJoin(); }
    public final V join() { quietlyJoin(); return report(); }
    public final V invoke() { quietlyInvoke(); return report(); }
    public final V get() throws InterruptedException, ExecutionException { await(false, false, 0); return reportGet(); }
    public final V get(long time, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
        if (!await(false, true, unit.toNanos(time))) throw new TimeoutException();
        return reportGet();
    }

    public static void invokeAll(ForkJoinTask<?> a, ForkJoinTask<?> b) { invokeAll(new ForkJoinTask<?>[] {a, b}); }
    /** The first exception ends it: the others are cancelled. */
    public static void invokeAll(ForkJoinTask<?>... all) {
        for (ForkJoinTask<?> t : all) if (t == null) throw new NullPointerException();
        for (int i = all.length - 1; i > 0; i--) all[i].fork();
        for (int i = 0; i < all.length; i++) {
            if (i == 0) all[i].quietlyInvoke(); else all[i].quietlyJoin();
            if (all[i].state == DONE) continue;
            for (int k = i + 1; k < all.length; k++) all[k].cancel(false);
            all[i].report();
        }
    }
    public static <T extends ForkJoinTask<?>> Collection<T> invokeAll(Collection<T> all) { invokeAll(all.toArray(new ForkJoinTask<?>[0])); return all; }

    public boolean cancel(boolean interrupt) { end(CANCELLED, null); return state == CANCELLED; }
    public final boolean isDone() { return state != NEW; }
    public final boolean isCancelled() { return state == CANCELLED; }
    public final boolean isCompletedNormally() { return state == DONE; }
    public final boolean isCompletedAbnormally() { return state >= FAILED; }
    public final Throwable getException() { return state == CANCELLED ? new CancellationException() : why; }
    public void completeExceptionally(Throwable e) { fail(e instanceof RuntimeException || e instanceof Error ? e : new RuntimeException(e)); }
    public void complete(V v) { try { setRawResult(v); } catch (Throwable e) { fail(e); return; } end(DONE, null); }
    public final void quietlyComplete() { end(DONE, null); }
    public void reinitialize() { state = NEW; why = null; }
    public boolean tryUnfork() { ForkJoinWorkerThread w = ForkJoinPool.worker(); return w != null && w.tasks.peekLast() == this && take(w.pool); }

    public static void helpQuiesce() { ForkJoinWorkerThread w = ForkJoinPool.worker(); (w != null ? w.pool : ForkJoinPool.commonPool()).quiesce(w, false, 0); }
    public static ForkJoinPool getPool() { return ForkJoinPool.here(); }
    public static boolean inForkJoinPool() { return ForkJoinPool.here() != null; }
    public static int getQueuedTaskCount() { ForkJoinWorkerThread w = ForkJoinPool.worker(); return w == null ? 0 : w.tasks.size(); }
    public static int getSurplusQueuedTaskCount() { ForkJoinWorkerThread w = ForkJoinPool.worker(); return w == null ? 0 : w.pool.surplus(w); }
    protected static ForkJoinTask<?> peekNextLocalTask() { ForkJoinWorkerThread w = ForkJoinPool.worker(); return w == null ? null : w.pool.getAsyncMode() ? w.tasks.peekFirst() : w.tasks.peekLast(); }
    protected static ForkJoinTask<?> pollNextLocalTask() { ForkJoinWorkerThread w = ForkJoinPool.worker(); return w == null ? null : w.pool.local(w); }
    protected static ForkJoinTask<?> pollTask() { ForkJoinWorkerThread w = ForkJoinPool.worker(); return w == null ? null : w.pool.any(w); }
    protected static ForkJoinTask<?> pollSubmission() { ForkJoinWorkerThread w = ForkJoinPool.worker(); return w == null ? null : w.pool.pollSubmission(); }

    public final short getForkJoinTaskTag() { return tag; }
    public final short setForkJoinTaskTag(short t) { short old = tag; tag = t; return old; }
    public final boolean compareAndSetForkJoinTaskTag(short old, short t) { if (tag != old) return false; tag = t; return true; }

    public static ForkJoinTask<?> adapt(Runnable r) { return adapt(r, null); }
    public static <T> ForkJoinTask<T> adapt(Runnable r, T result) { if (r == null) throw new NullPointerException(); return new Adapted<>(null, r, result); }
    public static <T> ForkJoinTask<T> adapt(Callable<? extends T> c) { if (c == null) throw new NullPointerException(); return new Adapted<>(c, null, null); }
    static final class Adapted<T> extends ForkJoinTask<T> implements RunnableFuture<T> {
        private final Callable<? extends T> call;
        private final Runnable run;
        private T result;
        Adapted(Callable<? extends T> call, Runnable run, T result) { this.call = call; this.run = run; this.result = result; }
        public T getRawResult() { return result; }
        protected void setRawResult(T v) { result = v; }
        protected boolean exec() {
            if (run != null) run.run();
            else try { result = call.call(); } catch (RuntimeException e) { throw e; } catch (Exception e) { throw new RuntimeException(e); }
            return true;
        }
        public void run() { invoke(); }
        public String toString() { return super.toString() + "[Wrapped task = " + (run != null ? run : call) + "]"; }
    }
}
