package azz.stream;

import java.util.*;
import java.util.function.*;
import java.util.stream.BaseStream;

/** A stream after some of its steps. Its elements are objects here in any case; the streams of numbers are a dress over that. */
abstract class Line<T, S extends BaseStream<T, S>> implements BaseStream<T, S> {
    /** What all steps of a stream share. */
    static final class End {
        boolean parallel;
        private ArrayList<Runnable> jobs = new ArrayList<>();
        void add(Runnable r) { jobs.add(Objects.requireNonNull(r)); }
        void close() {
            ArrayList<Runnable> todo = jobs;
            jobs = new ArrayList<>();
            Throwable first = null;
            for (Runnable r : todo) try { r.run(); } catch (Throwable t) { if (first == null) first = t; else if (first != t) first.addSuppressed(t); }
            if (first != null) Line.<RuntimeException>hurl(first);
        }
    }
    @SuppressWarnings("unchecked") private static <X extends Throwable> void hurl(Throwable t) throws X { throw (X) t; }

    private Spliterator<T> from;
    final End end;
    Line(Spliterator<T> from, End end) { this.from = from; this.end = end; }
    private void unused() { if (from == null) throw new IllegalStateException("stream has already been operated upon or closed"); }
    /** Where the elements come from. Only one step can have them. */
    final Spliterator<T> take() { unused(); Spliterator<T> s = from; from = null; return s; }
    @SuppressWarnings("unchecked") private S self() { return (S) this; }
    @Override public boolean isParallel() { return end.parallel; }
    @Override public S sequential() { end.parallel = false; return self(); }
    @Override public S parallel() { end.parallel = true; return self(); }
    @Override public S unordered() { unused(); return self(); }
    @Override public S onClose(Runnable r) { unused(); end.add(r); return self(); }
    @Override public void close() { from = null; end.close(); }

    public final long count() {
        Spliterator<T> s = take();
        if (s.hasCharacteristics(Spliterator.SIZED)) return s.estimateSize();
        long[] n = {0};
        s.forEachRemaining(x -> n[0]++);
        return n[0];
    }
    /** Is there an element of which `p` says `want`? */
    final boolean some(Predicate<? super T> p, boolean want) {
        boolean[] hit = {false};
        Spliterator<T> s = take();
        while (!hit[0] && s.tryAdvance(x -> hit[0] = p.test(x) == want)) { }
        return hit[0];
    }
    /** The first element, in a list of one, or an empty list. */
    final List<T> first() { ArrayList<T> l = new ArrayList<>(1); take().tryAdvance(l::add); return l; }
    /** All elements put together from the left, in the same way. */
    final List<T> fold(BinaryOperator<T> f) {
        ArrayList<T> l = new ArrayList<>(1);
        take().forEachRemaining(x -> { if (l.isEmpty()) l.add(x); else l.set(0, f.apply(l.get(0), x)); });
        return l;
    }
    final T fold(T start, BinaryOperator<T> f) { Object[] sum = {start}; take().forEachRemaining(x -> sum[0] = f.apply(Line.<T>as(sum[0]), x)); return as(sum[0]); }
    final <R> R gather(R into, BiConsumer<R, ? super T> f) { take().forEachRemaining(x -> f.accept(into, x)); return into; }
    @SuppressWarnings("unchecked") static <T> T as(Object o) { return (T) o; }
    static long size(long n) { if (n < 0) throw new IllegalArgumentException(Long.toString(n)); return n; }
}
