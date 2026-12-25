package java.util.concurrent;

import java.util.Collection;
import java.util.List;

public final class Executors {
    private Executors() { }

    public static ExecutorService newFixedThreadPool(int n) { return newFixedThreadPool(n, defaultThreadFactory()); }
    public static ExecutorService newFixedThreadPool(int n, ThreadFactory f) { return new ThreadPoolExecutor(n, n, 0, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), f); }
    public static ExecutorService newCachedThreadPool() { return newCachedThreadPool(defaultThreadFactory()); }
    public static ExecutorService newCachedThreadPool(ThreadFactory f) { return new ThreadPoolExecutor(0, Integer.MAX_VALUE, 60, TimeUnit.SECONDS, new SynchronousQueue<>(), f); }
    public static ExecutorService newSingleThreadExecutor() { return newSingleThreadExecutor(defaultThreadFactory()); }
    public static ExecutorService newSingleThreadExecutor(ThreadFactory f) { return new Plain(newFixedThreadPool(1, f)); }
    public static ScheduledExecutorService newScheduledThreadPool(int core) { return new ScheduledThreadPoolExecutor(core); }
    public static ScheduledExecutorService newScheduledThreadPool(int core, ThreadFactory f) { return new ScheduledThreadPoolExecutor(core, f); }
    public static ScheduledExecutorService newSingleThreadScheduledExecutor() { return new Timed(new ScheduledThreadPoolExecutor(1)); }
    public static ScheduledExecutorService newSingleThreadScheduledExecutor(ThreadFactory f) { return new Timed(new ScheduledThreadPoolExecutor(1, f)); }
    public static ExecutorService newWorkStealingPool() { return newWorkStealingPool(Runtime.getRuntime().availableProcessors()); }
    public static ExecutorService newWorkStealingPool(int n) { return new ForkJoinPool(n, ForkJoinPool.defaultForkJoinWorkerThreadFactory, null, true); }
    public static ExecutorService unconfigurableExecutorService(ExecutorService e) { if (e == null) throw new NullPointerException(); return new Plain(e); }
    public static ScheduledExecutorService unconfigurableScheduledExecutorService(ScheduledExecutorService e) { if (e == null) throw new NullPointerException(); return new Timed(e); }

    public static ThreadFactory defaultThreadFactory() { return new Factory(); }
    public static ThreadFactory privilegedThreadFactory() { return new Factory(); }
    private static final class Factory implements ThreadFactory {
        private static int pools;
        private final int pool = ++pools;
        private final ThreadGroup group = Thread.currentThread().getThreadGroup();
        private int threads;
        public Thread newThread(Runnable r) {
            Thread t = new Thread(group, r, "pool-" + pool + "-thread-" + ++threads, 0);
            if (t.isDaemon()) t.setDaemon(false);
            if (t.getPriority() != Thread.NORM_PRIORITY) t.setPriority(Thread.NORM_PRIORITY);
            return t;
        }
    }

    public static <T> Callable<T> callable(Runnable r, T result) { if (r == null) throw new NullPointerException(); return new RunnableAdapter<>(r, result); }
    public static Callable<Object> callable(Runnable r) { return callable(r, null); }
    public static <T> Callable<T> privilegedCallable(Callable<T> c) { if (c == null) throw new NullPointerException(); return c; }
    public static <T> Callable<T> privilegedCallableUsingCurrentClassLoader(Callable<T> c) { return privilegedCallable(c); }
    private static final class RunnableAdapter<T> implements Callable<T> {
        private final Runnable task;
        private final T result;
        RunnableAdapter(Runnable task, T result) { this.task = task; this.result = result; }
        public T call() { task.run(); return result; }
        public String toString() { return super.toString() + "[Wrapped task = " + task + "]"; }
    }

    /** Shows no more of an executor than that it is one. */
    private static class Plain implements ExecutorService {
        private final ExecutorService e;
        Plain(ExecutorService e) { this.e = e; }
        public void execute(Runnable r) { e.execute(r); }
        public void shutdown() { e.shutdown(); }
        public List<Runnable> shutdownNow() { return e.shutdownNow(); }
        public boolean isShutdown() { return e.isShutdown(); }
        public boolean isTerminated() { return e.isTerminated(); }
        public boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException { return e.awaitTermination(time, unit); }
        public Future<?> submit(Runnable r) { return e.submit(r); }
        public <T> Future<T> submit(Callable<T> c) { return e.submit(c); }
        public <T> Future<T> submit(Runnable r, T result) { return e.submit(r, result); }
        public <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> c) throws InterruptedException { return e.invokeAll(c); }
        public <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> c, long time, TimeUnit unit) throws InterruptedException { return e.invokeAll(c, time, unit); }
        public <T> T invokeAny(Collection<? extends Callable<T>> c) throws InterruptedException, ExecutionException { return e.invokeAny(c); }
        public <T> T invokeAny(Collection<? extends Callable<T>> c, long time, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException { return e.invokeAny(c, time, unit); }
    }
    private static final class Timed extends Plain implements ScheduledExecutorService {
        private final ScheduledExecutorService e;
        Timed(ScheduledExecutorService e) { super(e); this.e = e; }
        public ScheduledFuture<?> schedule(Runnable r, long delay, TimeUnit unit) { return e.schedule(r, delay, unit); }
        public <V> ScheduledFuture<V> schedule(Callable<V> c, long delay, TimeUnit unit) { return e.schedule(c, delay, unit); }
        public ScheduledFuture<?> scheduleAtFixedRate(Runnable r, long delay, long period, TimeUnit unit) { return e.scheduleAtFixedRate(r, delay, period, unit); }
        public ScheduledFuture<?> scheduleWithFixedDelay(Runnable r, long delay, long pause, TimeUnit unit) { return e.scheduleWithFixedDelay(r, delay, pause, unit); }
    }
}
