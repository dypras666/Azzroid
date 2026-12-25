package azz.more.java.util;

import java.util.Comparator;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

final class Arrays {
    private Arrays() { }
    static Spliterator spliterator(Object[] a) { return Spliterators.spliterator(a, Spliterator.ORDERED | Spliterator.IMMUTABLE); }
    static Spliterator spliterator(Object[] a, int from, int to) { return Spliterators.spliterator(a, from, to, Spliterator.ORDERED | Spliterator.IMMUTABLE); }
    static Stream stream(Object[] a) { return StreamSupport.stream(spliterator(a), false); }
    static Stream stream(Object[] a, int from, int to) { return StreamSupport.stream(spliterator(a, from, to), false); }
    static Spliterator.OfInt spliterator(int[] a) { return Spliterators.spliterator(a, Spliterator.ORDERED | Spliterator.IMMUTABLE); }
    static Spliterator.OfInt spliterator(int[] a, int from, int to) { return Spliterators.spliterator(a, from, to, Spliterator.ORDERED | Spliterator.IMMUTABLE); }
    static IntStream stream(int[] a) { return StreamSupport.intStream(spliterator(a), false); }
    static IntStream stream(int[] a, int from, int to) { return StreamSupport.intStream(spliterator(a, from, to), false); }
    static Spliterator.OfLong spliterator(long[] a) { return Spliterators.spliterator(a, Spliterator.ORDERED | Spliterator.IMMUTABLE); }
    static Spliterator.OfLong spliterator(long[] a, int from, int to) { return Spliterators.spliterator(a, from, to, Spliterator.ORDERED | Spliterator.IMMUTABLE); }
    static LongStream stream(long[] a) { return StreamSupport.longStream(spliterator(a), false); }
    static LongStream stream(long[] a, int from, int to) { return StreamSupport.longStream(spliterator(a, from, to), false); }
    static Spliterator.OfDouble spliterator(double[] a) { return Spliterators.spliterator(a, Spliterator.ORDERED | Spliterator.IMMUTABLE); }
    static Spliterator.OfDouble spliterator(double[] a, int from, int to) { return Spliterators.spliterator(a, from, to, Spliterator.ORDERED | Spliterator.IMMUTABLE); }
    static DoubleStream stream(double[] a) { return StreamSupport.doubleStream(spliterator(a), false); }
    static DoubleStream stream(double[] a, int from, int to) { return StreamSupport.doubleStream(spliterator(a, from, to), false); }
    static void parallelSort(int[] a) { java.util.Arrays.sort(a); }
    static void parallelSort(long[] a) { java.util.Arrays.sort(a); }
    static void parallelSort(double[] a) { java.util.Arrays.sort(a); }
    static void parallelSort(byte[] a) { java.util.Arrays.sort(a); }
    static void parallelSort(Comparable[] a) { java.util.Arrays.sort(a); }
    static void parallelSort(Object[] a, Comparator c) { java.util.Arrays.sort(a, c); }
    static int mismatch(byte[] a, byte[] b) { int n = Math.min(a.length, b.length); for (int i = 0; i < n; i++) if (a[i] != b[i]) return i; return a.length == b.length ? -1 : n; }
    static int mismatch(byte[] a, int i, int j, byte[] b, int k, int l) { java.util.Objects.checkFromToIndex(i, j, a.length); java.util.Objects.checkFromToIndex(k, l, b.length); int n = Math.min(j - i, l - k); for (int x = 0; x < n; x++) if (a[i + x] != b[k + x]) return x; return j - i == l - k ? -1 : n; }
    static int mismatch(int[] a, int[] b) { int n = Math.min(a.length, b.length); for (int i = 0; i < n; i++) if (a[i] != b[i]) return i; return a.length == b.length ? -1 : n; }
    static int mismatch(long[] a, long[] b) { int n = Math.min(a.length, b.length); for (int i = 0; i < n; i++) if (a[i] != b[i]) return i; return a.length == b.length ? -1 : n; }
    static int mismatch(char[] a, char[] b) { int n = Math.min(a.length, b.length); for (int i = 0; i < n; i++) if (a[i] != b[i]) return i; return a.length == b.length ? -1 : n; }
    static int mismatch(Object[] a, Object[] b) { int n = Math.min(a.length, b.length); for (int i = 0; i < n; i++) if (!java.util.Objects.equals(a[i], b[i])) return i; return a.length == b.length ? -1 : n; }
    static int compare(byte[] a, byte[] b) { if (a == b) return 0; if (a == null || b == null) return a == null ? -1 : 1; int i = mismatch(a, b); return i >= 0 && i < Math.min(a.length, b.length) ? Byte.compare(a[i], b[i]) : a.length - b.length; }
    static int compareUnsigned(byte[] a, byte[] b) { if (a == b) return 0; if (a == null || b == null) return a == null ? -1 : 1; int i = mismatch(a, b); return i >= 0 && i < Math.min(a.length, b.length) ? (a[i] & 255) - (b[i] & 255) : a.length - b.length; }
    static int compare(int[] a, int[] b) { if (a == b) return 0; if (a == null || b == null) return a == null ? -1 : 1; int i = mismatch(a, b); return i >= 0 && i < Math.min(a.length, b.length) ? Integer.compare(a[i], b[i]) : a.length - b.length; }
    static int compare(long[] a, long[] b) { if (a == b) return 0; if (a == null || b == null) return a == null ? -1 : 1; int i = mismatch(a, b); return i >= 0 && i < Math.min(a.length, b.length) ? Long.compare(a[i], b[i]) : a.length - b.length; }
    static int compare(char[] a, char[] b) { if (a == b) return 0; if (a == null || b == null) return a == null ? -1 : 1; int i = mismatch(a, b); return i >= 0 && i < Math.min(a.length, b.length) ? a[i] - b[i] : a.length - b.length; }
    static void setAll(int[] a, java.util.function.IntUnaryOperator f) { java.util.Objects.requireNonNull(f); for (int i = 0; i < a.length; i++) a[i] = f.applyAsInt(i); }
    static void parallelSetAll(int[] a, java.util.function.IntUnaryOperator f) { setAll(a, f); }
    static void setAll(long[] a, java.util.function.IntToLongFunction f) { java.util.Objects.requireNonNull(f); for (int i = 0; i < a.length; i++) a[i] = f.applyAsLong(i); }
    static void parallelSetAll(long[] a, java.util.function.IntToLongFunction f) { setAll(a, f); }
    static void setAll(double[] a, java.util.function.IntToDoubleFunction f) { java.util.Objects.requireNonNull(f); for (int i = 0; i < a.length; i++) a[i] = f.applyAsDouble(i); }
    static void parallelSetAll(double[] a, java.util.function.IntToDoubleFunction f) { setAll(a, f); }
    static void setAll(Object[] a, java.util.function.IntFunction f) { java.util.Objects.requireNonNull(f); for (int i = 0; i < a.length; i++) a[i] = f.apply(i); }
    static void parallelSetAll(Object[] a, java.util.function.IntFunction f) { setAll(a, f); }
    static void parallelPrefix(int[] a, java.util.function.IntBinaryOperator f) { parallelPrefix(a, 0, a.length, f); }
    static void parallelPrefix(int[] a, int from, int to, java.util.function.IntBinaryOperator f) { java.util.Objects.checkFromToIndex(from, to, a.length); for (int i = from + 1; i < to; i++) a[i] = f.applyAsInt(a[i - 1], a[i]); }
    static void parallelPrefix(long[] a, java.util.function.LongBinaryOperator f) { parallelPrefix(a, 0, a.length, f); }
    static void parallelPrefix(long[] a, int from, int to, java.util.function.LongBinaryOperator f) { java.util.Objects.checkFromToIndex(from, to, a.length); for (int i = from + 1; i < to; i++) a[i] = f.applyAsLong(a[i - 1], a[i]); }
    static void parallelPrefix(double[] a, java.util.function.DoubleBinaryOperator f) { parallelPrefix(a, 0, a.length, f); }
    static void parallelPrefix(double[] a, int from, int to, java.util.function.DoubleBinaryOperator f) { java.util.Objects.checkFromToIndex(from, to, a.length); for (int i = from + 1; i < to; i++) a[i] = f.applyAsDouble(a[i - 1], a[i]); }
    static void parallelPrefix(Object[] a, java.util.function.BinaryOperator f) { parallelPrefix(a, 0, a.length, f); }
    static void parallelPrefix(Object[] a, int from, int to, java.util.function.BinaryOperator f) { java.util.Objects.checkFromToIndex(from, to, a.length); for (int i = from + 1; i < to; i++) a[i] = f.apply(a[i - 1], a[i]); }
    static void parallelSort(byte[] a, int from, int to) { java.util.Arrays.sort(a, from, to); }
    static void parallelSort(char[] a, int from, int to) { java.util.Arrays.sort(a, from, to); }
    static void parallelSort(short[] a, int from, int to) { java.util.Arrays.sort(a, from, to); }
    static void parallelSort(int[] a, int from, int to) { java.util.Arrays.sort(a, from, to); }
    static void parallelSort(long[] a, int from, int to) { java.util.Arrays.sort(a, from, to); }
    static void parallelSort(float[] a, int from, int to) { java.util.Arrays.sort(a, from, to); }
    static void parallelSort(double[] a, int from, int to) { java.util.Arrays.sort(a, from, to); }
    static void parallelSort(char[] a) { java.util.Arrays.sort(a); }
    static void parallelSort(short[] a) { java.util.Arrays.sort(a); }
    static void parallelSort(float[] a) { java.util.Arrays.sort(a); }
    static void parallelSort(Comparable[] a, int from, int to) { java.util.Arrays.sort(a, from, to); }
    static void parallelSort(Object[] a, int from, int to, Comparator c) { java.util.Arrays.sort(a, from, to, c); }
}
