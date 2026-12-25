package azz.stream;

import java.util.*;
import java.util.function.*;
import java.util.stream.BaseStream;

/** Where streams begin, and what happens to the elements on their way. Nothing is fetched before somebody wants it. */
final class Steps {
    private Steps() { }
    /** Comes after another one. Unless it says otherwise, nobody knows how many elements it lets through. */
    private abstract static class Step<T, R> implements Spliterator<R> {
        final Spliterator<T> from;
        Step(Spliterator<T> from) { this.from = from; }
        @Override public Spliterator<R> trySplit() { return null; }
        @Override public long estimateSize() { return Long.MAX_VALUE; }
        @Override public int characteristics() { return ORDERED; }
        final int sized() { return ORDERED | from.characteristics() & SIZED; }
    }
    static final class Filter<T> extends Step<T, T> {
        private final Predicate<? super T> p;
        Filter(Spliterator<T> from, Predicate<? super T> p) { super(from); this.p = Objects.requireNonNull(p); }
        @Override public boolean tryAdvance(Consumer<? super T> c) { boolean[] hit = {false}; while (!hit[0] && from.tryAdvance(x -> { if (p.test(x)) { hit[0] = true; c.accept(x); } })) { } return hit[0]; }
        @Override public void forEachRemaining(Consumer<? super T> c) { from.forEachRemaining(x -> { if (p.test(x)) c.accept(x); }); }
    }
    static final class Change<T, R> extends Step<T, R> {
        private final Function<? super T, ? extends R> f;
        Change(Spliterator<T> from, Function<? super T, ? extends R> f) { super(from); this.f = Objects.requireNonNull(f); }
        @Override public boolean tryAdvance(Consumer<? super R> c) { return from.tryAdvance(x -> c.accept(f.apply(x))); }
        @Override public void forEachRemaining(Consumer<? super R> c) { from.forEachRemaining(x -> c.accept(f.apply(x))); }
        @Override public long estimateSize() { return from.estimateSize(); }
        @Override public int characteristics() { return sized(); }
    }
    static <T> Spliterator<T> peek(Spliterator<T> from, Consumer<? super T> f) { Objects.requireNonNull(f); return new Change<>(from, x -> { f.accept(x); return x; }); }
    static <T> Spliterator<T> distinct(Spliterator<T> from) { return new Filter<>(from, new HashSet<T>()::add); }
    /** Every element becomes a stream of others. */
    static final class Flat<T, R> extends Step<T, R> {
        private final Function<? super T, ? extends BaseStream<? extends R, ?>> f;
        private BaseStream<? extends R, ?> now;
        private Spliterator<? extends R> in;
        Flat(Spliterator<T> from, Function<? super T, ? extends BaseStream<? extends R, ?>> f) { super(from); this.f = Objects.requireNonNull(f); }
        private void done() { BaseStream<?, ?> s = now; now = null; in = null; if (s != null) s.close(); }
        private boolean next(Consumer<? super R> c) { boolean ok = false; try { ok = in != null && in.tryAdvance(c); } finally { if (!ok) done(); } return ok; }
        @Override public boolean tryAdvance(Consumer<? super R> c) {
            while (!next(c)) if (!from.tryAdvance(x -> { now = f.apply(x); in = now == null ? null : now.spliterator(); })) return false;
            return true;
        }
        @Override public void forEachRemaining(Consumer<? super R> c) {
            try { if (in != null) in.forEachRemaining(c); } finally { done(); }
            from.forEachRemaining(x -> { try (BaseStream<? extends R, ?> s = f.apply(x)) { if (s != null) s.spliterator().forEachRemaining(c); } });
        }
    }
    static final class Multi<T, R> extends Step<T, R> {
        private final BiConsumer<? super T, Consumer<R>> f;
        private final ArrayDeque<Object[]> got = new ArrayDeque<>();
        Multi(Spliterator<T> from, BiConsumer<? super T, Consumer<R>> f) { super(from); this.f = Objects.requireNonNull(f); }
        @Override public boolean tryAdvance(Consumer<? super R> c) {
            while (got.isEmpty()) if (!from.tryAdvance(x -> f.accept(x, y -> got.add(new Object[] {y})))) return false;
            c.accept(Line.<R>as(got.poll()[0]));
            return true;
        }
        @Override public void forEachRemaining(Consumer<? super R> c) { while (!got.isEmpty()) tryAdvance(c); from.forEachRemaining(x -> f.accept(x, c::accept)); }
    }
    static final class Limit<T> extends Step<T, T> {
        private long left;
        Limit(Spliterator<T> from, long n) { super(from); left = Line.size(n); }
        @Override public boolean tryAdvance(Consumer<? super T> c) { if (left <= 0) return false; left--; return from.tryAdvance(c); }
        @Override public long estimateSize() { return Math.min(left, from.estimateSize()); }
        @Override public int characteristics() { return sized(); }
    }
    static final class Skip<T> extends Step<T, T> {
        private long left;
        Skip(Spliterator<T> from, long n) { super(from); left = Line.size(n); }
        private boolean skip() { for (; left > 0; left--) if (!from.tryAdvance(x -> { })) return false; return true; }
        @Override public boolean tryAdvance(Consumer<? super T> c) { return skip() && from.tryAdvance(c); }
        @Override public void forEachRemaining(Consumer<? super T> c) { if (skip()) from.forEachRemaining(c); }
        @Override public long estimateSize() { long n = from.estimateSize(); return n == Long.MAX_VALUE ? n : Math.max(0, n - left); }
        @Override public int characteristics() { return sized(); }
    }
    static final class TakeWhile<T> extends Step<T, T> {
        private final Predicate<? super T> p;
        private boolean over;
        TakeWhile(Spliterator<T> from, Predicate<? super T> p) { super(from); this.p = Objects.requireNonNull(p); }
        @Override public boolean tryAdvance(Consumer<? super T> c) { return !over && from.tryAdvance(x -> { if (p.test(x)) c.accept(x); else over = true; }) && !over; }
    }
    static final class DropWhile<T> extends Step<T, T> {
        private final Predicate<? super T> p;
        private boolean on;
        DropWhile(Spliterator<T> from, Predicate<? super T> p) { super(from); this.p = Objects.requireNonNull(p); }
        @Override public boolean tryAdvance(Consumer<? super T> c) { boolean[] hit = {false}; while (!hit[0] && from.tryAdvance(x -> { if (on || (on = !p.test(x))) { hit[0] = true; c.accept(x); } })) { } return hit[0]; }
        @Override public void forEachRemaining(Consumer<? super T> c) { if (on || tryAdvance(c)) from.forEachRemaining(c); }
    }
    static final class Sorted<T> extends Step<T, T> {
        private final Comparator<? super T> order;
        private Iterator<T> all;
        Sorted(Spliterator<T> from, Comparator<? super T> order) { super(from); this.order = order; }
        private Iterator<T> all() { if (all == null) { ArrayList<T> l = new ArrayList<>(); from.forEachRemaining(l::add); l.sort(order); all = l.iterator(); } return all; }
        @Override public boolean tryAdvance(Consumer<? super T> c) { if (!all().hasNext()) return false; c.accept(all.next()); return true; }
        @Override public void forEachRemaining(Consumer<? super T> c) { all().forEachRemaining(c); }
        @Override public long estimateSize() { return from.estimateSize(); }
        @Override public int characteristics() { return sized(); }
    }

    /** One after the other, each made when it is wanted. */
    abstract static class Source<T> extends Spliterators.AbstractSpliterator<T> {
        Source(long size, int kind) { super(size, kind | ORDERED); }
        @Override public Spliterator<T> trySplit() { return null; }
    }
    static <T> Spliterator<T> iterate(T seed, Predicate<? super T> on, UnaryOperator<T> next) {
        Objects.requireNonNull(next);
        Objects.requireNonNull(on);
        return new Source<T>(Long.MAX_VALUE, 0) {
            private T last = seed;
            private boolean begun, over;
            @Override public boolean tryAdvance(Consumer<? super T> c) {
                Objects.requireNonNull(c);
                if (over) return false;
                if (begun) last = next.apply(last); else begun = true;
                if (!on.test(last)) { last = null; over = true; return false; }
                c.accept(last);
                return true;
            }
        };
    }
    static <T> Spliterator<T> generate(Supplier<? extends T> f) {
        Objects.requireNonNull(f);
        return new Source<T>(Long.MAX_VALUE, 0) { @Override public boolean tryAdvance(Consumer<? super T> c) { c.accept(f.get()); return true; } };
    }
    /** Whole numbers from `from` until before `to`. */
    static <T> Spliterator<T> range(long from, long to, LongFunction<T> as) {
        return new Source<T>(0, Spliterator.SIZED | Spliterator.DISTINCT | Spliterator.SORTED) {
            private long at = from;
            @Override public boolean tryAdvance(Consumer<? super T> c) { Objects.requireNonNull(c); if (at >= to) return false; c.accept(as.apply(at++)); return true; }
            @Override public void forEachRemaining(Consumer<? super T> c) { Objects.requireNonNull(c); long i = at; at = Math.max(at, to); for (; i < to; i++) c.accept(as.apply(i)); }
            @Override public long estimateSize() { return at >= to ? 0 : to - at < 0 ? Long.MAX_VALUE : to - at; }
            @Override public Comparator<? super T> getComparator() { return null; }
        };
    }
    static <T> Spliterator<T> concat(Spliterator<? extends T> a, Spliterator<? extends T> b) {
        boolean sized = a.hasCharacteristics(Spliterator.SIZED) && b.hasCharacteristics(Spliterator.SIZED) && a.estimateSize() + b.estimateSize() >= 0;
        return new Source<T>(Long.MAX_VALUE, sized ? Spliterator.SIZED : 0) {
            private boolean second;
            @Override public boolean tryAdvance(Consumer<? super T> c) { if (!second) { if (a.tryAdvance(c)) return true; second = true; } return b.tryAdvance(c); }
            @Override public void forEachRemaining(Consumer<? super T> c) { if (!second) a.forEachRemaining(c); second = true; b.forEachRemaining(c); }
            @Override public long estimateSize() { long n = a.estimateSize() + b.estimateSize(); return n < 0 ? Long.MAX_VALUE : n; }
        };
    }
    /** A source that is only asked for when the stream runs. */
    static <T> Spliterator<T> later(Supplier<? extends Spliterator<T>> f) {
        Objects.requireNonNull(f);
        return new Spliterator<T>() {
            private Spliterator<T> s;
            private Spliterator<T> s() { if (s == null) s = f.get(); return s; }
            @Override public boolean tryAdvance(Consumer<? super T> c) { return s().tryAdvance(c); }
            @Override public void forEachRemaining(Consumer<? super T> c) { s().forEachRemaining(c); }
            @Override public Spliterator<T> trySplit() { return s().trySplit(); }
            @Override public long estimateSize() { return s().estimateSize(); }
            @Override public int characteristics() { return s().characteristics(); }
            @Override public Comparator<? super T> getComparator() { return s().getComparator(); }
        };
    }
}
