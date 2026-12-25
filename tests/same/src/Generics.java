package same;

import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/** Generic types out of signatures: libraries compare them with types that they have made themselves. */
class Generics {
    static class Box<T> { T value; List<T> list; T[] array; Map<String, List<? extends T>> map; Box<Box<T>> nested; }
    static class Two<A extends Number & Comparable<A>, B extends List<? super A>, C> extends Box<Map<A, B>> implements Comparable<Two<A, B, C>>, Callable<C[]> { public int compareTo(Two<A, B, C> o) { return 0; } public C[] call() { return null; } A a; B b; C c; }
    static class Names extends ArrayList<String> {}
    static class Index extends HashMap<String, List<Integer>> {}
    static class Raw extends ArrayList implements Comparable { public int compareTo(Object o) { return 0; } }
    static class Loop<T extends Loop<T>> { T me; }
    static class Outer<X> { class Inner<Y> { X x; Y y; Map<X, Y> both; class Deepest { Map<X, Y> all; } } Inner<String> inner; static class Free<Z> { Z z; } Free<X> free; Outer<String>.Inner<Integer>.Deepest deepest; class Bare { X x; } Bare bare; }
    interface Source<T> { T get(); <R> Source<R> map(Function<? super T, ? extends R> f); <E extends Exception> void fail(E e) throws E, java.io.IOException; }
    abstract static class Token<T> { final Type type = ((ParameterizedType) getClass().getGenericSuperclass()).getActualTypeArguments()[0]; }
    enum Kind implements Supplier<String> { ONE; public String get() { return ""; } }

    static class Fields {
        String text; int number; int[] numbers; String[][] texts; List raw;
        List<String> strings; List<?> any; List<? extends Number> producer; List<? super Integer> consumer; List<? extends List<? super Integer[]>> mixed; List<String>[] array; List<int[]> ofArrays; List<String[]> ofTexts;
        Map<String, Map<Integer, List<Long>>> deep; Map.Entry<String, Integer> entry; Outer<String>.Inner<Integer> inner; Outer.Free<String> free; Future<List<String>> future; CompletableFuture<Void> done; Optional<Class<? extends Number>> optional; Comparable<?>[][] tables;
    }
    <T, L extends List<T>> L method(T a, List<? extends T>[] b, Map<String, T> c, int d, String e) { return null; }
    <T extends Comparable<? super T>> void sort(List<T> list) {}
    <Q> Generics(Q q, List<Q> list) {}
    Generics() {}
    static void varargs(List<String>... all) {}

    static void e(Out o, String what, Callable<?> c) { try { o.p(what, c.call()); } catch (Throwable t) { o.p(what, "! " + t.getClass().getName()); } }

    /** What there is to know about a type, without order that depends on the platform. */
    static String show(Type t, int depth) {
        if (t == null) return "null";
        String s = t.toString() + (t instanceof Class ? "" : " = " + t.getTypeName());
        if (depth > 3) return s;
        if (t instanceof ParameterizedType) {
            ParameterizedType p = (ParameterizedType) t;
            StringBuilder b = new StringBuilder("P{" + s + " raw " + p.getRawType() + " owner " + p.getOwnerType());
            for (Type a : p.getActualTypeArguments()) b.append(", ").append(show(a, depth + 1));
            return b + "}";
        }
        if (t instanceof GenericArrayType) return "A{" + s + " of " + show(((GenericArrayType) t).getGenericComponentType(), depth + 1) + "}";
        if (t instanceof WildcardType) return "W{" + s + " " + list(((WildcardType) t).getUpperBounds(), depth) + list(((WildcardType) t).getLowerBounds(), depth) + "}";
        if (t instanceof TypeVariable) return "V{" + s + " " + ((TypeVariable<?>) t).getName() + " of " + ((TypeVariable<?>) t).getGenericDeclaration() + " " + list(((TypeVariable<?>) t).getBounds(), depth + 1) + "}";
        return "C{" + s + "}";
    }
    static String list(Type[] all, int depth) { StringBuilder b = new StringBuilder("["); for (Type t : all) b.append(b.length() == 1 ? "" : ", ").append(show(t, depth + 1)); return b + "]"; }

    /** Like the ones in Gson and Retrofit. */
    static ParameterizedType with(Type owner, Class<?> raw, Type... args) {
        return new ParameterizedType() {
            public Type[] getActualTypeArguments() { return args; } public Type getRawType() { return raw; } public Type getOwnerType() { return owner; }
            @Override public boolean equals(Object o) { return o instanceof ParameterizedType && raw.equals(((ParameterizedType) o).getRawType()) && Objects.equals(owner, ((ParameterizedType) o).getOwnerType()) && Arrays.equals(args, ((ParameterizedType) o).getActualTypeArguments()); }
            @Override public int hashCode() { return Arrays.hashCode(args) ^ Objects.hashCode(owner) ^ raw.hashCode(); }
        };
    }
    static Type field(Class<?> c, String n) throws Exception { return c.getDeclaredField(n).getGenericType(); }
    static String plain(String s) { return s.replace("java.util.Sequenced", "java.util."); }

    static void run(Out o) throws Exception {
        for (Class<?> c : new Class<?>[] {Box.class, Two.class, Names.class, Index.class, Raw.class, Loop.class, Outer.class, Outer.Inner.class, Outer.Inner.Deepest.class, Outer.Free.class, Source.class, Kind.class, Fields.class, String[].class, int.class, List[].class}) {
            String n = c.getSimpleName();
            o.p(n + " variables", list(c.getTypeParameters(), 0));
            o.p(n + " above", show(c.getGenericSuperclass(), 0));
            o.p(n + " interfaces", list(c.getGenericInterfaces(), 0));
            o.p(n + " text", c.toGenericString());
        }
        for (Class<?> c : new Class<?>[] {Box.class, Two.class, Loop.class, Outer.class, Outer.Inner.class, Outer.Inner.Deepest.class, Outer.Free.class, Outer.Bare.class, Fields.class}) {
            List<String> v = new ArrayList<>();
            for (Field f : c.getDeclaredFields()) if (!f.isSynthetic()) v.add(f.getName() + ": " + show(f.getGenericType(), 0) + " | " + f.toGenericString());
            Collections.sort(v);
            for (String x : v) o.p(c.getSimpleName() + "." + x.substring(0, x.indexOf(':')), x.substring(x.indexOf(':')));
        }
        List<Executable> all = new ArrayList<>();
        for (Class<?> c : new Class<?>[] {Generics.class, Source.class}) {
            for (Method m : c.getDeclaredMethods()) if (!m.isSynthetic() && !m.getName().equals("run") && !m.getName().equals("e")) all.add(m);
            for (Constructor<?> m : c.getDeclaredConstructors()) if (m.getParameterCount() > 0) all.add(m);
        }
        all.sort(Comparator.comparing(Executable::toString));
        for (Executable m : all) {
            String n = m.getName();
            if (n.equals("show") || n.equals("list") || n.equals("with") || n.equals("field") || n.equals("plain")) continue;
            o.p(n + " variables", list(m.getTypeParameters(), 0));
            o.p(n + " takes", list(m.getGenericParameterTypes(), 0));
            o.p(n + " throws", list(m.getGenericExceptionTypes(), 0));
            if (m instanceof Method) o.p(n + " gives", show(((Method) m).getGenericReturnType(), 0));
            o.p(n + " text", m.toGenericString() + " | " + m);
            for (Parameter p : m.getParameters()) o.p(n + " " + p.getName(), show(p.getParameterizedType(), 0) + " " + p);
        }

        Type strings = field(Fields.class, "strings"), deep = field(Fields.class, "deep");
        o.p("equal to our own", strings.equals(with(null, List.class, String.class)) + " " + with(null, List.class, String.class).equals(strings) + " " + (strings.hashCode() == with(null, List.class, String.class).hashCode()) + " " + strings.equals(with(null, List.class, Integer.class)) + " " + strings.equals(with(null, Collection.class, String.class)) + " " + strings.equals(List.class));
        o.p("equal, deeper", deep.equals(with(null, Map.class, String.class, with(null, Map.class, Integer.class, with(null, List.class, Long.class)))) + " " + (deep.hashCode() == with(null, Map.class, String.class, with(null, Map.class, Integer.class, with(null, List.class, Long.class))).hashCode()));
        o.p("equal, with an owner", field(Fields.class, "entry").equals(with(Map.class, Map.Entry.class, String.class, Integer.class)) + " " + field(Fields.class, "entry").equals(with(null, Map.Entry.class, String.class, Integer.class)));
        o.p("equal each time", strings.equals(field(Fields.class, "strings")) + " " + field(Fields.class, "mixed").equals(field(Fields.class, "mixed")) + " " + field(Fields.class, "array").equals(field(Fields.class, "array")) + " " + field(Fields.class, "producer").equals(field(Fields.class, "consumer")) + " " + (field(Fields.class, "mixed").hashCode() == field(Fields.class, "mixed").hashCode()));
        o.p("variables", Box.class.getTypeParameters()[0].equals(field(Box.class, "value")) + " " + Box.class.getTypeParameters()[0].equals(Loop.class.getTypeParameters()[0]) + " " + (Box.class.getTypeParameters()[0].hashCode() == (Box.class.hashCode() ^ "T".hashCode())) + " " + (field(Box.class, "value").hashCode() == Box.class.getTypeParameters()[0].hashCode()) + " " + Two.class.getTypeParameters()[0].equals(Two.class.getTypeParameters()[1]));
        Method m = Generics.class.getDeclaredMethod("sort", List.class);
        o.p("variable of a method", m.getTypeParameters()[0].getGenericDeclaration().equals(m) + " " + m.getTypeParameters()[0].equals(((ParameterizedType) m.getGenericParameterTypes()[0]).getActualTypeArguments()[0]));
        o.p("bounds of itself", ((ParameterizedType) Loop.class.getTypeParameters()[0].getBounds()[0]).getActualTypeArguments()[0].equals(Loop.class.getTypeParameters()[0]));
        o.p("arguments are a copy", ((ParameterizedType) strings).getActualTypeArguments() != ((ParameterizedType) strings).getActualTypeArguments());
        e(o, "changing the copy", () -> { ((ParameterizedType) strings).getActualTypeArguments()[0] = null; return strings; });
        o.p("token", show(new Token<List<Map<String, int[]>>>() {}.type, 0));
        o.p("token of a class", show(new Token<String>() {}.type, 0) + show(new Token<String[]>() {}.type, 0) + show(new Token<List<String>[]>() {}.type, 0));
        o.p("in a map", new HashMap<Type, String>(Map.of(with(null, List.class, String.class), "found")).get(strings));
        for (Class<?> c : new Class<?>[] {List.class, Map.class, Set.class, Collection.class, ArrayList.class, LinkedList.class, HashMap.class, LinkedHashMap.class, TreeMap.class, HashSet.class, LinkedHashSet.class, TreeSet.class, Map.Entry.class, Iterable.class, Iterator.class, Comparable.class, Comparator.class, Queue.class, Deque.class, ArrayDeque.class, PriorityQueue.class, SortedMap.class, SortedSet.class, NavigableMap.class, NavigableSet.class,
            Callable.class, Future.class, CompletableFuture.class, FutureTask.class, ConcurrentHashMap.class, ConcurrentMap.class, CopyOnWriteArrayList.class, LinkedBlockingQueue.class, BlockingQueue.class, Optional.class, Class.class, Enum.class, ThreadLocal.class, AbstractList.class, AbstractMap.class, AbstractCollection.class, AbstractSet.class, AbstractQueue.class, EnumMap.class,
            Function.class, BiFunction.class, Supplier.class, Consumer.class, Predicate.class, UnaryOperator.class, BinaryOperator.class, IntFunction.class, java.lang.ref.WeakReference.class, java.lang.ref.Reference.class, java.util.concurrent.atomic.AtomicReference.class, java.util.stream.Stream.class, java.util.stream.Collector.class, Properties.class, WeakHashMap.class, Constructor.class, TypeVariable.class}) {
            StringBuilder b = new StringBuilder();
            for (TypeVariable<?> v : c.getTypeParameters()) b.append(v).append(Arrays.toString(v.getBounds())).append(' ');
            o.p("platform " + c.getSimpleName(), b);
        }
        for (Class<?> c : new Class<?>[] {List.class, Set.class, Collection.class, ArrayList.class, HashMap.class, LinkedHashMap.class, TreeMap.class, HashSet.class, LinkedHashSet.class, Map.Entry.class, Iterable.class, Queue.class, ArrayDeque.class, PriorityQueue.class, SortedMap.class, NavigableMap.class, NavigableSet.class, Future.class, CompletableFuture.class, FutureTask.class, ConcurrentHashMap.class,
            ConcurrentMap.class, CopyOnWriteArrayList.class, PriorityBlockingQueue.class, BlockingQueue.class, AbstractList.class, AbstractMap.class, AbstractCollection.class, AbstractSet.class, AbstractQueue.class, EnumMap.class, UnaryOperator.class, BinaryOperator.class, java.lang.ref.WeakReference.class, java.util.stream.Stream.class, WeakHashMap.class, Exception.class})
            o.p("platform " + c.getSimpleName() + " above", plain(c.getGenericSuperclass() + " " + new TreeSet<>(Arrays.asList(plain(list(c.getGenericInterfaces(), 4)).replace("[", "").replace("]", "").split(", ")))));
        o.p("platform methods", List.class.getMethod("get", int.class).getGenericReturnType() + " " + Map.class.getMethod("put", Object.class, Object.class).toGenericString() + " " + Callable.class.getMethod("call").toGenericString() + " " + Collection.class.getMethod("addAll", Collection.class).toGenericString() + " " + Map.class.getMethod("entrySet").getGenericReturnType());
    }
}
