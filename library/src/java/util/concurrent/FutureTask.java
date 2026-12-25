package java.util.concurrent;

import azz.Line;

/** Something to do, and its result. "At once" is explained in azz.Line. */
public class FutureTask<V> implements RunnableFuture<V> {
    private static final int NEW = 0, DONE = 1, FAILED = 2, CANCELLED = 3, STOPPING = 4, STOPPED = 5;
    private int state, $ticks;
    private Callable<V> work;
    /** What came of it: a value or an exception. */
    private Object result;
    private Thread runner;

    public FutureTask(Callable<V> c) { if (c == null) throw new NullPointerException(); work = c; }
    public FutureTask(Runnable r, V result) { work = Executors.callable(r, result); }

    public boolean isCancelled() { return state >= CANCELLED; }
    public boolean isDone() { return state != NEW; }
    public boolean cancel(boolean interrupt) {
        // At once.
        if (state != NEW) return false;
        state = interrupt ? STOPPING : CANCELLED;
        Thread t = runner;
        if (interrupt) try { if (t != null) t.interrupt(); } finally { state = STOPPED; }
        finish();
        return true;
    }
    protected void done() { }
    // At once, both, until the call.
    protected void set(V v) { if (state != NEW) return; result = v; state = DONE; finish(); }
    protected void setException(Throwable e) { if (state != NEW) return; result = e; state = FAILED; finish(); }
    private void finish() { $ticks++; Line.tellAll(this); done(); work = null; }

    public void run() { go(false); }
    /** Do it without keeping the result, so that it can be done again. False if it failed or was cancelled. */
    protected boolean runAndReset() { return go(true); }
    private boolean go(boolean again) {
        Thread me = Thread.currentThread();
        // At once.
        if (state != NEW || runner != null) return false;
        runner = me;
        boolean ran = false;
        try {
            V v = null;
            try { v = work.call(); ran = true; } catch (Throwable e) { setException(e); }
            if (ran && !again) set(v);
        } finally {
            runner = null;
            // An interrupt by cancel() that is on its way must not hit what this thread does next.
            while (state == STOPPING) Thread.yield();
        }
        return ran && state == NEW;
    }

    public V get() throws InterruptedException, ExecutionException { await(false, 0); return report(); }
    public V get(long time, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
        if (!await(true, unit.toNanos(time))) throw new TimeoutException();
        return report();
    }
    private boolean await(boolean timed, long nanos) throws InterruptedException {
        if (state != NEW) return true;
        Line.check();
        long end = timed ? System.nanoTime() + nanos : 0;
        for (;;) {
            int t = $ticks;
            if (state != NEW) return true;
            long left = timed ? end - System.nanoTime() : -1;
            if (timed && left <= 0) return state != NEW;
            Line.await(this, t, left);
        }
    }
    @SuppressWarnings("unchecked")
    private V report() throws ExecutionException {
        if (state == DONE) return (V) result;
        if (state >= CANCELLED) throw new CancellationException();
        throw new ExecutionException((Throwable) result);
    }
    public String toString() {
        Callable<?> w = work;
        return super.toString() + (state == DONE ? "[Completed normally]" : state == FAILED ? "[Completed exceptionally: " + result + "]" : state >= CANCELLED ? "[Cancelled]" : w == null ? "[Not completed]" : "[Not completed, task = " + w + "]");
    }
}
