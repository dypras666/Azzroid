package java.util.concurrent.atomic;

import java.util.function.LongBinaryOperator;
import java.util.function.LongUnaryOperator;

/** A long that threads change without a lock. The native methods are in src/rt/conc.rs. */
public class AtomicLong extends Number {
    private volatile long value;
    public AtomicLong() { }
    public AtomicLong(long v) { value = v; }

    public final native long get();
    public final native void set(long v);
    public final native void lazySet(long v);
    public final native long getAndSet(long v);
    public final native boolean compareAndSet(long expect, long update);
    public final native boolean weakCompareAndSet(long expect, long update);
    public final native long compareAndExchange(long expect, long update);
    public final native long getAndIncrement();
    public final native long getAndDecrement();
    public final native long getAndAdd(long n);
    public final native long incrementAndGet();
    public final native long decrementAndGet();
    public final native long addAndGet(long n);

    // Nobody can come between the test and the change: see azz.Line.
    public final long getAndUpdate(LongUnaryOperator f) { for (;;) { long v = value, n = f.applyAsLong(v); if (value == v) { value = n; return v; } } }
    public final long updateAndGet(LongUnaryOperator f) { for (;;) { long v = value, n = f.applyAsLong(v); if (value == v) { value = n; return n; } } }
    public final long getAndAccumulate(long x, LongBinaryOperator f) { for (;;) { long v = value, n = f.applyAsLong(v, x); if (value == v) { value = n; return v; } } }
    public final long accumulateAndGet(long x, LongBinaryOperator f) { for (;;) { long v = value, n = f.applyAsLong(v, x); if (value == v) { value = n; return n; } } }

    // There is only one processor for the app, so all orders are the same.
    public final long getPlain() { return value; }
    public final long getOpaque() { return value; }
    public final long getAcquire() { return value; }
    public final void setPlain(long v) { value = v; }
    public final void setOpaque(long v) { value = v; }
    public final void setRelease(long v) { value = v; }
    public final boolean weakCompareAndSetPlain(long expect, long update) { return compareAndSet(expect, update); }
    public final boolean weakCompareAndSetAcquire(long expect, long update) { return compareAndSet(expect, update); }
    public final boolean weakCompareAndSetRelease(long expect, long update) { return compareAndSet(expect, update); }
    public final boolean weakCompareAndSetVolatile(long expect, long update) { return compareAndSet(expect, update); }
    public final long compareAndExchangeAcquire(long expect, long update) { return compareAndExchange(expect, update); }
    public final long compareAndExchangeRelease(long expect, long update) { return compareAndExchange(expect, update); }

    public String toString() { return Long.toString(value); }
    public int intValue() { return (int) value; }
    public long longValue() { return value; }
    public float floatValue() { return value; }
    public double doubleValue() { return value; }
}
