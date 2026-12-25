package java.util.stream;

import java.util.*;
import java.util.function.*;

public interface Collector<T, A, R> {
    Supplier<A> supplier();
    BiConsumer<A, T> accumulator();
    BinaryOperator<A> combiner();
    Function<A, R> finisher();
    Set<Characteristics> characteristics();
    enum Characteristics { CONCURRENT, UNORDERED, IDENTITY_FINISH }
    static <T, R> Collector<T, R, R> of(Supplier<R> into, BiConsumer<R, T> f, BinaryOperator<R> both, Characteristics... kind) {
        EnumSet<Characteristics> k = EnumSet.of(Characteristics.IDENTITY_FINISH, kind);
        return new Collectors.Way<>(into, f, both, x -> x, k);
    }
    static <T, A, R> Collector<T, A, R> of(Supplier<A> into, BiConsumer<A, T> f, BinaryOperator<A> both, Function<A, R> end, Characteristics... kind) {
        EnumSet<Characteristics> k = EnumSet.noneOf(Characteristics.class);
        Collections.addAll(k, kind);
        return new Collectors.Way<>(into, f, both, end, k);
    }
}
