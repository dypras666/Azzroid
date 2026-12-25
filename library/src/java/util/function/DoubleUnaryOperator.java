package java.util.function;

import java.util.Objects;

@FunctionalInterface
public interface DoubleUnaryOperator {
    double applyAsDouble(double v);
    default DoubleUnaryOperator compose(DoubleUnaryOperator first) { Objects.requireNonNull(first); return v -> applyAsDouble(first.applyAsDouble(v)); }
    default DoubleUnaryOperator andThen(DoubleUnaryOperator next) { Objects.requireNonNull(next); return v -> next.applyAsDouble(applyAsDouble(v)); }
    static DoubleUnaryOperator identity() { return v -> v; }
}
