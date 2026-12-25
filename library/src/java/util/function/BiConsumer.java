package java.util.function;

import java.util.Objects;

@FunctionalInterface
public interface BiConsumer<T, U> {
    void accept(T a, U b);
    default BiConsumer<T, U> andThen(BiConsumer<? super T, ? super U> next) { Objects.requireNonNull(next); return (a, b) -> { accept(a, b); next.accept(a, b); }; }
}
