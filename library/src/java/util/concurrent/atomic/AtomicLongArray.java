package java.util.concurrent.atomic;

import java.util.Arrays;
import java.util.function.LongBinaryOperator;
import java.util.function.LongUnaryOperator;

/** An array whose elements threads change without a lock. The native methods are in src/rt/conc.rs. */
public class AtomicLongArray implements java.io.Serializable {
    private final long[] array;
    public AtomicLongArray(int length) { array = new long[length]; }
    public AtomicLongArray(long[] from) { array = from.clone(); }

    public final native int length();
    public final native long get(int i);
    public final native void set(int i, long v);
    public final native void lazySet(int i, long v);
    public final native long getAndSet(int i, long v);
    public final native boolean compareAndSet(int i, long expect, long update);
    public final native boolean weakCompareAndSet(int i, long expect, long update);
    public final native long compareAndExchange(int i, long expect, long update);
    public final native long getAndIncrement(int i);
    public final native long getAndDecrement(int i);
    public final native long getAndAdd(int i, long n);
    public final native long incrementAndGet(int i);
    public final native long decrementAndGet(int i);
    public final native long addAndGet(int i, long n);

    public final long getAndUpdate(int i, LongUnaryOperator f) { for (;;) { long v = get(i); if (compareAndSet(i, v, f.applyAsLong(v))) return v; } }
    public final long updateAndGet(int i, LongUnaryOperator f) { for (;;) { long v = get(i), n = f.applyAsLong(v); if (compareAndSet(i, v, n)) return n; } }
    public final long getAndAccumulate(int i, long x, LongBinaryOperator f) { for (;;) { long v = get(i); if (compareAndSet(i, v, f.applyAsLong(v, x))) return v; } }
    public final long accumulateAndGet(int i, long x, LongBinaryOperator f) { for (;;) { long v = get(i), n = f.applyAsLong(v, x); if (compareAndSet(i, v, n)) return n; } }

    public final long getPlain(int i) { return get(i); }
    public final long getOpaque(int i) { return get(i); }
    public final long getAcquire(int i) { return get(i); }
    public final void setPlain(int i, long v) { set(i, v); }
    public final void setOpaque(int i, long v) { set(i, v); }
    public final void setRelease(int i, long v) { set(i, v); }
    public final boolean weakCompareAndSetPlain(int i, long expect, long update) { return compareAndSet(i, expect, update); }
    public final boolean weakCompareAndSetAcquire(int i, long expect, long update) { return compareAndSet(i, expect, update); }
    public final boolean weakCompareAndSetRelease(int i, long expect, long update) { return compareAndSet(i, expect, update); }
    public final boolean weakCompareAndSetVolatile(int i, long expect, long update) { return compareAndSet(i, expect, update); }
    public final long compareAndExchangeAcquire(int i, long expect, long update) { return compareAndExchange(i, expect, update); }
    public final long compareAndExchangeRelease(int i, long expect, long update) { return compareAndExchange(i, expect, update); }

    public String toString() { return Arrays.toString(array); }
}
