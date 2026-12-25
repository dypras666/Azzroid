package java.util.stream;

import azz.stream.Streams;
import java.util.*;
import java.util.function.*;

public interface LongStream extends BaseStream<Long, LongStream> {
    LongStream filter(LongPredicate p);
    LongStream map(LongUnaryOperator f);
    <U> Stream<U> mapToObj(LongFunction<? extends U> f);
    IntStream mapToInt(LongToIntFunction f);
    DoubleStream mapToDouble(LongToDoubleFunction f);
    LongStream flatMap(LongFunction<? extends LongStream> f);
    default LongStream mapMulti(LongMapMultiConsumer f) { return Streams.again(this).mapMulti(f); }
    LongStream distinct();
    LongStream sorted();
    LongStream peek(LongConsumer f);
    LongStream limit(long n);
    LongStream skip(long n);
    default LongStream takeWhile(LongPredicate p) { return Streams.again(this).takeWhile(p); }
    default LongStream dropWhile(LongPredicate p) { return Streams.again(this).dropWhile(p); }
    void forEach(LongConsumer f);
    void forEachOrdered(LongConsumer f);
    long[] toArray();
    long reduce(long start, LongBinaryOperator f);
    OptionalLong reduce(LongBinaryOperator f);
    <R> R collect(Supplier<R> into, ObjLongConsumer<R> f, BiConsumer<R, R> both);
    long sum();
    OptionalLong min();
    OptionalLong max();
    long count();
    OptionalDouble average();
    LongSummaryStatistics summaryStatistics();
    boolean anyMatch(LongPredicate p);
    boolean allMatch(LongPredicate p);
    boolean noneMatch(LongPredicate p);
    OptionalLong findFirst();
    OptionalLong findAny();
    DoubleStream asDoubleStream();
    Stream<Long> boxed();
    @Override PrimitiveIterator.OfLong iterator();
    @Override Spliterator.OfLong spliterator();
    static Builder builder() { return Streams.longBuilder(); }
    static LongStream empty() { return of(new long[0]); }
    static LongStream of(long v) { return of(new long[] {v}); }
    static LongStream of(long... v) { return Arrays.stream(v); }
    static LongStream iterate(long seed, LongUnaryOperator f) { return iterate(seed, x -> true, f); }
    static LongStream iterate(long seed, LongPredicate on, LongUnaryOperator f) { return Streams.iterate(seed, on, f); }
    static LongStream generate(LongSupplier f) { return Streams.generate(f); }
    static LongStream range(long from, long to) { return Streams.longs(from, to); }
    static LongStream rangeClosed(long from, long to) { return to != Long.MAX_VALUE ? Streams.longs(from, to + 1) : concat(Streams.longs(from, to), of(to)); }
    static LongStream concat(LongStream a, LongStream b) { return Streams.concat(a, b); }
    interface Builder extends LongConsumer {
        @Override void accept(long v);
        default Builder add(long v) { accept(v); return this; }
        LongStream build();
    }
    @FunctionalInterface interface LongMapMultiConsumer { void accept(long v, LongConsumer next); }
}
