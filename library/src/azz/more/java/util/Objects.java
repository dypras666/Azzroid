package azz.more.java.util;

import java.util.Comparator;

final class Objects {
    private Objects() { }
    static int compare(Object a, Object b, Comparator c) { return a == b ? 0 : c.compare(a, b); }
    static boolean deepEquals(Object a, Object b) { return a == b || a != null && b != null && java.util.Arrays.deepEquals(new Object[] {a}, new Object[] {b}); }
    static int checkFromToIndex(int from, int to, int n) { if (from < 0 || from > to || to > n) throw new IndexOutOfBoundsException("Range [" + from + ", " + to + ") out of bounds for length " + n); return from; }
    static int checkFromIndexSize(int from, int size, int n) { if ((from | size | n) < 0 || size > n - from) throw new IndexOutOfBoundsException("Range [" + from + ", " + from + " + " + size + ") out of bounds for length " + n); return from; }
    static long checkIndex(long i, long n) { if (i < 0 || i >= n) throw new IndexOutOfBoundsException("Index " + i + " out of bounds for length " + n); return i; }
    static long checkFromToIndex(long from, long to, long n) { if (from < 0 || from > to || to > n) throw new IndexOutOfBoundsException("Range [" + from + ", " + to + ") out of bounds for length " + n); return from; }
    static long checkFromIndexSize(long from, long size, long n) { if ((from | size | n) < 0 || size > n - from) throw new IndexOutOfBoundsException("Range [" + from + ", " + from + " + " + size + ") out of bounds for length " + n); return from; }
}
