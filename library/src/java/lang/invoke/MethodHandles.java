package java.lang.invoke;

import azz.Mirror;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;

public class MethodHandles {
    private static final int ALL = Lookup.PUBLIC | Lookup.PRIVATE | Lookup.PROTECTED | Lookup.PACKAGE;

    public static Lookup lookup() { return new Lookup(Mirror.caller(), ALL); }
    public static Lookup publicLookup() { return new Lookup(Object.class, Lookup.PUBLIC); }
    public static Lookup privateLookupIn(Class<?> c, Lookup l) throws IllegalAccessException { return new Lookup(c, ALL); }

    /** Finds members for a class, which may use what the class may use. */
    public static final class Lookup {
        public static final int PUBLIC = 1, PRIVATE = 2, PROTECTED = 4, PACKAGE = 8;
        private final Class<?> of;
        /** Negative: everything is allowed. Libraries get such a one by reflection, by just these parameters. */
        private final int modes;

        private Lookup(Class<?> of, int modes) { this.of = of; this.modes = modes; }
        public Class<?> lookupClass() { return of; }
        public int lookupModes() { return modes & ALL; }
        public Lookup in(Class<?> c) { return new Lookup(c, c == of ? modes : modes & (c.getPackageName().equals(of.getPackageName()) ? ~PRIVATE & ~PROTECTED : PUBLIC)); }
        @Override public String toString() { return of.getName(); }

        private void check(Member m, boolean open) throws IllegalAccessException {
            int f = m.getModifiers();
            Class<?> c = m.getDeclaringClass();
            boolean near = c.getPackageName().equals(of.getPackageName());
            if (open || modes < 0 || Modifier.isPublic(f)) return;
            if (Modifier.isPrivate(f) ? c == of && (modes & PRIVATE) != 0 : near && (modes & PACKAGE) != 0 || Modifier.isProtected(f) && c.isAssignableFrom(of) && (modes & PROTECTED) != 0) return;
            throw new IllegalAccessException("no such access: " + m + ", from " + this);
        }
        private static Method find(Class<?> c, String name, MethodType t, boolean fixed) throws NoSuchMethodException {
            Method hit = null;
            for (Class<?> k = c; k != null && hit == null; k = k.getSuperclass())
                for (Method m : k.getDeclaredMethods())
                    if (m.getName().equals(name) && m.getReturnType() == t.returnType() && Arrays.equals(m.getParameterTypes(), t.parameterArray())) hit = m;
            if (hit == null) hit = c.getMethod(name, t.parameterArray());
            if (Modifier.isStatic(hit.getModifiers()) != fixed || hit.getReturnType() != t.returnType()) throw new NoSuchMethodException("no such method: " + c.getName() + "." + name + t);
            return hit;
        }
        private static MethodHandle method(Method m, Class<?> receiver, boolean special) {
            boolean fixed = Modifier.isStatic(m.getModifiers());
            MethodType t = MethodType.methodType(m.getReturnType(), m.getParameterTypes());
            return new MethodHandle(fixed ? t : t.insertParameterTypes(0, receiver), args -> {
                Object x = fixed ? null : args[0];
                Object[] rest = fixed ? args : Arrays.copyOfRange(args, 1, args.length);
                if (special) return Mirror.special(m, x, rest);
                try { return m.invoke(x, rest); } catch (InvocationTargetException e) { throw e.getCause(); }
            });
        }
        public MethodHandle findVirtual(Class<?> c, String name, MethodType t) throws NoSuchMethodException, IllegalAccessException { Method m = find(c, name, t, false); check(m, false); return method(m, c, false); }
        public MethodHandle findStatic(Class<?> c, String name, MethodType t) throws NoSuchMethodException, IllegalAccessException { Method m = find(c, name, t, true); check(m, false); return method(m, c, false); }
        public MethodHandle findSpecial(Class<?> c, String name, MethodType t, Class<?> caller) throws NoSuchMethodException, IllegalAccessException { return unreflectSpecial(find(c, name, t, false), caller); }
        public MethodHandle findConstructor(Class<?> c, MethodType t) throws NoSuchMethodException, IllegalAccessException { return unreflectConstructor(c.getDeclaredConstructor(t.parameterArray())); }
        public MethodHandle findGetter(Class<?> c, String name, Class<?> t) throws NoSuchFieldException, IllegalAccessException { return unreflectGetter(field(c, name, t, false)); }
        public MethodHandle findSetter(Class<?> c, String name, Class<?> t) throws NoSuchFieldException, IllegalAccessException { return unreflectSetter(field(c, name, t, false)); }
        public MethodHandle findStaticGetter(Class<?> c, String name, Class<?> t) throws NoSuchFieldException, IllegalAccessException { return unreflectGetter(field(c, name, t, true)); }
        public MethodHandle findStaticSetter(Class<?> c, String name, Class<?> t) throws NoSuchFieldException, IllegalAccessException { return unreflectSetter(field(c, name, t, true)); }
        private static Field field(Class<?> c, String name, Class<?> t, boolean fixed) throws NoSuchFieldException {
            for (Class<?> k = c; k != null; k = k.getSuperclass())
                for (Field f : k.getDeclaredFields())
                    if (f.getName().equals(name) && f.getType() == t && Modifier.isStatic(f.getModifiers()) == fixed) return f;
            throw new NoSuchFieldException("no such field: " + c.getName() + "." + name + "/" + t.getName());
        }
        public MethodHandle unreflect(Method m) throws IllegalAccessException { check(m, m.isAccessible()); return method(m, m.getDeclaringClass(), false); }
        /** Exactly this method, as `super.name()` would call it. */
        public MethodHandle unreflectSpecial(Method m, Class<?> caller) throws IllegalAccessException {
            if (modes >= 0 && (caller != of || (modes & PRIVATE) == 0)) throw new IllegalAccessException("no private access for invokespecial: " + caller + ", from " + this);
            return method(m, caller, true);
        }
        public MethodHandle unreflectConstructor(Constructor<?> c) throws IllegalAccessException {
            check(c, c.isAccessible());
            return new MethodHandle(MethodType.methodType(c.getDeclaringClass(), c.getParameterTypes()), args -> { try { return c.newInstance(args); } catch (InvocationTargetException e) { throw e.getCause(); } });
        }
        public MethodHandle unreflectGetter(Field f) throws IllegalAccessException {
            check(f, f.isAccessible());
            boolean fixed = Modifier.isStatic(f.getModifiers());
            return new MethodHandle(fixed ? MethodType.methodType(f.getType()) : MethodType.methodType(f.getType(), f.getDeclaringClass()), args -> f.get(fixed ? null : args[0]));
        }
        public MethodHandle unreflectSetter(Field f) throws IllegalAccessException {
            check(f, f.isAccessible());
            boolean fixed = Modifier.isStatic(f.getModifiers());
            if (Modifier.isFinal(f.getModifiers()) && !f.isAccessible()) throw new IllegalAccessException("final field has no write access: " + f + ", from " + this);
            return new MethodHandle(fixed ? MethodType.methodType(void.class, f.getType()) : MethodType.methodType(void.class, f.getDeclaringClass(), f.getType()), args -> { f.set(fixed ? null : args[0], args[args.length - 1]); return null; });
        }
    }
}
