package java.util.concurrent.atomic;

import java.util.function.BinaryOperator;
import java.util.function.UnaryOperator;

/** A reference that threads change without a lock. The native methods are in src/rt/conc.rs. */
public class AtomicReference<V> implements java.io.Serializable {
    private volatile V value;
    public AtomicReference() { }
    public AtomicReference(V v) { value = v; }

    public final native V get();
    public final native void set(V v);
    public final native void lazySet(V v);
    public final native V getAndSet(V v);
    public final native boolean compareAndSet(V expect, V update);
    public final native boolean weakCompareAndSet(V expect, V update);
    public final native V compareAndExchange(V expect, V update);

    // Nobody can come between the test and the change: see azz.Line.
    public final V getAndUpdate(UnaryOperator<V> f) { for (;;) { V v = value, n = f.apply(v); if (value == v) { value = n; return v; } } }
    public final V updateAndGet(UnaryOperator<V> f) { for (;;) { V v = value, n = f.apply(v); if (value == v) { value = n; return n; } } }
    public final V getAndAccumulate(V x, BinaryOperator<V> f) { for (;;) { V v = value, n = f.apply(v, x); if (value == v) { value = n; return v; } } }
    public final V accumulateAndGet(V x, BinaryOperator<V> f) { for (;;) { V v = value, n = f.apply(v, x); if (value == v) { value = n; return n; } } }

    public final V getPlain() { return value; }
    public final V getOpaque() { return value; }
    public final V getAcquire() { return value; }
    public final void setPlain(V v) { value = v; }
    public final void setOpaque(V v) { value = v; }
    public final void setRelease(V v) { value = v; }
    public final boolean weakCompareAndSetPlain(V expect, V update) { return compareAndSet(expect, update); }
    public final boolean weakCompareAndSetAcquire(V expect, V update) { return compareAndSet(expect, update); }
    public final boolean weakCompareAndSetRelease(V expect, V update) { return compareAndSet(expect, update); }
    public final boolean weakCompareAndSetVolatile(V expect, V update) { return compareAndSet(expect, update); }
    public final V compareAndExchangeAcquire(V expect, V update) { return compareAndExchange(expect, update); }
    public final V compareAndExchangeRelease(V expect, V update) { return compareAndExchange(expect, update); }

    public String toString() { return String.valueOf(value); }
}
