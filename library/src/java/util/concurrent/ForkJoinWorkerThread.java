package java.util.concurrent;

public class ForkJoinWorkerThread extends Thread {
    final ForkJoinPool pool;
    private final int index;
    /** What this one has forked: the last one is done first, and others take the first one. */
    final ConcurrentLinkedDeque<ForkJoinTask<?>> tasks = new ConcurrentLinkedDeque<>();
    /** Its place in the pool's list of those that have nothing to do. */
    ForkJoinWorkerThread above, below;
    boolean idle, counts = true;
    int $ticks;

    protected ForkJoinWorkerThread(ForkJoinPool pool) { this(null, pool, true); }
    protected ForkJoinWorkerThread(ThreadGroup g, ForkJoinPool pool, boolean keepLocals) {
        super(g, null, pool.nextName(), 0);
        this.pool = pool;
        index = pool.nextIndex();
        if (pool.getUncaughtExceptionHandler() != null) setUncaughtExceptionHandler(pool.getUncaughtExceptionHandler());
        setDaemon(true);
    }
    public ForkJoinPool getPool() { return pool; }
    public int getPoolIndex() { return index; }
    protected void onStart() { }
    protected void onTermination(Throwable e) { }
    public void run() {
        Throwable why = null;
        try { onStart(); pool.work(this); }
        catch (Throwable e) { why = e; }
        try { onTermination(why); } catch (Throwable e) { if (why == null) why = e; }
        pool.gone(this);
        if (why != null) ForkJoinTask.<RuntimeException>raise(why);
    }
}
