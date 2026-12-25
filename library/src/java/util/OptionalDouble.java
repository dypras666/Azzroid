package java.util;

import java.util.function.*;
import java.util.stream.DoubleStream;

public final class OptionalDouble {
    private static final OptionalDouble NONE = new OptionalDouble(false, 0);
    private final boolean there;
    private final double value;
    private OptionalDouble(boolean there, double value) { this.there = there; this.value = value; }
    public static OptionalDouble empty() { return NONE; }
    public static OptionalDouble of(double value) { return new OptionalDouble(true, value); }
    public double getAsDouble() { if (!there) throw new NoSuchElementException("No value present"); return value; }
    public boolean isPresent() { return there; }
    public boolean isEmpty() { return !there; }
    public void ifPresent(DoubleConsumer f) { if (there) f.accept(value); }
    public void ifPresentOrElse(DoubleConsumer f, Runnable g) { if (there) f.accept(value); else g.run(); }
    public DoubleStream stream() { return there ? DoubleStream.of(value) : DoubleStream.empty(); }
    public double orElse(double other) { return there ? value : other; }
    public double orElseGet(DoubleSupplier f) { return there ? value : f.getAsDouble(); }
    public double orElseThrow() { return getAsDouble(); }
    public <X extends Throwable> double orElseThrow(Supplier<? extends X> f) throws X { if (!there) throw f.get(); return value; }
    @Override public boolean equals(Object x) { if (!(x instanceof OptionalDouble)) return false; OptionalDouble o = (OptionalDouble) x; return there == o.there && Double.compare(value, o.value) == 0; }
    @Override public int hashCode() { return there ? Double.hashCode(value) : 0; }
    @Override public String toString() { return there ? "OptionalDouble[" + value + "]" : "OptionalDouble.empty"; }
}
