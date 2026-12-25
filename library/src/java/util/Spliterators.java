package java.util;

import java.util.function.*;

public final class Spliterators {
    private Spliterators() { }
    private static void within(int n, int from, int to) {
        if (from > to) throw new ArrayIndexOutOfBoundsException("origin(" + from + ") > fence(" + to + ")");
        if (from < 0) throw new ArrayIndexOutOfBoundsException(from);
        if (to > n) throw new ArrayIndexOutOfBoundsException(to);
    }
    public abstract static class AbstractSpliterator<T> implements Spliterator<T> {
        private long size;
        private final int kind;
        protected AbstractSpliterator(long size, int kind) { this.size = size; this.kind = (kind & SIZED) != 0 ? kind | SUBSIZED : kind; }
        @Override public Spliterator<T> trySplit() {
            Object[] some = new Object[1024];
            int[] n = {0};
            while (n[0] < some.length && tryAdvance(x -> some[n[0]++] = x)) { }
            if (n[0] == 0) return null;
            if (size != Long.MAX_VALUE) size -= n[0];
            return spliterator(some, 0, n[0], kind);
        }
        @Override public long estimateSize() { return size; }
        @Override public int characteristics() { return kind; }
    }
    private static final class Over<T> implements Spliterator<T> {
        private final Object[] a;
        private int at;
        private final int end, kind;
        Over(Object[] a, int from, int to, int kind) { this.a = a; at = from; end = to; this.kind = kind | SIZED | SUBSIZED; }
        @SuppressWarnings("unchecked") @Override public boolean tryAdvance(Consumer<? super T> c) { Objects.requireNonNull(c); if (at >= end) return false; c.accept((T) a[at++]); return true; }
        @SuppressWarnings("unchecked") @Override public void forEachRemaining(Consumer<? super T> c) { Objects.requireNonNull(c); for (int i = at, n = at = end; i < n; i++) c.accept((T) a[i]); }
        @Override public Spliterator<T> trySplit() { int mid = at + end >>> 1; if (mid <= at) return null; Spliterator<T> s = new Over<>(a, at, mid, kind); at = mid; return s; }
        @Override public long estimateSize() { return end - at; }
        @Override public int characteristics() { return kind; }
        @Override public Comparator<? super T> getComparator() { if ((kind & SORTED) != 0) return null; throw new IllegalStateException(); }
    }
    /** Over an iterator, or over a collection, which is only looked at when the first element is wanted. */
    private static final class Walk<T> extends AbstractSpliterator<T> {
        private final Collection<? extends T> of;
        private Iterator<? extends T> it;
        private long left;
        Walk(Collection<? extends T> of, int kind) { super(0, kind); this.of = Objects.requireNonNull(of); }
        Walk(Iterator<? extends T> it, long size, int kind) { super(size, kind); of = null; this.it = Objects.requireNonNull(it); left = size; }
        private Iterator<? extends T> it() { if (it == null) { it = of.iterator(); left = of.size(); } return it; }
        @Override public boolean tryAdvance(Consumer<? super T> c) { Objects.requireNonNull(c); if (!it().hasNext()) return false; if (left != Long.MAX_VALUE) left--; c.accept(it.next()); return true; }
        @Override public void forEachRemaining(Consumer<? super T> c) { Objects.requireNonNull(c); for (Iterator<? extends T> i = it(); i.hasNext(); ) c.accept(i.next()); if (left != Long.MAX_VALUE) left = 0; }
        @Override public long estimateSize() { it(); return left; }
        @SuppressWarnings("unchecked") @Override public Comparator<? super T> getComparator() {
            if (!hasCharacteristics(SORTED)) throw new IllegalStateException();
            return of instanceof SortedSet ? ((SortedSet<T>) of).comparator() : null;
        }
    }
    public static <T> Spliterator<T> emptySpliterator() { return new Over<>(new Object[0], 0, 0, 0); }
    public static <T> Spliterator<T> spliterator(Object[] a, int kind) { return new Over<>(a, 0, a.length, kind); }
    public static <T> Spliterator<T> spliterator(Object[] a, int from, int to, int kind) { within(a.length, from, to); return new Over<>(a, from, to, kind); }
    public static <T> Spliterator<T> spliterator(Collection<? extends T> c, int kind) { return new Walk<>(c, (kind & Spliterator.CONCURRENT) == 0 ? kind | Spliterator.SIZED : kind); }
    public static <T> Spliterator<T> spliterator(Iterator<? extends T> it, long size, int kind) { return new Walk<>(it, size, (kind & Spliterator.CONCURRENT) == 0 ? kind | Spliterator.SIZED : kind); }
    public static <T> Spliterator<T> spliteratorUnknownSize(Iterator<? extends T> it, int kind) { return new Walk<>(it, Long.MAX_VALUE, kind & ~(Spliterator.SIZED | Spliterator.SUBSIZED)); }
    public static <T> Iterator<T> iterator(Spliterator<? extends T> s) {
        Objects.requireNonNull(s);
        return new Iterator<T>() {
            private boolean has;
            private T next;
            @Override public boolean hasNext() { return has || s.tryAdvance(x -> { next = x; has = true; }); }
            @Override public T next() { if (!hasNext()) throw new NoSuchElementException(); has = false; T x = next; next = null; return x; }
            @Override public void forEachRemaining(Consumer<? super T> c) { Objects.requireNonNull(c); if (has) c.accept(next()); s.forEachRemaining(c); }
        };
    }

    public abstract static class AbstractIntSpliterator implements Spliterator.OfInt {
        private long size;
        private final int kind;
        protected AbstractIntSpliterator(long size, int kind) { this.size = size; this.kind = (kind & SIZED) != 0 ? kind | SUBSIZED : kind; }
        @Override public Spliterator.OfInt trySplit() {
            int[] some = new int[1024];
            int[] n = {0};
            while (n[0] < some.length && tryAdvance((IntConsumer) x -> some[n[0]++] = x)) { }
            if (n[0] == 0) return null;
            if (size != Long.MAX_VALUE) size -= n[0];
            return spliterator(some, 0, n[0], kind);
        }
        @Override public long estimateSize() { return size; }
        @Override public int characteristics() { return kind; }
    }
    private static final class Ints implements Spliterator.OfInt {
        private final int[] a;
        private int at;
        private final int end, kind;
        Ints(int[] a, int from, int to, int kind) { this.a = a; at = from; end = to; this.kind = kind | SIZED | SUBSIZED; }
        @Override public boolean tryAdvance(IntConsumer c) { Objects.requireNonNull(c); if (at >= end) return false; c.accept(a[at++]); return true; }
        @Override public void forEachRemaining(IntConsumer c) { Objects.requireNonNull(c); for (int i = at, n = at = end; i < n; i++) c.accept(a[i]); }
        @Override public Spliterator.OfInt trySplit() { int mid = at + end >>> 1; if (mid <= at) return null; Spliterator.OfInt s = new Ints(a, at, mid, kind); at = mid; return s; }
        @Override public long estimateSize() { return end - at; }
        @Override public int characteristics() { return kind; }
        @Override public Comparator<? super Integer> getComparator() { if ((kind & SORTED) != 0) return null; throw new IllegalStateException(); }
    }
    public static Spliterator.OfInt emptyIntSpliterator() { return new Ints(new int[0], 0, 0, 0); }
    public static Spliterator.OfInt spliterator(int[] a, int kind) { return new Ints(a, 0, a.length, kind); }
    public static Spliterator.OfInt spliterator(int[] a, int from, int to, int kind) { within(a.length, from, to); return new Ints(a, from, to, kind); }
    public static Spliterator.OfInt spliterator(PrimitiveIterator.OfInt it, long size, int kind) { Objects.requireNonNull(it); return walk(it, size, (kind & Spliterator.CONCURRENT) == 0 ? kind | Spliterator.SIZED : kind); }
    public static Spliterator.OfInt spliteratorUnknownSize(PrimitiveIterator.OfInt it, int kind) { Objects.requireNonNull(it); return walk(it, Long.MAX_VALUE, kind & ~(Spliterator.SIZED | Spliterator.SUBSIZED)); }
    private static Spliterator.OfInt walk(PrimitiveIterator.OfInt it, long size, int kind) {
        return new AbstractIntSpliterator(size, kind) {
            @Override public boolean tryAdvance(IntConsumer c) { Objects.requireNonNull(c); if (!it.hasNext()) return false; c.accept(it.nextInt()); return true; }
            @Override public Comparator<? super Integer> getComparator() { if (hasCharacteristics(SORTED)) return null; throw new IllegalStateException(); }
        };
    }
    public static PrimitiveIterator.OfInt iterator(Spliterator.OfInt s) {
        Objects.requireNonNull(s);
        return new PrimitiveIterator.OfInt() {
            private boolean has;
            private int next;
            @Override public boolean hasNext() { return has || s.tryAdvance((IntConsumer) x -> { next = x; has = true; }); }
            @Override public int nextInt() { if (!hasNext()) throw new NoSuchElementException(); has = false; return next; }
            @Override public void forEachRemaining(IntConsumer c) { Objects.requireNonNull(c); if (has) { has = false; c.accept(next); } s.forEachRemaining(c); }
        };
    }

    public abstract static class AbstractLongSpliterator implements Spliterator.OfLong {
        private long size;
        private final int kind;
        protected AbstractLongSpliterator(long size, int kind) { this.size = size; this.kind = (kind & SIZED) != 0 ? kind | SUBSIZED : kind; }
        @Override public Spliterator.OfLong trySplit() {
            long[] some = new long[1024];
            int[] n = {0};
            while (n[0] < some.length && tryAdvance((LongConsumer) x -> some[n[0]++] = x)) { }
            if (n[0] == 0) return null;
            if (size != Long.MAX_VALUE) size -= n[0];
            return spliterator(some, 0, n[0], kind);
        }
        @Override public long estimateSize() { return size; }
        @Override public int characteristics() { return kind; }
    }
    private static final class Longs implements Spliterator.OfLong {
        private final long[] a;
        private int at;
        private final int end, kind;
        Longs(long[] a, int from, int to, int kind) { this.a = a; at = from; end = to; this.kind = kind | SIZED | SUBSIZED; }
        @Override public boolean tryAdvance(LongConsumer c) { Objects.requireNonNull(c); if (at >= end) return false; c.accept(a[at++]); return true; }
        @Override public void forEachRemaining(LongConsumer c) { Objects.requireNonNull(c); for (int i = at, n = at = end; i < n; i++) c.accept(a[i]); }
        @Override public Spliterator.OfLong trySplit() { int mid = at + end >>> 1; if (mid <= at) return null; Spliterator.OfLong s = new Longs(a, at, mid, kind); at = mid; return s; }
        @Override public long estimateSize() { return end - at; }
        @Override public int characteristics() { return kind; }
        @Override public Comparator<? super Long> getComparator() { if ((kind & SORTED) != 0) return null; throw new IllegalStateException(); }
    }
    public static Spliterator.OfLong emptyLongSpliterator() { return new Longs(new long[0], 0, 0, 0); }
    public static Spliterator.OfLong spliterator(long[] a, int kind) { return new Longs(a, 0, a.length, kind); }
    public static Spliterator.OfLong spliterator(long[] a, int from, int to, int kind) { within(a.length, from, to); return new Longs(a, from, to, kind); }
    public static Spliterator.OfLong spliterator(PrimitiveIterator.OfLong it, long size, int kind) { Objects.requireNonNull(it); return walk(it, size, (kind & Spliterator.CONCURRENT) == 0 ? kind | Spliterator.SIZED : kind); }
    public static Spliterator.OfLong spliteratorUnknownSize(PrimitiveIterator.OfLong it, int kind) { Objects.requireNonNull(it); return walk(it, Long.MAX_VALUE, kind & ~(Spliterator.SIZED | Spliterator.SUBSIZED)); }
    private static Spliterator.OfLong walk(PrimitiveIterator.OfLong it, long size, int kind) {
        return new AbstractLongSpliterator(size, kind) {
            @Override public boolean tryAdvance(LongConsumer c) { Objects.requireNonNull(c); if (!it.hasNext()) return false; c.accept(it.nextLong()); return true; }
            @Override public Comparator<? super Long> getComparator() { if (hasCharacteristics(SORTED)) return null; throw new IllegalStateException(); }
        };
    }
    public static PrimitiveIterator.OfLong iterator(Spliterator.OfLong s) {
        Objects.requireNonNull(s);
        return new PrimitiveIterator.OfLong() {
            private boolean has;
            private long next;
            @Override public boolean hasNext() { return has || s.tryAdvance((LongConsumer) x -> { next = x; has = true; }); }
            @Override public long nextLong() { if (!hasNext()) throw new NoSuchElementException(); has = false; return next; }
            @Override public void forEachRemaining(LongConsumer c) { Objects.requireNonNull(c); if (has) { has = false; c.accept(next); } s.forEachRemaining(c); }
        };
    }

    public abstract static class AbstractDoubleSpliterator implements Spliterator.OfDouble {
        private long size;
        private final int kind;
        protected AbstractDoubleSpliterator(long size, int kind) { this.size = size; this.kind = (kind & SIZED) != 0 ? kind | SUBSIZED : kind; }
        @Override public Spliterator.OfDouble trySplit() {
            double[] some = new double[1024];
            int[] n = {0};
            while (n[0] < some.length && tryAdvance((DoubleConsumer) x -> some[n[0]++] = x)) { }
            if (n[0] == 0) return null;
            if (size != Long.MAX_VALUE) size -= n[0];
            return spliterator(some, 0, n[0], kind);
        }
        @Override public long estimateSize() { return size; }
        @Override public int characteristics() { return kind; }
    }
    private static final class Doubles implements Spliterator.OfDouble {
        private final double[] a;
        private int at;
        private final int end, kind;
        Doubles(double[] a, int from, int to, int kind) { this.a = a; at = from; end = to; this.kind = kind | SIZED | SUBSIZED; }
        @Override public boolean tryAdvance(DoubleConsumer c) { Objects.requireNonNull(c); if (at >= end) return false; c.accept(a[at++]); return true; }
        @Override public void forEachRemaining(DoubleConsumer c) { Objects.requireNonNull(c); for (int i = at, n = at = end; i < n; i++) c.accept(a[i]); }
        @Override public Spliterator.OfDouble trySplit() { int mid = at + end >>> 1; if (mid <= at) return null; Spliterator.OfDouble s = new Doubles(a, at, mid, kind); at = mid; return s; }
        @Override public long estimateSize() { return end - at; }
        @Override public int characteristics() { return kind; }
        @Override public Comparator<? super Double> getComparator() { if ((kind & SORTED) != 0) return null; throw new IllegalStateException(); }
    }
    public static Spliterator.OfDouble emptyDoubleSpliterator() { return new Doubles(new double[0], 0, 0, 0); }
    public static Spliterator.OfDouble spliterator(double[] a, int kind) { return new Doubles(a, 0, a.length, kind); }
    public static Spliterator.OfDouble spliterator(double[] a, int from, int to, int kind) { within(a.length, from, to); return new Doubles(a, from, to, kind); }
    public static Spliterator.OfDouble spliterator(PrimitiveIterator.OfDouble it, long size, int kind) { Objects.requireNonNull(it); return walk(it, size, (kind & Spliterator.CONCURRENT) == 0 ? kind | Spliterator.SIZED : kind); }
    public static Spliterator.OfDouble spliteratorUnknownSize(PrimitiveIterator.OfDouble it, int kind) { Objects.requireNonNull(it); return walk(it, Long.MAX_VALUE, kind & ~(Spliterator.SIZED | Spliterator.SUBSIZED)); }
    private static Spliterator.OfDouble walk(PrimitiveIterator.OfDouble it, long size, int kind) {
        return new AbstractDoubleSpliterator(size, kind) {
            @Override public boolean tryAdvance(DoubleConsumer c) { Objects.requireNonNull(c); if (!it.hasNext()) return false; c.accept(it.nextDouble()); return true; }
            @Override public Comparator<? super Double> getComparator() { if (hasCharacteristics(SORTED)) return null; throw new IllegalStateException(); }
        };
    }
    public static PrimitiveIterator.OfDouble iterator(Spliterator.OfDouble s) {
        Objects.requireNonNull(s);
        return new PrimitiveIterator.OfDouble() {
            private boolean has;
            private double next;
            @Override public boolean hasNext() { return has || s.tryAdvance((DoubleConsumer) x -> { next = x; has = true; }); }
            @Override public double nextDouble() { if (!hasNext()) throw new NoSuchElementException(); has = false; return next; }
            @Override public void forEachRemaining(DoubleConsumer c) { Objects.requireNonNull(c); if (has) { has = false; c.accept(next); } s.forEachRemaining(c); }
        };
    }
}
