package java.util.concurrent.atomic;

import java.util.Arrays;
import java.util.function.BinaryOperator;
import java.util.function.UnaryOperator;

/** An array whose elements threads change without a lock. The native methods are in src/rt/conc.rs. */
public class AtomicReferenceArray<E> implements java.io.Serializable {
    private final Object[] array;
    public AtomicReferenceArray(int length) { array = new Object[length]; }
    public AtomicReferenceArray(E[] from) { array = new Object[from.length]; System.arraycopy(from, 0, array, 0, from.length); }

    public final native int length();
    public final native E get(int i);
    public final native void set(int i, E v);
    public final native void lazySet(int i, E v);
    public final native E getAndSet(int i, E v);
    public final native boolean compareAndSet(int i, E expect, E update);
    public final native boolean weakCompareAndSet(int i, E expect, E update);
    public final native E compareAndExchange(int i, E expect, E update);

    public final E getAndUpdate(int i, UnaryOperator<E> f) { for (;;) { E v = get(i); if (compareAndSet(i, v, f.apply(v))) return v; } }
    public final E updateAndGet(int i, UnaryOperator<E> f) { for (;;) { E v = get(i), n = f.apply(v); if (compareAndSet(i, v, n)) return n; } }
    public final E getAndAccumulate(int i, E x, BinaryOperator<E> f) { for (;;) { E v = get(i); if (compareAndSet(i, v, f.apply(v, x))) return v; } }
    public final E accumulateAndGet(int i, E x, BinaryOperator<E> f) { for (;;) { E v = get(i), n = f.apply(v, x); if (compareAndSet(i, v, n)) return n; } }

    public final E getPlain(int i) { return get(i); }
    public final E getOpaque(int i) { return get(i); }
    public final E getAcquire(int i) { return get(i); }
    public final void setPlain(int i, E v) { set(i, v); }
    public final void setOpaque(int i, E v) { set(i, v); }
    public final void setRelease(int i, E v) { set(i, v); }
    public final boolean weakCompareAndSetPlain(int i, E expect, E update) { return compareAndSet(i, expect, update); }
    public final boolean weakCompareAndSetAcquire(int i, E expect, E update) { return compareAndSet(i, expect, update); }
    public final boolean weakCompareAndSetRelease(int i, E expect, E update) { return compareAndSet(i, expect, update); }
    public final boolean weakCompareAndSetVolatile(int i, E expect, E update) { return compareAndSet(i, expect, update); }
    public final E compareAndExchangeAcquire(int i, E expect, E update) { return compareAndExchange(i, expect, update); }
    public final E compareAndExchangeRelease(int i, E expect, E update) { return compareAndExchange(i, expect, update); }

    public String toString() { return Arrays.toString(array); }
}
