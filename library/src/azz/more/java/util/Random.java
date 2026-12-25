package azz.more.java.util;

import java.util.stream.*;

/** Streams of random numbers. */
final class Random {
    private Random() { }
    private static void size(long n) { if (n < 0) throw new IllegalArgumentException("size must be non-negative"); }
    private static int next(java.util.Random r, int from, int to) { if (to - from > 0) return r.nextInt(to - from) + from; int v; do v = r.nextInt(); while (v < from || v >= to); return v; }
    private static long next(java.util.Random r, long from, long to) {
        long v = r.nextLong(), n = to - from, m = n - 1;
        if ((n & m) == 0) return (v & m) + from;
        if (n > 0) { for (long u = v >>> 1; u + m - (v = u % n) < 0; u = r.nextLong() >>> 1) { } return v + from; }
        while (v < from || v >= to) v = r.nextLong();
        return v;
    }
    private static double next(java.util.Random r, double from, double to) { double v = r.nextDouble() * (to - from) + from; return v >= to ? Math.nextDown(to) : v; }
    private static void range(boolean ok) { if (!ok) throw new IllegalArgumentException("bound must be greater than origin"); }
    static IntStream ints(java.util.Random r) { return IntStream.generate(r::nextInt); }
    static IntStream ints(java.util.Random r, long n) { size(n); return ints(r).limit(n); }
    static IntStream ints(java.util.Random r, int a, int b) { range(a < b); return IntStream.generate(() -> next(r, a, b)); }
    static IntStream ints(java.util.Random r, long n, int a, int b) { size(n); return ints(r, a, b).limit(n); }
    static LongStream longs(java.util.Random r) { return LongStream.generate(r::nextLong); }
    static LongStream longs(java.util.Random r, long n) { size(n); return longs(r).limit(n); }
    static LongStream longs(java.util.Random r, long a, long b) { range(a < b); return LongStream.generate(() -> next(r, a, b)); }
    static LongStream longs(java.util.Random r, long n, long a, long b) { size(n); return longs(r, a, b).limit(n); }
    static DoubleStream doubles(java.util.Random r) { return DoubleStream.generate(r::nextDouble); }
    static DoubleStream doubles(java.util.Random r, long n) { size(n); return doubles(r).limit(n); }
    static DoubleStream doubles(java.util.Random r, double a, double b) { range(a < b); return DoubleStream.generate(() -> next(r, a, b)); }
    static DoubleStream doubles(java.util.Random r, long n, double a, double b) { size(n); return doubles(r, a, b).limit(n); }
}
