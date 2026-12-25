package java.util.concurrent.atomic;

import java.util.function.LongBinaryOperator;

/** A value to which many threads add by a function. Nobody can come between the test and the change: see azz.Line. */
public class LongAccumulator extends Number {
    private final LongBinaryOperator function;
    private final long identity;
    private long value;
    public LongAccumulator(LongBinaryOperator function, long identity) { this.function = function; this.identity = value = identity; }
    public void accumulate(long x) { for (;;) { long v = value, n = function.applyAsLong(v, x); if (value == v) { value = n; return; } } }
    public long get() { return value; }
    public void reset() { value = identity; }
    public long getThenReset() { long v = value; value = identity; return v; }
    public String toString() { return Long.toString(value); }
    public long longValue() { return (long) value; }
    public int intValue() { return (int) value; }
    public float floatValue() { return (float) value; }
    public double doubleValue() { return value; }
}
