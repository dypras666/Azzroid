package java.util.concurrent;

/** A task that is complete when nothing is pending any more, and then lets the one it belongs to know. "At once" is explained in azz.Line. */
public abstract class CountedCompleter<T> extends ForkJoinTask<T> {
    final CountedCompleter<?> completer;
    int pending;

    protected CountedCompleter(CountedCompleter<?> c, int pending) { completer = c; this.pending = pending; }
    protected CountedCompleter(CountedCompleter<?> c) { this(c, 0); }
    protected CountedCompleter() { this(null, 0); }

    public abstract void compute();
    public void onCompletion(CountedCompleter<?> by) { }
    public boolean onExceptionalCompletion(Throwable e, CountedCompleter<?> by) { return true; }
    public T getRawResult() { return null; }
    protected void setRawResult(T v) { }
    protected final boolean exec() { compute(); return false; }

    public final CountedCompleter<?> getCompleter() { return completer; }
    public final CountedCompleter<?> getRoot() { CountedCompleter<?> c = this; while (c.completer != null) c = c.completer; return c; }
    public final int getPendingCount() { return pending; }
    public final void setPendingCount(int n) { pending = n; }
    public final void addToPendingCount(int n) { pending += n; }
    public final boolean compareAndSetPendingCount(int old, int n) { if (pending != old) return false; pending = n; return true; }
    public final int decrementPendingCountUnlessZero() { return pending == 0 ? 0 : pending--; }

    private void up(boolean tell) {
        CountedCompleter<?> by = this;
        for (CountedCompleter<?> c = this; c != null; by = c, c = c.completer) {
            // At once.
            if (c.pending != 0) { c.pending--; return; }
            if (tell) c.onCompletion(by);
        }
        by.quietlyComplete();
    }
    public final void tryComplete() { up(true); }
    public final void propagateCompletion() { up(false); }
    public void complete(T v) {
        setRawResult(v);
        onCompletion(this);
        quietlyComplete();
        if (completer != null) completer.tryComplete();
    }
    public final CountedCompleter<?> firstComplete() { if (pending == 0) return this; pending--; return null; }
    public final CountedCompleter<?> nextComplete() { if (completer != null) return completer.firstComplete(); quietlyComplete(); return null; }
    public final void quietlyCompleteRoot() { getRoot().quietlyComplete(); }
    public final void helpComplete(int most) {
        ForkJoinWorkerThread w = ForkJoinPool.worker();
        for (int n = 0; w != null && n < most && !isDone(); n++) {
            ForkJoinTask<?> t = w.tasks.peekLast();
            CountedCompleter<?> c = t instanceof CountedCompleter ? (CountedCompleter<?>) t : null;
            while (c != null && c != this) c = c.completer;
            if (c == null || !t.tryUnfork()) return;
            t.go();
        }
    }
    boolean fail(Throwable e) {
        if (!super.fail(e)) return false;
        if (onExceptionalCompletion(e, this)) for (CountedCompleter<?> by = this, c = completer; c != null && c.failed(e) && c.onExceptionalCompletion(e, by); by = c, c = c.completer) { }
        return true;
    }
    private boolean failed(Throwable e) { return super.fail(e); }
}
