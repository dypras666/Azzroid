package java.util.stream;

import azz.stream.Streams;
import java.util.*;
import java.util.function.*;

public interface Stream<T> extends BaseStream<T, Stream<T>> {
    Stream<T> filter(Predicate<? super T> p);
    <R> Stream<R> map(Function<? super T, ? extends R> f);
    IntStream mapToInt(ToIntFunction<? super T> f);
    LongStream mapToLong(ToLongFunction<? super T> f);
    DoubleStream mapToDouble(ToDoubleFunction<? super T> f);
    <R> Stream<R> flatMap(Function<? super T, ? extends Stream<? extends R>> f);
    IntStream flatMapToInt(Function<? super T, ? extends IntStream> f);
    LongStream flatMapToLong(Function<? super T, ? extends LongStream> f);
    DoubleStream flatMapToDouble(Function<? super T, ? extends DoubleStream> f);
    default <R> Stream<R> mapMulti(BiConsumer<? super T, ? super Consumer<R>> f) { return Streams.again(this).mapMulti(f); }
    default IntStream mapMultiToInt(BiConsumer<? super T, ? super IntConsumer> f) { return Streams.again(this).mapMultiToInt(f); }
    default LongStream mapMultiToLong(BiConsumer<? super T, ? super LongConsumer> f) { return Streams.again(this).mapMultiToLong(f); }
    default DoubleStream mapMultiToDouble(BiConsumer<? super T, ? super DoubleConsumer> f) { return Streams.again(this).mapMultiToDouble(f); }
    Stream<T> distinct();
    Stream<T> sorted();
    Stream<T> sorted(Comparator<? super T> c);
    Stream<T> peek(Consumer<? super T> f);
    Stream<T> limit(long n);
    Stream<T> skip(long n);
    default Stream<T> takeWhile(Predicate<? super T> p) { return Streams.again(this).takeWhile(p); }
    default Stream<T> dropWhile(Predicate<? super T> p) { return Streams.again(this).dropWhile(p); }
    void forEach(Consumer<? super T> f);
    void forEachOrdered(Consumer<? super T> f);
    Object[] toArray();
    <A> A[] toArray(IntFunction<A[]> f);
    T reduce(T start, BinaryOperator<T> f);
    Optional<T> reduce(BinaryOperator<T> f);
    <U> U reduce(U start, BiFunction<U, ? super T, U> f, BinaryOperator<U> both);
    <R> R collect(Supplier<R> into, BiConsumer<R, ? super T> f, BiConsumer<R, R> both);
    <R, A> R collect(Collector<? super T, A, R> c);
    @SuppressWarnings("unchecked") default List<T> toList() { return (List<T>) Collections.unmodifiableList(new ArrayList<>(Arrays.asList(toArray()))); }
    Optional<T> min(Comparator<? super T> c);
    Optional<T> max(Comparator<? super T> c);
    long count();
    boolean anyMatch(Predicate<? super T> p);
    boolean allMatch(Predicate<? super T> p);
    boolean noneMatch(Predicate<? super T> p);
    Optional<T> findFirst();
    Optional<T> findAny();
    static <T> Builder<T> builder() { return Streams.builder(); }
    static <T> Stream<T> empty() { return Streams.of(Spliterators.emptySpliterator()); }
    static <T> Stream<T> of(T v) { return Streams.of(Spliterators.spliterator(new Object[] {v}, Spliterator.ORDERED | Spliterator.IMMUTABLE)); }
    static <T> Stream<T> ofNullable(T v) { return v == null ? empty() : of(v); }
    @SafeVarargs static <T> Stream<T> of(T... v) { return Arrays.stream(v); }
    static <T> Stream<T> iterate(T seed, UnaryOperator<T> f) { return Streams.iterate(seed, x -> true, f); }
    static <T> Stream<T> iterate(T seed, Predicate<? super T> on, UnaryOperator<T> f) { return Streams.iterate(seed, on, f); }
    static <T> Stream<T> generate(Supplier<? extends T> f) { return Streams.generate(f); }
    static <T> Stream<T> concat(Stream<? extends T> a, Stream<? extends T> b) { return Streams.concat(a, b); }
    interface Builder<T> extends Consumer<T> {
        @Override void accept(T v);
        default Builder<T> add(T v) { accept(v); return this; }
        Stream<T> build();
    }
}
