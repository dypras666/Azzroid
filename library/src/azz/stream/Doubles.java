package azz.stream;

import java.util.*;
import java.util.function.*;
import java.util.stream.*;

/** Streams of double. */
final class Doubles extends Line<Double, DoubleStream> implements DoubleStream {
    Doubles(Spliterator<Double> from, End end) { super(from, end); }
    private DoubleStream to(Spliterator<Double> s) { return new Doubles(s, end); }
    @Override public DoubleStream filter(DoublePredicate p) { Objects.requireNonNull(p); return to(new Steps.Filter<>(take(), p::test)); }
    @Override public DoubleStream map(DoubleUnaryOperator f) { Objects.requireNonNull(f); return to(new Steps.Change<>(take(), f::applyAsDouble)); }
    @Override public <U> Stream<U> mapToObj(DoubleFunction<? extends U> f) { Objects.requireNonNull(f); return new Things<>(new Steps.Change<>(take(), f::apply), end); }
    @Override public IntStream mapToInt(DoubleToIntFunction f) { Objects.requireNonNull(f); return new Ints(new Steps.Change<>(take(), f::applyAsInt), end); }
    @Override public LongStream mapToLong(DoubleToLongFunction f) { Objects.requireNonNull(f); return new Longs(new Steps.Change<>(take(), f::applyAsLong), end); }
    @Override public DoubleStream flatMap(DoubleFunction<? extends DoubleStream> f) { Objects.requireNonNull(f); return to(new Steps.Flat<>(take(), f::apply)); }
    @Override public DoubleStream mapMulti(DoubleMapMultiConsumer f) { Objects.requireNonNull(f); return to(new Steps.Multi<>(take(), (x, c) -> f.accept(x, c::accept))); }
    @Override public DoubleStream distinct() { return to(Steps.distinct(take())); }
    @Override public DoubleStream sorted() { return to(new Steps.Sorted<>(take(), null)); }
    @Override public DoubleStream peek(DoubleConsumer f) { Objects.requireNonNull(f); return to(Steps.peek(take(), f::accept)); }
    @Override public DoubleStream limit(long n) { size(n); return to(new Steps.Limit<>(take(), n)); }
    @Override public DoubleStream skip(long n) { return size(n) == 0 ? this : to(new Steps.Skip<>(take(), n)); }
    @Override public DoubleStream takeWhile(DoublePredicate p) { Objects.requireNonNull(p); return to(new Steps.TakeWhile<>(take(), p::test)); }
    @Override public DoubleStream dropWhile(DoublePredicate p) { Objects.requireNonNull(p); return to(new Steps.DropWhile<>(take(), p::test)); }
    @Override public void forEach(DoubleConsumer f) { Objects.requireNonNull(f); take().forEachRemaining(f::accept); }
    @Override public void forEachOrdered(DoubleConsumer f) { forEach(f); }
    @Override public double[] toArray() {
        ArrayList<Double> l = gather(new ArrayList<>(), ArrayList::add);
        double[] a = new double[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i);
        return a;
    }
    @Override public double reduce(double start, DoubleBinaryOperator f) { Objects.requireNonNull(f); return fold(start, f::applyAsDouble); }
    private static OptionalDouble one(List<Double> l) { return l.isEmpty() ? OptionalDouble.empty() : OptionalDouble.of(l.get(0)); }
    @Override public OptionalDouble reduce(DoubleBinaryOperator f) { Objects.requireNonNull(f); return one(fold(f::applyAsDouble)); }
    @Override public <R> R collect(Supplier<R> into, ObjDoubleConsumer<R> f, BiConsumer<R, R> both) { Objects.requireNonNull(both); return gather(into.get(), f::accept); }
    @Override public double sum() { Sum s = new Sum(); take().forEachRemaining(s::add); return s.get(); }
    @Override public OptionalDouble average() { DoubleSummaryStatistics s = summaryStatistics(); return s.getCount() == 0 ? OptionalDouble.empty() : OptionalDouble.of(s.getAverage()); }
    @Override public OptionalDouble min() { return reduce(Math::min); }
    @Override public OptionalDouble max() { return reduce(Math::max); }
    @Override public DoubleSummaryStatistics summaryStatistics() { DoubleSummaryStatistics s = new DoubleSummaryStatistics(); take().forEachRemaining(s::accept); return s; }
    @Override public boolean anyMatch(DoublePredicate p) { Objects.requireNonNull(p); return some(p::test, true); }
    @Override public boolean allMatch(DoublePredicate p) { Objects.requireNonNull(p); return !some(p::test, false); }
    @Override public boolean noneMatch(DoublePredicate p) { Objects.requireNonNull(p); return !some(p::test, true); }
    @Override public OptionalDouble findFirst() { return one(first()); }
    @Override public OptionalDouble findAny() { return one(first()); }
    @Override public Stream<Double> boxed() { return new Things<>(take(), end); }
    @Override public PrimitiveIterator.OfDouble iterator() { return Spliterators.iterator(spliterator()); }
    @Override public Spliterator.OfDouble spliterator() {
        Spliterator<Double> s = take();
        if (s instanceof Spliterator.OfDouble) return (Spliterator.OfDouble) s;
        return new Spliterator.OfDouble() {
            @Override public boolean tryAdvance(DoubleConsumer c) { Objects.requireNonNull(c); return s.tryAdvance(c::accept); }
            @Override public void forEachRemaining(DoubleConsumer c) { Objects.requireNonNull(c); s.forEachRemaining(c::accept); }
            @Override public Spliterator.OfDouble trySplit() { return null; }
            @Override public long estimateSize() { return s.estimateSize(); }
            @Override public int characteristics() { return s.characteristics(); }
            @Override public Comparator<? super Double> getComparator() { return s.getComparator(); }
        };
    }
}
