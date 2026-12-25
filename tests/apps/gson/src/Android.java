package id.azzura.test.gson;

import android.app.Activity;
import android.os.Build;
import android.view.View;
import android.widget.TextView;
import java.lang.annotation.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import sun.misc.Unsafe;

/** Reflection where Android differs from a JDK: messages, texts, order, what the platform says of itself. */
class Android {
    @Retention(RetentionPolicy.RUNTIME) @interface Note { String value() default "v"; int[] list() default {1, 2}; char c() default 'x'; long n() default 5; float f() default 1.5f; Class<?> type() default String.class; Kind kind() default Kind.FIRST; Inside in() default @Inside; byte b() default 7; String[] texts() default {"a", "b"}; }
    @Retention(RetentionPolicy.RUNTIME) @interface Inside { int x() default 3; }
    static class Thing {
        public int open = 1; protected String text = "t"; private long secret = 5; private final int fixed = 9; static int shared = 4; private static final Object ONE = new Object(); volatile boolean flag; final String given; double wide = 2.5; byte small = 3; char letter = 'c'; short half = 4; float real = 1.5f;
        Thing(String given) { this.given = given; }
        private Thing() { this("private"); }
        public int add(int a, long b) { return (int) (a + b); }
        private static String hide(String s) { return "hidden " + s; }
        void fail() throws java.io.IOException { throw new java.io.IOException("no"); }
        @Note public void noted() {}
        @Note(value = "x\"y", list = {}, texts = "z") public void other() {}
    }
    abstract static class Half { abstract void x(); }
    interface Shape { double area(int side); default String name() { return "shape"; } }
    enum Kind { FIRST, SECOND }

    static void run(Checks c) {
        c.part("properties", () -> properties(c)); c.part("messages", () -> messages(c)); c.part("annotations", () -> annotations(c)); c.part("unsafe", () -> unsafe(c)); c.part("platform", () -> platform(c)); c.part("loaders", () -> loaders(c)); c.part("proxies", () -> proxies(c)); c.part("waiting", () -> waiting(c));
    }

    static void properties(Checks c) {
        String[] want = {"java.vm.name=Dalvik", "java.vm.version=2.1.0", "java.version=0", "java.specification.version=0.9", "java.vendor=The Android Project", "java.vm.vendor=The Android Project", "java.vendor.url=http://www.android.com/", "os.name=Linux", "user.dir=/", "line.separator=\n", "file.separator=/", "path.separator=:", "file.encoding=UTF-8", "java.class.path=.", "nothing=null"};
        for (String w : want) { int i = w.indexOf('='); c.eq("property " + w.substring(0, i), w.substring(i + 1), String.valueOf(System.getProperty(w.substring(0, i)))); }
        c.eq("http.agent", "Dalvik/2.1.0 (Linux; U; Android " + Build.VERSION.RELEASE + "; " + Build.MODEL + " Build/" + Build.ID + ")", System.getProperty("http.agent"));
        c.eq("tmpdir", "/data/data/id.azzura.test.gson/cache", System.getProperty("java.io.tmpdir")); c.eq("tmpdir is there", true, new java.io.File(System.getProperty("java.io.tmpdir")).isDirectory());
        c.eq("default", "d", System.getProperty("a.b", "d")); c.eq("set", null, System.setProperty("a.b", "c")); c.eq("set again", "c", System.setProperty("a.b", "e")); c.eq("remembered", "e", System.getProperty("a.b", "d")); c.eq("in all", "e", System.getProperties().getProperty("a.b")); c.eq("cleared", "e", System.clearProperty("a.b")); c.eq("gone", null, System.getProperty("a.b"));
        c.refuses("no key", "NullPointerException", () -> System.getProperty(null)); c.refuses("empty key", "IllegalArgumentException", () -> System.getProperty("")); c.refuses("no value", "NullPointerException", () -> System.setProperty("a", null));
        System.setProperty("n", "0x1F"); c.eq("as a number", 31, Integer.getInteger("n")); c.eq("as a long", 31L, Long.getLong("n", 5)); c.eq("no number", 7, Integer.getInteger("java.vm.name", 7)); System.setProperty("n", "TRUE"); c.eq("as a boolean", true, Boolean.getBoolean("n")); c.eq("no boolean", false, Boolean.getBoolean("m")); System.clearProperty("n");
        c.eq("environment", null, System.getenv("NOTHING_LIKE_THIS")); c.eq("whole environment", true, System.getenv() != null); c.eq("security manager", null, System.getSecurityManager());
    }

    static void messages(Checks c) throws Exception {
        String T = Thing.class.getName(), ME = Android.class.getName(); Thing t = new Thing("g");
        c.fails("no method", "NoSuchMethodException: " + T + ".nothing [class java.lang.String, int, class [I]", () -> Thing.class.getMethod("nothing", String.class, int.class, int[].class)); c.fails("no public method", "NoSuchMethodException: " + T + ".hide [class java.lang.String]", () -> Thing.class.getMethod("hide", String.class)); c.fails("no constructor", "NoSuchMethodException: " + T + ".<init> [int]", () -> Thing.class.getDeclaredConstructor(int.class));
        c.eq("no declared field", true, message(() -> Thing.class.getDeclaredField("nothing")).startsWith("No field nothing in class L" + T.replace('.', '/') + ";")); c.fails("no field", "NoSuchFieldException: nothing", () -> Thing.class.getField("nothing")); c.fails("no class", "ClassNotFoundException: a.b.C", () -> Class.forName("a.b.C")); c.refuses("a path", "ClassNotFoundException", () -> Class.forName("java/lang/String"));
        Method add = Thing.class.getMethod("add", int.class, long.class);
        c.eq("invoke", 7, add.invoke(t, 3, 4L)); c.eq("invoke, wider", 5, add.invoke(t, (byte) 2, 'c' - 'a' + 1)); c.fails("too few", "IllegalArgumentException: Wrong number of arguments; expected 2, got 1", () -> add.invoke(t, 1)); c.fails("none", "IllegalArgumentException: Wrong number of arguments; expected 2, got 0", () -> add.invoke(t));
        c.fails("wrong type", "IllegalArgumentException: method " + T + ".add argument 1 has type int, got java.lang.String", () -> add.invoke(t, "1", 2L)); c.fails("narrower", "IllegalArgumentException: method " + T + ".add argument 1 has type int, got java.lang.Long", () -> add.invoke(t, 1L, 2L)); c.fails("null for a number", "IllegalArgumentException: method " + T + ".add argument 2 has type long, got null", () -> add.invoke(t, 1, null));
        c.fails("no receiver", "NullPointerException: null receiver", () -> add.invoke(null, 1, 2L)); c.fails("wrong receiver", "IllegalArgumentException: Expected receiver of type " + T + ", but got java.lang.String", () -> add.invoke("x", 1, 2L));
        Method hide = Thing.class.getDeclaredMethod("hide", String.class); String m = message(() -> hide.invoke(null, "x")); c.eq("private", "Class java.lang.Class<" + ME + "> cannot access private static method java.lang.String " + T + ".hide(java.lang.String) of class java.lang.Class<" + T + ">", String.valueOf(m).replace("  ", " ")); hide.setAccessible(true); c.eq("made accessible", "hidden x", hide.invoke(null, "x")); c.eq("asked", true, hide.isAccessible()); c.eq("another object", false, Thing.class.getDeclaredMethod("hide", String.class).isAccessible());
        try { Thing.class.getDeclaredMethod("fail").invoke(t); c.eq("fail", 1, 2); } catch (InvocationTargetException e) { c.eq("wrapped", "java.io.IOException: no", e.getTargetException().toString()); c.eq("no message", null, e.getMessage()); c.eq("cause", e.getTargetException(), e.getCause()); }
        Field open = Thing.class.getField("open"); c.fails("field of the wrong type", "IllegalArgumentException: field " + T + ".open has type int, got java.lang.String", () -> { open.set(t, "x"); return null; }); c.fails("field of null", "IllegalArgumentException: field " + T + ".open has type int, got null", () -> { open.set(t, null); return null; }); c.refuses("field without an object", "NullPointerException", () -> open.get(null)); c.fails("field of something else", "IllegalArgumentException: Expected receiver of type " + T + ", but got java.lang.Integer", () -> open.get(1)); c.refuses("getBoolean of an int", "IllegalArgumentException", () -> open.getBoolean(t));
        Field fixed = Thing.class.getDeclaredField("fixed"); fixed.setAccessible(true); fixed.set(t, 3); c.eq("a final field", 3, fixed.get(t)); Field one = Thing.class.getDeclaredField("ONE"); c.refuses("a private constant", "IllegalAccessException", () -> one.get(null)); c.fails("abstract", "InstantiationException: Can't instantiate abstract class " + Half.class.getName(), () -> Half.class.getDeclaredConstructor().newInstance()); c.refuses("an interface", "NoSuchMethodException", () -> Shape.class.getDeclaredConstructor());
        c.fails("cast", "ClassCastException: Cannot cast java.lang.String to java.lang.Integer", () -> Integer.class.cast("x")); c.refuses("asSubclass", "ClassCastException", () -> String.class.asSubclass(Number.class)); c.fails("valueOf", "IllegalArgumentException: No enum constant " + Kind.class.getCanonicalName() + ".THIRD", () -> Kind.valueOf("THIRD"));
        c.eq("method as text", "public int " + T + ".add(int,long)", add.toString()); c.eq("field as text", "private final int " + T + ".fixed", fixed.toString()); c.eq("constructor as text", T + "(java.lang.String)", Thing.class.getDeclaredConstructor(String.class).toString());
    }
    static String message(Checks.Value v) { try { return "nothing, but " + v.get(); } catch (Throwable t) { return t.getMessage(); } }

    static void annotations(Checks c) throws Exception {
        String N = Note.class.getName(), I = Inside.class.getName();
        c.eq("text", "@" + N + "(b=7, c=x, f=1.5, in=@" + I + "(x=3), kind=FIRST, list=[1, 2], n=5, texts=[a, b], type=class java.lang.String, value=v)", Thing.class.getMethod("noted").getAnnotation(Note.class).toString());
        c.eq("another text", "@" + N + "(b=7, c=x, f=1.5, in=@" + I + "(x=3), kind=FIRST, list=[], n=5, texts=[z], type=class java.lang.String, value=x\"y)", Thing.class.getMethod("other").getAnnotation(Note.class).toString());
        List<String> names = new ArrayList<>(); for (Field f : Thing.class.getDeclaredFields()) names.add(f.getName()); c.eq("fields in the order of the DEX file", "[fixed, flag, given, half, letter, open, real, secret, small, text, wide, ONE, shared]", names.toString());
        names.clear(); for (Method m : Note.class.getDeclaredMethods()) names.add(m.getName()); c.eq("methods in the order of the DEX file", "[b, c, f, in, kind, list, n, texts, type, value]", names.toString());
    }

    static class Sub extends Thing { public int open = 2; Object thing = "s"; Sub() { super("sub"); } }
    static void unsafe(Checks c) throws Exception {
        Field f = Unsafe.class.getDeclaredField("theUnsafe"); f.setAccessible(true); Unsafe u = (Unsafe) f.get(null); c.eq("the same one", u, f.get(null)); c.refuses("getUnsafe", "SecurityException", () -> Unsafe.getUnsafe());
        Thing t = (Thing) u.allocateInstance(Thing.class); c.eq("no constructor ran", "0 null null 0.0", t.open + " " + t.text + " " + t.given + " " + t.wide); c.refuses("allocate an interface", "InstantiationException", () -> u.allocateInstance(Shape.class)); c.refuses("allocate an abstract class", "InstantiationException", () -> u.allocateInstance(Half.class)); c.refuses("allocate an array", "InstantiationException", () -> u.allocateInstance(int[].class));
        Thing s = new Sub(); long open = at(u, "open"), text = at(u, "text"), secret = at(u, "secret"), flag = at(u, "flag"), wide = at(u, "wide"), small = at(u, "small"), letter = at(u, "letter"), half = at(u, "half"), real = at(u, "real"), given = at(u, "given"), hidden = u.objectFieldOffset(Sub.class.getDeclaredField("open")), thing = u.objectFieldOffset(Sub.class.getDeclaredField("thing"));
        c.eq("places differ", 12, new HashSet<>(Arrays.asList(open, text, secret, flag, wide, small, letter, half, real, given, hidden, thing)).size());
        c.eq("read", "1 t 5 false 2.5 3 c 4 1.5 sub 2 s", u.getInt(s, open) + " " + u.getObject(s, text) + " " + u.getLong(s, secret) + " " + u.getBoolean(s, flag) + " " + u.getDouble(s, wide) + " " + u.getByte(s, small) + " " + u.getChar(s, letter) + " " + u.getShort(s, half) + " " + u.getFloat(s, real) + " " + u.getObject(s, given) + " " + u.getInt(s, hidden) + " " + u.getObject(s, thing));
        u.putInt(s, open, -1); u.putObject(s, text, "new"); u.putLong(s, secret, Long.MIN_VALUE); u.putBoolean(s, flag, true); u.putDouble(s, wide, -0.0); u.putByte(s, small, (byte) -128); u.putChar(s, letter, '\uffff'); u.putShort(s, half, (short) -2); u.putFloat(s, real, Float.NaN); u.putObject(s, given, null); u.putOrderedInt(s, hidden, 8); u.putObjectVolatile(s, thing, s);
        c.eq("written", "-1 new -9223372036854775808 true -0.0 -128 65535 -2 NaN null 8 true", s.open + " " + s.text + " " + s.secret + " " + s.flag + " " + s.wide + " " + s.small + " " + (int) s.letter + " " + s.half + " " + s.real + " " + s.given + " " + ((Sub) s).open + " " + (((Sub) s).thing == s));
        c.eq("swap", "true false -7", u.compareAndSwapInt(s, open, -1, -7) + " " + u.compareAndSwapInt(s, open, -1, 0) + " " + s.open); c.eq("swap long", "true false 6", u.compareAndSwapLong(s, secret, Long.MIN_VALUE, 6) + " " + u.compareAndSwapLong(s, secret, 0, 1) + " " + s.secret); c.eq("swap object", "true false null", u.compareAndSwapObject(s, text, "new", null) + " " + u.compareAndSwapObject(s, text, "new", "x") + " " + s.text);
        c.eq("add", "-7 -2 6 16 x", u.getAndAddInt(s, open, 5) + " " + s.open + " " + u.getAndAddLong(s, secret, 10) + " " + s.secret + " " + (u.getAndSetObject(s, text, "x") == null ? s.text : "?"));
        Field shared = Thing.class.getDeclaredField("shared"); Object base = u.staticFieldBase(shared); long at = u.staticFieldOffset(shared); c.eq("static", 4, u.getInt(base, at)); u.putInt(base, at, 5); c.eq("static set", 5, Thing.shared); Thing.shared = 4;
        byte[] b = {1, 2, 3, 4, 5, 6, 7, 8, -1, 0, 0, 0}; int B = u.arrayBaseOffset(byte[].class); c.eq("scales", "1 1 2 2 4 4 8 8", u.arrayIndexScale(byte[].class) + " " + u.arrayIndexScale(boolean[].class) + " " + u.arrayIndexScale(char[].class) + " " + u.arrayIndexScale(short[].class) + " " + u.arrayIndexScale(int[].class) + " " + u.arrayIndexScale(float[].class) + " " + u.arrayIndexScale(long[].class) + " " + u.arrayIndexScale(double[].class));
        c.eq("bytes", "3 -1 " + 0x0807060504030201L + " " + 0x05040302 + " " + 0x0403, u.getByte(b, B + 2L) + " " + u.getByte(b, B + 8L) + " " + u.getLong(b, (long) B) + " " + u.getInt(b, B + 1L) + " " + u.getShort(b, B + 2L)); u.putLong(b, B + 3L, 0x1122334455667788L); c.eq("bytes written", "[1, 2, 3, -120, 119, 102, 85, 68, 51, 34, 17, 0]", Arrays.toString(b)); u.putChar(b, (long) B, '\uffee'); c.eq("two bytes", "[-18, -1]", Arrays.toString(Arrays.copyOf(b, 2)));
        int[] n = {1, 2, 3}; long N = u.arrayBaseOffset(int[].class); u.putInt(n, N + 4, 9); c.eq("ints", "[1, 9, 3] " + (9L << 32 | 1), Arrays.toString(n) + " " + u.getLong(n, N)); c.eq("swap in an array", "true 5", u.compareAndSwapInt(n, N + 8, 3, 5) + " " + n[2]); long[] l = {-1, 1}; u.putInt(l, u.arrayBaseOffset(long[].class) + 4L, 0); c.eq("half a long", 0xffffffffL, l[0]); double[] d = {1.5}; c.eq("bits of a double", Double.doubleToLongBits(1.5), u.getLong(d, (long) u.arrayBaseOffset(double[].class)));
        Object[] o = {"a", "b"}; long O = u.arrayBaseOffset(Object[].class), W = u.arrayIndexScale(Object[].class); c.eq("objects", "b", u.getObject(o, O + W)); u.putOrderedObject(o, O + W, "c"); c.eq("objects written", "[a, c]", Arrays.toString(o)); c.eq("swap objects", "true false", u.compareAndSwapObject(o, O, "a", null) + " " + u.compareAndSwapObject(o, O, "a", null));
        // Mistakes that would bring a phone down are only errors here.
        c.refuses("a number for an object", "InternalError", () -> { u.putInt(s, text, 12345); return null; }); c.refuses("an object out of a number", "InternalError", () -> u.getObject(s, open)); c.refuses("before the array", "InternalError", () -> u.getInt(n, N - 4)); c.refuses("behind the array", "InternalError", () -> u.getLong(n, N + 8)); c.refuses("no object", "InternalError", () -> u.getInt(null, 1000L)); c.refuses("far away", "InternalError", () -> u.getInt(s, Long.MAX_VALUE)); c.refuses("far before", "InternalError", () -> u.getByte(b, Long.MIN_VALUE)); c.refuses("not at a field", "InternalError", () -> u.getInt(s, open + 1)); c.refuses("numbers out of objects", "InternalError", () -> u.getInt(o, O)); c.refuses("the static of another class", "InternalError", () -> u.getInt(String.class, at)); c.refuses("static field as another", "IllegalArgumentException", () -> u.objectFieldOffset(shared));
    }
    static long at(Unsafe u, String n) throws Exception { return u.objectFieldOffset(Thing.class.getDeclaredField(n)); }

    static void platform(Checks c) throws Exception {
        c.eq("SDK_INT", Build.VERSION.SDK_INT, Class.forName("android.os.Build$VERSION").getField("SDK_INT").getInt(null)); c.eq("MODEL", Build.MODEL, Build.class.getField("MODEL").get(null)); c.eq("a constant", 8, View.class.getField("GONE").getInt(null)); c.eq("a constant by its interface", 1, android.widget.LinearLayout.class.getDeclaredField("VERTICAL").getInt(null));
        c.refuses("a method that Android has not", "NoSuchMethodException", () -> View.class.getMethod("setSomethingThatIsNotThere", int.class)); c.refuses("with other types", "NoSuchMethodException", () -> View.class.getMethod("setVisibility", String.class)); c.refuses("a field that Android has not", "NoSuchFieldException", () -> View.class.getField("NOTHING")); c.refuses("a class that Android has not", "ClassNotFoundException", () -> Class.forName("android.view.Nothing"));
        c.eq("a method that is there", "void setVisibility 1 " + View.class, View.class.getMethod("setVisibility", int.class).getReturnType() + " " + View.class.getMethod("setVisibility", int.class).getName() + " " + View.class.getMethod("setVisibility", int.class).getModifiers() + " " + TextView.class.getMethod("setVisibility", int.class).getDeclaringClass());
        c.eq("inherited by the app's class", Activity.class, MainActivity.class.getMethod("getTitle").getDeclaringClass()); c.eq("overridden by it", true, Modifier.isProtected(MainActivity.class.getDeclaredMethod("onCreate", android.os.Bundle.class).getModifiers()));
        c.eq("call by name", 3, String.class.getMethod("length").invoke("abc")); c.eq("static by name", 5, Integer.class.getMethod("parseInt", String.class).invoke(null, "5")); c.eq("constructor by name", "x", String.class.getConstructor(String.class).newInstance("x")); Object list = Class.forName("java.util.ArrayList").getDeclaredConstructor().newInstance(); list.getClass().getMethod("add", Object.class).invoke(list, 1); c.eq("list by name", "[1]", list.toString());
        c.eq("listener", "[public abstract void android.view.View$OnClickListener.onClick(android.view.View)]", Arrays.toString(View.OnClickListener.class.getMethods())); c.eq("interface", true, View.OnClickListener.class.isInterface() && !View.class.isInterface() && Runnable.class.isInterface()); c.eq("declaring", View.class, View.OnClickListener.class.getDeclaringClass());
        c.eq("supers", "class android.widget.TextView class android.view.View class java.lang.Object null", android.widget.Button.class.getSuperclass() + " " + TextView.class.getSuperclass() + " " + View.class.getSuperclass() + " " + Object.class.getSuperclass()); c.eq("enum of the platform", "[NEW, RUNNABLE, BLOCKED, WAITING, TIMED_WAITING, TERMINATED]", Arrays.toString(Thread.State.class.getEnumConstants()));
    }

    static void loaders(Checks c) throws Exception {
        ClassLoader l = Android.class.getClassLoader(); c.eq("same for all", l, MainActivity.class.getClassLoader()); c.eq("of a thread", l, Thread.currentThread().getContextClassLoader()); c.eq("load", Thing.class, l.loadClass(Thing.class.getName())); c.eq("load a platform class", String.class, l.loadClass("java.lang.String")); c.refuses("load nothing", "ClassNotFoundException", () -> l.loadClass("nothing.at.All")); c.eq("forName with a loader", Thing.class, Class.forName(Thing.class.getName(), false, l)); c.eq("without one", String.class, Class.forName("java.lang.String", true, null));
        c.eq("kind of loader", "dalvik.system.PathClassLoader java.lang.BootClassLoader", l.getClass().getName() + " " + l.getParent().getClass().getName()); c.eq("resource", null, l.getResourceAsStream("nothing")); c.eq("loader of the platform", true, String.class.getClassLoader() != l); c.eq("package", "id.azzura.test.gson", Android.class.getPackage().getName()); try (java.io.InputStream in = l.getResourceAsStream("AndroidManifest.xml")) { c.eq("a file of the APK", 3, in.read()); } c.eq("the same by a class", true, Android.class.getResourceAsStream("/AndroidManifest.xml") != null); c.eq("relative to the package", null, Android.class.getResourceAsStream("AndroidManifest.xml"));
    }

    static void proxies(Checks c) throws Exception {
        ClassLoader l = Android.class.getClassLoader(); InvocationHandler nothing = (p, m, a) -> null, text = (p, m, a) -> "x";
        c.fails("null for a double", "NullPointerException: Expected to unbox a 'double' primitive type but was returned null", () -> ((Shape) Proxy.newProxyInstance(l, new Class<?>[] {Shape.class}, nothing)).area(1)); c.fails("text for a double", "ClassCastException: Couldn't convert result of type java.lang.String to double", () -> ((Shape) Proxy.newProxyInstance(l, new Class<?>[] {Shape.class}, text)).area(1));
        c.eq("name", true, Proxy.getProxyClass(l, Runnable.class).getName().matches("\\$Proxy\\d+")); c.eq("name with a package", true, Proxy.getProxyClass(l, Shape.class).getName().matches("id\\.azzura\\.test\\.gson\\.\\$Proxy\\d+")); c.eq("modifiers", "public final", Modifier.toString(Proxy.getProxyClass(l, Shape.class).getModifiers()));
        // As Retrofit 2.9 does it on Android.
        Constructor<java.lang.invoke.MethodHandles.Lookup> k = java.lang.invoke.MethodHandles.Lookup.class.getDeclaredConstructor(Class.class, int.class); k.setAccessible(true);
        Shape s = (Shape) Proxy.newProxyInstance(l, new Class<?>[] {Shape.class}, (p, m, a) -> m.isDefault() ? k.newInstance(m.getDeclaringClass(), -1).unreflectSpecial(m, m.getDeclaringClass()).bindTo(p).invokeWithArguments(a) : 2.5); c.eq("default method by a handle", "shape 2.5", s.name() + " " + s.area(1));
        List<String> seen = new ArrayList<>(); View v = new View(MainActivity.last); v.setOnClickListener((View.OnClickListener) Proxy.newProxyInstance(l, new Class<?>[] {View.OnClickListener.class}, (p, m, a) -> { seen.add(m.getName() + (a[0] == v)); return null; })); v.performClick(); c.eq("a listener", "[onClicktrue]", seen.toString());
    }

    /** Handlers that wait for a long time, on many threads, while garbage has to go: about 200 MB pass through here. */
    static void waiting(Checks c) throws Exception {
        AtomicInteger done = new AtomicInteger(); Thread[] ts = new Thread[12]; Object gate = new Object();
        for (int i = 0; i < ts.length; i++) {
            int n = i; Shape s = (Shape) Proxy.newProxyInstance(Android.class.getClassLoader(), new Class<?>[] {Shape.class}, (p, m, a) -> { synchronized (gate) { gate.wait(5000); } byte[] keep = new byte[1000]; keep[999] = 7; Thread.sleep(5); return (double) ((Integer) a[0] * keep[999]); });
            Method area = Shape.class.getMethod("area", int.class);
            (ts[i] = new Thread(() -> { try { if ((n % 2 == 0 ? s.area(n) : (Double) area.invoke(s, n)) == n * 7) done.incrementAndGet(); } catch (Throwable t) { t.printStackTrace(); } })).start();
        }
        Runtime r = Runtime.getRuntime(); long most = 0; for (int i = 0; i < 2000; i++) { byte[] b = new byte[100_000]; b[5] = 1; if (i % 200 == 0) Thread.sleep(1); most = Math.max(most, r.totalMemory() - r.freeMemory()); }
        c.eq("still waiting", 0, done.get()); synchronized (gate) { gate.notifyAll(); } for (Thread t : ts) t.join(); c.eq("all answered", 12, done.get());
    }
}
