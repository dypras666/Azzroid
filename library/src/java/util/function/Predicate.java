package java.util.function;

import java.util.Objects;

@FunctionalInterface
public interface Predicate<T> {
    boolean test(T v);
    default Predicate<T> and(Predicate<? super T> o) { Objects.requireNonNull(o); return v -> test(v) && o.test(v); }
    default Predicate<T> negate() { return v -> !test(v); }
    default Predicate<T> or(Predicate<? super T> o) { Objects.requireNonNull(o); return v -> test(v) || o.test(v); }
    static <T> Predicate<T> isEqual(Object o) { return o == null ? Objects::isNull : o::equals; }
    @SuppressWarnings("unchecked") static <T> Predicate<T> not(Predicate<? super T> o) { Objects.requireNonNull(o); return (Predicate<T>) o.negate(); }
}
