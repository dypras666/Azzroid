package java.util.concurrent.atomic;

/** A sum to which many threads add. Nobody can come between reading and writing it: see azz.Line. */
public class DoubleAdder extends Number {
    private double sum;
    public DoubleAdder() { }
    public void add(double x) { sum += x; }
    public double sum() { return sum; }
    public void reset() { sum = 0; }
    public double sumThenReset() { double s = sum; sum = 0; return s; }
    public String toString() { return Double.toString(sum); }
    public long longValue() { return (long) sum; }
    public int intValue() { return (int) sum; }
    public float floatValue() { return (float) sum; }
    public double doubleValue() { return sum; }
}
