package java.util;

import java.util.function.*;

public class LongSummaryStatistics implements LongConsumer, IntConsumer {
    private long n, sum;
    private long min = Long.MAX_VALUE, max = Long.MIN_VALUE;
    public LongSummaryStatistics() { }
    public LongSummaryStatistics(long n, long min, long max, long sum) {
        if (n < 0) throw new IllegalArgumentException("Negative count value");
        if (n == 0) return;
        if (min > max) throw new IllegalArgumentException("Minimum greater than maximum");
        this.n = n; this.min = min; this.max = max; this.sum = sum;
    }
    @Override public void accept(long v) { n++; sum += v; if (v < min) min = v; if (v > max) max = v; }
    public void accept(int v) { accept((long) v); }
    public void combine(LongSummaryStatistics o) { n += o.n; sum += o.sum; min = Math.min(min, o.min); max = Math.max(max, o.max); }
    public final long getCount() { return n; }
    public final long getSum() { return sum; }
    public final long getMin() { return min; }
    public final long getMax() { return max; }
    public final double getAverage() { return n > 0 ? (double) sum / n : 0; }
    @Override public String toString() { return String.format("%s{count=%d, sum=%d, min=%d, average=%f, max=%d}", getClass().getSimpleName(), n, sum, min, getAverage(), max); }
}
