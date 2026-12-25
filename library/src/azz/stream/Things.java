package azz.stream;

import java.util.*;
import java.util.function.*;
import java.util.stream.*;

/** Streams of objects. */
final class Things<T> extends Line<T, Stream<T>> implements Stream<T> {
    Things(Spliterator<T> from, End end) { super(from, end); }
    private <R> Stream<R> to(Spliterator<R> s) { return new Things<>(s, end); }
    @Override public Stream<T> filter(Predicate<? super T> p) { Objects.requireNonNull(p); return to(new Steps.Filter<>(take(), p)); }
    @Override public <R> Stream<R> map(Function<? super T, ? extends R> f) { Objects.requireNonNull(f); return to(new Steps.Change<>(take(), f)); }
    @Override public IntStream mapToInt(ToIntFunction<? super T> f) { Objects.requireNonNull(f); return new Ints(new Steps.Change<>(take(), f::applyAsInt), end); }
    @Override public LongStream mapToLong(ToLongFunction<? super T> f) { Objects.requireNonNull(f); return new Longs(new Steps.Change<>(take(), f::applyAsLong), end); }
    @Override public DoubleStream mapToDouble(ToDoubleFunction<? super T> f) { Objects.requireNonNull(f); return new Doubles(new Steps.Change<>(take(), f::applyAsDouble), end); }
    @Override public <R> Stream<R> flatMap(Function<? super T, ? extends Stream<? extends R>> f) { Objects.requireNonNull(f); return to(new Steps.Flat<>(take(), f)); }
    @Override public IntStream flatMapToInt(Function<? super T, ? extends IntStream> f) { Objects.requireNonNull(f); return new Ints(new Steps.Flat<>(take(), f), end); }
    @Override public LongStream flatMapToLong(Function<? super T, ? extends LongStream> f) { Objects.requireNonNull(f); return new Longs(new Steps.Flat<>(take(), f), end); }
    @Override public DoubleStream flatMapToDouble(Function<? super T, ? extends DoubleStream> f) { Objects.requireNonNull(f); return new Doubles(new Steps.Flat<>(take(), f), end); }
    @Override public <R> Stream<R> mapMulti(BiConsumer<? super T, ? super Consumer<R>> f) { Objects.requireNonNull(f); return to(new Steps.Multi<T, R>(take(), f::accept)); }
    @Override public IntStream mapMultiToInt(BiConsumer<? super T, ? super IntConsumer> f) { Objects.requireNonNull(f); return new Ints(new Steps.Multi<T, Integer>(take(), (x, c) -> f.accept(x, (IntConsumer) c::accept)), end); }
    @Override public LongStream mapMultiToLong(BiConsumer<? super T, ? super LongConsumer> f) { Objects.requireNonNull(f); return new Longs(new Steps.Multi<T, Long>(take(), (x, c) -> f.accept(x, (LongConsumer) c::accept)), end); }
    @Override public DoubleStream mapMultiToDouble(BiConsumer<? super T, ? super DoubleConsumer> f) { Objects.requireNonNull(f); return new Doubles(new Steps.Multi<T, Double>(take(), (x, c) -> f.accept(x, (DoubleConsumer) c::accept)), end); }
    @Override public Stream<T> distinct() { return to(Steps.distinct(take())); }
    @Override public Stream<T> sorted() { return to(new Steps.Sorted<>(take(), null)); }
    @Override public Stream<T> sorted(Comparator<? super T> c) { return to(new Steps.Sorted<>(take(), c)); }
    @Override public Stream<T> peek(Consumer<? super T> f) { Objects.requireNonNull(f); return to(Steps.peek(take(), f)); }
    @Override public Stream<T> limit(long n) { size(n); return to(new Steps.Limit<>(take(), n)); }
    @Override public Stream<T> skip(long n) { return size(n) == 0 ? this : to(new Steps.Skip<>(take(), n)); }
    @Override public Stream<T> takeWhile(Predicate<? super T> p) { Objects.requireNonNull(p); return to(new Steps.TakeWhile<>(take(), p)); }
    @Override public Stream<T> dropWhile(Predicate<? super T> p) { Objects.requireNonNull(p); return to(new Steps.DropWhile<>(take(), p)); }
    @Override public void forEach(Consumer<? super T> f) { Objects.requireNonNull(f); take().forEachRemaining(f); }
    @Override public void forEachOrdered(Consumer<? super T> f) { forEach(f); }
    @Override public Object[] toArray() { return gather(new ArrayList<Object>(), ArrayList::add).toArray(); }
    @Override public <A> A[] toArray(IntFunction<A[]> f) {
        Objects.requireNonNull(f);
        ArrayList<Object> l = gather(new ArrayList<>(), ArrayList::add);
        A[] a = f.apply(l.size());
        for (int i = 0; i < l.size(); i++) a[i] = as(l.get(i));
        return a;
    }
    @Override public T reduce(T start, BinaryOperator<T> f) { Objects.requireNonNull(f); return fold(start, f); }
    private static <T> Optional<T> one(List<T> l) { return l.isEmpty() ? Optional.empty() : Optional.of(l.get(0)); }
    @Override public Optional<T> reduce(BinaryOperator<T> f) { Objects.requireNonNull(f); return one(fold(f)); }
    @Override public <U> U reduce(U start, BiFunction<U, ? super T, U> f, BinaryOperator<U> both) {
        Objects.requireNonNull(f);
        Objects.requireNonNull(both);
        Object[] sum = {start};
        take().forEachRemaining(x -> sum[0] = f.apply(Line.<U>as(sum[0]), x));
        return as(sum[0]);
    }
    @Override public <R> R collect(Supplier<R> into, BiConsumer<R, ? super T> f, BiConsumer<R, R> both) { Objects.requireNonNull(f); Objects.requireNonNull(both); return gather(into.get(), f); }
    @Override public <R, A> R collect(Collector<? super T, A, R> c) {
        A all = gather(c.supplier().get(), c.accumulator());
        return c.characteristics().contains(Collector.Characteristics.IDENTITY_FINISH) ? as(all) : c.finisher().apply(all);
    }
    @Override public Optional<T> min(Comparator<? super T> c) { return reduce(BinaryOperator.minBy(c)); }
    @Override public Optional<T> max(Comparator<? super T> c) { return reduce(BinaryOperator.maxBy(c)); }
    @Override public boolean anyMatch(Predicate<? super T> p) { Objects.requireNonNull(p); return some(p, true); }
    @Override public boolean allMatch(Predicate<? super T> p) { Objects.requireNonNull(p); return !some(p, false); }
    @Override public boolean noneMatch(Predicate<? super T> p) { Objects.requireNonNull(p); return !some(p, true); }
    @Override public Optional<T> findFirst() { return one(first()); }
    @Override public Optional<T> findAny() { return one(first()); }
    @Override public Iterator<T> iterator() { return Spliterators.iterator(take()); }
    @Override public Spliterator<T> spliterator() { return take(); }
}
