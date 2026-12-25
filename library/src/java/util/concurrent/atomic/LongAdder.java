package java.util.concurrent.atomic;

/** A sum to which many threads add. Nobody can come between reading and writing it: see azz.Line. */
public class LongAdder extends Number {
    private long sum;
    public LongAdder() { }
    public void add(long x) { sum += x; }
    public void increment() { sum++; }
    public void decrement() { sum--; }
    public long sum() { return sum; }
    public void reset() { sum = 0; }
    public long sumThenReset() { long s = sum; sum = 0; return s; }
    public String toString() { return Long.toString(sum); }
    public long longValue() { return (long) sum; }
    public int intValue() { return (int) sum; }
    public float floatValue() { return (float) sum; }
    public double doubleValue() { return sum; }
}
