package same;

import java.lang.annotation.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.*;

/** What libraries for JSON and HTTP build on reflection, in small: objects by their fields, types through generic superclasses, calls through annotated interfaces. */
class GsonLike {
    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.FIELD, ElementType.PARAMETER}) @interface Name { String value(); String[] also() default {}; }
    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.FIELD) @interface With { Class<? extends Codec<?>> value(); }
    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD) @interface Get { String value(); String[] headers() default {}; }
    interface Codec<T> { String write(T x); T read(String s); }

    // ---- types ----
    static final class Param implements ParameterizedType {
        final Type owner, raw; final Type[] args;
        Param(Type owner, Type raw, Type... args) { this.owner = owner; this.raw = raw; this.args = args; }
        public Type[] getActualTypeArguments() { return args.clone(); } public Type getRawType() { return raw; } public Type getOwnerType() { return owner; }
        @Override public boolean equals(Object o) { return o instanceof ParameterizedType && raw.equals(((ParameterizedType) o).getRawType()) && Objects.equals(owner, ((ParameterizedType) o).getOwnerType()) && Arrays.equals(args, ((ParameterizedType) o).getActualTypeArguments()); }
        @Override public int hashCode() { return Arrays.hashCode(args) ^ raw.hashCode() ^ Objects.hashCode(owner); }
    }
    static Class<?> raw(Type t) {
        if (t instanceof Class) return (Class<?>) t;
        if (t instanceof ParameterizedType) return (Class<?>) ((ParameterizedType) t).getRawType();
        if (t instanceof GenericArrayType) return Array.newInstance(raw(((GenericArrayType) t).getGenericComponentType()), 0).getClass();
        if (t instanceof WildcardType) return raw(((WildcardType) t).getUpperBounds()[0]);
        return raw(((TypeVariable<?>) t).getBounds()[0]);
    }
    /** The type `of` seen from `t`: ArrayList<String> as Collection is Collection<String>. */
    static Type as(Type t, Class<?> of) {
        Class<?> r = raw(t);
        if (r == of) return t;
        List<Type> up = new ArrayList<>(Arrays.asList(r.getGenericInterfaces()));
        if (r.getGenericSuperclass() != null) up.add(r.getGenericSuperclass());
        for (Type u : up) if (of.isAssignableFrom(raw(u))) return as(bind(t, u), of);
        return of;
    }
    /** `t` with the type variables replaced by what `context` says. */
    static Type bind(Type context, Type t) {
        if (t instanceof TypeVariable) {
            GenericDeclaration d = ((TypeVariable<?>) t).getGenericDeclaration();
            if (!(d instanceof Class)) return t;
            Type seen = as(context, (Class<?>) d);
            if (!(seen instanceof ParameterizedType)) return t;
            return ((ParameterizedType) seen).getActualTypeArguments()[Arrays.asList(d.getTypeParameters()).indexOf(t)];
        }
        if (t instanceof ParameterizedType) { ParameterizedType p = (ParameterizedType) t; Type[] a = p.getActualTypeArguments(); for (int i = 0; i < a.length; i++) a[i] = bind(context, a[i]); return new Param(p.getOwnerType(), p.getRawType(), a); }
        if (t instanceof GenericArrayType) { Type of = bind(context, ((GenericArrayType) t).getGenericComponentType()); return (GenericArrayType) () -> of; }
        if (t instanceof WildcardType) return bind(context, ((WildcardType) t).getUpperBounds()[0]);
        return t;
    }

    // ---- objects ----
    static String name(Field f) { Name n = f.getAnnotation(Name.class); return n == null ? f.getName() : n.value(); }
    static List<Field> fields(Class<?> c) {
        List<Field> v = new ArrayList<>();
        for (; c != Object.class && c != null; c = c.getSuperclass()) for (Field f : c.getDeclaredFields()) if (!f.isSynthetic() && !Modifier.isStatic(f.getModifiers()) && !Modifier.isTransient(f.getModifiers())) { f.setAccessible(true); v.add(f); }
        v.sort(Comparator.comparing(GsonLike::name));
        return v;
    }
    static String write(Object x) throws Exception {
        if (x == null || x instanceof Number || x instanceof Boolean) return String.valueOf(x);
        if (x instanceof CharSequence || x instanceof Character) return "'" + x + "'";
        if (x instanceof Enum) { Name n = x.getClass().isEnum() ? x.getClass().getField(((Enum<?>) x).name()).getAnnotation(Name.class) : null; return "'" + (n == null ? ((Enum<?>) x).name() : n.value()) + "'"; }
        StringBuilder b = new StringBuilder();
        if (x.getClass().isArray()) { for (int i = 0; i < Array.getLength(x); i++) b.append(i == 0 ? "" : ",").append(write(Array.get(x, i))); return "[" + b + "]"; }
        if (x instanceof Collection) { for (Object y : (Collection<?>) x) b.append(b.length() == 0 ? "" : ",").append(write(y)); return "[" + b + "]"; }
        if (x instanceof Map) { for (Map.Entry<?, ?> e : ((Map<?, ?>) x).entrySet()) b.append(b.length() == 0 ? "" : ",").append(e.getKey()).append(':').append(write(e.getValue())); return "{" + b + "}"; }
        for (Field f : fields(x.getClass())) { Object v = f.get(x); if (v == null) continue; With w = f.getAnnotation(With.class); b.append(b.length() == 0 ? "" : ",").append(name(f)).append(':').append(w == null ? write(v) : codec(w).write(v)); }
        return "{" + b + "}";
    }
    @SuppressWarnings("unchecked") static Codec<Object> codec(With w) throws Exception { Constructor<? extends Codec<?>> c = w.value().getDeclaredConstructor(); c.setAccessible(true); return (Codec<Object>) c.newInstance(); }
    /** Reads what `write` has written. */
    static class Reader {
        final String s; int at;
        Reader(String s) { this.s = s; }
        boolean next(char c) { if (at < s.length() && s.charAt(at) == c) { at++; return true; } return false; }
        String until(String ends) { int from = at; while (at < s.length() && ends.indexOf(s.charAt(at)) < 0) at++; return s.substring(from, at); }
        @SuppressWarnings({"unchecked", "rawtypes"}) Object read(Type t) throws Exception {
            Class<?> r = raw(t);
            if (next('[')) {
                List<Object> v = new ArrayList<>();
                Type of = r.isArray() ? t instanceof GenericArrayType ? ((GenericArrayType) t).getGenericComponentType() : r.getComponentType() : r == Object.class ? Object.class : bind(t, ((ParameterizedType) as(t, Collection.class)).getActualTypeArguments()[0]);
                while (!next(']')) { v.add(read(of)); next(','); }
                if (r.isArray()) { Object a = Array.newInstance(raw(of), v.size()); for (int i = 0; i < v.size(); i++) Array.set(a, i, v.get(i)); return a; }
                Collection c = r.isInterface() || r == Object.class ? Set.class.isAssignableFrom(r) ? new LinkedHashSet<>() : new ArrayList<>() : (Collection) r.getDeclaredConstructor().newInstance();
                c.addAll(v);
                return c;
            }
            if (next('{')) {
                if (Map.class.isAssignableFrom(r) || r == Object.class) {
                    Type[] kv = r == Object.class ? new Type[] {String.class, Object.class} : ((ParameterizedType) as(t, Map.class)).getActualTypeArguments();
                    Map m = r.isInterface() || r == Object.class ? new LinkedHashMap<>() : (Map) r.getDeclaredConstructor().newInstance();
                    while (!next('}')) { Object k = value(until(":"), raw(kv[0])); at++; m.put(k, read(kv[1])); next(','); }
                    return m;
                }
                Object x = make(r);
                Map<String, Field> all = new HashMap<>();
                for (Field f : fields(r)) { all.put(name(f), f); Name n = f.getAnnotation(Name.class); if (n != null) for (String a : n.also()) all.put(a, f); }
                while (!next('}')) { Field f = all.get(until(":")); at++; if (f == null) read(Object.class); else { With w = f.getAnnotation(With.class); if (w != null) { at++; f.set(x, codec(w).read(until("'"))); at++; } else { Object v = read(bind(t, f.getGenericType())); if (v != null || !f.getType().isPrimitive()) f.set(x, v); } } next(','); }
                return x;
            }
            if (next('\'')) { String v = until("'"); at++; return value(v, r); }
            String v = until(",]}");
            return v.equals("null") ? null : value(v, r);
        }
    }
    static Object make(Class<?> c) throws Exception {
        try { Constructor<?> k = c.getDeclaredConstructor(); k.setAccessible(true); return k.newInstance(); }
        catch (NoSuchMethodException e) { Class<?> u = Class.forName("sun.misc.Unsafe"); Field f = u.getDeclaredField("theUnsafe"); f.setAccessible(true); return u.getMethod("allocateInstance", Class.class).invoke(f.get(null), c); }
    }
    static Object value(String v, Class<?> c) throws Exception {
        if (c == String.class || c == Object.class || c == CharSequence.class) return v;
        if (c == char.class || c == Character.class) return v.charAt(0);
        if (c.isEnum()) { for (Object e : c.getEnumConstants()) { Name n = c.getField(((Enum<?>) e).name()).getAnnotation(Name.class); if (v.equals(n == null ? ((Enum<?>) e).name() : n.value())) return e; } return null; }
        if (c.isPrimitive()) { Object box = Array.get(Array.newInstance(c, 1), 0); return box.getClass().getMethod("valueOf", String.class).invoke(null, v); }
        if (c == Number.class) return Double.valueOf(v);
        return c.getMethod("valueOf", String.class).invoke(null, v);
    }

    enum Size { @Name("s") SMALL, BIG { @Override int factor() { return 2; } }; int factor() { return 1; } }
    static class Hex implements Codec<Integer> { private Hex() {} public String write(Integer x) { return "'" + Integer.toHexString(x) + "'"; } public Integer read(String s) { return Integer.parseInt(s, 16); } }
    static class Plain { boolean a = true; byte b = -1; char c = 'x'; short d = -2; int e = 3; long f = 1L << 40; float g = 1.5f; double h = -0.25; Integer i; String j = "t"; private Size k = Size.BIG; @Name(value = "ell", also = {"l", "el"}) int l = 9; @With(Hex.class) Integer m = 255; transient int n = 5; static int o = 6; final int p; Plain() { p = 4; } }
    static class Pair<A, B> { A first; B second; Pair(A first, B second) { this.first = first; this.second = second; } }
    static class Base<T> { List<T> items; Map<String, T[]> arrays; T one; }
    static class Middle<X, Y> extends Base<Pair<X, Y>> { Y other; }
    static class Bottom extends Middle<Size, List<Integer>> { Set<? extends Number> numbers; Supplier<String> none; }
    static class Names extends ArrayList<String> {}
    static class Table extends TreeMap<Integer, Names> {}
    static class Holder { Names names; Table table; int[][] grid; List<int[]> rows; Object any; Collection<Character> letters; }

    // ---- calls ----
    interface Service {
        @Get(value = "users/{id}", headers = {"A: 1", "B: 2"}) List<Pair<String, Integer>> users(@Name("id") long id, @Name("q") String q, String other);
        @Get("none") void nothing();
        @Get("map") Map<String, Size> map(@Name("many") int... many);
        default int twice(int x) { return 2 * x; }
    }
    @SuppressWarnings("unchecked") static <T> T client(Class<T> c, List<String> log, String answer) {
        return (T) Proxy.newProxyInstance(c.getClassLoader(), new Class<?>[] {c}, (p, m, a) -> {
            if (m.getDeclaringClass() == Object.class) return m.getName().equals("toString") ? "client of " + c.getSimpleName() : m.invoke(log, a);
            Get g = m.getAnnotation(Get.class);
            if (g == null) return m.isDefault() ? 77 : null;
            String path = g.value() + Arrays.toString(g.headers());
            Annotation[][] marks = m.getParameterAnnotations();
            for (int i = 0; i < marks.length; i++) for (Annotation x : marks[i]) if (x instanceof Name) path = path.replace("{" + ((Name) x).value() + "}", write(a[i])) + " " + ((Name) x).value() + "=" + write(a[i]);
            log.add(path + " -> " + m.getGenericReturnType());
            return m.getReturnType() == void.class ? null : new Reader(answer).read(m.getGenericReturnType());
        });
    }

    static Object there(String s, Type t) throws Exception { Reader r = new Reader(s); Object x = r.read(t); if (r.at != s.length()) throw new IllegalStateException("rest"); return x; }
    static void e(Out o, String what, java.util.concurrent.Callable<?> c) { try { o.p(what, c.call()); } catch (Throwable t) { StringBuilder b = new StringBuilder("!"); for (Throwable x = t; x != null; x = x.getCause()) b.append(' ').append(x.getClass().getName()); o.p(what, b); } }

    static void run(Out o) throws Exception {
        String s = write(new Plain());
        o.p("plain", s);
        o.p("plain, there and back", write(there(s, Plain.class)).equals(s));
        Plain p = (Plain) there("{a:false,b:7,c:'y',d:8,e:-9,f:-10,g:2.5,h:1.0E10,i:11,j:null,k:'s',l:12,m:'10',n:13,o:14,p:15,q:{r:[1,2]}}", Plain.class);
        o.p("plain, read", p.a + " " + p.b + p.c + p.d + p.e + p.f + " " + p.g + " " + p.h + " " + p.i + p.j + p.k + p.l + " " + p.m + " " + p.n + Plain.o + " " + p.p);
        Type bottom = Bottom.class;
        String deep = "{arrays:{x:[{first:'s',second:[1]},null]},items:[{first:'BIG',second:[2,3]}],numbers:[1.5],one:{second:[]},other:[4]}";
        Bottom b = (Bottom) there(deep, bottom);
        o.p("types from far above", write(b) + " " + b.items.get(0).first.factor() + " " + b.items.get(0).second.get(1).getClass() + " " + b.other.get(0).getClass() + " " + b.arrays.get("x").getClass() + " " + b.arrays.get("x")[0].first + " " + b.numbers.getClass().getSimpleName() + b.numbers);
        for (Field f : fields(Bottom.class)) o.p("bound " + f.getName(), bind(bottom, f.getGenericType()) instanceof Param ? raw(bind(bottom, f.getGenericType())) + Arrays.toString(Arrays.stream(((Param) bind(bottom, f.getGenericType())).args).map(x -> x instanceof Param ? raw(x) + "<" + raw(((Param) x).args[0]) + ">" : raw(x).toString()).toArray()) : raw(bind(bottom, f.getGenericType())).toString());
        String held = "{any:{a:[b,1]},grid:[[1],[],[2,3]],letters:['x','y'],names:['n','m'],rows:[[7,8]],table:{2:['b'],10:['a','c']}}";
        Holder h = (Holder) there(held, Holder.class);
        o.p("held", write(h) + " " + h.names.getClass().getSimpleName() + h.table.lastKey().getClass() + h.table.get(10).get(1) + h.any.getClass() + h.letters.iterator().next().getClass());
        o.p("collection of", ((ParameterizedType) as(Names.class, Collection.class)).getActualTypeArguments()[0] + " " + ((ParameterizedType) as(Names.class, Iterable.class)).getActualTypeArguments()[0] + " " + Arrays.toString(((ParameterizedType) as(Table.class, Map.class)).getActualTypeArguments()) + " " + ((ParameterizedType) as(Table.class, SortedMap.class)).getActualTypeArguments()[0]);
        o.p("a type of our own", ((Pair<?, ?>) there("{first:1,second:['z']}", new Param(GsonLike.class, Pair.class, Long.class, new Param(null, List.class, String.class)))).first.getClass() + " " + new Param(GsonLike.class, Pair.class, String.class, Integer.class).equals(((ParameterizedType) Service.class.getMethod("users", long.class, String.class, String.class).getGenericReturnType()).getActualTypeArguments()[0]));
        List<String> log = new ArrayList<>();
        Service x = client(Service.class, log, "[{first:'a',second:1},{first:null,second:2}]");
        List<Pair<String, Integer>> users = x.users(5, "it's", "unseen");
        o.p("call", users.size() + users.get(0).first + (users.get(0).second + users.get(1).second) + " " + log);
        x.nothing();
        o.p("another call", client(Service.class, log, "{k:'s',l:'BIG'}").map(1, 2) + " " + log.subList(1, 3) + " " + x + " " + x.twice(3) + " " + x.equals(x));
        e(o, "wrong enum", () -> there("{k:'NOTHING'}", Plain.class) == null ? 1 : ((Plain) there("{k:'NOTHING'}", Plain.class)).k);
        e(o, "wrong number", () -> there("{e:'z'}", Plain.class));
        e(o, "object for an int", () -> there("{e:{}}", Plain.class));
        e(o, "wrong answer", () -> client(Service.class, log, "{k:'s'}").users(1, "", ""));
        long sum = 0;
        for (int i = 0; i < 300; i++) sum += write(there(deep, bottom)).length();
        o.p("again and again", sum);
    }
}
