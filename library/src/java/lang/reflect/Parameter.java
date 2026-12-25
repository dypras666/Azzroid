package java.lang.reflect;

import java.lang.annotation.Annotation;

/** Made by Executable.getParameters. */
public final class Parameter implements AnnotatedElement {
    private String name;
    private int flags, index;
    private Executable of;

    private Parameter() {}
    /** Whether the app was compiled in a way that keeps the names. */
    public boolean isNamePresent() { return name != null; }
    public String getName() { return name == null ? "arg" + index : name; }
    public Executable getDeclaringExecutable() { return of; }
    public int getModifiers() { return flags; }
    public Class<?> getType() { return of.getParameterTypes()[index]; }
    public Type getParameterizedType() {
        Type[] all = of.getGenericParameterTypes();
        // A signature says nothing of parameters that the compiler has added.
        return all.length == of.getParameterCount() ? all[index] : getType();
    }
    public boolean isImplicit() { return (flags & 0x8000) != 0; }
    public boolean isSynthetic() { return (flags & 0x1000) != 0; }
    public boolean isVarArgs() { return of.isVarArgs() && index == of.getParameterCount() - 1; }
    public Annotation[] getDeclaredAnnotations() { return of.getParameterAnnotations()[index]; }
    public Annotation[] getAnnotations() { return getDeclaredAnnotations(); }
    public <T extends Annotation> T getAnnotation(Class<T> type) { return getDeclaredAnnotation(type); }
    @Override public boolean equals(Object o) { return o instanceof Parameter && ((Parameter) o).of.equals(of) && ((Parameter) o).index == index; }
    @Override public int hashCode() { return of.hashCode() ^ index; }
    @Override public String toString() {
        String type = getParameterizedType().getTypeName(), m = Modifier.toString(flags);
        if (isVarArgs() && type.endsWith("[]")) type = type.substring(0, type.length() - 2) + "...";
        return (m.isEmpty() ? "" : m + " ") + type + " " + getName();
    }
}
