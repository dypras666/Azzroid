package java.util.stream;

import azz.stream.Streams;
import java.util.*;
import java.util.function.*;

public interface DoubleStream extends BaseStream<Double, DoubleStream> {
    DoubleStream filter(DoublePredicate p);
    DoubleStream map(DoubleUnaryOperator f);
    <U> Stream<U> mapToObj(DoubleFunction<? extends U> f);
    IntStream mapToInt(DoubleToIntFunction f);
    LongStream mapToLong(DoubleToLongFunction f);
    DoubleStream flatMap(DoubleFunction<? extends DoubleStream> f);
    default DoubleStream mapMulti(DoubleMapMultiConsumer f) { return Streams.again(this).mapMulti(f); }
    DoubleStream distinct();
    DoubleStream sorted();
    DoubleStream peek(DoubleConsumer f);
    DoubleStream limit(long n);
    DoubleStream skip(long n);
    default DoubleStream takeWhile(DoublePredicate p) { return Streams.again(this).takeWhile(p); }
    default DoubleStream dropWhile(DoublePredicate p) { return Streams.again(this).dropWhile(p); }
    void forEach(DoubleConsumer f);
    void forEachOrdered(DoubleConsumer f);
    double[] toArray();
    double reduce(double start, DoubleBinaryOperator f);
    OptionalDouble reduce(DoubleBinaryOperator f);
    <R> R collect(Supplier<R> into, ObjDoubleConsumer<R> f, BiConsumer<R, R> both);
    double sum();
    OptionalDouble min();
    OptionalDouble max();
    long count();
    OptionalDouble average();
    DoubleSummaryStatistics summaryStatistics();
    boolean anyMatch(DoublePredicate p);
    boolean allMatch(DoublePredicate p);
    boolean noneMatch(DoublePredicate p);
    OptionalDouble findFirst();
    OptionalDouble findAny();
    Stream<Double> boxed();
    @Override PrimitiveIterator.OfDouble iterator();
    @Override Spliterator.OfDouble spliterator();
    static Builder builder() { return Streams.doubleBuilder(); }
    static DoubleStream empty() { return of(new double[0]); }
    static DoubleStream of(double v) { return of(new double[] {v}); }
    static DoubleStream of(double... v) { return Arrays.stream(v); }
    static DoubleStream iterate(double seed, DoubleUnaryOperator f) { return iterate(seed, x -> true, f); }
    static DoubleStream iterate(double seed, DoublePredicate on, DoubleUnaryOperator f) { return Streams.iterate(seed, on, f); }
    static DoubleStream generate(DoubleSupplier f) { return Streams.generate(f); }
    static DoubleStream concat(DoubleStream a, DoubleStream b) { return Streams.concat(a, b); }
    interface Builder extends DoubleConsumer {
        @Override void accept(double v);
        default Builder add(double v) { accept(v); return this; }
        DoubleStream build();
    }
    @FunctionalInterface interface DoubleMapMultiConsumer { void accept(double v, DoubleConsumer next); }
}
