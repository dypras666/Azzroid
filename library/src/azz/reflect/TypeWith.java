package azz.reflect;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.Objects;

/** A class with arguments, like List<String>. The machine makes these, and compares as the JDK does: libraries have their own kind and mix them. */
public final class TypeWith implements ParameterizedType {
    private Class<?> raw;
    private Type[] args;
    private Type owner;

    private TypeWith() {}
    public Type[] getActualTypeArguments() { return args.clone(); }
    public Type getRawType() { return raw; }
    public Type getOwnerType() { return owner; }
    @Override public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof ParameterizedType)) return false;
        ParameterizedType t = (ParameterizedType) o;
        return raw.equals(t.getRawType()) && Objects.equals(owner, t.getOwnerType()) && Arrays.equals(args, t.getActualTypeArguments());
    }
    @Override public int hashCode() { return Arrays.hashCode(args) ^ Objects.hashCode(owner) ^ raw.hashCode(); }
    @Override public String toString() {
        StringBuilder b = new StringBuilder();
        if (owner == null) b.append(raw.getName());
        else if (owner instanceof TypeWith) b.append(owner).append('$').append(raw.getName().replace(((TypeWith) owner).raw.getName() + "$", ""));
        else b.append(owner.getTypeName()).append('$').append(raw.getSimpleName());
        return args.length == 0 ? b.toString() : b.append('<').append(Text.join(args, ", ")).append('>').toString();
    }
}
