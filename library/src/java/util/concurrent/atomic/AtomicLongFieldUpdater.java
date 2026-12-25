package java.util.concurrent.atomic;

import java.util.function.LongBinaryOperator;
import java.util.function.LongUnaryOperator;

/** Changes a long field of other objects without a lock. */
public abstract class AtomicLongFieldUpdater<T> {
    protected AtomicLongFieldUpdater() { }
    public static <U> AtomicLongFieldUpdater<U> newUpdater(Class<U> of, String field) { return new azz.LongUpdater<>(of, field); }

    public abstract boolean compareAndSet(T o, long expect, long update);
    public abstract boolean weakCompareAndSet(T o, long expect, long update);
    public abstract void set(T o, long v);
    public abstract void lazySet(T o, long v);
    public abstract long get(T o);

    public long getAndSet(T o, long v) { for (;;) { long x = get(o); if (compareAndSet(o, x, v)) return x; } }
    public long getAndAdd(T o, long n) { for (;;) { long x = get(o); if (compareAndSet(o, x, x + n)) return x; } }
    public long getAndIncrement(T o) { return getAndAdd(o, 1); }
    public long getAndDecrement(T o) { return getAndAdd(o, -1); }
    public long addAndGet(T o, long n) { return getAndAdd(o, n) + n; }
    public long incrementAndGet(T o) { return addAndGet(o, 1); }
    public long decrementAndGet(T o) { return addAndGet(o, -1); }

    public final long getAndUpdate(T o, LongUnaryOperator f) { for (;;) { long v = get(o); if (compareAndSet(o, v, f.applyAsLong(v))) return v; } }
    public final long updateAndGet(T o, LongUnaryOperator f) { for (;;) { long v = get(o), n = f.applyAsLong(v); if (compareAndSet(o, v, n)) return n; } }
    public final long getAndAccumulate(T o, long x, LongBinaryOperator f) { for (;;) { long v = get(o); if (compareAndSet(o, v, f.applyAsLong(v, x))) return v; } }
    public final long accumulateAndGet(T o, long x, LongBinaryOperator f) { for (;;) { long v = get(o), n = f.applyAsLong(v, x); if (compareAndSet(o, v, n)) return n; } }
}
