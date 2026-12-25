package java.util.concurrent;

public interface Future<V> {
    boolean cancel(boolean mayInterruptIfRunning);
    boolean isCancelled();
    boolean isDone();
    V get() throws InterruptedException, ExecutionException;
    V get(long timeout, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException;

    enum State { RUNNING, SUCCESS, FAILED, CANCELLED }
    default State state() { return !isDone() ? State.RUNNING : isCancelled() ? State.CANCELLED : why() == null ? State.SUCCESS : State.FAILED; }
    default V resultNow() {
        if (!isDone()) throw new IllegalStateException("Task has not completed");
        if (isCancelled()) throw new IllegalStateException("Task was cancelled");
        boolean interrupted = false;
        try {
            for (;;) try { return get(); } catch (InterruptedException e) { interrupted = true; } catch (ExecutionException e) { throw new IllegalStateException("Task completed with exception"); }
        } finally { if (interrupted) Thread.currentThread().interrupt(); }
    }
    default Throwable exceptionNow() {
        if (!isDone()) throw new IllegalStateException("Task has not completed");
        if (isCancelled()) throw new IllegalStateException("Task was cancelled");
        Throwable e = why();
        if (e == null) throw new IllegalStateException("Task completed with a result");
        return e;
    }
    /** What it failed with, null if it did not. Only when it is done. */
    private Throwable why() {
        boolean interrupted = false;
        try {
            for (;;) try { get(); return null; } catch (InterruptedException e) { interrupted = true; } catch (ExecutionException e) { return e.getCause(); }
        } finally { if (interrupted) Thread.currentThread().interrupt(); }
    }
}
