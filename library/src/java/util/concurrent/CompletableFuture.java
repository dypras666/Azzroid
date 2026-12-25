package java.util.concurrent;

import azz.Line;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** A result that comes later, with what follows it. "At once" is explained in azz.Line. */
public class CompletableFuture<T> implements Future<T>, CompletionStage<T> {
    public interface AsynchronousCompletionTask { }

    // Not private, or other classes in here would need a method for each of them.
    boolean done;
    T value;
    Throwable error;
    private int $ticks;
    /** What follows; the last that came is the first. */
    Link next;
    private int links, most = 16;

    public CompletableFuture() { }

    static final class Link { final Step<?, ?> step; Link next; Link(Step<?, ?> s) { step = s; } }
    private interface Work<T, U> { void run(T v, Throwable t, CompletableFuture<U> to) throws Throwable; }
    /** When something begins: after this one, after both, after the first of both. And with what: a value, an exception. */
    private static final int ONE = 0, BOTH = 1, EITHER = 2, GOOD = 1, BAD = 2;

    /** Something to do when the results that it needs are there. */
    static final class Step<T, U> implements Runnable, AsynchronousCompletionTask {
        final CompletableFuture<T> a, b;
        final int when, on;
        final Executor by;
        final Work<T, U> work;
        final CompletableFuture<U> to;
        boolean begun;
        Step(CompletableFuture<T> a, CompletableFuture<T> b, int when, int on, Executor by, Work<T, U> work, CompletableFuture<U> to) { this.a = a; this.b = b; this.when = when; this.on = on; this.by = by; this.work = work; this.to = to; }

        /** Begin if it is time. The answer is what may be complete now. */
        @SuppressWarnings("unchecked")
        CompletableFuture<U> fire() {
            // At once until `begun`.
            if (begun || !(when == ONE ? a.done : when == BOTH ? a.done && b.done : a.done || b.done)) return null;
            begun = true;
            Throwable t = when == EITHER && !a.done ? b.error : when == BOTH && a.error == null ? b.error : a.error;
            if (to.done) return to;
            // What the step is not made for goes past it, also past its executor.
            if ((on & (t == null ? GOOD : BAD)) == 0) { if (t != null) to.fail(t); else to.end((U) a.value, null); }
            else if (by == null) go();
            else try { by.execute(this); } catch (Throwable e) { to.fail(e); }
            return to;
        }
        private void go() {
            if (to.done) return;
            CompletableFuture<T> s = when == EITHER && !a.done ? b : a;
            try { work.run(s.value, s.error, to); } catch (Throwable e) { to.fail(e); }
        }
        public void run() { go(); to.post(); }
    }

    /** Be complete. What follows begins with post(). */
    final boolean end(T v, Throwable e) {
        // At once.
        if (done) return false;
        value = v;
        error = e;
        done = true;
        $ticks++;
        Line.tellAll(this);
        return true;
    }
    final boolean fail(Throwable e) { return end(null, e instanceof CompletionException ? e : new CompletionException(e)); }
    /** Begin with what follows, and with what follows that: in a loop, as chains can be long. */
    final void post() {
        if (!done) return;
        // At once: these belong to this thread now.
        Link todo = next;
        next = null;
        while (todo != null) {
            CompletableFuture<?> f = todo.step.fire();
            todo = todo.next;
            if (f == null || !f.done) continue;
            Link l = f.next;
            f.next = null;
            while (l != null) { Link n = l.next; l.next = todo; todo = l; l = n; }
        }
    }
    /** Let `s` follow. False if this is complete already. */
    private boolean add(Step<?, ?> s) {
        Link l = new Link(s);
        if (++links > most) sweep();
        // At once.
        if (done) return false;
        l.next = next;
        next = l;
        return true;
    }
    /** Forget what need not follow any more: one future may live long and be in many races. */
    private void sweep() {
        int n = 0;
        for (Link before = null, l = next; l != null && !done; l = l.next) {
            // At once.
            if (!l.step.to.done) { before = l; n++; }
            else if (before != null) before.next = l.next;
            else if (next == l) next = l.next;
        }
        links = n;
        most = Math.max(16, 2 * n);
    }
    private <U> CompletableFuture<U> follow(CompletableFuture<T> b, int when, int on, Executor by, CompletableFuture<U> to, Work<T, U> w) {
        Step<T, U> s = new Step<>(this, b, when, on, by, w, to);
        boolean x = add(s), y = b == null || b == this || b.add(s);
        if (!x || !y) s.fire();
        return to;
    }
    private <U> CompletableFuture<U> then(int on, Executor by, Work<T, U> w) { return follow(null, ONE, on, by, newIncompleteFuture(), w); }
    @SuppressWarnings("unchecked")
    private <U, V> CompletableFuture<V> both(CompletionStage<U> o, Executor by, BiFunction<? super T, ? super U, ? extends V> f) {
        CompletableFuture<U> b = o.toCompletableFuture();
        return follow((CompletableFuture<T>) b, BOTH, GOOD, by, newIncompleteFuture(), (v, t, to) -> to.end(f.apply(v, b.value), null));
    }
    @SuppressWarnings("unchecked")
    private <U> CompletableFuture<U> either(CompletionStage<?> o, Executor by, Function<? super T, ? extends U> f) {
        return follow((CompletableFuture<T>) o.toCompletableFuture(), EITHER, GOOD, by, newIncompleteFuture(), (v, t, to) -> to.end(f.apply(v), null));
    }
    /** `to` ends as this one does. */
    private <U> CompletableFuture<U> relay(CompletableFuture<U> to) { return follow(null, ONE, 0, null, to, null); }

    private static <F> F some(F f) { if (f == null) throw new NullPointerException(); return f; }
    private static <F> Function<F, Void> of(Runnable r) { some(r); return v -> { r.run(); return null; }; }
    private static <F> Function<F, Void> of(Consumer<? super F> c) { some(c); return v -> { c.accept(v); return null; }; }
    private <U> CompletableFuture<U> apply(Executor by, Function<? super T, ? extends U> f) { some(f); return then(GOOD, by, (v, t, to) -> to.end(f.apply(v), null)); }
    private <U> CompletableFuture<U> compose(int on, Executor by, BiFunction<T, Throwable, ? extends CompletionStage<U>> f) {
        return then(on, by, (v, t, to) -> { CompletableFuture<U> g = f.apply(v, t).toCompletableFuture(); g.relay(to); });
    }
    private CompletableFuture<T> when(Executor by, BiConsumer<? super T, ? super Throwable> f) {
        some(f);
        return then(GOOD | BAD, by, (v, t, to) -> {
            try { f.accept(v, t); } catch (Throwable e) { if (t == null) throw e; if (t != e) t.addSuppressed(e); }
            if (t != null) to.fail(t); else to.end(v, null);
        });
    }

    public <U> CompletableFuture<U> thenApply(Function<? super T, ? extends U> f) { return apply(null, f); }
    public <U> CompletableFuture<U> thenApplyAsync(Function<? super T, ? extends U> f) { return apply(defaultExecutor(), f); }
    public <U> CompletableFuture<U> thenApplyAsync(Function<? super T, ? extends U> f, Executor e) { return apply(some(e), f); }
    public CompletableFuture<Void> thenAccept(Consumer<? super T> f) { return apply(null, of(f)); }
    public CompletableFuture<Void> thenAcceptAsync(Consumer<? super T> f) { return apply(defaultExecutor(), of(f)); }
    public CompletableFuture<Void> thenAcceptAsync(Consumer<? super T> f, Executor e) { return apply(some(e), of(f)); }
    public CompletableFuture<Void> thenRun(Runnable f) { return apply(null, of(f)); }
    public CompletableFuture<Void> thenRunAsync(Runnable f) { return apply(defaultExecutor(), of(f)); }
    public CompletableFuture<Void> thenRunAsync(Runnable f, Executor e) { return apply(some(e), of(f)); }
    public <U, V> CompletableFuture<V> thenCombine(CompletionStage<? extends U> o, BiFunction<? super T, ? super U, ? extends V> f) { return both(o, null, some(f)); }
    public <U, V> CompletableFuture<V> thenCombineAsync(CompletionStage<? extends U> o, BiFunction<? super T, ? super U, ? extends V> f) { return both(o, defaultExecutor(), some(f)); }
    public <U, V> CompletableFuture<V> thenCombineAsync(CompletionStage<? extends U> o, BiFunction<? super T, ? super U, ? extends V> f, Executor e) { return both(o, some(e), some(f)); }
    private <U> CompletableFuture<Void> acceptBoth(CompletionStage<? extends U> o, BiConsumer<? super T, ? super U> f, Executor e) { some(f); return both(o, e, (v, u) -> { f.accept(v, u); return null; }); }
    public <U> CompletableFuture<Void> thenAcceptBoth(CompletionStage<? extends U> o, BiConsumer<? super T, ? super U> f) { return acceptBoth(o, f, null); }
    public <U> CompletableFuture<Void> thenAcceptBothAsync(CompletionStage<? extends U> o, BiConsumer<? super T, ? super U> f) { return acceptBoth(o, f, defaultExecutor()); }
    public <U> CompletableFuture<Void> thenAcceptBothAsync(CompletionStage<? extends U> o, BiConsumer<? super T, ? super U> f, Executor e) { return acceptBoth(o, f, some(e)); }
    private CompletableFuture<Void> runBoth(CompletionStage<?> o, Runnable f, Executor e) { some(f); return both(o, e, (v, u) -> { f.run(); return null; }); }
    public CompletableFuture<Void> runAfterBoth(CompletionStage<?> o, Runnable f) { return runBoth(o, f, null); }
    public CompletableFuture<Void> runAfterBothAsync(CompletionStage<?> o, Runnable f) { return runBoth(o, f, defaultExecutor()); }
    public CompletableFuture<Void> runAfterBothAsync(CompletionStage<?> o, Runnable f, Executor e) { return runBoth(o, f, some(e)); }
    public <U> CompletableFuture<U> applyToEither(CompletionStage<? extends T> o, Function<? super T, U> f) { return either(o, null, some(f)); }
    public <U> CompletableFuture<U> applyToEitherAsync(CompletionStage<? extends T> o, Function<? super T, U> f) { return either(o, defaultExecutor(), some(f)); }
    public <U> CompletableFuture<U> applyToEitherAsync(CompletionStage<? extends T> o, Function<? super T, U> f, Executor e) { return either(o, some(e), some(f)); }
    public CompletableFuture<Void> acceptEither(CompletionStage<? extends T> o, Consumer<? super T> f) { return either(o, null, of(f)); }
    public CompletableFuture<Void> acceptEitherAsync(CompletionStage<? extends T> o, Consumer<? super T> f) { return either(o, defaultExecutor(), of(f)); }
    public CompletableFuture<Void> acceptEitherAsync(CompletionStage<? extends T> o, Consumer<? super T> f, Executor e) { return either(o, some(e), of(f)); }
    public CompletableFuture<Void> runAfterEither(CompletionStage<?> o, Runnable f) { return either(o, null, of(f)); }
    public CompletableFuture<Void> runAfterEitherAsync(CompletionStage<?> o, Runnable f) { return either(o, defaultExecutor(), of(f)); }
    public CompletableFuture<Void> runAfterEitherAsync(CompletionStage<?> o, Runnable f, Executor e) { return either(o, some(e), of(f)); }
    public <U> CompletableFuture<U> thenCompose(Function<? super T, ? extends CompletionStage<U>> f) { some(f); return compose(GOOD, null, (v, t) -> f.apply(v)); }
    public <U> CompletableFuture<U> thenComposeAsync(Function<? super T, ? extends CompletionStage<U>> f) { return thenComposeAsync(f, defaultExecutor()); }
    public <U> CompletableFuture<U> thenComposeAsync(Function<? super T, ? extends CompletionStage<U>> f, Executor e) { some(f); return compose(GOOD, some(e), (v, t) -> f.apply(v)); }
    private <U> CompletableFuture<U> handle(Executor by, BiFunction<? super T, Throwable, ? extends U> f) { some(f); return then(GOOD | BAD, by, (v, t, to) -> to.end(f.apply(v, t), null)); }
    public <U> CompletableFuture<U> handle(BiFunction<? super T, Throwable, ? extends U> f) { return handle(null, f); }
    public <U> CompletableFuture<U> handleAsync(BiFunction<? super T, Throwable, ? extends U> f) { return handle(defaultExecutor(), f); }
    public <U> CompletableFuture<U> handleAsync(BiFunction<? super T, Throwable, ? extends U> f, Executor e) { return handle(some(e), f); }
    public CompletableFuture<T> whenComplete(BiConsumer<? super T, ? super Throwable> f) { return when(null, f); }
    public CompletableFuture<T> whenCompleteAsync(BiConsumer<? super T, ? super Throwable> f) { return when(defaultExecutor(), f); }
    public CompletableFuture<T> whenCompleteAsync(BiConsumer<? super T, ? super Throwable> f, Executor e) { return when(some(e), f); }
    private CompletableFuture<T> rescue(Executor by, Function<Throwable, ? extends T> f) { some(f); return then(BAD, by, (v, t, to) -> to.end(f.apply(t), null)); }
    public CompletableFuture<T> exceptionally(Function<Throwable, ? extends T> f) { return rescue(null, f); }
    public CompletableFuture<T> exceptionallyAsync(Function<Throwable, ? extends T> f) { return rescue(defaultExecutor(), f); }
    public CompletableFuture<T> exceptionallyAsync(Function<Throwable, ? extends T> f, Executor e) { return rescue(some(e), f); }
    public CompletableFuture<T> exceptionallyCompose(Function<Throwable, ? extends CompletionStage<T>> f) { some(f); return compose(BAD, null, (v, t) -> f.apply(t)); }
    public CompletableFuture<T> exceptionallyComposeAsync(Function<Throwable, ? extends CompletionStage<T>> f) { return exceptionallyComposeAsync(f, defaultExecutor()); }
    public CompletableFuture<T> exceptionallyComposeAsync(Function<Throwable, ? extends CompletionStage<T>> f, Executor e) { some(f); return compose(BAD, some(e), (v, t) -> f.apply(t)); }
    public CompletableFuture<T> toCompletableFuture() { return this; }

    private static final class AsyncSupply<U> implements Runnable, AsynchronousCompletionTask {
        private final CompletableFuture<U> to;
        private final Supplier<? extends U> from;
        AsyncSupply(CompletableFuture<U> to, Supplier<? extends U> from) { this.to = to; this.from = some(from); }
        public void run() {
            if (!to.done) try { to.end(from.get(), null); } catch (Throwable e) { to.fail(e); }
            to.post();
        }
    }
    private static final class Each implements Executor { public void execute(Runnable r) { Thread t = new Thread(some(r)); t.setDaemon(true); t.start(); } }
    /** Where things are done if no executor is given. */
    private static final class Pool { static final Executor IT = ForkJoinPool.getCommonPoolParallelism() > 1 ? ForkJoinPool.commonPool() : new Each(); }
    public Executor defaultExecutor() { return Pool.IT; }
    public static <U> CompletableFuture<U> supplyAsync(Supplier<U> s) { return supplyAsync(s, Pool.IT); }
    public static <U> CompletableFuture<U> supplyAsync(Supplier<U> s, Executor e) { return new CompletableFuture<U>().completeAsync(s, e); }
    public static CompletableFuture<Void> runAsync(Runnable r) { return runAsync(r, Pool.IT); }
    public static CompletableFuture<Void> runAsync(Runnable r, Executor e) { some(r); return supplyAsync(() -> { r.run(); return null; }, e); }
    public CompletableFuture<T> completeAsync(Supplier<? extends T> s) { return completeAsync(s, defaultExecutor()); }
    public CompletableFuture<T> completeAsync(Supplier<? extends T> s, Executor e) { AsyncSupply<T> r = new AsyncSupply<>(this, s); some(e).execute(r); return this; }
    private static <U, F extends CompletableFuture<U>> F ended(F f, U v, Throwable e) { f.end(v, e); return f; }
    public static <U> CompletableFuture<U> completedFuture(U v) { return ended(new CompletableFuture<U>(), v, null); }
    public static <U> CompletionStage<U> completedStage(U v) { return ended(new Stage<U>(), v, null); }
    public static <U> CompletableFuture<U> failedFuture(Throwable e) { return ended(new CompletableFuture<U>(), null, some(e)); }
    public static <U> CompletionStage<U> failedStage(Throwable e) { return ended(new Stage<U>(), null, some(e)); }

    public static CompletableFuture<Void> allOf(CompletableFuture<?>... all) {
        for (CompletableFuture<?> f : all) some(f);
        return all.length == 0 ? completedFuture(null) : all(all, 0, all.length);
    }
    /** After those from `a` to `b`, by halves. The exception of the first one that has one counts. */
    private static CompletableFuture<Void> all(CompletableFuture<?>[] l, int a, int b) {
        if (b - a == 1) return l[a].thenRun(() -> { });
        int m = (a + b) >>> 1;
        return (m - a == 1 ? l[a] : all(l, a, m)).runAfterBoth(b - m == 1 ? l[m] : all(l, m, b), () -> { });
    }
    @SuppressWarnings("unchecked")
    public static CompletableFuture<Object> anyOf(CompletableFuture<?>... all) {
        for (CompletableFuture<?> f : all) some(f);
        CompletableFuture<Object> to = new CompletableFuture<>();
        for (CompletableFuture<?> f : all) { if (to.done) break; ((CompletableFuture<Object>) f).relay(to); }
        return to;
    }

    public boolean complete(T v) { boolean was = end(v, null); post(); return was; }
    public boolean completeExceptionally(Throwable e) { boolean was = end(null, some(e)); post(); return was; }
    public boolean cancel(boolean interrupt) { boolean was = !done && end(null, new CancellationException()); post(); return was || isCancelled(); }
    public boolean isDone() { return done; }
    public boolean isCancelled() { return error instanceof CancellationException; }
    public boolean isCompletedExceptionally() { return error != null; }
    public void obtrudeValue(T v) { force(v, null); }
    public void obtrudeException(Throwable e) { force(null, some(e)); }
    private void force(T v, Throwable e) { value = v; error = e; done = true; $ticks++; Line.tellAll(this); post(); }

    private boolean await(boolean deaf, boolean timed, long nanos) throws InterruptedException {
        if (done) return true;
        if (!deaf) Line.check();
        long end = timed ? System.nanoTime() + nanos : 0;
        ForkJoinPool p = ForkJoinPool.here();
        if (p != null) p.waits(1);
        try {
            for (;;) {
                int t = $ticks;
                if (done) return true;
                long left = timed ? end - System.nanoTime() : -1;
                if (timed && left <= 0) return done;
                if (deaf) Line.awaitDeaf(this, t, left); else Line.await(this, t, left);
            }
        } finally { if (p != null) p.waits(-1); }
    }
    private T report() throws ExecutionException {
        Throwable e = error;
        if (e == null) return value;
        if (e instanceof CancellationException) throw (CancellationException) e;
        throw new ExecutionException(e instanceof CompletionException && e.getCause() != null ? e.getCause() : e);
    }
    private T reportJoin() {
        Throwable e = error;
        if (e == null) return value;
        if (e instanceof CancellationException) throw (CancellationException) e;
        throw e instanceof CompletionException ? (CompletionException) e : new CompletionException(e);
    }
    public T get() throws InterruptedException, ExecutionException { await(false, false, 0); return report(); }
    public T get(long time, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
        if (!await(false, true, unit.toNanos(time))) throw new TimeoutException();
        return report();
    }
    public T join() { try { await(true, false, 0); } catch (InterruptedException e) { throw new AssertionError(e); } return reportJoin(); }
    public T getNow(T other) { return done ? reportJoin() : other; }

    public int getNumberOfDependents() { int n = 0; for (Link l = next; l != null; l = l.next) n++; return n; }
    public String toString() {
        int n = getNumberOfDependents();
        return super.toString() + (!done ? n == 0 ? "[Not completed]" : "[Not completed, " + n + " dependents]" : error != null ? "[Completed exceptionally: " + error + "]" : "[Completed normally]");
    }

    public <U> CompletableFuture<U> newIncompleteFuture() { return new CompletableFuture<>(); }
    public CompletableFuture<T> copy() { return relay(newIncompleteFuture()); }
    public CompletionStage<T> minimalCompletionStage() { return relay(new Stage<T>()); }

    /** The thread that waits for the time to come. */
    private static final class Clock {
        static final ScheduledThreadPoolExecutor IT = new ScheduledThreadPoolExecutor(1, r -> { Thread t = new Thread(r, "CompletableFutureDelayScheduler"); t.setDaemon(true); return t; });
        static { IT.setRemoveOnCancelPolicy(true); }
    }
    private CompletableFuture<T> late(Runnable r, long time, TimeUnit unit) {
        some(unit);
        if (done) return this;
        Future<?> f = Clock.IT.schedule(r, time, unit);
        whenComplete((v, t) -> f.cancel(false));
        return this;
    }
    public CompletableFuture<T> orTimeout(long time, TimeUnit unit) { return late(() -> completeExceptionally(new TimeoutException()), time, unit); }
    public CompletableFuture<T> completeOnTimeout(T v, long time, TimeUnit unit) { return late(() -> complete(v), time, unit); }
    public static Executor delayedExecutor(long time, TimeUnit unit) { return delayedExecutor(time, unit, Pool.IT); }
    public static Executor delayedExecutor(long time, TimeUnit unit, Executor e) { some(unit); some(e); return r -> Clock.IT.schedule(() -> e.execute(r), time, unit); }

    /** Shows only that it is a CompletionStage. */
    private static final class Stage<T> extends CompletableFuture<T> {
        private static <X> X no() { throw new UnsupportedOperationException(); }
        public <U> CompletableFuture<U> newIncompleteFuture() { return new Stage<>(); }
        public CompletableFuture<T> toCompletableFuture() { return super.relay(new CompletableFuture<T>()); }
        public T get() { return no(); }
        public T get(long time, TimeUnit unit) { return no(); }
        public T getNow(T other) { return no(); }
        public T join() { return no(); }
        public boolean complete(T v) { return no(); }
        public boolean completeExceptionally(Throwable e) { return no(); }
        public boolean cancel(boolean interrupt) { return no(); }
        public void obtrudeValue(T v) { no(); }
        public void obtrudeException(Throwable e) { no(); }
        public boolean isDone() { return no(); }
        public boolean isCancelled() { return no(); }
        public boolean isCompletedExceptionally() { return no(); }
        public int getNumberOfDependents() { return no(); }
        public CompletableFuture<T> completeAsync(Supplier<? extends T> s, Executor e) { return no(); }
        public CompletableFuture<T> completeAsync(Supplier<? extends T> s) { return no(); }
        public CompletableFuture<T> orTimeout(long time, TimeUnit unit) { return no(); }
        public CompletableFuture<T> completeOnTimeout(T v, long time, TimeUnit unit) { return no(); }
        public String toString() { return "java.util.concurrent.CompletableFuture$MinimalStage@" + Integer.toHexString(hashCode()) + (!done ? "[Not completed]" : error != null ? "[Completed exceptionally: " + error + "]" : "[Completed normally]"); }
    }
}
