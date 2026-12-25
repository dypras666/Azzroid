package id.azzura.test.gson;

import com.google.gson.*;
import com.google.gson.annotations.*;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.*;
import java.io.*;
import java.lang.reflect.*;
import java.math.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** What apps do with Gson. Nothing here needs Android: the same class passes on a JDK. The fields are in alphabetical order, as they are in a DEX file. */
class Json {
    enum Color { @SerializedName("r") RED, @SerializedName(value = "g", alternate = {"green", "GRUEN"}) GREEN, BLUE { @Override public String toString() { return "blue!"; } } }
    static class Address { String city; int number; String street; Address() {} Address(String street, int number, String city) { this.street = street; this.number = number; this.city = city; } }
    static class Person {
        Address address; int age; List<Person> children; Color color; private String name; Map<String, Double> scores; String[] tags;
        transient int hidden = 5; static String shared = "static";
        Person(String name, int age) { this.name = name; this.age = age; }
    }
    static class Everything {
        boolean a; byte b; char c; short d; int e; long f; float g; double h; Boolean i; Byte j; Character k; Short l; Integer m; Long n; Float o; Double p; String q; Number r; BigDecimal s; BigInteger t; Object u; int[] v; int[][] w; List<int[]> x; Integer[] y;
    }
    static class Base { int common = 1; private String secret = "base"; }
    static class Derived extends Base { String extra = "more"; }
    static class Clash extends Base { int common = 2; }
    static class Node<T> { Node<T> next; T value; Node(T value, Node<T> next) { this.value = value; this.next = next; } }
    static class Response<T> { int code; T data; List<T> more; Map<String, ? extends T> named; }
    static class People extends Response<List<Person>> {}
    static class Named { @SerializedName("the_name") String a; @SerializedName(value = "b", alternate = {"bb", "bbb"}) int b; }
    static class Visible { @Expose int both; @Expose(serialize = false) int in; int none; @Expose(deserialize = false) int out; }
    static class Versions { @Since(1.1) int newer = 1; @Until(1.1) int older = 3; int plain = 2; }
    static class Naming { int aURL = 1; int camelCaseName = 2; int _under = 3; }
    @JsonAdapter(PointAdapter.class) static class Point { final int x, y; Point(int x, int y) { this.x = x; this.y = y; } @Override public boolean equals(Object o) { return o instanceof Point && ((Point) o).x == x && ((Point) o).y == y; } @Override public int hashCode() { return x * 31 + y; } }
    static class PointAdapter extends TypeAdapter<Point> {
        @Override public void write(JsonWriter w, Point p) throws IOException { if (p == null) w.nullValue(); else w.value(p.x + ";" + p.y); }
        @Override public Point read(JsonReader r) throws IOException { if (r.peek() == JsonToken.NULL) { r.nextNull(); return null; } String[] s = r.nextString().split(";"); return new Point(Integer.parseInt(s[0]), Integer.parseInt(s[1])); }
    }
    static class Shape { @JsonAdapter(Hex.class) int color; Point corner; }
    static class Hex implements JsonSerializer<Integer>, JsonDeserializer<Integer> {
        public JsonElement serialize(Integer v, Type t, JsonSerializationContext c) { return new JsonPrimitive("#" + Integer.toHexString(v)); }
        public Integer deserialize(JsonElement e, Type t, JsonDeserializationContext c) { return Integer.parseInt(e.getAsString().substring(1), 16); }
    }
    static class Collections2 { ArrayDeque<Integer> deque; LinkedHashSet<String> hashed; LinkedList<Integer> linked; Queue<Integer> queue; Set<Color> set; SortedMap<String, Integer> sorted; TreeSet<String> tree; ConcurrentMap<String, Integer> together; EnumMap<Color, Integer> byColor; Collection<Long> any; }
    static class NoArgs { int kept = 7; String text = "initial"; private NoArgs() { kept = 8; } }
    static class Throws { int x; Throws() { throw new IllegalStateException("no " + "way"); } }
    interface Face { int x(); }
    abstract static class Half { int x; }
    static class Loop { Loop me; }
    static class Animal { String name; } static class Dog extends Animal { boolean barks = true; } static class Zoo { List<Animal> all = new ArrayList<>(); Animal star; Object thing; }
    class Inner { int inside = 3; }

    static void run(Checks c) {
        c.part("simple", () -> simple(c)); c.part("objects", () -> objects(c)); c.part("types", () -> types(c)); c.part("names", () -> names(c)); c.part("adapters", () -> adapters(c));
        c.part("numbers", () -> numbers(c)); c.part("tree", () -> tree(c)); c.part("errors", () -> errors(c)); c.part("streaming", () -> streaming(c)); c.part("making", () -> making(c)); c.part("others", () -> others(c)); c.part("many", () -> many(c));
    }

    static void simple(Checks c) {
        Gson g = new Gson();
        c.eq("int", "1", g.toJson(1)); c.eq("text", "\"a\\\"b\\\\\\n\\u003c\\u0027\\u2028\u00e9\"", g.toJson("a\"b\\\n<'\u2028\u00e9")); c.eq("null", "null", g.toJson(null)); c.eq("char", "\"x\"", g.toJson('x')); c.eq("double", "1.0", g.toJson(1.0)); c.eq("long", "9007199254740993", g.toJson(9007199254740993L));
        c.eq("plain html", "\"<&>\"", new GsonBuilder().disableHtmlEscaping().create().toJson("<&>"));
        c.eq("array", "[1,2,3]", g.toJson(new int[] {1, 2, 3})); c.eq("texts", "[\"a\",null,\"\"]", g.toJson(new String[] {"a", null, ""})); c.eq("nested array", "[[1],[],[2,3]]", g.toJson(new int[][] {{1}, {}, {2, 3}}));
        c.eq("list", "[1,\"x\",null,true,[2.5]]", g.toJson(Arrays.asList(1, "x", null, true, Collections.singletonList(2.5)))); c.eq("map", "{\"1\":\"a\",\"2\":\"b\"}", g.toJson(new TreeMap<>(Map.of(1, "a", 2, "b"))));
        c.eq("read int", 5, g.fromJson("5", int.class)); c.eq("read Integer", 5, g.fromJson(" 5 ", Integer.class)); c.eq("read text", "a\n\u00e9\ud83d\ude00/", g.fromJson("\"a\\n\\u00e9\\ud83d\\ude00\\/\"", String.class)); c.eq("read true", true, g.fromJson("true", Boolean.class)); c.eq("read null", null, g.fromJson("null", Person.class)); c.eq("read nothing", null, g.fromJson("", Person.class));
        c.eq("read array", "[1, 2, 3]", Arrays.toString(g.fromJson("[1,2,3]", int[].class))); c.eq("read deep", "[[1], [2, 3]]", Arrays.deepToString(g.fromJson("[[1],[2,3]]", int[][].class))); c.eq("read texts", "[a, null]", Arrays.toString(g.fromJson("[\"a\",null]", String[].class)));
        c.eq("read object", "{a=1.0, b=[true, null, x], c={d=2.5}}", g.fromJson("{\"a\":1,\"b\":[true,null,\"x\"],\"c\":{\"d\":2.5}}", Object.class).toString()); c.eq("read list", ArrayList.class, g.fromJson("[]", Object.class).getClass());
        c.eq("color", "[\"r\",\"g\",\"BLUE\"]", g.toJson(Color.values())); c.eq("read color", "[RED, GREEN, GREEN, blue!, null]", Arrays.toString(g.fromJson("[\"r\",\"g\",\"GRUEN\",\"BLUE\",\"PINK\"]", Color[].class)));
    }

    static void objects(Checks c) {
        Gson g = new Gson();
        Person p = new Person("Ana", 30);
        c.eq("few fields", "{\"age\":30,\"name\":\"Ana\"}", g.toJson(p));
        p.address = new Address("Jalan \"A\"", 5, "Metro"); p.color = Color.GREEN; p.tags = new String[] {"x", "y"}; p.scores = new LinkedHashMap<>(); p.scores.put("math", 1.5); p.scores.put("art", null); p.children = Arrays.asList(new Person("Budi", 3), null);
        String all = "{\"address\":{\"city\":\"Metro\",\"number\":5,\"street\":\"Jalan \\\"A\\\"\"},\"age\":30,\"children\":[{\"age\":3,\"name\":\"Budi\"},null],\"color\":\"g\",\"name\":\"Ana\",\"scores\":{\"math\":1.5},\"tags\":[\"x\",\"y\"]}";
        c.eq("many fields", all, g.toJson(p));
        Person q = g.fromJson(all, Person.class);
        c.eq("there and back", all, g.toJson(q)); c.eq("read", "Ana 30 Metro 5 GREEN y Budi null 1.5", q.name + " " + q.age + " " + q.address.city + " " + q.address.number + " " + q.color + " " + q.tags[1] + " " + q.children.get(0).name + " " + q.children.get(1) + " " + q.scores.get("math"));
        c.eq("transient of an object without constructor", 0, q.hidden); c.eq("class of a list", ArrayList.class, q.children.getClass()); c.eq("class of a map", "LinkedTreeMap", q.scores.getClass().getSimpleName());
        c.eq("nulls", "{\"address\":null,\"age\":1,\"children\":null,\"color\":null,\"name\":null,\"scores\":null,\"tags\":null}", new GsonBuilder().serializeNulls().create().toJson(new Person(null, 1)));
        c.eq("inherited", "{\"extra\":\"more\",\"common\":1,\"secret\":\"base\"}", g.toJson(new Derived()));
        Derived d = g.fromJson("{\"common\":9,\"secret\":\"s\",\"extra\":null,\"unknown\":[{}]}", Derived.class); c.eq("read inherited", "9 s null", d.common + " " + ((Base) d).secret + " " + d.extra);
        c.fails("two of one name", "IllegalArgumentException: Class " + Clash.class.getName() + " declares multiple JSON fields named 'common'; conflict is caused by fields " + Clash.class.getName() + "#common and " + Base.class.getName() + "#common", () -> g.toJson(new Clash()));
        Everything e = g.fromJson("{\"a\":true,\"b\":-1,\"c\":\"z\",\"d\":-300,\"e\":7,\"f\":1234567890123,\"g\":1.5,\"h\":-2.25e10,\"i\":false,\"j\":5,\"k\":\"\\u20ac\",\"l\":6,\"m\":7,\"n\":8,\"o\":9.5,\"p\":10.5,\"q\":\"q\",\"r\":11.25,\"s\":123456789012345678901234567890.5,\"t\":123456789012345678901234567890,\"u\":{\"x\":1},\"v\":[1,2],\"w\":[[3],[]],\"x\":[[4,5]],\"y\":[6,null]}", Everything.class);
        c.eq("every type", "{\"a\":true,\"b\":-1,\"c\":\"z\",\"d\":-300,\"e\":7,\"f\":1234567890123,\"g\":1.5,\"h\":-2.25E10,\"i\":false,\"j\":5,\"k\":\"\u20ac\",\"l\":6,\"m\":7,\"n\":8,\"o\":9.5,\"p\":10.5,\"q\":\"q\",\"r\":11.25,\"s\":123456789012345678901234567890.5,\"t\":123456789012345678901234567890,\"u\":{\"x\":1.0},\"v\":[1,2],\"w\":[[3],[]],\"x\":[[4,5]],\"y\":[6,null]}", g.toJson(e));
        c.eq("types of them", "Integer LazilyParsedNumber LinkedTreeMap", e.y[0].getClass().getSimpleName() + " " + e.r.getClass().getSimpleName() + " " + e.u.getClass().getSimpleName());
        Zoo z = new Zoo(); Dog rex = new Dog(); rex.name = "Rex"; z.star = rex; z.all.add(rex); z.thing = rex;
        c.eq("runtime types", "{\"all\":[{\"barks\":true,\"name\":\"Rex\"}],\"star\":{\"barks\":true,\"name\":\"Rex\"},\"thing\":{\"barks\":true,\"name\":\"Rex\"}}", g.toJson(z));
        c.eq("as its superclass", "{\"name\":\"Rex\"}", g.toJson(rex, Animal.class));
        c.eq("anonymous", "null", g.toJson(new Object() { int x = 1; })); class Local { int x = 1; } c.eq("local", "null", g.toJson(new Local())); c.eq("inner", "{\"inside\":3}", g.toJson(new Json().new Inner())); c.eq("no inner", "null", new GsonBuilder().disableInnerClassSerialization().create().toJson(new Json().new Inner()));
        Collections2 x = g.fromJson("{\"any\":[1],\"byColor\":{\"r\":1,\"BLUE\":2},\"deque\":[1,2],\"hashed\":[\"b\",\"a\",\"b\"],\"linked\":[3],\"queue\":[4],\"set\":[\"r\",\"g\"],\"sorted\":{\"b\":1,\"a\":2},\"together\":{\"k\":5},\"tree\":[\"z\",\"y\"]}", Collections2.class);
        c.eq("collections", "[1] {RED=1, blue!=2} [1, 2] [b, a] [3] [4] [RED, GREEN] {a=2, b=1} {k=5} [y, z]", x.any + " " + x.byColor + " " + x.deque + " " + x.hashed + " " + x.linked + " " + x.queue + " " + x.set + " " + x.sorted + " " + x.together + " " + x.tree);
        c.eq("classes of them", "ArrayList EnumMap ArrayDeque LinkedHashSet LinkedList ArrayDeque LinkedHashSet TreeMap ConcurrentHashMap TreeSet", names(x.any, x.byColor, x.deque, x.hashed, x.linked, x.queue, x.set, x.sorted, x.together, x.tree)); c.eq("elements of them", "Long Integer String", names(x.any.iterator().next(), x.deque.peek(), x.tree.first()));
        c.eq("long in the wrong list", true, x.any.contains(1L));
    }
    static String names(Object... all) { StringBuilder b = new StringBuilder(); for (Object x : all) b.append(b.length() == 0 ? "" : " ").append(x.getClass().getSimpleName()); return b.toString(); }

    static void types(Checks c) throws Exception {
        Gson g = new Gson();
        List<Person> l = g.fromJson("[{\"name\":\"A\",\"age\":1},{\"name\":\"B\"}]", new TypeToken<List<Person>>() {}.getType()); c.eq("list of objects", "A1B0", l.get(0).name + l.get(0).age + l.get(1).name + l.get(1).age);
        Map<String, List<Person>> m = g.fromJson("{\"x\":[{\"name\":\"C\"}],\"y\":[]}", new TypeToken<Map<String, List<Person>>>() {}.getType()); c.eq("map of lists", "C [x, y]", m.get("x").get(0).name + " " + m.keySet());
        Map<Integer, Color> n = g.fromJson("{\"3\":\"g\",\"1\":\"r\"}", new TypeToken<TreeMap<Integer, Color>>() {}); c.eq("numbers as keys", "{1=RED, 3=GREEN}", n.toString()); c.eq("class of the key", Integer.class, n.keySet().iterator().next().getClass());
        c.fails("a key twice", "JsonSyntaxException: duplicate key: a", () -> g.fromJson("{\"a\":1,\"a\":2}", new TypeToken<Map<String, Integer>>() {}));
        c.eq("complex keys", "[[{\"city\":\"x\",\"number\":0},1]]", new GsonBuilder().enableComplexMapKeySerialization().create().toJson(Map.of(new Address(null, 0, "x"), 1)));
        Response<Person> r = g.fromJson("{\"code\":200,\"data\":{\"name\":\"D\"},\"more\":[{\"name\":\"E\"}],\"named\":{\"f\":{\"name\":\"F\"}}}", new TypeToken<Response<Person>>() {}.getType()); c.eq("generic class", "200 D E F", r.code + " " + r.data.name + " " + r.more.get(0).name + " " + ((Person) r.named.get("f")).name);
        Response<List<Integer>> s = g.fromJson("{\"data\":[1,2],\"more\":[[3]]}", TypeToken.getParameterized(Response.class, TypeToken.getParameterized(List.class, Integer.class).getType()).getType()); c.eq("made type", "3 3", s.data.get(0) + s.data.get(1) + " " + s.more.get(0).get(0));
        People p = g.fromJson("{\"data\":[{\"name\":\"G\"}],\"more\":[[{\"name\":\"H\"}]]}", People.class); c.eq("type of the superclass", "G H", p.data.get(0).name + " " + p.more.get(0).get(0).name);
        Node<String> node = g.fromJson("{\"value\":\"a\",\"next\":{\"value\":\"b\"}}", new TypeToken<Node<String>>() {}.getType()); c.eq("recursive type", "ab" + null, node.value + node.next.value + node.next.next); c.eq("write recursive", "{\"next\":{\"value\":2},\"value\":1}", g.toJson(new Node<>(1, new Node<>(2, null))));
        List<String>[] arrays = g.fromJson("[[\"a\"],[\"b\",\"c\"]]", new TypeToken<List<String>[]>() {}.getType()); c.eq("array of lists", "[[a], [b, c]]", Arrays.toString(arrays));
        c.eq("text of types", "java.util.Map<java.lang.String, java.util.List<" + Person.class.getName() + ">>", new TypeToken<Map<String, List<Person>>>() {}.toString()); c.eq("equal types", true, new TypeToken<List<Person>>() {}.equals(TypeToken.getParameterized(List.class, Person.class))); c.eq("equal hashes", new TypeToken<List<String>>() {}.hashCode(), TypeToken.getParameterized(List.class, String.class).hashCode());
        c.eq("raw", List.class, new TypeToken<List<Person>>() {}.getRawType()); c.eq("array type", String[].class, TypeToken.getArray(String.class).getRawType());
        c.eq("wildcard", "java.util.List<? extends java.lang.Number>", new TypeToken<List<? extends Number>>() {}.toString()); List<? extends Number> w = g.fromJson("[1,2.5]", new TypeToken<List<? extends Number>>() {}.getType()); c.eq("read wildcard", "[1, 2.5]", w.toString());
        c.fails("token without a type", "IllegalStateException: TypeToken must be created with a type argument: new TypeToken<...>() {}; When using code shrinkers (ProGuard, R8, ...) make sure that generic signatures are preserved.", () -> new TypeToken() {});
        c.fails("too few arguments", "IllegalArgumentException: java.util.Map requires 2 type arguments, but got 1", () -> TypeToken.getParameterized(Map.class, String.class));
        c.fails("argument out of bounds", "IllegalArgumentException: Type argument class java.lang.String does not satisfy bounds for type variable E declared by " + EnumSet.class, () -> TypeToken.getParameterized(EnumSet.class, String.class));
        c.eq("raw list", "[1.0, {a=b}]", g.fromJson("[1,{\"a\":\"b\"}]", List.class).toString());
    }

    static void names(Checks c) {
        Gson g = new Gson();
        Named n = g.fromJson("{\"the_name\":\"x\",\"bbb\":4}", Named.class); c.eq("names", "x4", n.a + n.b); c.eq("write names", "{\"the_name\":\"x\",\"b\":4}", g.toJson(n));
        Visible v = new Visible(); v.both = 1; v.in = 2; v.none = 3; v.out = 4; Gson e = new GsonBuilder().excludeFieldsWithoutExposeAnnotation().create();
        c.eq("exposed", "{\"both\":1,\"out\":4}", e.toJson(v)); Visible u = e.fromJson("{\"both\":1,\"in\":2,\"none\":3,\"out\":4}", Visible.class); c.eq("read exposed", "1200", "" + u.both + u.in + u.none + u.out);
        c.eq("versions", "{\"older\":3,\"plain\":2}", new GsonBuilder().setVersion(1.0).create().toJson(new Versions())); c.eq("later", "{\"newer\":1,\"plain\":2}", new GsonBuilder().setVersion(1.1).create().toJson(new Versions()));
        Naming x = new Naming(); StringBuilder b = new StringBuilder(); for (FieldNamingPolicy p : FieldNamingPolicy.values()) b.append(sorted(new GsonBuilder().setFieldNamingPolicy(p).create().toJsonTree(x))).append(' ');
        c.eq("policies", "[_under, aURL, camelCaseName] [AURL, CamelCaseName, _Under] [A U R L, Camel Case Name, _Under] [A_U_R_L, CAMEL_CASE_NAME, _UNDER] [_under, a_u_r_l, camel_case_name] [_under, a-u-r-l, camel-case-name] [_under, a.u.r.l, camel.case.name] ", b.toString());
        c.eq("own names", "{\"0AURL\":1}", new GsonBuilder().setFieldNamingStrategy(f -> f.getName().length() + "").setExclusionStrategies(new ExclusionStrategy() { public boolean shouldSkipField(FieldAttributes f) { return !f.getName().equals("aURL") || f.getDeclaringClass() != Naming.class || f.getDeclaredClass() != int.class; } public boolean shouldSkipClass(Class<?> k) { return k == String.class; } }).setFieldNamingStrategy(f -> "0" + f.getName().toUpperCase(Locale.ROOT)).create().toJson(x));
        c.eq("by modifiers", "{\"hidden\":5}", new GsonBuilder().excludeFieldsWithModifiers(Modifier.STATIC, Modifier.PRIVATE).setExclusionStrategies(new ExclusionStrategy() { public boolean shouldSkipField(FieldAttributes f) { return !f.hasModifier(Modifier.TRANSIENT); } public boolean shouldSkipClass(Class<?> k) { return false; } }).create().toJson(new Person("x", 1)));
    }
    static String sorted(JsonElement e) { return new TreeSet<>(e.getAsJsonObject().keySet()).toString(); }

    static void adapters(Checks c) {
        Gson g = new Gson();
        Shape s = g.fromJson("{\"color\":\"#ff00\",\"corner\":\"3;4\"}", Shape.class); c.eq("JsonAdapter", "65280 3 4", s.color + " " + s.corner.x + " " + s.corner.y); c.eq("write JsonAdapter", "{\"color\":\"#ff00\",\"corner\":\"3;4\"}", g.toJson(s));
        Gson h = new GsonBuilder().registerTypeAdapter(Address.class, (JsonSerializer<Address>) (a, t, x) -> new JsonPrimitive(a.city)).registerTypeAdapter(Address.class, (JsonDeserializer<Address>) (e, t, x) -> new Address("?", 1, e.getAsString())).create();
        Person p = new Person("I", 1); p.address = new Address("a", 2, "Metro"); c.eq("serializer", "{\"address\":\"Metro\",\"age\":1,\"name\":\"I\"}", h.toJson(p)); c.eq("deserializer", "Kotabumi1", h.fromJson("{\"address\":\"Kotabumi\"}", Person.class).address.city + h.fromJson("{\"address\":\"Kotabumi\"}", Person.class).address.number);
        c.eq("instance creator", 77, new GsonBuilder().registerTypeAdapter(Person.class, (InstanceCreator<Person>) t -> new Person("made", 77)).create().fromJson("{}", Person.class).age);
        c.eq("hierarchy", "{\"star\":\"Dog Rex\"}", new GsonBuilder().registerTypeHierarchyAdapter(Animal.class, (JsonSerializer<Animal>) (a, t, x) -> new JsonPrimitive(a.getClass().getSimpleName() + " " + a.name)).create().toJson(zoo()));
        List<String> seen = new ArrayList<>();
        Gson f = new GsonBuilder().registerTypeAdapterFactory(new TypeAdapterFactory() {
            public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
                if (type.getRawType() != Address.class) return null;
                TypeAdapter<T> next = gson.getDelegateAdapter(this, type);
                return new TypeAdapter<T>() {
                    @Override public void write(JsonWriter out, T v) throws IOException { seen.add("w"); next.write(out, v); }
                    @Override public T read(JsonReader in) throws IOException { seen.add("r"); return next.read(in); }
                };
            }
        }).create();
        c.eq("factory", "{\"address\":{\"city\":\"Metro\",\"number\":2,\"street\":\"a\"},\"age\":1,\"name\":\"I\"}", f.toJson(p)); f.fromJson("{\"address\":{}}", Person.class); f.fromJson("[{}]", Address[].class); c.eq("factory asked", "[w, r, r]", seen.toString());
        c.eq("null safe", "[null,\"1;2\"]", new GsonBuilder().registerTypeAdapter(Point.class, new PointAdapter().nullSafe()).create().toJson(new Point[] {null, new Point(1, 2)}));
        Gson dates = new GsonBuilder().setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ").create(); Date d = new Date(1700000000123L); c.eq("date", d, dates.fromJson(dates.toJson(d), Date.class)); c.eq("read date", 0L, dates.fromJson("\"1970-01-01T07:00:00.000+0700\"", Date.class).getTime()); c.eq("ISO date", 1700000000000L, g.fromJson("\"2023-11-14T22:13:20Z\"", Date.class).getTime()); c.eq("ISO date with a zone", 1700000000123L, g.fromJson("\"2023-11-15T05:13:20.123+07:00\"", Date.class).getTime());
        c.eq("context", "[{\"city\":\"q\",\"number\":1}]", new GsonBuilder().registerTypeAdapter(Zoo.class, (JsonSerializer<Zoo>) (z, t, x) -> { JsonArray a = new JsonArray(); a.add(x.serialize(new Address(null, 1, "q"))); return a; }).create().toJson(new Zoo()));
    }
    static Zoo zoo() { Zoo z = new Zoo(); Dog d = new Dog(); d.name = "Rex"; z.star = d; z.all = null; return z; }

    static void numbers(Checks c) {
        Gson g = new Gson();
        c.eq("big", "123456789012345678901234567890", g.fromJson("123456789012345678901234567890", BigInteger.class).toString()); c.eq("exact", "0.10000000000000000000000000001", g.fromJson("0.10000000000000000000000000001", BigDecimal.class).toString()); c.eq("number", "1e3", g.fromJson("1e3", Number.class).toString()); c.eq("number as int", 12, g.fromJson("12", Number.class).intValue());
        c.eq("long limits", Long.MIN_VALUE, g.fromJson("-9223372036854775808", long.class)); c.eq("double", 1.7976931348623157E308, g.fromJson("1.7976931348623157E308", double.class)); c.eq("smallest", 4.9E-324, g.fromJson("4.9E-324", double.class)); c.eq("float", 3.4028235E38f, g.fromJson("3.4028235E38", float.class)); c.eq("number in text", 42, g.fromJson("\"42\"", int.class)); c.eq("whole double", 1, g.fromJson("1.0", int.class));
        c.fails("too large", "JsonSyntaxException: java.lang.NumberFormatException: Expected an int but was 2147483648 at line 1 column 11 path $", () -> g.fromJson("2147483648", int.class)); c.fails("not whole", "JsonSyntaxException: java.lang.NumberFormatException: Expected an int but was 1.5 at line 1 column 4 path $", () -> g.fromJson("1.5", int.class)); c.fails("a byte too large", "JsonSyntaxException: Lossy conversion from 300 to byte; at path $", () -> g.fromJson("300", byte.class));
        c.fails("NaN", "IllegalArgumentException: NaN is not a valid double value as per JSON specification. To override this behavior, use GsonBuilder.serializeSpecialFloatingPointValues() method.", () -> g.toJson(Double.NaN)); c.eq("special", "[NaN,-Infinity]", new GsonBuilder().serializeSpecialFloatingPointValues().create().toJson(new double[] {Double.NaN, Double.NEGATIVE_INFINITY}));
        c.eq("longs as text", "{\"a\":\"5\"}", new GsonBuilder().setLongSerializationPolicy(LongSerializationPolicy.STRING).create().toJson(Map.of("a", 5L)));
        c.eq("policies", "[1.0, 1, 1, 1.5]", Arrays.asList(new Gson().fromJson("1", Object.class), new GsonBuilder().setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE).create().fromJson("1", Object.class), new GsonBuilder().setObjectToNumberStrategy(ToNumberPolicy.BIG_DECIMAL).create().fromJson("1", Object.class), new GsonBuilder().setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE).create().fromJson("1.5", Object.class)).toString());
        c.eq("doubles", "[0.1,1.0E-5,1.0E7,123456.789,-0.0]", g.toJson(new double[] {0.1, 0.00001, 1e7, 123456.789, -0.0})); c.eq("floats", "[0.1,1.0E10]", g.toJson(new float[] {0.1f, 1e10f}));
        c.eq("equal numbers", true, new JsonPrimitive(1).equals(new JsonPrimitive(1L)) && new JsonPrimitive(1.0).equals(new JsonPrimitive(1.0f)) && !new JsonPrimitive(1).equals(new JsonPrimitive(2)));
    }

    static void tree(Checks c) {
        JsonObject o = JsonParser.parseString("{\"a\":1,\"b\":[1,\"x\",null,{\"c\":false}],\"d\":null}").getAsJsonObject();
        c.eq("tree", "{\"a\":1,\"b\":[1,\"x\",null,{\"c\":false}],\"d\":null}", o.toString()); c.eq("members", "[a, b, d] 3", o.keySet() + " " + o.size()); c.eq("get", "1 x false true", o.get("a").getAsInt() + " " + o.getAsJsonArray("b").get(1).getAsString() + " " + o.getAsJsonArray("b").get(3).getAsJsonObject().get("c").getAsBoolean() + " " + o.get("d").isJsonNull()); c.eq("missing", null, o.get("zz"));
        JsonObject p = o.deepCopy(); c.eq("copy", true, p.equals(o) && p.hashCode() == o.hashCode() && p != o); p.addProperty("e", 'c'); p.remove("a"); p.add("f", new JsonArray()); p.getAsJsonArray("f").add(2.5); c.eq("changed", "{\"b\":[1,\"x\",null,{\"c\":false}],\"d\":null,\"e\":\"c\",\"f\":[2.5]}", p.toString()); c.eq("not the same", false, p.equals(o));
        Person q = new Gson().fromJson(JsonParser.parseString("{\"name\":\"T\",\"age\":4}"), Person.class); c.eq("from a tree", "T4", q.name + q.age); c.eq("to a tree", 4, new Gson().toJsonTree(q).getAsJsonObject().getAsJsonPrimitive("age").getAsInt());
        c.eq("pretty", "{\n  \"age\": 4,\n  \"children\": [\n    {\n      \"age\": 1,\n      \"name\": \"U\"\n    }\n  ],\n  \"name\": \"T\",\n  \"scores\": {},\n  \"tags\": []\n}", new GsonBuilder().setPrettyPrinting().create().toJson(pretty(q)));
        int sum = 0; for (JsonElement e : JsonParser.parseString("[1,2,3]").getAsJsonArray()) sum += e.getAsInt(); c.eq("walk", 6, sum); StringBuilder b = new StringBuilder(); for (Map.Entry<String, JsonElement> e : o.entrySet()) b.append(e.getKey()).append(e.getValue().getClass().getSimpleName()); c.eq("entries", "aJsonPrimitivebJsonArraydJsonNull", b.toString());
        c.eq("reader", "7", JsonParser.parseReader(new StringReader("7")).toString()); JsonStreamParser s = new JsonStreamParser("1 [2] {\"a\":3}"); b.setLength(0); while (s.hasNext()) b.append(s.next()).append('|'); c.eq("stream of values", "1|[2]|{\"a\":3}|", b.toString());
        c.fails("not an object", "IllegalStateException: Not a JSON Object: [1]", () -> JsonParser.parseString("[1]").getAsJsonObject()); c.fails("several", "IllegalStateException: Array must have size 1, but has size 2", () -> JsonParser.parseString("[1,2]").getAsInt());
    }
    static Person pretty(Person p) { p.children = Collections.singletonList(new Person("U", 1)); p.scores = Collections.emptyMap(); p.tags = new String[0]; return p; }

    static void errors(Checks c) {
        Gson g = new Gson();
        c.fails("text for an object", "JsonSyntaxException: java.lang.IllegalStateException: Expected BEGIN_OBJECT but was STRING at line 1 column 2 path $", () -> g.fromJson("\"x\"", Person.class)); c.fails("object for a list", "JsonSyntaxException: java.lang.IllegalStateException: Expected BEGIN_ARRAY but was BEGIN_OBJECT at line 1 column 14 path $.children", () -> g.fromJson("{\"children\":{}}", Person.class)); c.fails("text for a number", "JsonSyntaxException: java.lang.NumberFormatException: For input string: \"x\"", () -> g.fromJson("\"x\"", int.class));
        c.fails("cut off", "JsonSyntaxException: java.io.EOFException: End of input at line 1 column 9 path $.age", () -> g.fromJson("{\"age\":3", Person.class)); c.fails("no value", "JsonSyntaxException: com.google.gson.stream.MalformedJsonException: Expected value at line 1 column 8 path $.age", () -> g.fromJson("{\"age\":}", Person.class)); c.fails("rubbish", "JsonSyntaxException: com.google.gson.stream.MalformedJsonException: Unterminated object at line 1 column 11 path $.age", () -> g.fromJson("{\"age\":3 x}", Person.class));
        c.fails("rest", "JsonSyntaxException: com.google.gson.stream.MalformedJsonException: Use JsonReader.setLenient(true) to accept malformed JSON at line 1 column 5 path $", () -> g.fromJson("{} }", Person.class)); c.fails("bad escape", "JsonSyntaxException: com.google.gson.stream.MalformedJsonException: Invalid escape sequence at line 1 column 4 path $", () -> JsonParser.parseString("\"\\q\""));
        c.fails("cause", "EOFException: End of input at line 1 column 2 path $[0]", () -> { try { return g.fromJson("[", int[].class); } catch (JsonSyntaxException e) { throw e.getCause(); } });
        c.fails("from the constructor", "RuntimeException: Failed to invoke constructor '" + Throws.class.getName() + "()' with no args", () -> g.fromJson("{}", Throws.class)); c.fails("its cause", "IllegalStateException: no way", () -> { try { return g.fromJson("{}", Throws.class); } catch (RuntimeException e) { throw e.getCause(); } });
        c.fails("an interface", "JsonIOException: Interfaces can't be instantiated! Register an InstanceCreator or a TypeAdapter for this type. Interface name: " + Face.class.getName(), () -> g.fromJson("{}", Face.class)); c.fails("an abstract class", "JsonIOException: Abstract classes can't be instantiated! Register an InstanceCreator or a TypeAdapter for this type. Class name: " + Half.class.getName(), () -> g.fromJson("{}", Half.class));
        c.fails("a class", "UnsupportedOperationException: Attempted to serialize java.lang.Class: java.lang.String. Forgot to register a type adapter?", () -> g.toJson(String.class));
        Loop l = new Loop(); l.me = new Loop(); l.me.me = l; try { g.toJson(l); c.eq("loop", "an error", "nothing"); } catch (StackOverflowError e) { c.eq("loop", 1, 1); }
        c.eq("after an error", "{}", g.toJson(new Loop()));
        StringBuilder deep = new StringBuilder(); for (int i = 0; i < 300; i++) deep.append('['); for (int i = 0; i < 300; i++) deep.append(']'); c.eq("deep", deep.toString(), JsonParser.parseString(deep.toString()).toString());
    }

    static void streaming(Checks c) throws IOException {
        StringWriter s = new StringWriter(); JsonWriter w = new JsonWriter(s); w.setIndent(" "); w.beginObject().name("a").value(1).name("b").beginArray().value(true).value("x").nullValue().value(2.5).endArray().name("c").beginObject().endObject().name("d").jsonValue("[1]").endObject(); w.close();
        c.eq("writer", "{\n \"a\": 1,\n \"b\": [\n  true,\n  \"x\",\n  null,\n  2.5\n ],\n \"c\": {},\n \"d\": [1]\n}", s.toString());
        JsonReader r = new JsonReader(new StringReader("{'a':1,b:[true,\"x\",null,2.5,{}], /* note */ \"c\":\"\\t\"} // end\n")); r.setLenient(true); StringBuilder b = new StringBuilder(); r.beginObject();
        while (r.hasNext()) { String n = r.nextName(); b.append(n).append('='); if (r.peek() == JsonToken.BEGIN_ARRAY) { r.beginArray(); while (r.hasNext()) { b.append(r.peek()).append('@').append(r.getPath()).append(','); r.skipValue(); } r.endArray(); } else b.append(r.nextString()); b.append(';'); } r.endObject(); b.append(r.peek());
        c.eq("reader", "a=1;b=BOOLEAN@$.b[0],STRING@$.b[1],NULL@$.b[2],NUMBER@$.b[3],BEGIN_OBJECT@$.b[4],;c=\t;END_DOCUMENT", b.toString());
        Gson g = new Gson(); JsonReader many = g.newJsonReader(new StringReader("[{\"name\":\"1\"},{\"name\":\"2\"}]")); many.beginArray(); b.setLength(0); while (many.hasNext()) b.append(((Person) g.fromJson(many, Person.class)).name); many.endArray(); c.eq("one after the other", "12", b.toString());
        ByteArrayOutputStream out = new ByteArrayOutputStream(); try (Writer o = new OutputStreamWriter(out, "UTF-8")) { g.toJson(new Address("\u00fc\ud83d\ude00", 1, null), o); } c.eq("bytes", 30, out.size()); try (Reader i = new BufferedReader(new InputStreamReader(new ByteArrayInputStream(out.toByteArray()), "UTF-8"))) { c.eq("from bytes", "\u00fc\ud83d\ude00", g.fromJson(i, Address.class).street); }
        c.fails("two roots", "IllegalStateException: JSON must have only one top-level value.", () -> new JsonWriter(new StringWriter()).value(1).value(2)); c.fails("a name in an array", "IllegalStateException: Nesting problem.", () -> new JsonWriter(new StringWriter()).beginArray().name("x").value(1));
    }

    static void making(Checks c) {
        Gson g = new Gson();
        NoArgs n = g.fromJson("{\"text\":\"t\"}", NoArgs.class); c.eq("private constructor", "8t", n.kept + n.text);
        c.fails("no unsafe", "JsonIOException: Unable to create instance of class " + Person.class.getName() + "; usage of JDK Unsafe is disabled. Registering an InstanceCreator or a TypeAdapter for this type, adding a no-args constructor, or enabling usage of JDK Unsafe may fix this problem.", () -> new GsonBuilder().disableJdkUnsafe().create().fromJson("{}", Person.class));
        c.eq("a filter", "{\"age\":1}", new GsonBuilder().addReflectionAccessFilter(k -> ReflectionAccessFilter.FilterResult.ALLOW).create().toJson(new Person(null, 1)));
        c.eq("adapter by hand", "{\"me\":null}", g.getAdapter(Loop.class).toJson(new Loop())); c.eq("the same adapter", true, g.getAdapter(Person.class) == g.getAdapter(TypeToken.get(Person.class))); c.eq("text of gson", true, g.toString().startsWith("{serializeNulls:false,factories:["));
        Gson again = g.newBuilder().serializeNulls().create(); c.eq("new builder", "{\"me\":null}", again.toJson(new Loop()));
    }

    static void others(Checks c) throws Exception {
        Gson g = new Gson();
        UUID u = new UUID(1, 2); c.eq("UUID", u, g.fromJson(g.toJson(u), UUID.class)); c.eq("Locale", "\"en_US\"", g.toJson(Locale.US)); c.eq("read Locale", "ID", g.fromJson("\"in_ID\"", Locale.class).getCountry()); BitSet bits = new BitSet(); bits.set(1); bits.set(3); c.eq("BitSet", "[0,1,0,1]", g.toJson(bits)); c.eq("read BitSet", bits, g.fromJson("[0,1,0,true]", BitSet.class));
        c.eq("AtomicInteger", "[1,[2,3],true]", g.toJson(new Object[] {new AtomicInteger(1), new AtomicIntegerArray(new int[] {2, 3}), new AtomicBoolean(true)})); c.eq("read AtomicInteger", 5, g.fromJson("5", AtomicInteger.class).get()); c.eq("read AtomicLongArray", "[6, 7]", g.fromJson("[6,7]", AtomicLongArray.class).toString());
        c.eq("StringBuilder", "\"sb\"", g.toJson(new StringBuilder("sb"))); c.eq("read StringBuffer", "x", g.fromJson("\"x\"", StringBuffer.class).toString()); c.eq("URL", "http://a/b?c", g.fromJson("\"http://a/b?c\"", java.net.URL.class).toExternalForm()); c.eq("URI", java.net.URI.create("a:b"), g.fromJson("\"a:b\"", java.net.URI.class));
        Calendar k = new GregorianCalendar(2024, 1, 29, 12, 30, 15); c.eq("Calendar", "{\"year\":2024,\"month\":1,\"dayOfMonth\":29,\"hourOfDay\":12,\"minute\":30,\"second\":15}", g.toJson(k, Calendar.class)); c.eq("read Calendar", k.getTime(), g.fromJson("{\"year\":2024,\"month\":1,\"dayOfMonth\":29,\"hourOfDay\":12,\"minute\":30,\"second\":15}", Calendar.class).getTime()); c.eq("Currency", "\"IDR\"", g.toJson(Currency.getInstance("IDR"), Currency.class));
    }

    static void many(Checks c) throws Exception {
        Gson g = new Gson(); List<Person> all = new ArrayList<>(); for (int i = 0; i < 500; i++) { Person p = new Person("P" + i, i); p.address = new Address("S" + i, i, "C"); p.tags = new String[] {"t" + i}; all.add(p); }
        String s = g.toJson(all); List<Person> back = g.fromJson(s, new TypeToken<List<Person>>() {}.getType()); c.eq("many", 500, back.size()); c.eq("the last", "P499 S499 t499", back.get(499).name + " " + back.get(499).address.street + " " + back.get(499).tags[0]); c.eq("the same text", s, g.toJson(back));
        // The first use of a type by several threads at once.
        Gson fresh = new Gson(); Thread[] ts = new Thread[6]; AtomicInteger right = new AtomicInteger(); for (int i = 0; i < ts.length; i++) (ts[i] = new Thread(() -> { for (int k = 0; k < 20; k++) if (fresh.toJson(fresh.fromJson("{\"address\":{\"number\":5},\"age\":3,\"children\":[{\"age\":1}]}", Person.class)).equals("{\"address\":{\"number\":5},\"age\":3,\"children\":[{\"age\":1}]}")) right.incrementAndGet(); })).start(); for (Thread t : ts) t.join(); c.eq("threads", 120, right.get());
    }
}
