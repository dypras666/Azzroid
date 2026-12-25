package java.util;

import java.util.function.*;
import java.util.stream.LongStream;

public final class OptionalLong {
    private static final OptionalLong NONE = new OptionalLong(false, 0);
    private final boolean there;
    private final long value;
    private OptionalLong(boolean there, long value) { this.there = there; this.value = value; }
    public static OptionalLong empty() { return NONE; }
    public static OptionalLong of(long value) { return new OptionalLong(true, value); }
    public long getAsLong() { if (!there) throw new NoSuchElementException("No value present"); return value; }
    public boolean isPresent() { return there; }
    public boolean isEmpty() { return !there; }
    public void ifPresent(LongConsumer f) { if (there) f.accept(value); }
    public void ifPresentOrElse(LongConsumer f, Runnable g) { if (there) f.accept(value); else g.run(); }
    public LongStream stream() { return there ? LongStream.of(value) : LongStream.empty(); }
    public long orElse(long other) { return there ? value : other; }
    public long orElseGet(LongSupplier f) { return there ? value : f.getAsLong(); }
    public long orElseThrow() { return getAsLong(); }
    public <X extends Throwable> long orElseThrow(Supplier<? extends X> f) throws X { if (!there) throw f.get(); return value; }
    @Override public boolean equals(Object x) { if (!(x instanceof OptionalLong)) return false; OptionalLong o = (OptionalLong) x; return there == o.there && value == o.value; }
    @Override public int hashCode() { return there ? Long.hashCode(value) : 0; }
    @Override public String toString() { return there ? "OptionalLong[" + value + "]" : "OptionalLong.empty"; }
}
