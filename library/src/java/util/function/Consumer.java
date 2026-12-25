package java.util.function;

import java.util.Objects;

@FunctionalInterface
public interface Consumer<T> {
    void accept(T v);
    default Consumer<T> andThen(Consumer<? super T> next) { Objects.requireNonNull(next); return v -> { accept(v); next.accept(v); }; }
}
