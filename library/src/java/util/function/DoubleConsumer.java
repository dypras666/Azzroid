package java.util.function;

import java.util.Objects;

@FunctionalInterface
public interface DoubleConsumer {
    void accept(double v);
    default DoubleConsumer andThen(DoubleConsumer next) { Objects.requireNonNull(next); return v -> { accept(v); next.accept(v); }; }
}
