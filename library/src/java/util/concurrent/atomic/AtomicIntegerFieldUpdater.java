package java.util.concurrent.atomic;

import java.util.function.IntBinaryOperator;
import java.util.function.IntUnaryOperator;

/** Changes an int field of other objects without a lock. */
public abstract class AtomicIntegerFieldUpdater<T> {
    protected AtomicIntegerFieldUpdater() { }
    public static <U> AtomicIntegerFieldUpdater<U> newUpdater(Class<U> of, String field) { return new azz.IntUpdater<>(of, field); }

    public abstract boolean compareAndSet(T o, int expect, int update);
    public abstract boolean weakCompareAndSet(T o, int expect, int update);
    public abstract void set(T o, int v);
    public abstract void lazySet(T o, int v);
    public abstract int get(T o);

    public int getAndSet(T o, int v) { for (;;) { int x = get(o); if (compareAndSet(o, x, v)) return x; } }
    public int getAndAdd(T o, int n) { for (;;) { int x = get(o); if (compareAndSet(o, x, x + n)) return x; } }
    public int getAndIncrement(T o) { return getAndAdd(o, 1); }
    public int getAndDecrement(T o) { return getAndAdd(o, -1); }
    public int addAndGet(T o, int n) { return getAndAdd(o, n) + n; }
    public int incrementAndGet(T o) { return addAndGet(o, 1); }
    public int decrementAndGet(T o) { return addAndGet(o, -1); }

    public final int getAndUpdate(T o, IntUnaryOperator f) { for (;;) { int v = get(o); if (compareAndSet(o, v, f.applyAsInt(v))) return v; } }
    public final int updateAndGet(T o, IntUnaryOperator f) { for (;;) { int v = get(o), n = f.applyAsInt(v); if (compareAndSet(o, v, n)) return n; } }
    public final int getAndAccumulate(T o, int x, IntBinaryOperator f) { for (;;) { int v = get(o); if (compareAndSet(o, v, f.applyAsInt(v, x))) return v; } }
    public final int accumulateAndGet(T o, int x, IntBinaryOperator f) { for (;;) { int v = get(o), n = f.applyAsInt(v, x); if (compareAndSet(o, v, n)) return n; } }
}
