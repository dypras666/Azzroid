package java.util;

import java.util.function.*;

public interface PrimitiveIterator<T, C> extends Iterator<T> {
    void forEachRemaining(C action);
    interface OfInt extends PrimitiveIterator<Integer, IntConsumer> {
        int nextInt();
        default void forEachRemaining(IntConsumer c) { Objects.requireNonNull(c); while (hasNext()) c.accept(nextInt()); }
        @Override default Integer next() { return nextInt(); }
        @Override default void forEachRemaining(Consumer<? super Integer> c) { Objects.requireNonNull(c); while (hasNext()) c.accept(nextInt()); }
    }
    interface OfLong extends PrimitiveIterator<Long, LongConsumer> {
        long nextLong();
        default void forEachRemaining(LongConsumer c) { Objects.requireNonNull(c); while (hasNext()) c.accept(nextLong()); }
        @Override default Long next() { return nextLong(); }
        @Override default void forEachRemaining(Consumer<? super Long> c) { Objects.requireNonNull(c); while (hasNext()) c.accept(nextLong()); }
    }
    interface OfDouble extends PrimitiveIterator<Double, DoubleConsumer> {
        double nextDouble();
        default void forEachRemaining(DoubleConsumer c) { Objects.requireNonNull(c); while (hasNext()) c.accept(nextDouble()); }
        @Override default Double next() { return nextDouble(); }
        @Override default void forEachRemaining(Consumer<? super Double> c) { Objects.requireNonNull(c); while (hasNext()) c.accept(nextDouble()); }
    }
}
