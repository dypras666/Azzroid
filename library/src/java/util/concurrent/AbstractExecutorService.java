package java.util.concurrent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;

public abstract class AbstractExecutorService implements ExecutorService {
    protected <T> RunnableFuture<T> newTaskFor(Runnable r, T value) { return new FutureTask<>(r, value); }
    protected <T> RunnableFuture<T> newTaskFor(Callable<T> c) { return new FutureTask<>(c); }
    private <T> Future<T> begin(RunnableFuture<T> f) { execute(f); return f; }
    public Future<?> submit(Runnable r) { if (r == null) throw new NullPointerException(); return begin(newTaskFor(r, null)); }
    public <T> Future<T> submit(Runnable r, T result) { if (r == null) throw new NullPointerException(); return begin(newTaskFor(r, result)); }
    public <T> Future<T> submit(Callable<T> c) { if (c == null) throw new NullPointerException(); return begin(newTaskFor(c)); }

    private static <T> void cancel(List<Future<T>> l, int from) { for (int i = from; i < l.size(); i++) l.get(i).cancel(true); }

    public <T> T invokeAny(Collection<? extends Callable<T>> tasks) throws InterruptedException, ExecutionException {
        try { return any(tasks, false, 0); } catch (TimeoutException e) { throw new AssertionError(e); }
    }
    public <T> T invokeAny(Collection<? extends Callable<T>> tasks, long time, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException { return any(tasks, true, unit.toNanos(time)); }
    private <T> T any(Collection<? extends Callable<T>> tasks, boolean timed, long nanos) throws InterruptedException, ExecutionException, TimeoutException {
        if (tasks.isEmpty()) throw new IllegalArgumentException();
        ExecutorCompletionService<T> s = new ExecutorCompletionService<>(this);
        ArrayList<Future<T>> all = new ArrayList<>();
        Iterator<? extends Callable<T>> i = tasks.iterator();
        long end = timed ? System.nanoTime() + nanos : 0;
        ExecutionException why = new ExecutionException((Throwable) null);
        int active = 0;
        try {
            // One more begins as long as none of the others has come to an end.
            for (;;) {
                Future<T> f = active > 0 ? s.poll() : null;
                if (f == null) {
                    if (i.hasNext()) { all.add(s.submit(i.next())); active++; continue; }
                    if (active == 0) throw why;
                    if (!timed) f = s.take();
                    else if ((f = s.poll(end - System.nanoTime(), TimeUnit.NANOSECONDS)) == null) throw new TimeoutException();
                }
                active--;
                try { return f.get(); }
                catch (ExecutionException e) { why = e; }
                catch (RuntimeException e) { why = new ExecutionException(e); }
            }
        } finally { cancel(all, 0); }
    }

    public <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> tasks) throws InterruptedException { return all(tasks, false, 0); }
    public <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> tasks, long time, TimeUnit unit) throws InterruptedException { return all(tasks, true, unit.toNanos(time)); }
    private <T> List<Future<T>> all(Collection<? extends Callable<T>> tasks, boolean timed, long nanos) throws InterruptedException {
        long end = timed ? System.nanoTime() + nanos : 0;
        ArrayList<Future<T>> all = new ArrayList<>(tasks.size());
        // Those before `done` have come to their end.
        int done = 0;
        try {
            for (Callable<T> c : tasks) all.add(newTaskFor(c));
            for (Future<T> f : all) {
                if (timed && end - System.nanoTime() <= 0) return all;
                execute((Runnable) f);
            }
            for (; done < all.size(); done++) {
                Future<T> f = all.get(done);
                if (f.isDone()) continue;
                try { if (timed) f.get(end - System.nanoTime(), TimeUnit.NANOSECONDS); else f.get(); }
                catch (CancellationException | ExecutionException ignored) { }
                catch (TimeoutException e) { return all; }
            }
            return all;
        } finally { cancel(all, done); }
    }
}
