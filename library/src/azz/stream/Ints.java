package azz.stream;

import java.util.*;
import java.util.function.*;
import java.util.stream.*;

/** Streams of int. */
final class Ints extends Line<Integer, IntStream> implements IntStream {
    Ints(Spliterator<Integer> from, End end) { super(from, end); }
    private IntStream to(Spliterator<Integer> s) { return new Ints(s, end); }
    @Override public IntStream filter(IntPredicate p) { Objects.requireNonNull(p); return to(new Steps.Filter<>(take(), p::test)); }
    @Override public IntStream map(IntUnaryOperator f) { Objects.requireNonNull(f); return to(new Steps.Change<>(take(), f::applyAsInt)); }
    @Override public <U> Stream<U> mapToObj(IntFunction<? extends U> f) { Objects.requireNonNull(f); return new Things<>(new Steps.Change<>(take(), f::apply), end); }
    @Override public LongStream mapToLong(IntToLongFunction f) { Objects.requireNonNull(f); return new Longs(new Steps.Change<>(take(), f::applyAsLong), end); }
    @Override public DoubleStream mapToDouble(IntToDoubleFunction f) { Objects.requireNonNull(f); return new Doubles(new Steps.Change<>(take(), f::applyAsDouble), end); }
    @Override public IntStream flatMap(IntFunction<? extends IntStream> f) { Objects.requireNonNull(f); return to(new Steps.Flat<>(take(), f::apply)); }
    @Override public IntStream mapMulti(IntMapMultiConsumer f) { Objects.requireNonNull(f); return to(new Steps.Multi<>(take(), (x, c) -> f.accept(x, c::accept))); }
    @Override public IntStream distinct() { return to(Steps.distinct(take())); }
    @Override public IntStream sorted() { return to(new Steps.Sorted<>(take(), null)); }
    @Override public IntStream peek(IntConsumer f) { Objects.requireNonNull(f); return to(Steps.peek(take(), f::accept)); }
    @Override public IntStream limit(long n) { size(n); return to(new Steps.Limit<>(take(), n)); }
    @Override public IntStream skip(long n) { return size(n) == 0 ? this : to(new Steps.Skip<>(take(), n)); }
    @Override public IntStream takeWhile(IntPredicate p) { Objects.requireNonNull(p); return to(new Steps.TakeWhile<>(take(), p::test)); }
    @Override public IntStream dropWhile(IntPredicate p) { Objects.requireNonNull(p); return to(new Steps.DropWhile<>(take(), p::test)); }
    @Override public void forEach(IntConsumer f) { Objects.requireNonNull(f); take().forEachRemaining(f::accept); }
    @Override public void forEachOrdered(IntConsumer f) { forEach(f); }
    @Override public int[] toArray() {
        ArrayList<Integer> l = gather(new ArrayList<>(), ArrayList::add);
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i);
        return a;
    }
    @Override public int reduce(int start, IntBinaryOperator f) { Objects.requireNonNull(f); return fold(start, f::applyAsInt); }
    private static OptionalInt one(List<Integer> l) { return l.isEmpty() ? OptionalInt.empty() : OptionalInt.of(l.get(0)); }
    @Override public OptionalInt reduce(IntBinaryOperator f) { Objects.requireNonNull(f); return one(fold(f::applyAsInt)); }
    @Override public <R> R collect(Supplier<R> into, ObjIntConsumer<R> f, BiConsumer<R, R> both) { Objects.requireNonNull(both); return gather(into.get(), f::accept); }
    @Override public int sum() { int[] n = {0}; take().forEachRemaining(x -> n[0] += x); return n[0]; }
    @Override public OptionalDouble average() { IntSummaryStatistics s = summaryStatistics(); return s.getCount() == 0 ? OptionalDouble.empty() : OptionalDouble.of(s.getAverage()); }
    @Override public OptionalInt min() { return reduce(Math::min); }
    @Override public OptionalInt max() { return reduce(Math::max); }
    @Override public IntSummaryStatistics summaryStatistics() { IntSummaryStatistics s = new IntSummaryStatistics(); take().forEachRemaining(s::accept); return s; }
    @Override public boolean anyMatch(IntPredicate p) { Objects.requireNonNull(p); return some(p::test, true); }
    @Override public boolean allMatch(IntPredicate p) { Objects.requireNonNull(p); return !some(p::test, false); }
    @Override public boolean noneMatch(IntPredicate p) { Objects.requireNonNull(p); return !some(p::test, true); }
    @Override public OptionalInt findFirst() { return one(first()); }
    @Override public OptionalInt findAny() { return one(first()); }
    @Override public LongStream asLongStream() { return mapToLong(x -> x); }
    @Override public DoubleStream asDoubleStream() { return mapToDouble(x -> x); }
    @Override public Stream<Integer> boxed() { return new Things<>(take(), end); }
    @Override public PrimitiveIterator.OfInt iterator() { return Spliterators.iterator(spliterator()); }
    @Override public Spliterator.OfInt spliterator() {
        Spliterator<Integer> s = take();
        if (s instanceof Spliterator.OfInt) return (Spliterator.OfInt) s;
        return new Spliterator.OfInt() {
            @Override public boolean tryAdvance(IntConsumer c) { Objects.requireNonNull(c); return s.tryAdvance(c::accept); }
            @Override public void forEachRemaining(IntConsumer c) { Objects.requireNonNull(c); s.forEachRemaining(c::accept); }
            @Override public Spliterator.OfInt trySplit() { return null; }
            @Override public long estimateSize() { return s.estimateSize(); }
            @Override public int characteristics() { return s.characteristics(); }
            @Override public Comparator<? super Integer> getComparator() { return s.getComparator(); }
        };
    }
}
