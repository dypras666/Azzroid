package azz.stream;

import java.util.*;
import java.util.function.*;
import java.util.stream.*;

/** How streams are made. */
public final class Streams {
    private Streams() { }
    public static <T> Stream<T> of(Spliterator<T> s) { return new Things<>(Objects.requireNonNull(s), new Line.End()); }
    /** For Rust: a stream of these objects, or of the numbers in them (1 for int, 2 for long, 3 for double). */
    static BaseStream<?, ?> of(Object[] a, int kind) {
        switch (kind) {
            case 1: return ints(Spliterators.<Integer>spliterator(a, 0));
            case 2: return longs(Spliterators.<Long>spliterator(a, 0));
            case 3: return doubles(Spliterators.<Double>spliterator(a, 0));
            default: return of(Spliterators.<Object>spliterator(a, 0));
        }
    }
    public static <T> Stream<T> later(Supplier<? extends Spliterator<T>> f) { return of(Steps.later(f)); }
    public static IntStream laterInts(Supplier<? extends Spliterator<Integer>> f) { return ints(Steps.later(f)); }
    public static LongStream laterLongs(Supplier<? extends Spliterator<Long>> f) { return longs(Steps.later(f)); }
    public static DoubleStream laterDoubles(Supplier<? extends Spliterator<Double>> f) { return doubles(Steps.later(f)); }
    /** The end of a stream that others go into: closing it closes them. */
    private static Line.End after(BaseStream<?, ?>... of) { Line.End e = new Line.End(); for (BaseStream<?, ?> s : of) { e.parallel |= s.isParallel(); e.add(s::close); } return e; }
    /** The stream of an app's own class as one of ours. */
    public static <T> Stream<T> again(Stream<T> s) { return new Things<>(s.spliterator(), after(s)); }
    public static <T> Stream<T> iterate(T seed, Predicate<? super T> on, UnaryOperator<T> f) { return of(Steps.iterate(seed, on, f)); }
    public static <T> Stream<T> generate(Supplier<? extends T> f) { return of(Steps.generate(f)); }
    public static <T> Stream<T> concat(Stream<? extends T> a, Stream<? extends T> b) { return new Things<>(Steps.<T>concat(a.spliterator(), b.spliterator()), after(a, b)); }
    public static IntStream range(long from, long to) { return ints(Steps.range(from, to, x -> (int) x)); }
    public static LongStream longs(long from, long to) { return longs(Steps.range(from, to, x -> x)); }

    private static class Built<T> {
        private ArrayList<T> l = new ArrayList<>();
        void add(T v) { if (l == null) throw new IllegalStateException(); l.add(v); }
        Spliterator<T> all() { if (l == null) throw new IllegalStateException(); Spliterator<T> s = l.spliterator(); l = null; return s; }
    }
    public static <T> Stream.Builder<T> builder() { return new Builder<>(); }
    private static final class Builder<T> implements Stream.Builder<T> {
        private final Built<T> all = new Built<>();
        @Override public void accept(T v) { all.add(v); }
        @Override public Stream<T> build() { return of(all.all()); }
    }

    public static IntStream ints(Spliterator<Integer> s) { return new Ints(Objects.requireNonNull(s), new Line.End()); }
    public static IntStream again(IntStream s) { return new Ints(s.spliterator(), after(s)); }
    public static IntStream iterate(int seed, IntPredicate on, IntUnaryOperator f) { Objects.requireNonNull(f); Objects.requireNonNull(on); return ints(Steps.<Integer>iterate(seed, on::test, f::applyAsInt)); }
    public static IntStream generate(IntSupplier f) { Objects.requireNonNull(f); return ints(Steps.<Integer>generate(f::getAsInt)); }
    public static IntStream concat(IntStream a, IntStream b) { return new Ints(Steps.concat(a.spliterator(), b.spliterator()), after(a, b)); }
    public static IntStream.Builder intBuilder() { return new IntBuilder(); }
    private static final class IntBuilder extends Built<Integer> implements IntStream.Builder { @Override public void accept(int v) { add((Integer) v); } @Override public IntStream build() { return ints(all()); } }

    public static LongStream longs(Spliterator<Long> s) { return new Longs(Objects.requireNonNull(s), new Line.End()); }
    public static LongStream again(LongStream s) { return new Longs(s.spliterator(), after(s)); }
    public static LongStream iterate(long seed, LongPredicate on, LongUnaryOperator f) { Objects.requireNonNull(f); Objects.requireNonNull(on); return longs(Steps.<Long>iterate(seed, on::test, f::applyAsLong)); }
    public static LongStream generate(LongSupplier f) { Objects.requireNonNull(f); return longs(Steps.<Long>generate(f::getAsLong)); }
    public static LongStream concat(LongStream a, LongStream b) { return new Longs(Steps.concat(a.spliterator(), b.spliterator()), after(a, b)); }
    public static LongStream.Builder longBuilder() { return new LongBuilder(); }
    private static final class LongBuilder extends Built<Long> implements LongStream.Builder { @Override public void accept(long v) { add((Long) v); } @Override public LongStream build() { return longs(all()); } }

    public static DoubleStream doubles(Spliterator<Double> s) { return new Doubles(Objects.requireNonNull(s), new Line.End()); }
    public static DoubleStream again(DoubleStream s) { return new Doubles(s.spliterator(), after(s)); }
    public static DoubleStream iterate(double seed, DoublePredicate on, DoubleUnaryOperator f) { Objects.requireNonNull(f); Objects.requireNonNull(on); return doubles(Steps.<Double>iterate(seed, on::test, f::applyAsDouble)); }
    public static DoubleStream generate(DoubleSupplier f) { Objects.requireNonNull(f); return doubles(Steps.<Double>generate(f::getAsDouble)); }
    public static DoubleStream concat(DoubleStream a, DoubleStream b) { return new Doubles(Steps.concat(a.spliterator(), b.spliterator()), after(a, b)); }
    public static DoubleStream.Builder doubleBuilder() { return new DoubleBuilder(); }
    private static final class DoubleBuilder extends Built<Double> implements DoubleStream.Builder { @Override public void accept(double v) { add((Double) v); } @Override public DoubleStream build() { return doubles(all()); } }
}
