package azz.reflect;

import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.Arrays;

/** "?", "? extends Number" or "? super Integer" */
public final class Wildcard implements WildcardType {
    private Type[] upper, lower;

    private Wildcard() {}
    public Type[] getUpperBounds() { return upper.clone(); }
    public Type[] getLowerBounds() { return lower.clone(); }
    @Override public boolean equals(Object o) { return o instanceof WildcardType && Arrays.equals(upper, ((WildcardType) o).getUpperBounds()) && Arrays.equals(lower, ((WildcardType) o).getLowerBounds()); }
    @Override public int hashCode() { return Arrays.hashCode(lower) ^ Arrays.hashCode(upper); }
    @Override public String toString() { return lower.length > 0 ? "? super " + Text.join(lower, " & ") : upper[0] == Object.class ? "?" : "? extends " + Text.join(upper, " & "); }
}
