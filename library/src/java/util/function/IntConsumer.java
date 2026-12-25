package java.util.function;

import java.util.Objects;

@FunctionalInterface
public interface IntConsumer {
    void accept(int v);
    default IntConsumer andThen(IntConsumer next) { Objects.requireNonNull(next); return v -> { accept(v); next.accept(v); }; }
}
