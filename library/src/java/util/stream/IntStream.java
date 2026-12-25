package java.util.stream;

import azz.stream.Streams;
import java.util.*;
import java.util.function.*;

public interface IntStream extends BaseStream<Integer, IntStream> {
    IntStream filter(IntPredicate p);
    IntStream map(IntUnaryOperator f);
    <U> Stream<U> mapToObj(IntFunction<? extends U> f);
    LongStream mapToLong(IntToLongFunction f);
    DoubleStream mapToDouble(IntToDoubleFunction f);
    IntStream flatMap(IntFunction<? extends IntStream> f);
    default IntStream mapMulti(IntMapMultiConsumer f) { return Streams.again(this).mapMulti(f); }
    IntStream distinct();
    IntStream sorted();
    IntStream peek(IntConsumer f);
    IntStream limit(long n);
    IntStream skip(long n);
    default IntStream takeWhile(IntPredicate p) { return Streams.again(this).takeWhile(p); }
    default IntStream dropWhile(IntPredicate p) { return Streams.again(this).dropWhile(p); }
    void forEach(IntConsumer f);
    void forEachOrdered(IntConsumer f);
    int[] toArray();
    int reduce(int start, IntBinaryOperator f);
    OptionalInt reduce(IntBinaryOperator f);
    <R> R collect(Supplier<R> into, ObjIntConsumer<R> f, BiConsumer<R, R> both);
    int sum();
    OptionalInt min();
    OptionalInt max();
    long count();
    OptionalDouble average();
    IntSummaryStatistics summaryStatistics();
    boolean anyMatch(IntPredicate p);
    boolean allMatch(IntPredicate p);
    boolean noneMatch(IntPredicate p);
    OptionalInt findFirst();
    OptionalInt findAny();
    LongStream asLongStream();
    DoubleStream asDoubleStream();
    Stream<Integer> boxed();
    @Override PrimitiveIterator.OfInt iterator();
    @Override Spliterator.OfInt spliterator();
    static Builder builder() { return Streams.intBuilder(); }
    static IntStream empty() { return of(new int[0]); }
    static IntStream of(int v) { return of(new int[] {v}); }
    static IntStream of(int... v) { return Arrays.stream(v); }
    static IntStream iterate(int seed, IntUnaryOperator f) { return iterate(seed, x -> true, f); }
    static IntStream iterate(int seed, IntPredicate on, IntUnaryOperator f) { return Streams.iterate(seed, on, f); }
    static IntStream generate(IntSupplier f) { return Streams.generate(f); }
    static IntStream range(int from, int to) { return Streams.range(from, to); }
    static IntStream rangeClosed(int from, int to) { return Streams.range(from, (long) to + 1); }
    static IntStream concat(IntStream a, IntStream b) { return Streams.concat(a, b); }
    interface Builder extends IntConsumer {
        @Override void accept(int v);
        default Builder add(int v) { accept(v); return this; }
        IntStream build();
    }
    @FunctionalInterface interface IntMapMultiConsumer { void accept(int v, IntConsumer next); }
}
