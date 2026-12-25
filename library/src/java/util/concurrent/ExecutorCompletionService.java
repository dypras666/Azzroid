package java.util.concurrent;

/** Gives the results in the order in which they come. */
public class ExecutorCompletionService<V> implements CompletionService<V> {
    private static final class Task<V> extends FutureTask<Void> {
        private final Future<V> task;
        private final BlockingQueue<Future<V>> to;
        Task(RunnableFuture<V> task, BlockingQueue<Future<V>> to) { super(task, null); this.task = task; this.to = to; }
        protected void done() { to.add(task); }
    }
    private final Executor executor;
    private final BlockingQueue<Future<V>> done;

    public ExecutorCompletionService(Executor e) { this(e, new LinkedBlockingQueue<>()); }
    public ExecutorCompletionService(Executor e, BlockingQueue<Future<V>> done) { if (e == null || done == null) throw new NullPointerException(); executor = e; this.done = done; }

    private Future<V> begin(RunnableFuture<V> f) { executor.execute(new Task<>(f, done)); return f; }
    public Future<V> submit(Callable<V> c) {
        if (c == null) throw new NullPointerException();
        return begin(executor instanceof AbstractExecutorService ? ((AbstractExecutorService) executor).newTaskFor(c) : new FutureTask<>(c));
    }
    public Future<V> submit(Runnable r, V result) {
        if (r == null) throw new NullPointerException();
        return begin(executor instanceof AbstractExecutorService ? ((AbstractExecutorService) executor).newTaskFor(r, result) : new FutureTask<>(r, result));
    }
    public Future<V> take() throws InterruptedException { return done.take(); }
    public Future<V> poll() { return done.poll(); }
    public Future<V> poll(long time, TimeUnit unit) throws InterruptedException { return done.poll(time, unit); }
}
