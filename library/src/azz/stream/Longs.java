package azz.stream;

import java.util.*;
import java.util.function.*;
import java.util.stream.*;

/** Streams of long. */
final class Longs extends Line<Long, LongStream> implements LongStream {
    Longs(Spliterator<Long> from, End end) { super(from, end); }
    private LongStream to(Spliterator<Long> s) { return new Longs(s, end); }
    @Override public LongStream filter(LongPredicate p) { Objects.requireNonNull(p); return to(new Steps.Filter<>(take(), p::test)); }
    @Override public LongStream map(LongUnaryOperator f) { Objects.requireNonNull(f); return to(new Steps.Change<>(take(), f::applyAsLong)); }
    @Override public <U> Stream<U> mapToObj(LongFunction<? extends U> f) { Objects.requireNonNull(f); return new Things<>(new Steps.Change<>(take(), f::apply), end); }
    @Override public IntStream mapToInt(LongToIntFunction f) { Objects.requireNonNull(f); return new Ints(new Steps.Change<>(take(), f::applyAsInt), end); }
    @Override public DoubleStream mapToDouble(LongToDoubleFunction f) { Objects.requireNonNull(f); return new Doubles(new Steps.Change<>(take(), f::applyAsDouble), end); }
    @Override public LongStream flatMap(LongFunction<? extends LongStream> f) { Objects.requireNonNull(f); return to(new Steps.Flat<>(take(), f::apply)); }
    @Override public LongStream mapMulti(LongMapMultiConsumer f) { Objects.requireNonNull(f); return to(new Steps.Multi<>(take(), (x, c) -> f.accept(x, c::accept))); }
    @Override public LongStream distinct() { return to(Steps.distinct(take())); }
    @Override public LongStream sorted() { return to(new Steps.Sorted<>(take(), null)); }
    @Override public LongStream peek(LongConsumer f) { Objects.requireNonNull(f); return to(Steps.peek(take(), f::accept)); }
    @Override public LongStream limit(long n) { size(n); return to(new Steps.Limit<>(take(), n)); }
    @Override public LongStream skip(long n) { return size(n) == 0 ? this : to(new Steps.Skip<>(take(), n)); }
    @Override public LongStream takeWhile(LongPredicate p) { Objects.requireNonNull(p); return to(new Steps.TakeWhile<>(take(), p::test)); }
    @Override public LongStream dropWhile(LongPredicate p) { Objects.requireNonNull(p); return to(new Steps.DropWhile<>(take(), p::test)); }
    @Override public void forEach(LongConsumer f) { Objects.requireNonNull(f); take().forEachRemaining(f::accept); }
    @Override public void forEachOrdered(LongConsumer f) { forEach(f); }
    @Override public long[] toArray() {
        ArrayList<Long> l = gather(new ArrayList<>(), ArrayList::add);
        long[] a = new long[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i);
        return a;
    }
    @Override public long reduce(long start, LongBinaryOperator f) { Objects.requireNonNull(f); return fold(start, f::applyAsLong); }
    private static OptionalLong one(List<Long> l) { return l.isEmpty() ? OptionalLong.empty() : OptionalLong.of(l.get(0)); }
    @Override public OptionalLong reduce(LongBinaryOperator f) { Objects.requireNonNull(f); return one(fold(f::applyAsLong)); }
    @Override public <R> R collect(Supplier<R> into, ObjLongConsumer<R> f, BiConsumer<R, R> both) { Objects.requireNonNull(both); return gather(into.get(), f::accept); }
    @Override public long sum() { long[] n = {0}; take().forEachRemaining(x -> n[0] += x); return n[0]; }
    @Override public OptionalDouble average() { LongSummaryStatistics s = summaryStatistics(); return s.getCount() == 0 ? OptionalDouble.empty() : OptionalDouble.of(s.getAverage()); }
    @Override public OptionalLong min() { return reduce(Math::min); }
    @Override public OptionalLong max() { return reduce(Math::max); }
    @Override public LongSummaryStatistics summaryStatistics() { LongSummaryStatistics s = new LongSummaryStatistics(); take().forEachRemaining(x -> s.accept(x.longValue())); return s; }
    @Override public boolean anyMatch(LongPredicate p) { Objects.requireNonNull(p); return some(p::test, true); }
    @Override public boolean allMatch(LongPredicate p) { Objects.requireNonNull(p); return !some(p::test, false); }
    @Override public boolean noneMatch(LongPredicate p) { Objects.requireNonNull(p); return !some(p::test, true); }
    @Override public OptionalLong findFirst() { return one(first()); }
    @Override public OptionalLong findAny() { return one(first()); }
    @Override public DoubleStream asDoubleStream() { return mapToDouble(x -> x); }
    @Override public Stream<Long> boxed() { return new Things<>(take(), end); }
    @Override public PrimitiveIterator.OfLong iterator() { return Spliterators.iterator(spliterator()); }
    @Override public Spliterator.OfLong spliterator() {
        Spliterator<Long> s = take();
        if (s instanceof Spliterator.OfLong) return (Spliterator.OfLong) s;
        return new Spliterator.OfLong() {
            @Override public boolean tryAdvance(LongConsumer c) { Objects.requireNonNull(c); return s.tryAdvance(c::accept); }
            @Override public void forEachRemaining(LongConsumer c) { Objects.requireNonNull(c); s.forEachRemaining(c::accept); }
            @Override public Spliterator.OfLong trySplit() { return null; }
            @Override public long estimateSize() { return s.estimateSize(); }
            @Override public int characteristics() { return s.characteristics(); }
            @Override public Comparator<? super Long> getComparator() { return s.getComparator(); }
        };
    }
}
