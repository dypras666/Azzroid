package java.util.function;

import java.util.Objects;

@FunctionalInterface
public interface LongUnaryOperator {
    long applyAsLong(long v);
    default LongUnaryOperator compose(LongUnaryOperator first) { Objects.requireNonNull(first); return v -> applyAsLong(first.applyAsLong(v)); }
    default LongUnaryOperator andThen(LongUnaryOperator next) { Objects.requireNonNull(next); return v -> next.applyAsLong(applyAsLong(v)); }
    static LongUnaryOperator identity() { return v -> v; }
}
