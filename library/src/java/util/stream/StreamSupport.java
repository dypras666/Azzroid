package java.util.stream;

import azz.stream.Streams;
import java.util.Spliterator;
import java.util.function.Supplier;

public final class StreamSupport {
    private StreamSupport() { }
    private static <S extends BaseStream<?, S>> S way(S s, boolean parallel) { return parallel ? s.parallel() : s; }
    public static <T> Stream<T> stream(Spliterator<T> s, boolean parallel) { return way(Streams.of(s), parallel); }
    public static <T> Stream<T> stream(Supplier<? extends Spliterator<T>> s, int kind, boolean parallel) { return way(Streams.later(s), parallel); }
    public static IntStream intStream(Spliterator.OfInt s, boolean parallel) { return way(Streams.ints(s), parallel); }
    public static IntStream intStream(Supplier<? extends Spliterator.OfInt> s, int kind, boolean parallel) { return way(Streams.laterInts(s), parallel); }
    public static LongStream longStream(Spliterator.OfLong s, boolean parallel) { return way(Streams.longs(s), parallel); }
    public static LongStream longStream(Supplier<? extends Spliterator.OfLong> s, int kind, boolean parallel) { return way(Streams.laterLongs(s), parallel); }
    public static DoubleStream doubleStream(Spliterator.OfDouble s, boolean parallel) { return way(Streams.doubles(s), parallel); }
    public static DoubleStream doubleStream(Supplier<? extends Spliterator.OfDouble> s, int kind, boolean parallel) { return way(Streams.laterDoubles(s), parallel); }
}
