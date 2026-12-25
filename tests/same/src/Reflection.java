package same;

import java.io.IOException;
import java.io.Serializable;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.Callable;

/** Class, Field, Method, Constructor and Array. The words of exceptions differ between the JDK and Android, so only their class counts. */
class Reflection {
    interface Named { String TITLE = "title"; String name(); default String hello() { return "hello " + name(); } static int twice(int x) { return 2 * x; } }
    interface Sized<T extends Comparable<T>> { T size(); default int two() { return 2; } }
    interface Both extends Named, Sized<Integer> { @Override default String hello() { return "both"; } }
    abstract static class Base implements Named {
        public int pub = 1;
        protected long prot = 2;
        short pack = 3;
        private byte priv = 4;
        public static String shared = "shared";
        static final int CONST = 7;
        private static double hidden = 0.5;
        protected Base() {}
        Base(int pub) { this.pub = pub; }
        public String name() { return "base"; }
        public Object make() { return "made"; }
        protected abstract int count();
        private String secret() { return "secret " + priv; }
        public String tell() { return secret(); }
        static int add(int a, long b) { return (int) (a + b); }
        public static void none() {}
        protected static synchronized String join(String a, String... more) { return a + Arrays.toString(more); }
    }
    static class Thing extends Base implements Sized<String>, Serializable, Cloneable {
        public int pub = 10;
        public boolean z = true;
        public byte b = 1;
        public short s = 2;
        public char c = 'c';
        public int i = 3;
        public long j = 4;
        public float f = 5.5f;
        public double d = 6.5;
        public String text = "text";
        public int[] ints = {1, 2};
        public List<String> list = new ArrayList<>();
        public final String fixed = new String("fixed");
        private final int fixedInt = Integer.parseInt("5");
        volatile int vol = 1;
        transient Object tra = null;
        static int made;
        public Thing() { made++; }
        public Thing(int i, String text) { super(i); this.i = i; this.text = text; }
        private Thing(long j) { this.j = j; }
        Thing(Object... all) { this.i = all.length; }
        public Thing(boolean bad) throws IOException { throw new IOException("no thing"); }
        @Override public String name() { return "thing"; }
        @Override public String make() { return "made by thing"; }
        @Override protected int count() { return 42; }
        public String size() { return "big"; }
        private String secret() { return "my secret"; }
        public final synchronized int calc(int a, int b) { return a * b; }
        public String all(boolean z, byte b, char c, short s, int i, long j, float f, double d, String t) { return z + " " + b + " " + c + " " + s + " " + i + " " + j + " " + f + " " + d + " " + t; }
        public long wide(long x) { return x; }
        public double real(double x) { return x; }
        public void fail(String how) throws Exception { if (how == null) throw new NullPointerException("how"); if (how.equals("error")) throw new StackOverflowError("deep"); throw new IOException(how); }
        public int[] array(int[] x) { return x; }
        public Object any(Object x) { return x; }
        class Deep { class Deeper { int x = pub; } }
        static class Flat {}
        protected interface Hook { void run(); }
        private enum Kind { ONE, TWO }
    }
    enum Colour {
        RED, GREEN { @Override int number() { return 2; } }, BLUE;
        static final Colour FIRST = RED;
        int number() { return 1; }
    }
    private enum Empty {}
    static abstract class Shape { Shape() {} }
    static class NoDefault { NoDefault(int x) {} }
    static class Failing { Failing() { throw new IllegalStateException("not today"); } }
    static class FailingInit { static int x = Integer.parseInt("no number"); }

    static void e(Out o, String what, Callable<?> c) {
        Object v;
        try { v = Out.text(c.call()); } catch (Throwable t) { v = "! " + t.getClass().getName() + (t instanceof InvocationTargetException || t instanceof ExceptionInInitializerError ? " " + t.getCause().getClass().getName() : ""); }
        o.p(what, v);
    }
    static String list(Object[] all) {
        List<String> v = new ArrayList<>();
        for (Object x : all) if (!(x instanceof Member) || !((Member) x).isSynthetic()) v.add(x instanceof Class ? ((Class<?>) x).getName() : x.toString());
        Collections.sort(v);
        return String.join("; ", v);
    }

    static void about(Out o, Class<?> c) {
        String n = c.getName();
        o.p(n + " names", c.getSimpleName() + " | " + c.getCanonicalName() + " | " + c.getTypeName() + " | " + c.getPackageName() + " | " + c);
        o.p(n + " text", c.toGenericString());
        o.p(n + " is", (c.isInterface() ? "interface " : "") + (c.isArray() ? "array " : "") + (c.isPrimitive() ? "primitive " : "") + (c.isEnum() ? "enum " : "") + (c.isAnnotation() ? "annotation " : "") + (c.isSynthetic() ? "synthetic " : "")
            + (c.isAnonymousClass() ? "anonymous " : "") + (c.isLocalClass() ? "local " : "") + (c.isMemberClass() ? "member " : ""));
        o.p(n + " modifiers", Modifier.toString(c.getModifiers()) + " " + Integer.toHexString(c.getModifiers()));
        o.p(n + " around", c.getDeclaringClass() + " " + c.getEnclosingClass() + " " + c.getEnclosingMethod() + " " + c.getEnclosingConstructor());
        o.p(n + " above", c.getSuperclass() + " " + Arrays.toString(c.getInterfaces()));
        o.p(n + " element", c.getComponentType());
        o.p(n + " package", c.getPackage());
    }
    static void members(Out o, Class<?> c) {
        String n = c.getName();
        o.p(n + " fields", list(c.getFields()));
        o.p(n + " own fields", list(c.getDeclaredFields()));
        o.p(n + " methods", list(own(c.getMethods())));
        o.p(n + " own methods", list(c.getDeclaredMethods()));
        o.p(n + " constructors", list(c.getConstructors()));
        o.p(n + " own constructors", list(c.getDeclaredConstructors()));
        if (!c.isEnum()) o.p(n + " classes", list(c.getClasses()));
        o.p(n + " own classes", list(c.getDeclaredClasses()));
    }
    /** The platform's classes do not have the same members everywhere. */
    static Object[] own(Method[] all) { List<Method> v = new ArrayList<>(); for (Method m : all) if (m.getDeclaringClass().getName().startsWith("same.")) v.add(m); return v.toArray(); }

    static Object anonymous = new Object() { @Override public String toString() { return "anonymous"; } };
    static Class<?> local(int x) throws Exception { class Local extends Thing { int y = x; } return Local.class; }
    static class Maker { final Class<?> c; Maker() { class InMaker {} c = InMaker.class; } }

    static void classes(Out o) throws Exception {
        Class<?>[] all = {int.class, void.class, char.class, int[].class, String[][].class, Named.class, Sized.class, Base.class, Thing.class, Thing.Deep.class, Thing.Deep.Deeper.class, Thing.Flat.class, Thing.Hook.class, Thing.Kind.class,
            Colour.class, Colour.GREEN.getClass(), Empty.class, anonymous.getClass(), local(1), new Maker().c, Thing.Deep[].class, ReflectionOther.class, Reflection.class};
        for (Class<?> c : all) about(o, c);
        for (Class<?> c : new Class<?>[] {Named.class, Sized.class, Both.class, Base.class, Thing.class, Thing.Flat.class, Colour.class, ReflectionOther.class}) members(o, c);
        Object[] things = {null, 1, "x", 'c', true, 2.0, new int[0], new String[0], new Integer[0], new Thing(), Colour.GREEN, new ArrayList<>(), Object.class};
        Class<?>[] types = {Object.class, Number.class, Comparable.class, Integer.class, Boolean.class, int.class, int[].class, Object[].class, Number[].class, Serializable.class, Cloneable.class, Named.class, Base.class, Colour.class, Collection.class, AbstractList.class, Class.class, Type.class, AnnotatedElement.class};
        for (Class<?> t : types) { StringBuilder b = new StringBuilder(); for (Object x : things) b.append(t.isInstance(x) ? 1 : 0); o.p("instances of " + t, b); }
        for (Class<?> t : types) { StringBuilder b = new StringBuilder(); for (Class<?> x : types) b.append(t.isAssignableFrom(x) ? 1 : 0); o.p("assignable to " + t, b); }
        o.p("numbers", (Object) true instanceof Number || (Object) 'c' instanceof Number);
        e(o, "cast", () -> Number.class.cast(3));
        e(o, "cast null", () -> Number.class.cast(null));
        e(o, "bad cast", () -> Number.class.cast("3"));
        e(o, "subclass", () -> Thing.class.asSubclass(Base.class));
        e(o, "bad subclass", () -> Base.class.asSubclass(Thing.class));
        e(o, "enum constants", () -> Colour.class.getEnumConstants());
        e(o, "enum constants again", () -> { Colour.class.getEnumConstants()[0] = null; return Colour.class.getEnumConstants(); });
        e(o, "no enum constants", () -> Empty.class.getEnumConstants());
        e(o, "not an enum", () -> Thing.class.getEnumConstants());
        e(o, "constant with a body", () -> Colour.GREEN.getClass().getEnumConstants() + " " + Colour.GREEN.getDeclaringClass() + " " + Colour.GREEN.getClass().getSuperclass());
        e(o, "is enum", () -> Colour.GREEN.getClass().isEnum() + " " + Colour.class.isEnum() + " " + Enum.class.isEnum());
        e(o, "constant fields", () -> { StringBuilder b = new StringBuilder(); for (Field f : Colour.class.getDeclaredFields()) if (!f.isSynthetic()) b.append(f.getName()).append(f.isEnumConstant() ? "! " : " "); String[] v = b.toString().split(" "); Arrays.sort(v); return v; });
        e(o, "thread states", () -> Thread.State.class.getEnumConstants());
        e(o, "units", () -> Arrays.toString(java.util.concurrent.TimeUnit.values()) + java.util.concurrent.TimeUnit.valueOf("DAYS"));
        e(o, "rounding", () -> Arrays.toString(java.math.RoundingMode.class.getEnumConstants()));
        e(o, "assertions", () -> Thing.class.desiredAssertionStatus());
        e(o, "hash", () -> Thing.class.hashCode() == Class.forName("same.Reflection$Thing").hashCode() && Thing.class.equals(Class.forName("same.Reflection$Thing")));
    }

    static void names(Out o) throws Exception {
        for (String n : new String[] {"same.Reflection$Thing", "same.Reflection.Thing", "same/Reflection", "java.lang.String", "[I", "[[Ljava.lang.String;", "[Lsame.Reflection$Thing;", "int", "I", "", " ", "[", "[Lint;", "[same.Reflection", "Ljava.lang.String;", "java.lang.Nothing", "same.Reflection$Thing$Deep$Deeper", "[Lsame.Nothing;", "java.lang.String;", "[Q", "[V"})
            e(o, "class '" + n + "'", () -> Class.forName(n));
        e(o, "no name", () -> Class.forName(null));
        ClassLoader l = Reflection.class.getClassLoader();
        e(o, "loader", () -> l == Thing.class.getClassLoader() && l == ClassLoader.getSystemClassLoader().loadClass("same.Out").getClassLoader());
        e(o, "loader of int", () -> int.class.getClassLoader());
        e(o, "loader of Thing[]", () -> Thing[].class.getClassLoader() == l);
        e(o, "load", () -> l.loadClass("same.Reflection$Thing"));
        e(o, "load a platform class", () -> l.loadClass("java.util.ArrayList"));
        e(o, "load nothing", () -> l.loadClass("same.Nothing"));
        e(o, "not initialised", () -> { Class<?> c = Class.forName("same.ReflectionLate", false, l); String before = System.getProperty("same.late"); c.getDeclaredField("x").get(null); return c.getName() + " " + before + " " + System.getProperty("same.late"); });
        e(o, "failing initialiser", () -> Class.forName("same.Reflection$FailingInit"));
        e(o, "own loader", () -> new ClassLoader(l) { @Override protected Class<?> findClass(String n) throws ClassNotFoundException { if (n.equals("other.Thing")) return Thing.class; throw new ClassNotFoundException("not " + n); } }.loadClass("other.Thing"));
        e(o, "own loader without", () -> new ClassLoader(l) { }.loadClass("other.Thing"));
        e(o, "context", () -> Thread.currentThread().getContextClassLoader() == l);
    }

    static void fields(Out o) throws Exception {
        Thing t = new Thing();
        for (String n : new String[] {"z", "b", "s", "c", "i", "j", "f", "d", "text", "ints", "fixed"}) {
            Field f = Thing.class.getField(n);
            Object v = f.get(t);
            o.p("field " + f, Out.text(v) + " " + v.getClass() + " " + f.getType() + " " + f.getName() + " " + f.getModifiers() + " " + f.getDeclaringClass());
            e(o, n + " as boolean", () -> f.getBoolean(t));
            e(o, n + " as byte", () -> f.getByte(t));
            e(o, n + " as char", () -> f.getChar(t));
            e(o, n + " as short", () -> f.getShort(t));
            e(o, n + " as int", () -> f.getInt(t));
            e(o, n + " as long", () -> f.getLong(t));
            e(o, n + " as float", () -> f.getFloat(t));
            e(o, n + " as double", () -> f.getDouble(t));
            Object[] news = {null, false, (byte) 11, 'x', (short) 12, 13, 14L, 15.5f, 16.5, "new", new int[] {3}, new Object()};
            StringBuilder b = new StringBuilder();
            for (Object x : news) { try { f.set(t, x); b.append(Out.text(f.get(t))); } catch (Exception e) { b.append(e.getClass().getSimpleName()); } b.append(' '); }
            o.p("set " + n, b);
            f.setAccessible(true);
            f.set(t, v);
            e(o, n + " back", () -> f.get(t).equals(v));
        }
        e(o, "set boolean", () -> { Thing.class.getField("z").setBoolean(t, false); return t.z; });
        e(o, "set byte in long", () -> { Thing.class.getField("j").setByte(t, (byte) -5); return t.j; });
        e(o, "set char in int", () -> { Thing.class.getField("i").setChar(t, 'A'); return t.i; });
        e(o, "set short in float", () -> { Thing.class.getField("f").setShort(t, (short) -3); return t.f; });
        e(o, "set int in double", () -> { Thing.class.getField("d").setInt(t, 77); return t.d; });
        e(o, "set long in double", () -> { Thing.class.getField("d").setLong(t, 1L << 40); return t.d; });
        e(o, "set float in double", () -> { Thing.class.getField("d").setFloat(t, 1.5f); return t.d; });
        e(o, "set long in int", () -> { Thing.class.getField("i").setLong(t, 1); return t.i; });
        e(o, "set int in char", () -> { Thing.class.getField("c").setInt(t, 65); return t.c; });
        e(o, "set double in float", () -> { Thing.class.getField("f").setDouble(t, 65); return t.f; });
        e(o, "set int in String", () -> { Thing.class.getField("text").setInt(t, 65); return t.text; });
        e(o, "both of one name", () -> Thing.class.getField("pub").get(t) + " " + Base.class.getField("pub").get(t));
        e(o, "inherited", () -> { Field f = Base.class.getDeclaredField("prot"); f.setLong(t, 99); return t.prot + " " + f; });
        e(o, "private", () -> { Field f = Base.class.getDeclaredField("priv"); f.setAccessible(true); f.set(t, (byte) 8); return t.tell() + " " + f.get(t); });
        e(o, "static", () -> { Field f = Base.class.getField("shared"); f.set(null, "changed"); Object v = Base.shared + f.get("ignored"); Base.shared = "shared"; return v; });
        e(o, "static of an interface", () -> Thing.class.getField("TITLE").get(null) + " " + Thing.class.getField("TITLE").getDeclaringClass());
        e(o, "static private", () -> { Field f = Base.class.getDeclaredField("hidden"); f.setAccessible(true); f.setDouble(null, 2.5); return f.get(null) + " " + Base.hidden; });
        e(o, "final", () -> { Field f = Thing.class.getDeclaredField("fixedInt"); f.setAccessible(true); f.setInt(t, 6); return f.getInt(t); });
        e(o, "final, not accessible", () -> { Field f = Thing.class.getField("fixed"); f.set(t, "x"); return f.get(t); });
        e(o, "wrong receiver", () -> Thing.class.getField("i").get("a string"));
        e(o, "no receiver", () -> Thing.class.getField("i").get(null));
        e(o, "set no receiver", () -> { Thing.class.getField("i").set(null, 1); return 1; });
        e(o, "none", () -> Thing.class.getField("nothing"));
        e(o, "none declared", () -> Thing.class.getDeclaredField("prot"));
        e(o, "not public", () -> Thing.class.getField("vol"));
        e(o, "no name", () -> Thing.class.getField(null));
        e(o, "other private", () -> ReflectionOther.class.getDeclaredField("secret").get(new ReflectionOther()));
        e(o, "other private set", () -> { ReflectionOther.class.getDeclaredField("secret").set(new ReflectionOther(), 1); return 1; });
        e(o, "other open", () -> { Field f = ReflectionOther.class.getDeclaredField("secret"); f.setAccessible(true); return f.isAccessible() + " " + f.get(new ReflectionOther()); });
        e(o, "other near", () -> ReflectionOther.class.getDeclaredField("near").get(new ReflectionOther()));
        e(o, "other protected", () -> ReflectionOther.class.getDeclaredField("kept").get(new ReflectionOther()));
        e(o, "equal", () -> { Field f = Thing.class.getField("i"), g = Thing.class.getDeclaredField("i"); return f.equals(g) + " " + (f == g) + " " + (f.hashCode() == g.hashCode()) + " " + f.equals(Thing.class.getField("j")) + " " + (f.hashCode() == ("same.Reflection$Thing".hashCode() ^ "i".hashCode())); });
        e(o, "access is of the object", () -> { Thing.class.getDeclaredField("fixedInt").setAccessible(true); return Thing.class.getDeclaredField("fixedInt").isAccessible(); });
        e(o, "all at once", () -> { Field[] all = ReflectionOther.class.getDeclaredFields(); AccessibleObject.setAccessible(all, true); int n = 0; for (Field f : all) if (f.isAccessible()) n++; return n == all.length; });
        e(o, "array length is no field", () -> list(int[].class.getFields()) + list(int[].class.getDeclaredFields()));
        e(o, "constants of the platform", () -> Integer.class.getField("MAX_VALUE").get(null) + " " + Long.class.getField("MIN_VALUE").getLong(null) + " " + Integer.class.getField("TYPE").get(null) + " " + Math.class.getField("PI").getDouble(null) + " " + Character.class.getField("MAX_RADIX").get(null) + " " + Boolean.class.getField("TRUE").get(null) + " " + Integer.class.getField("MAX_VALUE"));
        e(o, "none in the platform", () -> Integer.class.getField("NOTHING"));
        e(o, "none declared in the platform", () -> Collections.class.getDeclaredField("NOTHING"));
    }

    static Method method(String name) { for (Class<?> c = Thing.class; ; c = c.getSuperclass()) for (Method m : c.getDeclaredMethods()) if (m.getName().equals(name) && !m.isSynthetic()) return m; }

    static void methods(Out o) throws Exception {
        Thing t = new Thing();
        e(o, "call", () -> Thing.class.getMethod("name").invoke(t));
        e(o, "call of the superclass is virtual", () -> Base.class.getMethod("name").invoke(t));
        e(o, "call of the interface", () -> Named.class.getMethod("name").invoke(t));
        e(o, "default method", () -> Thing.class.getMethod("hello").invoke(t) + " " + Thing.class.getMethod("hello").isDefault() + " " + Thing.class.getMethod("name").isDefault());
        e(o, "overridden default method", () -> Both.class.getMethod("hello") + " " + Both.class.getMethod("two"));
        e(o, "private is not virtual", () -> { Method m = Base.class.getDeclaredMethod("secret"); m.setAccessible(true); return m.invoke(t); });
        e(o, "private", () -> { Method m = Thing.class.getDeclaredMethod("secret"); m.setAccessible(true); return m.invoke(t); });
        e(o, "static", () -> Base.class.getDeclaredMethod("add", int.class, long.class).invoke(null, 1, 2L));
        e(o, "static with widening", () -> Base.class.getDeclaredMethod("add", int.class, long.class).invoke(null, 'a', 2));
        e(o, "static with a receiver", () -> Base.class.getDeclaredMethod("add", int.class, long.class).invoke("whoever", (short) 1, (byte) 2));
        e(o, "static with narrowing", () -> Base.class.getDeclaredMethod("add", int.class, long.class).invoke(null, 1L, 2L));
        e(o, "static of an interface", () -> Named.class.getMethod("twice", int.class).invoke(null, 21));
        e(o, "static of an interface is not inherited", () -> Thing.class.getMethod("twice", int.class));
        e(o, "varargs", () -> { Method m = Base.class.getDeclaredMethod("join", String.class, String[].class); return m.isVarArgs() + " " + m.invoke(null, "a", new String[] {"b", "c"}); });
        e(o, "varargs, not packed", () -> Base.class.getDeclaredMethod("join", String.class, String[].class).invoke(null, "a", "b", "c"));
        e(o, "void", () -> Base.class.getMethod("none").invoke(null) + " " + Base.class.getMethod("none").getReturnType());
        e(o, "every type", () -> method("all").invoke(t, true, (byte) 1, 'c', (short) 2, 3, 4L, 5f, 6.0, "seven"));
        e(o, "every type, widened", () -> method("all").invoke(t, false, (byte) -1, 'd', (byte) -2, 'e', (short) -4, 5L, 6f, null));
        e(o, "long from char", () -> method("wide").invoke(t, 'a'));
        e(o, "double from long", () -> method("real").invoke(t, Long.MAX_VALUE));
        e(o, "double from int", () -> method("real").invoke(t, -7));
        e(o, "long from float", () -> method("wide").invoke(t, 1f));
        e(o, "long from boolean", () -> method("wide").invoke(t, true));
        e(o, "long from null", () -> method("wide").invoke(t, (Object) null));
        e(o, "result type", () -> method("wide").invoke(t, 1).getClass() + " " + method("calc").invoke(t, 1, 2).getClass());
        e(o, "array", () -> method("array").invoke(t, new int[] {4, 5}));
        e(o, "wrong array", () -> method("array").invoke(t, new long[] {4, 5}));
        e(o, "object", () -> method("any").invoke(t, 5).equals(5));
        e(o, "too few", () -> method("calc").invoke(t, 1));
        e(o, "too many", () -> method("calc").invoke(t, 1, 2, 3));
        e(o, "none", () -> method("calc").invoke(t));
        e(o, "null for none", () -> method("name").invoke(t, (Object[]) null));
        e(o, "null receiver", () -> method("calc").invoke(null, 1, 2));
        e(o, "wrong receiver", () -> method("calc").invoke("t", 1, 2));
        e(o, "throws", () -> method("fail").invoke(t, "disk"));
        e(o, "throws unchecked", () -> method("fail").invoke(t, (Object) null));
        e(o, "throws an error", () -> method("fail").invoke(t, "error"));
        e(o, "what it threw", () -> { try { return method("fail").invoke(t, "disk"); } catch (InvocationTargetException x) { return x.getMessage() + " " + x.getCause() + " " + (x.getTargetException() == x.getCause()) + " " + x; } });
        e(o, "bridge", () -> { int n = 0; for (Method m : Thing.class.getDeclaredMethods()) if (m.getName().equals("make") && m.isBridge()) n++; return n + " " + Thing.class.getMethod("make").getReturnType() + " " + Thing.class.getMethod("size").getReturnType(); });
        e(o, "bridge call", () -> { for (Method m : Thing.class.getDeclaredMethods()) if (m.getName().equals("make") && m.isBridge()) return m.invoke(t) + " " + m.getReturnType() + " " + m.isSynthetic(); return null; });
        e(o, "missing", () -> Thing.class.getMethod("nothing"));
        e(o, "missing with types", () -> Thing.class.getMethod("calc", int.class, long.class));
        e(o, "not public", () -> Thing.class.getMethod("count"));
        e(o, "not declared", () -> Thing.class.getDeclaredMethod("hello"));
        e(o, "a constructor is no method", () -> Thing.class.getDeclaredMethod("<init>"));
        e(o, "from Object", () -> Thing.class.getMethod("toString").getDeclaringClass() + " " + Thing.class.getMethod("wait", long.class).getDeclaringClass());
        e(o, "an interface has nothing from Object", () -> Named.class.getMethod("toString"));
        e(o, "Object's methods work", () -> Object.class.getMethod("equals", Object.class).invoke("a", "a") + " " + Object.class.getMethod("toString").invoke(5) + " " + Object.class.getMethod("hashCode").invoke("ab"));
        e(o, "other private", () -> ReflectionOther.class.getDeclaredMethod("hidden").invoke(new ReflectionOther()));
        e(o, "other private, open", () -> { Method m = ReflectionOther.class.getDeclaredMethod("hidden"); m.setAccessible(true); return m.invoke(new ReflectionOther()); });
        e(o, "exceptions", () -> Arrays.toString(method("fail").getExceptionTypes()) + Arrays.toString(method("calc").getExceptionTypes()));
        e(o, "parameters", () -> { StringBuilder b = new StringBuilder(); for (Parameter p : method("all").getParameters()) b.append(p.getType()).append(p.isNamePresent()).append(p.isVarArgs()).append(p.getName()).append(' '); return b + " " + method("all").getParameterCount(); });
        e(o, "parameter text", () -> Arrays.toString(method("join").getParameters()) + method("join").getParameters()[1].isVarArgs() + method("join").getParameters()[1].getDeclaringExecutable().getName());
        e(o, "equal", () -> { Method m = Thing.class.getMethod("name"), n = Thing.class.getDeclaredMethod("name"); return m.equals(n) + " " + (m == n) + " " + m.equals(Base.class.getMethod("name")) + " " + m.equals(null) + " " + (m.hashCode() == ("same.Reflection$Thing".hashCode() ^ "name".hashCode())); });
        e(o, "generic text", () -> method("fail").toGenericString() + "; " + Named.class.getMethod("hello").toGenericString() + "; " + method("join").toGenericString());
        e(o, "modifiers of calc", () -> Modifier.toString(method("calc").getModifiers()));
        e(o, "modifiers of join", () -> Integer.toHexString(method("join").getModifiers()) + " " + Modifier.toString(method("join").getModifiers() & Modifier.methodModifiers()));
        e(o, "clone of an array", () -> { int[] x = {1}; return x.getClass().getMethods().length > 5; });
        e(o, "deep", () -> { Method m = Reflection.class.getDeclaredMethod("down", int.class); return m.invoke(null, 20); });
    }
    static int down(int n) throws Exception { return n == 0 ? 0 : 1 + (Integer) Reflection.class.getDeclaredMethod("down", int.class).invoke(null, n - 1); }

    static void constructors(Out o) throws Exception {
        e(o, "new", () -> ((Thing) Thing.class.getConstructor().newInstance()).i);
        e(o, "new with arguments", () -> { Thing t = Thing.class.getConstructor(int.class, String.class).newInstance(7, "seven"); return t.i + t.text + ((Base) t).pub; });
        e(o, "new private", () -> { Constructor<Thing> c = Thing.class.getDeclaredConstructor(long.class); c.setAccessible(true); return c.newInstance(5).j; });
        e(o, "new varargs", () -> { Constructor<Thing> c = Thing.class.getDeclaredConstructor(Object[].class); return c.isVarArgs() + " " + c.newInstance((Object) new Object[] {1, 2, 3}).i; });
        e(o, "failing", () -> Thing.class.getConstructor(boolean.class).newInstance(true));
        e(o, "abstract", () -> Shape.class.getDeclaredConstructor().newInstance());
        e(o, "enum", () -> { Constructor<?> c = Colour.class.getDeclaredConstructors()[0]; c.setAccessible(true); return c.newInstance("X", 9); });
        e(o, "wrong argument", () -> Thing.class.getConstructor(int.class, String.class).newInstance("7", "seven"));
        e(o, "too few", () -> Thing.class.getConstructor(int.class, String.class).newInstance(7));
        e(o, "not public", () -> Thing.class.getConstructor(long.class));
        e(o, "missing", () -> Thing.class.getDeclaredConstructor(short.class));
        e(o, "interface", () -> Named.class.getDeclaredConstructors().length);
        e(o, "interface has none", () -> Named.class.getDeclaredConstructor());
        e(o, "primitive has none", () -> int.class.getDeclaredConstructors().length + int[].class.getConstructors().length);
        e(o, "inner class", () -> { Constructor<?> c = Thing.Deep.class.getDeclaredConstructors()[0]; return Arrays.toString(c.getParameterTypes()) + (c.newInstance(new Thing()) instanceof Thing.Deep); });
        e(o, "Class.newInstance", () -> ((Thing) Thing.class.newInstance()).i);
        e(o, "Class.newInstance of an abstract class", () -> Shape.class.newInstance());
        e(o, "Class.newInstance of an interface", () -> Named.class.newInstance());
        e(o, "Class.newInstance without a constructor", () -> { try { return NoDefault.class.newInstance(); } catch (InstantiationException x) { return "none"; } });
        e(o, "Class.newInstance of an array", () -> { try { return int[].class.newInstance(); } catch (InstantiationException x) { return "none"; } });
        e(o, "Class.newInstance failing", () -> Failing.class.newInstance());
        e(o, "other private", () -> ReflectionOther.class.getDeclaredConstructor(int.class).newInstance(1));
        e(o, "Class.newInstance of a private one", () -> ReflectionShut.class.newInstance());
        e(o, "text", () -> Thing.class.getConstructor(int.class, String.class) + " " + Thing.class.getConstructor(boolean.class) + " " + Thing.class.getDeclaredConstructor(Object[].class).toGenericString() + " " + Thing.class.getConstructor().getName());
        e(o, "equal", () -> Thing.class.getConstructor().equals(Thing.class.getDeclaredConstructor()) + " " + (Thing.class.getConstructor().hashCode() == "same.Reflection$Thing".hashCode()));
        e(o, "platform", () -> String.class.getConstructor(char[].class).newInstance((Object) new char[] {'o', 'k'}) + " " + ArrayList.class.getConstructor(Collection.class).newInstance(List.of(1, 2)) + " " + Integer.class.getConstructor(String.class).newInstance("12") + " " + HashMap.class.newInstance() + StringBuilder.class.getConstructor(String.class).newInstance("sb"));
        e(o, "exception by reflection", () -> { Exception x = IllegalStateException.class.getConstructor(String.class, Throwable.class).newInstance("m", new IOException("c")); return x + " " + x.getCause(); });
    }

    static void arrays(Out o) throws Exception {
        Class<?>[] types = {boolean.class, byte.class, char.class, short.class, int.class, long.class, float.class, double.class, String.class, int[].class};
        for (Class<?> t : types) { Object a = Array.newInstance(t, 2); o.p("array of " + t, a.getClass() + " " + Out.text(a) + " " + Array.getLength(a)); }
        e(o, "two dimensions", () -> { int[][] a = (int[][]) Array.newInstance(int.class, 2, 3); a[1][2] = 5; return a; });
        e(o, "two dimensions, of arrays", () -> Array.newInstance(int[].class, 1, 2).getClass());
        e(o, "last dimension empty", () -> Array.newInstance(String.class, 2, 0));
        e(o, "void", () -> Array.newInstance(void.class, 2));
        e(o, "negative", () -> Array.newInstance(int.class, -1));
        e(o, "negative second", () -> Array.newInstance(int.class, 1, -1));
        e(o, "no dimensions", () -> Array.newInstance(int.class, new int[0]));
        e(o, "no type", () -> Array.newInstance(null, 1));
        Object[] all = {new boolean[] {true}, new byte[] {-1}, new char[] {'a'}, new short[] {-2}, new int[] {-3}, new long[] {-4}, new float[] {1.5f}, new double[] {2.5}, new String[] {"s"}};
        for (Object a : all) {
            String n = a.getClass().getName();
            e(o, n + " get", () -> Array.get(a, 0) + " " + Array.get(a, 0).getClass());
            e(o, n + " getInt", () -> Array.getInt(a, 0));
            e(o, n + " getLong", () -> Array.getLong(a, 0));
            e(o, n + " getDouble", () -> Array.getDouble(a, 0));
            e(o, n + " getChar", () -> Array.getChar(a, 0));
            e(o, n + " getBoolean", () -> Array.getBoolean(a, 0));
            e(o, n + " setByte", () -> { Array.setByte(a, 0, (byte) 9); return Array.get(a, 0); });
            e(o, n + " setInt", () -> { Array.setInt(a, 0, 8); return Array.get(a, 0); });
            e(o, n + " set Integer", () -> { Array.set(a, 0, 7); return Array.get(a, 0); });
            e(o, n + " set null", () -> { Array.set(a, 0, null); return Array.get(a, 0); });
            e(o, n + " outside", () -> Array.get(a, 1));
            e(o, n + " set outside", () -> { Array.set(a, -1, Array.get(a, 0)); return 1; });
        }
        e(o, "no array", () -> Array.getLength("abc"));
        e(o, "null array", () -> Array.getLength(null));
        e(o, "get of no array", () -> Array.get("abc", 0));
        e(o, "set in Object[]", () -> { Object[] a = new Object[1]; Array.set(a, 0, 5); return a; });
        e(o, "set a wrong object", () -> { Array.set(new Integer[1], 0, "x"); return 1; });
    }

    /** What libraries look for in the classes of the platform. */
    static void platform(Out o) throws Exception {
        e(o, "String.isEmpty", () -> String.class.getMethod("isEmpty").invoke(""));
        e(o, "String.charAt", () -> String.class.getMethod("charAt", int.class).invoke("abc", 1));
        e(o, "String.valueOf", () -> String.class.getMethod("valueOf", Object.class).invoke(null, 5) + " " + String.class.getMethod("valueOf", int.class));
        e(o, "String.nothing", () -> String.class.getMethod("nothing"));
        e(o, "String.length with an argument", () -> String.class.getMethod("length", int.class));
        e(o, "List.add", () -> { List<Object> l = new ArrayList<>(); boolean b = (Boolean) List.class.getMethod("add", Object.class).invoke(l, "x"); List.class.getMethod("add", int.class, Object.class).invoke(l, 0, "y"); return b + " " + l; });
        e(o, "List.size", () -> List.class.getMethod("size") + " " + List.class.getMethod("size").invoke(List.of(1, 2)));
        e(o, "ArrayList.size", () -> ArrayList.class.getMethod("size") + " " + ArrayList.class.getMethod("size").invoke(new ArrayList<>(List.of(1))));
        e(o, "ArrayList.iterator", () -> ((Iterator<?>) ArrayList.class.getMethod("iterator").invoke(new ArrayList<>(List.of(1)))).next());
        e(o, "Map.put", () -> Map.class.getMethod("put", Object.class, Object.class) + " " + HashMap.class.getMethod("get", Object.class));
        e(o, "Throwable.addSuppressed", () -> { Method m = Throwable.class.getMethod("addSuppressed", Throwable.class); Exception x = new Exception("a"); m.invoke(x, new Exception("b")); return Arrays.toString(((Throwable[]) Throwable.class.getMethod("getSuppressed").invoke(x))); });
        e(o, "Throwable has", () -> { int n = 0; for (Method m : Throwable.class.getMethods()) if (m.getName().equals("addSuppressed") || m.getName().equals("getSuppressed")) n++; return n; });
        e(o, "Integer.parseInt", () -> Integer.class.getMethod("parseInt", String.class).invoke(null, "12") + " " + Integer.class.getMethod("parseInt", String.class));
        e(o, "Integer.parseInt failing", () -> Integer.class.getMethod("parseInt", String.class).invoke(null, "x"));
        e(o, "Integer.intValue", () -> Integer.class.getMethod("intValue").invoke(12).getClass() + " " + Number.class.getMethod("intValue"));
        e(o, "Runnable.run", () -> { int[] n = {0}; Runnable r = () -> n[0]++; Runnable.class.getMethod("run").invoke(r); return n[0] + " " + list(Runnable.class.getMethods()); });
        e(o, "Comparable", () -> list(Comparable.class.getDeclaredMethods()) + " " + Comparable.class.getMethod("compareTo", Object.class).invoke("a", "b"));
        e(o, "Callable", () -> list(Callable.class.getMethods()));
        e(o, "Iterator", () -> Iterator.class.getMethod("hasNext") + " " + Iterator.class.getMethod("remove").isDefault());
        e(o, "System", () -> System.class.getMethod("nanoTime").invoke(null).getClass());
        e(o, "Math", () -> Math.class.getMethod("max", int.class, int.class).invoke(null, 3, 4) + " " + Math.class.getMethod("max", long.class, long.class).invoke(null, 3, 4).getClass());
        e(o, "Class by reflection", () -> Class.class.getMethod("getName").invoke(Thing.class) + " " + Class.class.getMethod("forName", String.class).invoke(null, "java.lang.String"));
        e(o, "Method by reflection", () -> Method.class.getMethod("invoke", Object.class, Object[].class).invoke(Thing.class.getMethod("name"), new Thing(), null));
        e(o, "StringBuilder", () -> { StringBuilder b = new StringBuilder(); StringBuilder.class.getMethod("append", String.class).invoke(b, "x"); StringBuilder.class.getMethod("append", int.class).invoke(b, 5); return b; });
        for (Class<?> c : new Class<?>[] {Object.class, String.class, Integer.class, Number.class, Boolean.class, Character.class, Double.class, Enum.class, Exception.class, RuntimeException.class, Throwable.class, ArrayList.class, List.class, Collection.class, Map.class, HashMap.class,
            LinkedHashMap.class, TreeMap.class, HashSet.class, Set.class, Map.Entry.class, Iterable.class, Iterator.class, Runnable.class, Comparable.class, CharSequence.class, Thread.class, LinkedList.class, ArrayDeque.class, AbstractList.class, AbstractMap.class, Collections.class, Optional.class, UUID.class, Random.class})
            o.p("platform " + c.getName(), Modifier.toString(c.getModifiers()) + " | " + c.getSuperclass() + " | " + Arrays.toString(plain(c.getInterfaces())) + " | " + c.isInterface() + " " + c.getSimpleName() + " " + c.getDeclaringClass());
    }
    /** What a newer Java has put above its classes is not on Android. */
    static Object[] plain(Class<?>[] all) {
        List<Object> v = new ArrayList<>();
        for (Class<?> c : all) {
            String n = c.getName();
            if (n.startsWith("java.lang.constant") || n.startsWith("java.util.random")) continue;
            v.add(n.replace("Sequenced", ""));
        }
        return v.toArray();
    }

    static void run(Out o) throws Exception { classes(o); names(o); fields(o); methods(o); constructors(o); arrays(o); platform(o); }
}

/** Not in the same nest, so private is private. */
class ReflectionOther {
    private int secret = 5;
    int near = 6;
    protected int kept = 7;
    ReflectionOther() {}
    private ReflectionOther(int x) {}
    private String hidden() { return "hidden"; }
}
class ReflectionShut { private ReflectionShut() {} }
class ReflectionLate { static { System.setProperty("same.late", "now"); } static int x = 1; }
