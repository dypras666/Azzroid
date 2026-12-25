package azz.more.java.lang;

import java.util.Objects;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;

final class Iterable {
    private Iterable() { }
    static void forEach(java.lang.Iterable c, Consumer f) { Objects.requireNonNull(f); for (Object x : c) f.accept(x); }
    static Spliterator spliterator(java.lang.Iterable c) { return c instanceof java.util.Collection ? Spliterators.spliterator((java.util.Collection) c, c instanceof java.util.Set ? Spliterator.DISTINCT : c instanceof java.util.List ? Spliterator.ORDERED : 0) : Spliterators.spliteratorUnknownSize(c.iterator(), 0); }
}
