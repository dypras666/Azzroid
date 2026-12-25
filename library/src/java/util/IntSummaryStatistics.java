package java.util;

import java.util.function.*;

public class IntSummaryStatistics implements IntConsumer {
    private long n, sum;
    private int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
    public IntSummaryStatistics() { }
    public IntSummaryStatistics(long n, int min, int max, long sum) {
        if (n < 0) throw new IllegalArgumentException("Negative count value");
        if (n == 0) return;
        if (min > max) throw new IllegalArgumentException("Minimum greater than maximum");
        this.n = n; this.min = min; this.max = max; this.sum = sum;
    }
    @Override public void accept(int v) { n++; sum += v; if (v < min) min = v; if (v > max) max = v; }
    public void combine(IntSummaryStatistics o) { n += o.n; sum += o.sum; min = Math.min(min, o.min); max = Math.max(max, o.max); }
    public final long getCount() { return n; }
    public final long getSum() { return sum; }
    public final int getMin() { return min; }
    public final int getMax() { return max; }
    public final double getAverage() { return n > 0 ? (double) sum / n : 0; }
    @Override public String toString() { return String.format("%s{count=%d, sum=%d, min=%d, average=%f, max=%d}", getClass().getSimpleName(), n, sum, min, getAverage(), max); }
}
