package java.util.concurrent.atomic;

import java.util.function.BinaryOperator;
import java.util.function.UnaryOperator;

/** Changes a reference field of other objects without a lock. */
public abstract class AtomicReferenceFieldUpdater<T, V> {
    protected AtomicReferenceFieldUpdater() { }
    public static <U, W> AtomicReferenceFieldUpdater<U, W> newUpdater(Class<U> of, Class<W> type, String field) { return new azz.RefUpdater<>(of, type, field); }

    public abstract boolean compareAndSet(T o, V expect, V update);
    public abstract boolean weakCompareAndSet(T o, V expect, V update);
    public abstract void set(T o, V v);
    public abstract void lazySet(T o, V v);
    public abstract V get(T o);

    public V getAndSet(T o, V v) { for (;;) { V x = get(o); if (compareAndSet(o, x, v)) return x; } }

    public final V getAndUpdate(T o, UnaryOperator<V> f) { for (;;) { V v = get(o); if (compareAndSet(o, v, f.apply(v))) return v; } }
    public final V updateAndGet(T o, UnaryOperator<V> f) { for (;;) { V v = get(o), n = f.apply(v); if (compareAndSet(o, v, n)) return n; } }
    public final V getAndAccumulate(T o, V x, BinaryOperator<V> f) { for (;;) { V v = get(o); if (compareAndSet(o, v, f.apply(v, x))) return v; } }
    public final V accumulateAndGet(T o, V x, BinaryOperator<V> f) { for (;;) { V v = get(o), n = f.apply(v, x); if (compareAndSet(o, v, n)) return n; } }
}
