package azz.more.java.util;

import java.util.function.*;

final class Comparator {
    private Comparator() { }
    static java.util.Comparator thenComparing(java.util.Comparator c, Function f, java.util.Comparator d) { return c.thenComparing(java.util.Comparator.comparing(f, d)); }
    static java.util.Comparator thenComparingLong(java.util.Comparator c, ToLongFunction f) { return c.thenComparing((a, b) -> Long.compare(f.applyAsLong(a), f.applyAsLong(b))); }
    static java.util.Comparator thenComparingDouble(java.util.Comparator c, ToDoubleFunction f) { return c.thenComparing((a, b) -> Double.compare(f.applyAsDouble(a), f.applyAsDouble(b))); }
}
