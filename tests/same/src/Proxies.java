package same;

import java.io.IOException;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;

/** java.lang.reflect.Proxy. */
class Proxies {
    interface Every {
        boolean z(boolean x); byte b(byte x); char c(char x); short s(short x); int i(int x); long j(long x); float f(float x); double d(double x); String t(String x); int[] a(int[] x); Object o(Object x); void v();
        String many(int a, long b, String c, double d, char e, Object... rest);
    }
    interface Parent { Object get(); String name(); default String hello() { return "hello " + name(); } }
    interface Child extends Parent { String get(); int extra(); }
    interface Other { String name(); void other() throws IOException; static String fixed() { return "fixed"; } }
    interface Generic<T> { T take(T x); <E extends Exception> void fail(E e) throws E; }
    interface Strings extends Generic<String> { String take(String x); }
    interface Risky { void run() throws IOException, InterruptedException; int count(); }
    static class NotAnInterface {}
    static class Checked extends Exception { Checked(String m) { super(m); } }

    static void e(Out o, String what, Callable<?> c) { try { o.p(what, c.call()); } catch (Throwable t) { StringBuilder b = new StringBuilder("!"); for (Throwable x = t; x != null; x = x.getCause()) b.append(' ').append(x.getClass().getName()); o.p(what, b); } }
    static final ClassLoader L = Proxies.class.getClassLoader();
    @SuppressWarnings("unchecked") static <T> T of(InvocationHandler h, Class<?>... all) { return (T) Proxy.newProxyInstance(L, all, h); }
    static String call(Object proxy, Method m, Object[] args) { return m.getDeclaringClass().getSimpleName() + "." + m.getName() + Arrays.toString(m.getParameterTypes()) + Arrays.toString(m.getExceptionTypes()) + " " + (args == null ? "no array" : Out.text(args)); }

    static void run(Out o) throws Exception {
        List<String> log = new ArrayList<>();
        Every every = of((p, m, a) -> { log.add(call(p, m, a)); return m.getName().equals("many") ? a.length + " " + a[0].getClass().getSimpleName() + a[1].getClass().getSimpleName() + a[3].getClass().getSimpleName() + a[4].getClass().getSimpleName() + a[5].getClass().getSimpleName() : a == null ? null : a[0]; }, Every.class);
        o.p("boolean", every.z(true) + " " + every.z(false));
        o.p("byte", every.b((byte) -5));
        o.p("char", every.c('\uffff') + "" + every.c('x'));
        o.p("short", every.s((short) -30000));
        o.p("int", every.i(Integer.MIN_VALUE));
        o.p("long", every.j(Long.MIN_VALUE + 1));
        o.p("float", every.f(-1.5f) + " " + every.f(Float.NaN));
        o.p("double", every.d(1e300) + " " + every.d(-0.0));
        o.p("text", every.t("x") + every.t(null));
        int[] ints = {1, 2};
        o.p("array", every.a(ints) == ints);
        o.p("object", every.o(ints) == ints);
        every.v();
        o.p("many", every.many(1, 2L, "three", 4.0, '5', "six", 7));
        o.p("log", String.join("; ", log).replaceAll("@[0-9a-f]+", "@"));
        log.clear();

        Parent both = of((p, m, a) -> { log.add(call(p, m, a)); switch (m.getName()) { case "hashCode": return 7; case "equals": return a[0] == p; case "extra": return 9; default: return m.getDeclaringClass().getSimpleName() + "." + m.getName(); } }, Child.class, Other.class);
        o.p("inherited", both.get() + " " + ((Child) both).get() + " " + ((Child) both).extra() + " " + both.name() + " " + ((Other) both).name());
        o.p("a default method too", both.hello());
        ((Other) both).other();
        o.p("Object's", both.toString() + " " + both.hashCode() + " " + both.equals(both) + " " + both.equals(null) + " " + both.equals("x"));
        o.p("text of it", "" + both + String.valueOf(both) + new StringBuilder().append(both) + Objects.hash(both) + Objects.equals(both, both));
        o.p("log of both", String.join("; ", log).replaceAll("@[0-9a-f]+", "@"));
        o.p("not through the handler", both.getClass() == ((Object) both).getClass());
        e(o, "notify", () -> { synchronized (both) { both.notifyAll(); } return "fine"; });
        o.p("as a key", new HashMap<Object, String>(Map.of(both, "found")).get(both));

        Class<?> c = both.getClass();
        o.p("class", Proxy.isProxyClass(c) + " " + Proxy.isProxyClass(String.class) + " " + Proxy.isProxyClass(Proxy.class) + " " + c.getSuperclass() + " " + Arrays.toString(c.getInterfaces()) + " " + Modifier.isFinal(c.getModifiers()) + " " + c.isInterface() + " " + c.isSynthetic() + " " + c.isAnonymousClass() + " " + c.getDeclaringClass() + " " + c.isInstance(both) + " " + Parent.class.isAssignableFrom(c) + " " + (c.getClassLoader() == L));
        o.p("package", c.getPackageName() + " " + c.getSimpleName().startsWith("$Proxy") + " " + of((p, m, a) -> null, Runnable.class).getClass().getSimpleName().startsWith("$Proxy"));
        o.p("the same class", (of((p, m, a) -> null, Child.class, Other.class).getClass() == c) + " " + (of((p, m, a) -> null, Other.class, Child.class).getClass() == c) + " " + (Proxy.getProxyClass(L, Child.class, Other.class) == c));
        InvocationHandler h = (p, m, a) -> "h";
        Parent made = (Parent) Proxy.getProxyClass(L, Parent.class).getConstructor(InvocationHandler.class).newInstance(h);
        o.p("by the constructor", made.name() + " " + (Proxy.getInvocationHandler(made) == h));
        e(o, "handler of something else", () -> Proxy.getInvocationHandler("x"));
        e(o, "no handler", () -> Proxy.newProxyInstance(L, new Class<?>[] {Parent.class}, null));
        e(o, "no list", () -> Proxy.newProxyInstance(L, null, h));
        e(o, "no interfaces", () -> Proxy.newProxyInstance(L, new Class<?>[0], h).toString());
        e(o, "no interface in the list", () -> Proxy.newProxyInstance(L, new Class<?>[] {null}, h));
        e(o, "a class", () -> Proxy.newProxyInstance(L, new Class<?>[] {NotAnInterface.class}, h));
        e(o, "a primitive", () -> Proxy.newProxyInstance(L, new Class<?>[] {int.class}, h));
        e(o, "twice", () -> Proxy.newProxyInstance(L, new Class<?>[] {Parent.class, Parent.class}, h));
        e(o, "cast", () -> { Object x = of(h, Parent.class); return ((Child) x).extra(); });

        e(o, "null for an int", () -> PF.<Child>nothing(Child.class).extra());
        e(o, "null for an object", () -> PF.<Child>nothing(Child.class).get());
        e(o, "null for void", () -> { PF.<Risky>nothing(Risky.class).run(); return "fine"; });
        e(o, "a number for a String", () -> PF.<Child>always(5, Child.class).get());
        e(o, "a number for an Object", () -> PF.<Child>always(5, Parent.class).toString());
        e(o, "a String for an int", () -> PF.<Child>always("5", Child.class).extra());
        e(o, "something for void", () -> { PF.<Risky>always("5", Risky.class).run(); return "fine"; });
        e(o, "a wrong toString", () -> PF.<Child>always(5, Child.class).toString());
        e(o, "a wrong equals", () -> PF.<Child>nothing(Child.class).equals(1));
        e(o, "a boxed char", () -> PF.<Every>always('q', Every.class).c('a'));

        e(o, "unchecked", () -> { PF.<Risky>failing(new IllegalStateException("x"), Risky.class).run(); return 1; });
        e(o, "error", () -> { PF.<Risky>failing(new AssertionError("x"), Risky.class).run(); return 1; });
        e(o, "declared", () -> { PF.<Risky>failing(new IOException("x"), Risky.class).run(); return 1; });
        e(o, "declared by its superclass", () -> { PF.<Risky>failing(new java.io.FileNotFoundException("x"), Risky.class).run(); return 1; });
        e(o, "undeclared", () -> { PF.<Risky>failing(new Checked("x"), Risky.class).run(); return 1; });
        e(o, "undeclared on another method", () -> PF.<Risky>failing(new IOException("x"), Risky.class).count());
        e(o, "undeclared, looked at", () -> { try { return PF.<Risky>failing(new Checked("x"), Risky.class).count(); } catch (UndeclaredThrowableException x) { return x.getUndeclaredThrowable() + " " + (x.getCause() == x.getUndeclaredThrowable()) + " " + x.getMessage(); } });
        e(o, "undeclared in toString", () -> PF.<Risky>failing(new Checked("x"), Risky.class).toString());

        e(o, "by reflection", () -> Parent.class.getMethod("name").invoke(both));
        e(o, "by reflection, failing", () -> Risky.class.getMethod("run").invoke(PF.<Risky>failing(new Checked("x"), Risky.class)));
        e(o, "reflection on the class", () -> { List<String> v = new ArrayList<>(); for (Method m : c.getMethods()) if (m.getName().equals("extra") || m.getName().equals("hello")) v.add(m.getName() + Modifier.toString(m.getModifiers())); Collections.sort(v); return v; });
        e(o, "method of the class", () -> { Method m = c.getMethod("extra"); return m.invoke(both) + " " + (m.getDeclaringClass() == c) + " " + (m.equals(c.getDeclaredMethod("extra"))) + " " + m.getAnnotations().length + " " + c.getDeclaredConstructors().length; });
        e(o, "hashCode of the class", () -> c.getMethod("hashCode").invoke(both) + " " + (c.getMethod("hashCode").getDeclaringClass() == c));
        e(o, "a method that it has not", () -> c.getMethod("nothing"));
        e(o, "nor the static ones", () -> c.getMethod("fixed"));
        e(o, "generic", () -> { Strings s = of((p, m, a) -> { log.clear(); log.add(m.getReturnType() + " " + m.getDeclaringClass().getSimpleName()); return a[0] + "!"; }, Strings.class); return s.take("x") + " " + log + ((Generic) s).take("y") + " " + log; });
        e(o, "static of the interface", () -> Other.fixed());

        // Those who call an interface of the platform do not know that there is a proxy.
        e(o, "comparator", () -> { List<String> v = new ArrayList<>(List.of("bb", "a", "ccc")); Collections.sort(v, of((p, m, a) -> ((String) a[1]).length() - ((String) a[0]).length(), Comparator.class)); return v; });
        e(o, "runnable", () -> { int[] n = {0}; Thread t = new Thread(PF.<Runnable>run(() -> { Thread.sleep(5); n[0]++; return null; }, Runnable.class)); t.start(); t.join(); return n[0]; });
        e(o, "callable", () -> { ExecutorService x = Executors.newFixedThreadPool(2); try { return x.submit(PF.<Callable<String>>run(() -> { Thread.sleep(5); return "called"; }, Callable.class)).get(); } finally { x.shutdown(); } });
        e(o, "iterable", () -> { Iterable<Integer> i = of((p, m, a) -> List.of(1, 2, 3).iterator(), Iterable.class); int sum = 0; for (int x : i) sum += x; return sum; });
        e(o, "list", () -> { List<String> real = List.of("p", "q"); List<String> l = of((p, m, a) -> m.invoke(real, a), List.class); return new ArrayList<>(l) + " " + l.size() + " " + String.join("-", l) + " " + l.equals(real) + " " + l.contains("q"); });
        e(o, "char sequence", () -> { CharSequence real = "sequence"; CharSequence s = of((p, m, a) -> m.invoke(real, a), CharSequence.class); return new StringBuilder(s) + " " + s.length() + " " + "a sequence".contains(s); });
        e(o, "stream of proxies", () -> { java.util.function.Function<Integer, Integer> twice = of((p, m, a) -> 2 * (Integer) a[0], java.util.function.Function.class); return List.of(1, 2, 3).stream().map(twice).reduce(0, Integer::sum); });

        e(o, "nested", () -> { Generic<Object>[] g = new Generic[1]; g[0] = of((p, m, a) -> (Integer) a[0] == 0 ? "bottom" : g[0].take((Integer) a[0] - 1), Generic.class); return g[0].take(40); });
        e(o, "with garbage", () -> { long sum = 0; Every x = of((p, m, a) -> new StringBuilder((String) a[0]).reverse().toString(), Every.class); for (int i = 0; i < 20000; i++) sum += x.t("number " + i).length(); return sum; });
        e(o, "threads", () -> {
            Every x = of((p, m, a) -> { if ((Integer) a[0] % 50 == 0) Thread.sleep(1); return (Integer) a[0] + 1; }, Every.class);
            Thread[] ts = new Thread[8]; long[] sums = new long[8];
            for (int k = 0; k < 8; k++) { int n = k; (ts[k] = new Thread(() -> { for (int i = 0; i < 200; i++) sums[n] += x.i(i + n); })).start(); }
            for (Thread t : ts) t.join();
            return sums;
        });
        e(o, "locked", () -> { Object lock = new Object(); Every x = of((p, m, a) -> { synchronized (lock) { lock.wait(3); return a[0]; } }, Every.class); return x.j(5); });
        e(o, "handler without anything", () -> { Every x = of((p, m, a) -> { throw null; }, Every.class); return x.i(1); });
    }

    /** Proxies with a simple answer. */
    static class PF {
        static <T> T nothing(Class<?> c) { return of((p, m, a) -> null, c); }
        static <T> T always(Object x, Class<?> c) { return of((p, m, a) -> x, c); }
        static <T> T failing(Throwable t, Class<?> c) { return of((p, m, a) -> { throw t; }, c); }
        static <T> T run(Callable<?> x, Class<?> c) { return of((p, m, a) -> x.call(), c); }
    }
}
