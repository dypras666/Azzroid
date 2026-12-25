package java.util.function;

import java.util.Objects;

@FunctionalInterface
public interface BiFunction<T, U, R> {
    R apply(T a, U b);
    default <V> BiFunction<T, U, V> andThen(Function<? super R, ? extends V> next) { Objects.requireNonNull(next); return (a, b) -> next.apply(apply(a, b)); }
}
