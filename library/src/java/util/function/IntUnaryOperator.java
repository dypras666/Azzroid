package java.util.function;

import java.util.Objects;

@FunctionalInterface
public interface IntUnaryOperator {
    int applyAsInt(int v);
    default IntUnaryOperator compose(IntUnaryOperator first) { Objects.requireNonNull(first); return v -> applyAsInt(first.applyAsInt(v)); }
    default IntUnaryOperator andThen(IntUnaryOperator next) { Objects.requireNonNull(next); return v -> next.applyAsInt(applyAsInt(v)); }
    static IntUnaryOperator identity() { return v -> v; }
}
