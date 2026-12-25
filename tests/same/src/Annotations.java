package same;

import java.lang.annotation.*;
import java.lang.reflect.*;
import java.util.*;

/** Annotations read by reflection. Their text differs between the JDK and Android, everything else has to be the same. */
class Annotations {
    enum Level { LOW, MIDDLE, HIGH { } }
    @Retention(RetentionPolicy.RUNTIME) @interface Small { String value() default "small"; int n() default 1; }
    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.TYPE, ElementType.FIELD, ElementType.METHOD, ElementType.CONSTRUCTOR, ElementType.PARAMETER}) @interface Every {
        boolean z() default true; byte b() default -1; char c() default 'c'; short s() default -300; int i() default -70000; long j() default 1L << 40; float f() default 1.5f; double d() default -2.25; String t() default "text";
        Class<?> k() default String.class; Level e() default Level.MIDDLE; Small a() default @Small(n = 5);
        boolean[] zs() default {true, false}; byte[] bs() default {1, -2}; char[] cs() default {'a', 0, '\uffff'}; short[] ss() default {3, -4}; int[] is() default {5, -6, 0x7fffffff}; long[] js() default {7, Long.MIN_VALUE}; float[] fs() default {0.5f, Float.NaN}; double[] ds() default {Double.MAX_VALUE, -0.0};
        String[] ts() default {"", "a\u0000b", "\u00e9\ud83d\ude00"}; Class<?>[] ks() default {int.class, int[].class, void.class, Level.class, List.class}; Level[] es() default {Level.HIGH, Level.LOW}; Small[] as() default {@Small, @Small("x")};
    }
    @Retention(RetentionPolicy.CLASS) @interface Hidden {}
    @Retention(RetentionPolicy.SOURCE) @interface Gone {}
    @interface Plain {}
    @Retention(RetentionPolicy.RUNTIME) @Inherited @interface Family { String value(); }
    @Retention(RetentionPolicy.RUNTIME) @interface Own { String value() default ""; }
    @Retention(RetentionPolicy.RUNTIME) @Inherited @Repeatable(Tags.class) @interface Tag { String value(); }
    @Retention(RetentionPolicy.RUNTIME) @Inherited @interface Tags { Tag[] value(); }
    @Retention(RetentionPolicy.RUNTIME) @interface Must { String name(); int[] many(); }
    @Retention(RetentionPolicy.RUNTIME) @interface None {}

    @Family("top") @Own("top") @Tag("one") @Hidden @Gone @Plain static class Top {}
    static class Middle extends Top {}
    @Own @Tag("two") @Tag("three") static class Low extends Middle {}
    @Family("low") static class Lowest extends Low {}
    @Family("interface") @Own("interface") interface Face {}
    static class WithFace implements Face {}
    @Every @Must(name = "m", many = {}) static class Defaults {}
    @Every(z = false, b = 127, c = '\u20ac', s = 1, i = 2, j = 3, f = 4, d = 5, t = "", k = Map.Entry.class, e = Level.LOW, a = @Small(value = "inner", n = -1), zs = {}, bs = {}, cs = 'z', ss = {}, is = 9, js = {}, fs = {}, ds = {}, ts = "one", ks = {}, es = {}, as = {}) static class Set {}
    @Deprecated(since = "3", forRemoval = true) static class Old {}
    @FunctionalInterface interface One { void run(); }

    static class Places {
        @Small("field") public int field;
        @Small("static") static int fixed;
        int bare;
        @Small("constructor") Places(@Small("first") int a, long b, @Small("third") @Own("both") String c) {}
        Places() {}
        @Small("method") @None void method(int a, @Own("b") int b) {}
        void nothing(int a, int b) {}
        void none() {}
        @SafeVarargs static <T> void safe(T... all) {}
        class Inner { Inner(@Small("inner") int x) {} }
        enum Kind { @Small("a constant") ONE, TWO }
    }

    static void e(Out o, String what, java.util.concurrent.Callable<?> c) { try { o.p(what, c.call()); } catch (Throwable t) { o.p(what, "! " + t.getClass().getName()); } }
    /** An annotation as text of our own, in the order of the names. */
    static String show(Object x) throws Exception {
        if (x == null) return "null";
        if (x instanceof Annotation) {
            Class<?> t = ((Annotation) x).annotationType();
            TreeMap<String, String> v = new TreeMap<>();
            for (Method m : t.getDeclaredMethods()) { m.setAccessible(true); v.put(m.getName(), show(m.invoke(x))); }
            return "@" + t.getSimpleName() + v;
        }
        if (x.getClass().isArray()) { List<String> v = new ArrayList<>(); for (int i = 0; i < Array.getLength(x); i++) v.add(show(Array.get(x, i))); return x.getClass().getSimpleName() + v; }
        return x.getClass().getSimpleName() + ":" + x;
    }
    static String all(Annotation[] all) throws Exception { List<String> v = new ArrayList<>(); for (Annotation a : all) v.add(show(a)); Collections.sort(v); return v.toString(); }

    static void run(Out o) throws Exception {
        for (Class<?> c : new Class<?>[] {Top.class, Middle.class, Low.class, Lowest.class, Face.class, WithFace.class, Defaults.class, Set.class, Old.class, One.class, Places.class, Small.class, Every.class, Tag.class, Plain.class, int.class, int[].class, Top[].class}) {
            o.p(c.getSimpleName() + " has", all(c.getAnnotations()));
            o.p(c.getSimpleName() + " declares", all(c.getDeclaredAnnotations()));
            o.p(c.getSimpleName() + " tags", all(c.getAnnotationsByType(Tag.class)) + all(c.getDeclaredAnnotationsByType(Tag.class)) + all(c.getAnnotationsByType(Family.class)) + all(c.getAnnotationsByType(Own.class)));
            o.p(c.getSimpleName() + " one", show(c.getAnnotation(Family.class)) + show(c.getDeclaredAnnotation(Family.class)) + show(c.getAnnotation(Own.class)) + show(c.getAnnotation(Tags.class)) + c.isAnnotationPresent(Family.class) + c.isAnnotationPresent(Own.class) + c.isAnnotationPresent(Hidden.class) + c.isAnnotationPresent(Plain.class));
        }
        Every d = Defaults.class.getAnnotation(Every.class), s = Set.class.getAnnotation(Every.class);
        o.p("members", d.z() + " " + d.b() + " " + d.c() + " " + d.s() + " " + d.i() + " " + d.j() + " " + d.f() + " " + d.d() + " " + d.t() + " " + d.k() + " " + d.e() + " " + d.a().n() + d.a().value());
        o.p("arrays", new Object[] {d.zs(), d.bs(), d.cs(), d.ss(), d.is(), d.js(), d.fs(), d.ds(), d.ts(), d.ks(), d.es()});
        o.p("more", s.c() + " " + s.k() + " " + s.a().value() + " " + s.cs().length + s.is()[0] + s.ts()[0] + s.as().length);
        o.p("same constant", d.e() == Level.MIDDLE && d.es()[0] == Level.HIGH);
        o.p("array is a copy", d.is() != d.is() && Arrays.equals(d.is(), d.is()));
        e(o, "changed array", () -> { d.is()[0] = 100; return d.is()[0]; });
        o.p("type", d.annotationType() + " " + (d.annotationType() == Every.class) + " " + (d.getClass() == Every.class) + " " + (d instanceof Annotation) + " " + Proxy.isProxyClass(d.getClass()) + " " + Modifier.isFinal(d.getClass().getModifiers()));

        Must must = Defaults.class.getAnnotation(Must.class);
        o.p("must", must.name() + must.many().length);
        Small a = Places.class.getDeclaredField("field").getAnnotation(Small.class), b = Places.class.getField("field").getAnnotation(Small.class), c = Places.class.getDeclaredField("fixed").getAnnotation(Small.class);
        o.p("equal", a.equals(b) + " " + a.equals(c) + " " + a.equals(null) + " " + a.equals("x") + " " + a.equals(a) + " " + a.equals(must));
        o.p("hash", a.hashCode() + " " + b.hashCode() + " " + c.hashCode() + " " + must.hashCode() + " " + Top.class.getAnnotation(Tag.class).hashCode() + " " + Low.class.getAnnotation(Tags.class).hashCode() + " " + Places.class.getDeclaredMethod("method", int.class, int.class).getAnnotation(None.class).hashCode());
        o.p("hash as defined", a.hashCode() == (127 * "value".hashCode() ^ "field".hashCode()) + (127 * "n".hashCode() ^ 1));
        o.p("equal arrays", Defaults.class.getAnnotation(Every.class).equals(d) + " " + d.equals(s) + " " + (Defaults.class.getAnnotation(Every.class).hashCode() == d.hashCode()));
        Small mine = new Small() {
            public String value() { return "field"; } public int n() { return 1; } public Class<? extends Annotation> annotationType() { return Small.class; }
        };
        o.p("like one of our own", a.equals(mine) + " " + c.equals(mine));
        Tag tag = Top.class.getAnnotation(Tag.class);
        o.p("in a set", new HashSet<Annotation>(Arrays.asList(a, b, c, tag, Middle.class.getAnnotation(Tag.class))).size());

        for (Field f : new Field[] {Places.class.getDeclaredField("field"), Places.class.getDeclaredField("fixed"), Places.class.getDeclaredField("bare"), Places.Kind.class.getField("ONE"), Places.Kind.class.getField("TWO")})
            o.p("field " + f.getName(), all(f.getAnnotations()) + all(f.getDeclaredAnnotations()) + f.isAnnotationPresent(Small.class) + show(f.getAnnotation(Own.class)) + all(f.getAnnotationsByType(Small.class)));
        for (String n : new String[] {"method", "nothing", "none"}) {
            Method m = null;
            for (Method x : Places.class.getDeclaredMethods()) if (x.getName().equals(n)) m = x;
            StringBuilder p = new StringBuilder();
            for (Annotation[] x : m.getParameterAnnotations()) p.append(all(x));
            for (Parameter x : m.getParameters()) p.append(all(x.getAnnotations())).append(show(x.getAnnotation(Own.class))).append(x.isAnnotationPresent(Own.class));
            o.p("method " + n, all(m.getAnnotations()) + all(m.getDeclaredAnnotations()) + " " + p);
        }
        for (Constructor<?> k : new Constructor<?>[] {Places.class.getDeclaredConstructor(), Places.class.getDeclaredConstructor(int.class, long.class, String.class), Places.Inner.class.getDeclaredConstructors()[0]}) {
            StringBuilder p = new StringBuilder();
            for (Annotation[] x : k.getParameterAnnotations()) p.append(all(x));
            o.p("constructor " + k.getDeclaringClass().getSimpleName() + k.getParameterCount(), all(k.getAnnotations()) + " " + p + " " + k.getParameterAnnotations().length);
        }
        o.p("on a varargs method", all(Places.class.getDeclaredMethod("safe", Object[].class).getAnnotations()));

        TreeMap<String, String> defaults = new TreeMap<>();
        for (Method m : Every.class.getDeclaredMethods()) defaults.put(m.getName(), show(m.getDefaultValue()) + " " + Modifier.toString(m.getModifiers()));
        o.p("defaults", defaults);
        o.p("no default", Must.class.getDeclaredMethod("name").getDefaultValue());
        o.p("no default outside", Places.class.getDeclaredMethod("none").getDefaultValue());
        o.p("fresh defaults", Every.class.getDeclaredMethod("is").getDefaultValue() != Every.class.getDeclaredMethod("is").getDefaultValue());
        o.p("about", Every.class.isAnnotation() + " " + Every.class.isInterface() + " " + Modifier.toString(Every.class.getModifiers()) + " " + Arrays.toString(Every.class.getInterfaces()) + " " + Every.class.getSuperclass() + " " + Annotation.class.isAnnotation() + Annotation.class.isInterface());
        o.p("retention", Every.class.getAnnotation(Retention.class).value() + " " + Arrays.toString(Every.class.getAnnotation(Target.class).value()) + " " + Tag.class.getAnnotation(Repeatable.class).value() + " " + Tag.class.isAnnotationPresent(Inherited.class) + " " + show(Plain.class.getAnnotation(Retention.class)));
        o.p("policies", Arrays.toString(RetentionPolicy.values()) + RetentionPolicy.valueOf("CLASS").ordinal());
        e(o, "no class", () -> Top.class.getAnnotation(null));
        e(o, "no class for a field", () -> Places.class.getDeclaredField("field").getAnnotation(null));
        e(o, "nor for several", () -> Top.class.getAnnotationsByType(null));
        e(o, "a new array each time", () -> Top.class.getAnnotations() != Top.class.getAnnotations());
        e(o, "local", () -> { @Small("here") class Local {} return show(Local.class.getAnnotation(Small.class)); });
        e(o, "of the package", () -> all(Annotations.class.getPackage().getAnnotations()) + Annotations.class.getPackage().getName() + show(Annotations.class.getPackage().getAnnotation(Small.class)));
        e(o, "elements", () -> { int n = 0; for (AnnotatedElement x : new AnnotatedElement[] {Top.class, Places.class.getDeclaredField("field"), Places.class.getDeclaredMethod("none"), Top.class.getDeclaredConstructor(), Annotations.class.getPackage(), Places.class.getDeclaredMethod("nothing", int.class, int.class).getParameters()[0]}) n += x.getAnnotations().length; return n; });
        e(o, "from many threads", () -> {
            Thread[] ts = new Thread[8];
            int[] sum = {0};
            for (int i = 0; i < ts.length; i++) (ts[i] = new Thread(() -> { for (int k = 0; k < 50; k++) synchronized (sum) { sum[0] += Set.class.getAnnotation(Every.class).i() + Defaults.class.getAnnotations().length; } })).start();
            for (Thread t : ts) t.join();
            return sum[0];
        });
    }
}
