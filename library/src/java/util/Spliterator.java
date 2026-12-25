package java.util;

import java.util.function.*;

/** Walks over elements and can be cut in two. */
public interface Spliterator<T> {
    int ORDERED = 0x10, DISTINCT = 1, SORTED = 4, SIZED = 0x40, NONNULL = 0x100, IMMUTABLE = 0x400, CONCURRENT = 0x1000, SUBSIZED = 0x4000;
    boolean tryAdvance(Consumer<? super T> c);
    default void forEachRemaining(Consumer<? super T> c) { while (tryAdvance(c)) { } }
    Spliterator<T> trySplit();
    long estimateSize();
    default long getExactSizeIfKnown() { return (characteristics() & SIZED) == 0 ? -1 : estimateSize(); }
    int characteristics();
    default boolean hasCharacteristics(int c) { return (characteristics() & c) == c; }
    default Comparator<? super T> getComparator() { throw new IllegalStateException(); }

    interface OfPrimitive<T, C, S extends OfPrimitive<T, C, S>> extends Spliterator<T> {
        @Override S trySplit();
        boolean tryAdvance(C c);
        default void forEachRemaining(C c) { while (tryAdvance(c)) { } }
    }
    interface OfInt extends OfPrimitive<Integer, IntConsumer, OfInt> {
        @Override OfInt trySplit();
        @Override boolean tryAdvance(IntConsumer c);
        @Override default void forEachRemaining(IntConsumer c) { while (tryAdvance(c)) { } }
        @Override default boolean tryAdvance(Consumer<? super Integer> c) { return tryAdvance(c instanceof IntConsumer ? (IntConsumer) c : (IntConsumer) c::accept); }
        @Override default void forEachRemaining(Consumer<? super Integer> c) { forEachRemaining(c instanceof IntConsumer ? (IntConsumer) c : (IntConsumer) c::accept); }
    }
    interface OfLong extends OfPrimitive<Long, LongConsumer, OfLong> {
        @Override OfLong trySplit();
        @Override boolean tryAdvance(LongConsumer c);
        @Override default void forEachRemaining(LongConsumer c) { while (tryAdvance(c)) { } }
        @Override default boolean tryAdvance(Consumer<? super Long> c) { return tryAdvance(c instanceof LongConsumer ? (LongConsumer) c : (LongConsumer) c::accept); }
        @Override default void forEachRemaining(Consumer<? super Long> c) { forEachRemaining(c instanceof LongConsumer ? (LongConsumer) c : (LongConsumer) c::accept); }
    }
    interface OfDouble extends OfPrimitive<Double, DoubleConsumer, OfDouble> {
        @Override OfDouble trySplit();
        @Override boolean tryAdvance(DoubleConsumer c);
        @Override default void forEachRemaining(DoubleConsumer c) { while (tryAdvance(c)) { } }
        @Override default boolean tryAdvance(Consumer<? super Double> c) { return tryAdvance(c instanceof DoubleConsumer ? (DoubleConsumer) c : (DoubleConsumer) c::accept); }
        @Override default void forEachRemaining(Consumer<? super Double> c) { forEachRemaining(c instanceof DoubleConsumer ? (DoubleConsumer) c : (DoubleConsumer) c::accept); }
    }
}
