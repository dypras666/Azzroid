package java.util.function;

import java.util.Objects;

@FunctionalInterface
public interface Function<T, R> {
    R apply(T v);
    default <V> Function<V, R> compose(Function<? super V, ? extends T> first) { Objects.requireNonNull(first); return v -> apply(first.apply(v)); }
    default <V> Function<T, V> andThen(Function<? super R, ? extends V> next) { Objects.requireNonNull(next); return v -> next.apply(apply(v)); }
    static <T> Function<T, T> identity() { return v -> v; }
}
