package azz.more.java.util;

import java.util.Objects;
import java.util.function.Consumer;

final class Iterator {
    private Iterator() { }
    static void forEachRemaining(java.util.Iterator i, Consumer f) { Objects.requireNonNull(f); while (i.hasNext()) f.accept(i.next()); }
}
