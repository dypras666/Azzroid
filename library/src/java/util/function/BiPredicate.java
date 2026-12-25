package java.util.function;

import java.util.Objects;

@FunctionalInterface
public interface BiPredicate<T, U> {
    boolean test(T a, U b);
    default BiPredicate<T, U> and(BiPredicate<? super T, ? super U> o) { Objects.requireNonNull(o); return (a, b) -> test(a, b) && o.test(a, b); }
    default BiPredicate<T, U> negate() { return (a, b) -> !test(a, b); }
    default BiPredicate<T, U> or(BiPredicate<? super T, ? super U> o) { Objects.requireNonNull(o); return (a, b) -> test(a, b) || o.test(a, b); }
}
