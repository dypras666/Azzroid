package java.util;

import azz.stream.Sum;
import java.util.function.DoubleConsumer;

public class DoubleSummaryStatistics implements DoubleConsumer {
    private long n;
    private final Sum sum = new Sum();
    private double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
    public DoubleSummaryStatistics() { }
    public DoubleSummaryStatistics(long n, double min, double max, double sum) {
        if (n < 0) throw new IllegalArgumentException("Negative count value");
        if (n == 0) return;
        if (min > max) throw new IllegalArgumentException("Minimum greater than maximum");
        int nan = (min != min ? 1 : 0) + (max != max ? 1 : 0) + (sum != sum ? 1 : 0);
        if (nan > 0 && nan < 3) throw new IllegalArgumentException("Some, not all, of the minimum, maximum, or sum is NaN");
        this.n = n; this.min = min; this.max = max; this.sum.add(sum);
    }
    @Override public void accept(double v) { n++; sum.add(v); min = Math.min(min, v); max = Math.max(max, v); }
    public void combine(DoubleSummaryStatistics o) { n += o.n; sum.add(o.sum); min = Math.min(min, o.min); max = Math.max(max, o.max); }
    public final long getCount() { return n; }
    public final double getSum() { return sum.get(); }
    public final double getMin() { return min; }
    public final double getMax() { return max; }
    public final double getAverage() { return n > 0 ? getSum() / n : 0; }
    @Override public String toString() { return String.format("%s{count=%d, sum=%f, min=%f, average=%f, max=%f}", getClass().getSimpleName(), n, getSum(), min, getAverage(), max); }
}
