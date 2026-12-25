package java.lang.invoke;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The types of a method's result and parameters. */
public final class MethodType implements java.io.Serializable {
    private final Class<?> result;
    private final Class<?>[] args;

    private MethodType(Class<?> result, Class<?>[] args) {
        if (result == null) throw new NullPointerException();
        for (Class<?> c : args) if (c == void.class) throw new IllegalArgumentException("parameter type cannot be void");
        this.result = result;
        this.args = args;
    }
    public static MethodType methodType(Class<?> result, Class<?>[] args) { return new MethodType(result, args.clone()); }
    public static MethodType methodType(Class<?> result, List<Class<?>> args) { return new MethodType(result, args.toArray(new Class<?>[0])); }
    public static MethodType methodType(Class<?> result, Class<?> first, Class<?>... more) {
        Class<?>[] all = new Class<?>[more.length + 1];
        all[0] = first;
        System.arraycopy(more, 0, all, 1, more.length);
        return new MethodType(result, all);
    }
    public static MethodType methodType(Class<?> result) { return new MethodType(result, new Class<?>[0]); }
    public static MethodType methodType(Class<?> result, Class<?> arg) { return new MethodType(result, new Class<?>[] {arg}); }
    public static MethodType methodType(Class<?> result, MethodType like) { return new MethodType(result, like.args); }
    public static MethodType genericMethodType(int count) {
        Class<?>[] all = new Class<?>[count];
        Arrays.fill(all, Object.class);
        return new MethodType(Object.class, all);
    }
    public MethodType changeReturnType(Class<?> c) { return new MethodType(c, args); }
    public MethodType changeParameterType(int i, Class<?> c) { Class<?>[] all = args.clone(); all[i] = c; return new MethodType(result, all); }
    public MethodType dropParameterTypes(int from, int to) {
        List<Class<?>> all = new ArrayList<>(Arrays.asList(args));
        all.subList(from, to).clear();
        return methodType(result, all);
    }
    public MethodType insertParameterTypes(int at, Class<?>... more) {
        List<Class<?>> all = new ArrayList<>(Arrays.asList(args));
        all.addAll(at, Arrays.asList(more));
        return methodType(result, all);
    }
    public MethodType appendParameterTypes(Class<?>... more) { return insertParameterTypes(args.length, more); }
    public Class<?> returnType() { return result; }
    public Class<?> parameterType(int i) { return args[i]; }
    public int parameterCount() { return args.length; }
    public Class<?>[] parameterArray() { return args.clone(); }
    public List<Class<?>> parameterList() { return Arrays.asList(parameterArray()); }
    @Override public boolean equals(Object o) { return o instanceof MethodType && result == ((MethodType) o).result && Arrays.equals(args, ((MethodType) o).args); }
    @Override public int hashCode() { int h = 31 + result.hashCode(); for (Class<?> c : args) h = 31 * h + c.hashCode(); return h; }
    @Override public String toString() {
        StringBuilder b = new StringBuilder("(");
        for (Class<?> c : args) b.append(b.length() == 1 ? "" : ",").append(c.getSimpleName());
        return b.append(')').append(result.getSimpleName()).toString();
    }
}
