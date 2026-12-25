package java.util.concurrent.atomic;

import java.util.function.IntBinaryOperator;
import java.util.function.IntUnaryOperator;

/** An int that threads change without a lock. The native methods are in src/rt/conc.rs. */
public class AtomicInteger extends Number {
    private volatile int value;
    public AtomicInteger() { }
    public AtomicInteger(int v) { value = v; }

    public final native int get();
    public final native void set(int v);
    public final native void lazySet(int v);
    public final native int getAndSet(int v);
    public final native boolean compareAndSet(int expect, int update);
    public final native boolean weakCompareAndSet(int expect, int update);
    public final native int compareAndExchange(int expect, int update);
    public final native int getAndIncrement();
    public final native int getAndDecrement();
    public final native int getAndAdd(int n);
    public final native int incrementAndGet();
    public final native int decrementAndGet();
    public final native int addAndGet(int n);

    // Nobody can come between the test and the change: see azz.Line.
    public final int getAndUpdate(IntUnaryOperator f) { for (;;) { int v = value, n = f.applyAsInt(v); if (value == v) { value = n; return v; } } }
    public final int updateAndGet(IntUnaryOperator f) { for (;;) { int v = value, n = f.applyAsInt(v); if (value == v) { value = n; return n; } } }
    public final int getAndAccumulate(int x, IntBinaryOperator f) { for (;;) { int v = value, n = f.applyAsInt(v, x); if (value == v) { value = n; return v; } } }
    public final int accumulateAndGet(int x, IntBinaryOperator f) { for (;;) { int v = value, n = f.applyAsInt(v, x); if (value == v) { value = n; return n; } } }

    // There is only one processor for the app, so all orders are the same.
    public final int getPlain() { return value; }
    public final int getOpaque() { return value; }
    public final int getAcquire() { return value; }
    public final void setPlain(int v) { value = v; }
    public final void setOpaque(int v) { value = v; }
    public final void setRelease(int v) { value = v; }
    public final boolean weakCompareAndSetPlain(int expect, int update) { return compareAndSet(expect, update); }
    public final boolean weakCompareAndSetAcquire(int expect, int update) { return compareAndSet(expect, update); }
    public final boolean weakCompareAndSetRelease(int expect, int update) { return compareAndSet(expect, update); }
    public final boolean weakCompareAndSetVolatile(int expect, int update) { return compareAndSet(expect, update); }
    public final int compareAndExchangeAcquire(int expect, int update) { return compareAndExchange(expect, update); }
    public final int compareAndExchangeRelease(int expect, int update) { return compareAndExchange(expect, update); }

    public String toString() { return Integer.toString(value); }
    public int intValue() { return (int) value; }
    public long longValue() { return value; }
    public float floatValue() { return value; }
    public double doubleValue() { return value; }
}
