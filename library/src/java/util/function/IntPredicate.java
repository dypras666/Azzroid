package java.util.function;

import java.util.Objects;

@FunctionalInterface
public interface IntPredicate {
    boolean test(int v);
    default IntPredicate and(IntPredicate o) { Objects.requireNonNull(o); return v -> test(v) && o.test(v); }
    default IntPredicate negate() { return v -> !test(v); }
    default IntPredicate or(IntPredicate o) { Objects.requireNonNull(o); return v -> test(v) || o.test(v); }
}
