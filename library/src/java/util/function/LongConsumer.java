package java.util.function;

import java.util.Objects;

@FunctionalInterface
public interface LongConsumer {
    void accept(long v);
    default LongConsumer andThen(LongConsumer next) { Objects.requireNonNull(next); return v -> { accept(v); next.accept(v); }; }
}
