package id.azzura.test.language;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.*;
import java.text.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import java.util.regex.*;
import java.util.stream.*;

/** Checks the Java language and library. The screen lists what is wrong. */
public class MainActivity extends Activity {
    private final StringBuilder wrong = new StringBuilder();
    private int count;

    private void eq(String what, Object want, Object got) {
        count++;
        if (!Objects.equals(want, got)) wrong.append(what).append(": wanted ").append(want).append(", got ").append(got).append('\n');
    }
    interface Part { void run() throws Exception; }
    private void part(String name, Part p) {
        try { p.run(); } catch (Throwable t) { wrong.append(name).append(": ").append(t).append('\n'); t.printStackTrace(); }
    }

    enum Planet { MERCURY(1) { @Override int twice() { return 20; } }, EARTH(3); final int n; Planet(int n) { this.n = n; } int twice() { return n * 2; } }
    static abstract class Shape { abstract double area(); public String toString() { return getClass().getSimpleName() + " " + area(); } }
    static class Square extends Shape { double s; Square(double s) { this.s = s; } double area() { return s * s; } }
    static class Circle extends Shape { double r; Circle(double r) { this.r = r; } double area() { return Math.round(Math.PI * r * r * 100) / 100.0; } }
    static class Mine extends Exception { final int code; Mine(String m, int code) { super(m); this.code = code; } }
    static class Res implements AutoCloseable { static int closed; public void close() { closed++; } }
    interface Greeter { default String greet() { return "hello " + name(); } String name(); static Greeter of(String s) { return () -> s; } }
    static int fib(int n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); }
    static int finallyOrder(List<String> log) { try { log.add("a"); throw new IllegalStateException("x"); } catch (IllegalStateException e) { log.add(e.getMessage()); return 1; } finally { log.add("f"); } }
    static <T extends Comparable<T>> T max(Collection<? extends T> c) { T m = null; for (T x : c) if (m == null || x.compareTo(m) > 0) m = x; return m; }
    static int sum(int... v) { int s = 0; for (int x : v) s += x; return s; }

    private void numbers() {
        eq("int overflow", Integer.MIN_VALUE, Integer.MAX_VALUE + one());
        eq("div", -3, -7 / two()); eq("rem", -1, -7 % two());
        eq("shift", -1, -8 >> 3); eq("ushift", 536870911, -8 >>> 3); eq("shl", 2, one() << 33);
        eq("long mul", 9000000000L, 3000000000L * 3); eq("lushr", 1L, -1L >>> 63);
        eq("d2i", Integer.MAX_VALUE, (int) (1e20 * one())); eq("nan2i", 0, (int) Double.NaN); eq("l2b", (byte) -56, (byte) (200 * one()));
        eq("double", "0.1", "" + 0.1); eq("double2", "1.0E10", "" + 1e10); eq("double3", "100.0", "" + 100.0); eq("float", "3.14", "" + 3.14f); eq("small", "1.0E-5", "" + 0.00001);
        eq("0.1+0.2", "0.30000000000000004", "" + (0.1 + 0.2 * one())); eq("inf", "Infinity", "" + 1.0 / (one() - 1));
        eq("char", 'c', (char) ('a' + two())); eq("hex", "ff", Integer.toHexString(255)); eq("bin", "101", Integer.toBinaryString(5)); eq("parse", -42, Integer.parseInt("-42")); eq("radix", 255, Integer.parseInt("ff", 16));
        eq("bits", 8, Integer.bitCount(255)); eq("lz", 24, Integer.numberOfLeadingZeros(255)); eq("fib", 6765, fib(20));
        eq("math", 5.0, Math.hypot(3, 4)); eq("pow", 1024.0, Math.pow(2, 10)); eq("floorMod", 2, Math.floorMod(-1, 3)); eq("round", 3L, Math.round(2.5)); eq("round-", -2L, Math.round(-2.5));
        eq("big", "121932631112635269", new java.math.BigInteger("123456789").multiply(new java.math.BigInteger("987654321")).toString());
        eq("dec", "3.33", new java.math.BigDecimal("10").divide(new java.math.BigDecimal("3"), 2, java.math.RoundingMode.HALF_UP).toString());
        Integer a = 127, b = 127; eq("cache", true, a == b);
        try { int z = one() / (one() - 1); eq("no exception", 0, 1); } catch (ArithmeticException e) { eq("div0", "divide by zero", e.getMessage()); }
        long big = Long.MIN_VALUE; eq("longmin", "-9223372036854775808", "" + big); eq("cmp", 1, Double.compare(0.0, -0.0)); eq("trunc", (short) -25536, (short) 40000);
    }
    private int one() { return count >= 0 ? 1 : 0; }
    private int two() { return one() + 1; }

    private void strings() {
        String s = "Halo, Dunia";
        eq("sub", "Dunia", s.substring(6)); eq("idx", 6, s.indexOf("Dunia")); eq("last", 10, s.lastIndexOf('a')); eq("upper", "HALO, DUNIA", s.toUpperCase()); eq("rep", "Hulo, Duniu", s.replace('a', 'u')); eq("repl", "H-lo, Duni-", s.replaceAll("[a]", "-"));
        eq("split", "[a, b, , c]", Arrays.toString("a,b,,c,,".split(","))); eq("split2", 6, "a,b,,c,,".split(",", -1).length); eq("trim", "x", "  x ".trim()); eq("join", "1-2-3", String.join("-", "1", "2", "3"));
        eq("fmt", "007|3.14|  ab|ab  |1,234,567|ff|50%", String.format(Locale.US, "%03d|%.2f|%4s|%-4s|%,d|%x|%d%%", 7, Math.PI, "ab", "ab", 1234567, 255, 50));
        eq("hash", 99162322, "hello".hashCode()); eq("cmp", true, "a".compareTo("b") < 0); eq("eqi", true, "ABC".equalsIgnoreCase("abc")); eq("chars", 3L, "banana".chars().filter(c -> c == 'a').count());
        StringBuilder b = new StringBuilder(); for (int i = 0; i < 5; i++) b.append(i).append(','); b.setLength(b.length() - 1); b.insert(0, "[").append(']').reverse(); eq("sb", "]4,3,2,1,0[", b.toString()); b.deleteCharAt(0).setCharAt(0, 'X'); eq("sb2", "X,3,2,1,0[", b.toString());
        eq("utf8", 6, "aé€".getBytes(java.nio.charset.StandardCharsets.UTF_8).length); eq("emoji", 2, "😀".length()); eq("cp", 0x1F600, "😀".codePointAt(0)); eq("sw", "two", sw("dua")); eq("sw2", "?", sw("tiga")); eq("empty", true, "".isEmpty());
        Matcher m = Pattern.compile("(\\w+)@(\\w+)\\.com").matcher("ana@satu.com, budi@dua.com"); List<String> l = new ArrayList<>(); while (m.find()) l.add(m.group(1) + "/" + m.group(2)); eq("regex", "[ana/satu, budi/dua]", l.toString()); eq("matches", true, "2024-05-06".matches("\\d{4}-\\d\\d-\\d\\d")); eq("groups", "06/05/2024", "2024-05-06".replaceAll("(\\d+)-(\\d+)-(\\d+)", "$3/$2/$1"));
    }
    private static String sw(String s) { switch (s) { case "satu": return "one"; case "dua": return "two"; default: return "?"; } }

    private void objects() throws Exception {
        List<Shape> l = new ArrayList<>(List.of(new Square(2), new Circle(1))); eq("shapes", "[Square 4.0, Circle 3.14]", l.toString());
        l.sort(Comparator.comparingDouble(Shape::area)); eq("sorted", "Circle 3.14", l.get(0).toString());
        eq("enum", "MERCURY", Planet.values()[0].name()); eq("enum body", 20, Planet.MERCURY.twice()); eq("enum plain", 6, Planet.EARTH.twice()); eq("valueOf", Planet.EARTH, Planet.valueOf("EARTH")); EnumMap<Planet, String> em = new EnumMap<>(Planet.class); em.put(Planet.EARTH, "e"); em.put(Planet.MERCURY, "m"); eq("enummap", "{MERCURY=m, EARTH=e}", em.toString()); String w; switch (Planet.EARTH) { case EARTH: w = "yes"; break; default: w = "no"; } eq("enum switch", "yes", w);
        try { throw new Mine("bad", 7); } catch (Mine e) { eq("custom exception", "bad7", e.getMessage() + e.code); }
        List<String> log = new ArrayList<>(); eq("finally", 1, finallyOrder(log)); eq("finally order", "[a, x, f]", log.toString());
        try (Res r = new Res(); Res q = new Res()) { eq("open", 0, Res.closed); } eq("closed", 2, Res.closed);
        eq("default method", "hello ana", Greeter.of("ana").greet()); eq("generic", 9, max(Arrays.asList(3, 9, 4))); eq("varargs", 6, sum(1, 2, 3)); eq("varargs0", 0, sum());
        Object o = new int[][] {{1, 2}, {3}}; eq("array", 3, ((int[][]) o)[1][0]); try { Object s = "x"; Integer i = (Integer) s; eq("cast", 0, 1); } catch (ClassCastException e) { eq("cce", true, true); }
        try { int[] z = new int[2]; z[two()] = 1; } catch (ArrayIndexOutOfBoundsException e) { eq("aioobe", "length=2; index=2", e.getMessage()); }
        try { String n = count < 0 ? "" : null; n.length(); eq("npe", 0, 1); } catch (NullPointerException e) { eq("npe", true, true); }
        class Local { int v = count; int plus(int k) { return v + k - count; } } eq("local class", 5, new Local().plus(5));
        try { try { throw new IOException("inner"); } catch (IOException e) { throw new RuntimeException(e); } } catch (RuntimeException e) { eq("cause", "inner", e.getCause().getMessage()); eq("msg", "java.io.IOException: inner", e.getMessage()); }
        java.lang.reflect.Method m = Square.class.getDeclaredMethod("area"); eq("reflect", 9.0, m.invoke(new Square(3))); eq("class", "id.azzura.test.language.MainActivity$Square", Square.class.getName());
    }

    private void collections() {
        Map<String, Integer> m = new HashMap<>(); for (String w : "a b a c b a".split(" ")) m.merge(w, 1, Integer::sum); eq("merge", "{a=3, b=2, c=1}", new TreeMap<>(m).toString()); eq("getOrDefault", 0, m.getOrDefault("z", 0)); m.computeIfAbsent("d", k -> 9); eq("cia", 9, m.get("d"));
        Map<String, Integer> lm = new LinkedHashMap<>(); lm.put("z", 1); lm.put("a", 2); StringBuilder b = new StringBuilder(); for (Map.Entry<String, Integer> e : lm.entrySet()) b.append(e.getKey()).append(e.getValue()); eq("order", "z1a2", b.toString());
        TreeMap<Integer, String> t = new TreeMap<>(); for (int i = 0; i < 10; i++) t.put(i * 10, "v" + i); eq("floor", 30, t.floorKey(35)); eq("ceil", 40, t.ceilingKey(35)); eq("head", 4, t.headMap(40).size()); eq("first", 0, t.firstKey());
        Deque<Integer> d = new ArrayDeque<>(); d.push(1); d.addLast(2); d.offerFirst(0); eq("deque", "[0, 1, 2]", d.toString()); eq("poll", 0, d.poll()); PriorityQueue<Integer> pq = new PriorityQueue<>(Comparator.reverseOrder()); pq.addAll(Arrays.asList(3, 1, 4, 1, 5)); eq("pq", 5, pq.poll()); eq("pq2", 4, pq.poll());
        List<Integer> l = new ArrayList<>(Arrays.asList(5, 3, 8, 1)); Collections.sort(l); eq("sort", "[1, 3, 5, 8]", l.toString()); eq("bs", 2, Collections.binarySearch(l, 5)); l.removeIf(x -> x > 4); eq("removeIf", "[1, 3]", l.toString()); l.remove(Integer.valueOf(3)); eq("remove obj", 1, l.size()); Iterator<Integer> it = l.iterator(); it.next(); it.remove(); eq("it remove", true, l.isEmpty());
        try { List<Integer> c = new ArrayList<>(List.of(1, 2, 3)); for (Integer x : c) c.remove(x); eq("cme", 0, 1); } catch (ConcurrentModificationException e) { eq("cme", true, true); } try { List.of(1).add(2); eq("immutable", 0, 1); } catch (UnsupportedOperationException e) { eq("immutable", true, true); }
        eq("stream", "[4, 16]", Stream.of(1, 2, 3, 4).filter(x -> x % 2 == 0).map(x -> x * x).collect(Collectors.toList()).toString()); eq("range", 55, IntStream.rangeClosed(1, 10).sum()); eq("joining", "a;b", Stream.of("a", "b").collect(Collectors.joining(";"))); eq("group", "{1=[a, b], 2=[cc]}", new TreeMap<>(Stream.of("a", "b", "cc").collect(Collectors.groupingBy(String::length))).toString()); eq("reduce", 24, Stream.of(1, 2, 3, 4).reduce(1, (x, y) -> x * y)); eq("optional", "none", Optional.<String>empty().orElse("none"));
        Set<String> s = new TreeSet<>(Arrays.asList("c", "a", "b")); eq("treeset", "[a, b, c]", s.toString()); int[] a = {3, 1, 2}; Arrays.sort(a); eq("arrays", "[1, 2, 3]", Arrays.toString(a)); eq("copy", "[1, 2, 3, 0]", Arrays.toString(Arrays.copyOf(a, 4))); eq("hash list", Arrays.asList(1, 2).hashCode(), List.of(1, 2).hashCode()); eq("list eq", Arrays.asList(1, 2), List.of(1, 2)); eq("sublist", "[2, 3]", Arrays.asList(1, 2, 3).subList(1, 3).toString());
        Function<Integer, Integer> inc = x -> x + 1; eq("compose", 6, inc.andThen(x -> x * 2).apply(2)); Supplier<List<String>> sup = ArrayList::new; eq("ctor ref", 0, sup.get().size()); BiFunction<Integer, Integer, Integer> add = Integer::sum; eq("bifn", 3, add.apply(1, 2));
    }

    private int shared;
    private void threads() throws Exception {
        Thread[] ts = new Thread[4]; for (int i = 0; i < 4; i++) { ts[i] = new Thread(() -> { for (int k = 0; k < 500; k++) synchronized (this) { shared++; } }); ts[i].start(); } for (Thread t : ts) t.join(); eq("synchronized", 2000, shared);
        ExecutorService ex = Executors.newFixedThreadPool(3); List<Future<Integer>> fs = new ArrayList<>(); for (int i = 0; i < 5; i++) { final int n = i; fs.add(ex.submit(() -> { Thread.sleep(5); return n * n; })); } int s = 0; for (Future<Integer> f : fs) s += f.get(); eq("futures", 30, s); try { ex.submit(() -> { throw new IllegalStateException("in task"); }).get(); eq("no ee", 0, 1); } catch (ExecutionException e) { eq("ee", "in task", e.getCause().getMessage()); } ex.shutdown(); eq("await", true, ex.awaitTermination(1, TimeUnit.SECONDS));
        CountDownLatch l = new CountDownLatch(2); new Thread(l::countDown).start(); new Thread(l::countDown).start(); eq("latch", true, l.await(1, TimeUnit.SECONDS)); BlockingQueue<String> q = new LinkedBlockingQueue<>(); new Thread(() -> { try { Thread.sleep(10); } catch (InterruptedException e) { } q.add("x"); }).start(); eq("queue", "x", q.take()); AtomicInteger a = new AtomicInteger(); eq("cas", true, a.compareAndSet(0, 5)); eq("inc", 6, a.incrementAndGet());
        Object lock = new Object(); boolean[] go = {false}; new Thread(() -> { synchronized (lock) { go[0] = true; lock.notifyAll(); } }).start(); synchronized (lock) { while (!go[0]) lock.wait(1000); } eq("wait", true, go[0]); eq("cf", "3!", CompletableFuture.supplyAsync(() -> 3).thenApply(x -> x + "!").get());
    }
    private void files() throws Exception {
        File f = new File(getFilesDir(), "note.txt"); try (PrintWriter w = new PrintWriter(new FileWriter(f))) { w.println("satu"); w.println("dua"); } List<String> l = new ArrayList<>(); try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f)))) { String s; while ((s = r.readLine()) != null) l.add(s); } eq("lines", "[satu, dua]", l.toString()); eq("length", 9L, f.length()); eq("delete", true, f.delete()); eq("gone", false, f.exists()); try { new FileInputStream(f); eq("fnf", 0, 1); } catch (FileNotFoundException e) { eq("fnf", true, true); }
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); DataOutputStream o = new DataOutputStream(bo); o.writeInt(258); o.writeUTF("hé"); o.writeLong(-1); DataInputStream i = new DataInputStream(new ByteArrayInputStream(bo.toByteArray())); eq("dis", 258, i.readInt()); eq("utf", "hé", i.readUTF()); eq("dl", -1L, i.readLong()); java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256"); byte[] h = md.digest("abc".getBytes()); eq("sha", (byte) 0xba, h[0]); eq("b64", "aGFsbw==", android.util.Base64.encodeToString("halo".getBytes(), android.util.Base64.NO_WRAP));
        org.json.JSONObject j = new org.json.JSONObject("{\"a\":[1,2.5,\"x\"],\"b\":{\"c\":true},\"n\":null}"); eq("json", 2.5, j.getJSONArray("a").getDouble(1)); eq("json2", true, j.getJSONObject("b").getBoolean("c")); eq("json3", true, j.isNull("n")); j = new org.json.JSONObject().put("k", "v\"").put("n", 3); eq("json out", "{\"k\":\"v\\\"\",\"n\":3}", j.toString());
    }
    private void dates() throws Exception {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US); f.setTimeZone(TimeZone.getTimeZone("UTC")); eq("date", "2001-09-09 01:46:40", f.format(new Date(1000000000000L))); eq("parse", 1000000000000L, f.parse("2001-09-09 01:46:40").getTime()); SimpleDateFormat id = new SimpleDateFormat("EEEE, d MMMM yyyy", new Locale("id", "ID")); id.setTimeZone(TimeZone.getTimeZone("UTC")); eq("indonesian", "Minggu, 9 September 2001", id.format(new Date(1000000000000L)));
        Calendar c = new GregorianCalendar(2024, Calendar.FEBRUARY, 28); c.add(Calendar.DAY_OF_MONTH, 2); eq("leap", 1, c.get(Calendar.DAY_OF_MONTH)); eq("month", Calendar.MARCH, c.get(Calendar.MONTH)); eq("days", 29, new GregorianCalendar(2024, 1, 1).getActualMaximum(Calendar.DAY_OF_MONTH)); eq("dec", "1,234.50", new DecimalFormat("#,##0.00", new DecimalFormatSymbols(Locale.US)).format(1234.5)); eq("localdate", "2024-03-01", java.time.LocalDate.of(2024, 2, 29).plusDays(1).toString()); eq("rupiah", "Rp1.250.000", String.format(new Locale("id", "ID"), "Rp%,d", 1250000));
    }

    /** Recursion without an end has to stop with an error that the app can catch: in Java, through the library, and through views. */
    private int depth;
    private void down() { depth++; down(); }
    private void downThroughSort() { depth++; Collections.sort(new ArrayList<>(List.of(2, 1)), (a, b) -> { downThroughSort(); return 0; }); }
    private void recursion() {
        try { depth = 0; down(); eq("no overflow", 0, 1); } catch (StackOverflowError e) { eq("overflow", true, depth > 1000); }
        try { depth = 0; downThroughSort(); eq("no overflow in sort", 0, 1); } catch (StackOverflowError e) { eq("overflow in sort", true, depth > 50); }
        TextView v = new TextView(this); v.setOnClickListener(w -> { depth++; w.performClick(); });
        try { depth = 0; v.performClick(); eq("no overflow in views", 0, 1); } catch (StackOverflowError e) { eq("overflow in views", true, depth > 50); }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        part("numbers", this::numbers); part("strings", this::strings); part("objects", this::objects); part("collections", this::collections); part("threads", this::threads); part("recursion", this::recursion); part("files", this::files); part("dates", this::dates);
        long t = System.nanoTime(); int x = 0; for (int i = 0; i < 20_000_000; i++) x = x * 31 + i; long ms = (System.nanoTime() - t) / 1_000_000;
        TextView v = new TextView(this); v.setTextSize(12); v.setText((wrong.length() == 0 ? "ALL " + count + " CHECKS PASS" : count + " checks\n" + wrong) + "\nloop: " + ms + " ms " + (x == 0));
        ScrollView s = new ScrollView(this); s.addView(v); setContentView(s);
    }
}
