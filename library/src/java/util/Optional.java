package java.util;

import java.util.function.*;
import java.util.stream.Stream;

public final class Optional<T> {
    private static final Optional<?> NONE = new Optional<>(null);
    private final T value;
    private Optional(T value) { this.value = value; }
    @SuppressWarnings("unchecked") public static <T> Optional<T> empty() { return (Optional<T>) NONE; }
    public static <T> Optional<T> of(T value) { return new Optional<>(Objects.requireNonNull(value)); }
    public static <T> Optional<T> ofNullable(T value) { return value == null ? empty() : new Optional<>(value); }
    public T get() { if (value == null) throw new NoSuchElementException("No value present"); return value; }
    public boolean isPresent() { return value != null; }
    public boolean isEmpty() { return value == null; }
    public void ifPresent(Consumer<? super T> f) { if (value != null) f.accept(value); }
    public void ifPresentOrElse(Consumer<? super T> f, Runnable g) { if (value != null) f.accept(value); else g.run(); }
    public Optional<T> filter(Predicate<? super T> p) { Objects.requireNonNull(p); return value == null || p.test(value) ? this : empty(); }
    public <U> Optional<U> map(Function<? super T, ? extends U> f) { Objects.requireNonNull(f); return value == null ? empty() : ofNullable(f.apply(value)); }
    @SuppressWarnings("unchecked") public <U> Optional<U> flatMap(Function<? super T, ? extends Optional<? extends U>> f) { Objects.requireNonNull(f); return value == null ? empty() : (Optional<U>) Objects.requireNonNull(f.apply(value)); }
    @SuppressWarnings("unchecked") public Optional<T> or(Supplier<? extends Optional<? extends T>> f) { Objects.requireNonNull(f); return value != null ? this : (Optional<T>) Objects.requireNonNull(f.get()); }
    public Stream<T> stream() { return value == null ? Stream.empty() : Stream.of(value); }
    public T orElse(T other) { return value != null ? value : other; }
    public T orElseGet(Supplier<? extends T> f) { return value != null ? value : f.get(); }
    public T orElseThrow() { return get(); }
    public <X extends Throwable> T orElseThrow(Supplier<? extends X> f) throws X { if (value == null) throw f.get(); return value; }
    @Override public boolean equals(Object o) { return o instanceof Optional && Objects.equals(value, ((Optional<?>) o).value); }
    @Override public int hashCode() { return Objects.hashCode(value); }
    @Override public String toString() { return value == null ? "Optional.empty" : "Optional[" + value + "]"; }
}
