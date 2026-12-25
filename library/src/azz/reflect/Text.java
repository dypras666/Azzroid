package azz.reflect;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.GenericDeclaration;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;

/** Classes and members as the declarations that one would write, for toString and toGenericString. */
public final class Text {
    static String join(Type[] types, String between) {
        StringBuilder b = new StringBuilder();
        for (Type t : types) b.append(b.length() == 0 ? "" : between).append(t.getTypeName());
        return b.toString();
    }
    private static String flags(int m) { return m == 0 ? "" : Modifier.toString(m) + " "; }
    /** "<T extends Number,S>" */
    private static String variables(GenericDeclaration d) {
        StringBuilder b = new StringBuilder();
        for (TypeVariable<?> v : d.getTypeParameters()) {
            String bounds = join(v.getBounds(), " & ");
            b.append(b.length() == 0 ? "<" : ",").append(v.getName());
            if (!bounds.equals("java.lang.Object")) b.append(" extends ").append(bounds);
        }
        return b.length() == 0 ? "" : b.append('>').toString();
    }

    public static String of(Object o, boolean generic) {
        if (o instanceof Class) return of((Class<?>) o);
        if (o instanceof Field) {
            Field f = (Field) o;
            return flags(f.getModifiers()) + (generic ? f.getGenericType() : f.getType()).getTypeName() + " " + f.getDeclaringClass().getTypeName() + "." + f.getName();
        }
        Executable e = (Executable) o;
        StringBuilder b = new StringBuilder();
        Method m = e instanceof Method ? (Method) e : null;
        int f = e.getModifiers() & (m == null ? Modifier.constructorModifiers() : Modifier.methodModifiers());
        if (m != null && m.isDefault()) b.append(flags(f & 7)).append("default ").append(flags(f & ~7)); else b.append(flags(f));
        String v = generic ? variables(e) : "";
        if (!v.isEmpty()) b.append(v).append(' ');
        if (m != null) b.append((generic ? m.getGenericReturnType() : m.getReturnType()).getTypeName()).append(' ');
        b.append(e.getDeclaringClass().getTypeName());
        if (m != null) b.append('.').append(m.getName());
        String args = join(generic ? e.getGenericParameterTypes() : e.getParameterTypes(), ",");
        if (generic && e.isVarArgs() && args.endsWith("[]")) args = args.substring(0, args.length() - 2) + "...";
        b.append('(').append(args).append(')');
        String t = join(generic ? e.getGenericExceptionTypes() : e.getExceptionTypes(), ",");
        return t.isEmpty() ? b.toString() : b.append(" throws ").append(t).toString();
    }
    private static String of(Class<?> c) {
        if (c.isPrimitive()) return c.getName();
        Class<?> e = c;
        String dims = "";
        while (e.isArray()) { e = e.getComponentType(); dims += "[]"; }
        String kind = c.isArray() ? "" : flags(c.getModifiers() & Modifier.classModifiers()) + (c.isAnnotation() ? "@interface " : c.isInterface() ? "interface " : c.isEnum() ? "enum " : "class ");
        return kind + e.getName() + variables(e) + dims;
    }
}
