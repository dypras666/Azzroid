package azz.reflect;

import azz.Mirror;
import java.lang.annotation.Annotation;
import java.lang.reflect.GenericDeclaration;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;

/** The T of a class or method. Its bounds are read when they are asked for, because they can name T itself. */
public final class Variable<D extends GenericDeclaration> implements TypeVariable<D> {
    private D of;
    private String name, bounds;
    private Type[] types;

    private Variable() {}
    public Type[] getBounds() {
        if (types == null) {
            Type[] t = Mirror.bounds(of, bounds);
            types = t.length == 0 ? new Type[] {Object.class} : t;
        }
        return types.clone();
    }
    public D getGenericDeclaration() { return of; }
    public String getName() { return name; }
    public <T extends Annotation> T getAnnotation(Class<T> type) { if (type == null) throw new NullPointerException(); return null; }
    public Annotation[] getAnnotations() { return new Annotation[0]; }
    public Annotation[] getDeclaredAnnotations() { return new Annotation[0]; }
    @Override public boolean equals(Object o) { return o instanceof TypeVariable && name.equals(((TypeVariable<?>) o).getName()) && of.equals(((TypeVariable<?>) o).getGenericDeclaration()); }
    @Override public int hashCode() { return of.hashCode() ^ name.hashCode(); }
    @Override public String toString() { return name; }
}
