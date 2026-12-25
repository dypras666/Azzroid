package java.util;

import java.util.function.*;
import java.util.stream.IntStream;

public final class OptionalInt {
    private static final OptionalInt NONE = new OptionalInt(false, 0);
    private final boolean there;
    private final int value;
    private OptionalInt(boolean there, int value) { this.there = there; this.value = value; }
    public static OptionalInt empty() { return NONE; }
    public static OptionalInt of(int value) { return new OptionalInt(true, value); }
    public int getAsInt() { if (!there) throw new NoSuchElementException("No value present"); return value; }
    public boolean isPresent() { return there; }
    public boolean isEmpty() { return !there; }
    public void ifPresent(IntConsumer f) { if (there) f.accept(value); }
    public void ifPresentOrElse(IntConsumer f, Runnable g) { if (there) f.accept(value); else g.run(); }
    public IntStream stream() { return there ? IntStream.of(value) : IntStream.empty(); }
    public int orElse(int other) { return there ? value : other; }
    public int orElseGet(IntSupplier f) { return there ? value : f.getAsInt(); }
    public int orElseThrow() { return getAsInt(); }
    public <X extends Throwable> int orElseThrow(Supplier<? extends X> f) throws X { if (!there) throw f.get(); return value; }
    @Override public boolean equals(Object x) { if (!(x instanceof OptionalInt)) return false; OptionalInt o = (OptionalInt) x; return there == o.there && value == o.value; }
    @Override public int hashCode() { return there ? Integer.hashCode(value) : 0; }
    @Override public String toString() { return there ? "OptionalInt[" + value + "]" : "OptionalInt.empty"; }
}
