package azz.reflect;

import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Type;

/** An array of something that is no plain class, like T[] or List<String>[]. */
public final class ArrayOf implements GenericArrayType {
    private Type type;

    private ArrayOf() {}
    public Type getGenericComponentType() { return type; }
    @Override public boolean equals(Object o) { return o instanceof GenericArrayType && type.equals(((GenericArrayType) o).getGenericComponentType()); }
    @Override public int hashCode() { return type.hashCode(); }
    @Override public String toString() { return type.getTypeName() + "[]"; }
}
