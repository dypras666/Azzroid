package java.util.concurrent.atomic;

import java.util.Arrays;
import java.util.function.IntBinaryOperator;
import java.util.function.IntUnaryOperator;

/** An array whose elements threads change without a lock. The native methods are in src/rt/conc.rs. */
public class AtomicIntegerArray implements java.io.Serializable {
    private final int[] array;
    public AtomicIntegerArray(int length) { array = new int[length]; }
    public AtomicIntegerArray(int[] from) { array = from.clone(); }

    public final native int length();
    public final native int get(int i);
    public final native void set(int i, int v);
    public final native void lazySet(int i, int v);
    public final native int getAndSet(int i, int v);
    public final native boolean compareAndSet(int i, int expect, int update);
    public final native boolean weakCompareAndSet(int i, int expect, int update);
    public final native int compareAndExchange(int i, int expect, int update);
    public final native int getAndIncrement(int i);
    public final native int getAndDecrement(int i);
    public final native int getAndAdd(int i, int n);
    public final native int incrementAndGet(int i);
    public final native int decrementAndGet(int i);
    public final native int addAndGet(int i, int n);

    public final int getAndUpdate(int i, IntUnaryOperator f) { for (;;) { int v = get(i); if (compareAndSet(i, v, f.applyAsInt(v))) return v; } }
    public final int updateAndGet(int i, IntUnaryOperator f) { for (;;) { int v = get(i), n = f.applyAsInt(v); if (compareAndSet(i, v, n)) return n; } }
    public final int getAndAccumulate(int i, int x, IntBinaryOperator f) { for (;;) { int v = get(i); if (compareAndSet(i, v, f.applyAsInt(v, x))) return v; } }
    public final int accumulateAndGet(int i, int x, IntBinaryOperator f) { for (;;) { int v = get(i), n = f.applyAsInt(v, x); if (compareAndSet(i, v, n)) return n; } }

    public final int getPlain(int i) { return get(i); }
    public final int getOpaque(int i) { return get(i); }
    public final int getAcquire(int i) { return get(i); }
    public final void setPlain(int i, int v) { set(i, v); }
    public final void setOpaque(int i, int v) { set(i, v); }
    public final void setRelease(int i, int v) { set(i, v); }
    public final boolean weakCompareAndSetPlain(int i, int expect, int update) { return compareAndSet(i, expect, update); }
    public final boolean weakCompareAndSetAcquire(int i, int expect, int update) { return compareAndSet(i, expect, update); }
    public final boolean weakCompareAndSetRelease(int i, int expect, int update) { return compareAndSet(i, expect, update); }
    public final boolean weakCompareAndSetVolatile(int i, int expect, int update) { return compareAndSet(i, expect, update); }
    public final int compareAndExchangeAcquire(int i, int expect, int update) { return compareAndExchange(i, expect, update); }
    public final int compareAndExchangeRelease(int i, int expect, int update) { return compareAndExchange(i, expect, update); }

    public String toString() { return Arrays.toString(array); }
}
