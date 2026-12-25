package android.os;

import java.util.ArrayDeque;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public abstract class AsyncTask<Params, Progress, Result> {
    public enum Status { PENDING, RUNNING, FINISHED }

    private static int threads;
    private static ThreadPoolExecutor pool(int core, int max, BlockingQueue<Runnable> q) { return new ThreadPoolExecutor(core, max, 3, TimeUnit.SECONDS, q, r -> new Thread(r, "AsyncTask #" + ++threads)); }
    /** Many at the same time; what is too much waits for five more threads. */
    public static final Executor THREAD_POOL_EXECUTOR;
    /** One after the other. */
    public static final Executor SERIAL_EXECUTOR = new Serial();
    static {
        ThreadPoolExecutor more = pool(5, 5, new LinkedBlockingQueue<>()), p = pool(1, 20, new SynchronousQueue<>());
        more.allowCoreThreadTimeOut(true);
        p.setRejectedExecutionHandler((r, e) -> more.execute(r));
        THREAD_POOL_EXECUTOR = p;
    }
    private static Executor standard = SERIAL_EXECUTOR;
    private static final class Serial implements Executor {
        private final ArrayDeque<Runnable> waiting = new ArrayDeque<>();
        private boolean busy;
        public synchronized void execute(Runnable r) { if (r == null) throw new NullPointerException(); if (busy) waiting.add(r); else begin(r); }
        private void begin(Runnable r) { busy = true; THREAD_POOL_EXECUTOR.execute(() -> { try { r.run(); } finally { ended(); } }); }
        private synchronized void ended() { Runnable r = waiting.poll(); if (r == null) busy = false; else begin(r); }
    }
    private static final class Main { static final Handler HANDLER = new Handler(Looper.getMainLooper()); }

    private final FutureTask<Result> work = new FutureTask<Result>(this::work) { protected void done() { ended(); } };
    private Params[] params;
    private Status status = Status.PENDING;
    private boolean cancelled, begun;

    public AsyncTask() { }

    private Result work() {
        begun = true;
        Result r = null;
        try { return r = doInBackground(params); }
        catch (Throwable e) { cancelled = true; throw e; }
        finally { give(r); }
    }
    private void ended() {
        try { work.get(); }
        catch (InterruptedException ignored) { }
        catch (ExecutionException e) { throw new RuntimeException("An error occurred while executing doInBackground()", e.getCause()); }
        catch (CancellationException e) { if (!begun) give(null); }
    }
    private void give(Result r) { Main.HANDLER.post(() -> { if (cancelled) onCancelled(r); else onPostExecute(r); status = Status.FINISHED; }); }

    protected abstract Result doInBackground(Params... params);
    protected void onPreExecute() { }
    protected void onPostExecute(Result r) { }
    protected void onProgressUpdate(Progress... values) { }
    protected void onCancelled(Result r) { onCancelled(); }
    protected void onCancelled() { }

    public final Status getStatus() { return status; }
    public final boolean isCancelled() { return cancelled; }
    public final boolean cancel(boolean interrupt) { cancelled = true; return work.cancel(interrupt); }
    public final Result get() throws InterruptedException, ExecutionException { return work.get(); }
    public final Result get(long time, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException { return work.get(time, unit); }
    public final AsyncTask<Params, Progress, Result> execute(Params... params) { return executeOnExecutor(standard, params); }
    public final AsyncTask<Params, Progress, Result> executeOnExecutor(Executor e, Params... params) {
        if (status == Status.RUNNING) throw new IllegalStateException("Cannot execute task: the task is already running.");
        if (status == Status.FINISHED) throw new IllegalStateException("Cannot execute task: the task has already been executed (a task can be executed only once)");
        status = Status.RUNNING;
        onPreExecute();
        this.params = params;
        e.execute(work);
        return this;
    }
    public static void execute(Runnable r) { standard.execute(r); }
    protected final void publishProgress(Progress... values) { if (!cancelled) Main.HANDLER.post(() -> onProgressUpdate(values)); }
}
