package java.lang.invoke;

import java.util.List;

/** Something to call: made by MethodHandles.Lookup. Only invokeWithArguments works, invoke and invokeExact need instructions of their own. */
public class MethodHandle {
    /** What happens with all the arguments. */
    interface Body { Object run(Object[] args) throws Throwable; }

    private final MethodType type;
    private final Body body;

    MethodHandle(MethodType type, Body body) { this.type = type; this.body = body; }
    public MethodType type() { return type; }
    public Object invokeWithArguments(Object... args) throws Throwable {
        Object[] all = args == null ? new Object[0] : args;
        if (all.length != type.parameterCount()) throw new WrongMethodTypeException("cannot convert " + this + " to " + MethodType.genericMethodType(all.length));
        return body.run(all);
    }
    public Object invokeWithArguments(List<?> args) throws Throwable { return invokeWithArguments(args.toArray()); }
    /** The same with its first argument given for good. */
    public MethodHandle bindTo(Object x) {
        if (type.parameterCount() == 0 || type.parameterType(0).isPrimitive()) throw new IllegalArgumentException("no leading reference parameter");
        Object first = type.parameterType(0).cast(x);
        return new MethodHandle(type.dropParameterTypes(0, 1), args -> {
            Object[] all = new Object[args.length + 1];
            all[0] = first;
            System.arraycopy(args, 0, all, 1, args.length);
            return body.run(all);
        });
    }
    @Override public String toString() { return "MethodHandle" + type; }
}
