package same;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.util.stream.*;

/** Streams, what collects them, and the functions that go with them. */
class Flows {
    static final class Person { final String name, town; final int age; Person(String n, String t, int a) { name = n; town = t; age = a; } @Override public String toString() { return name + age; } }
    @SuppressWarnings({"unchecked", "rawtypes"}) static Map<?, ?> in(Map<?, ?> m) { return new TreeMap(m); }

    static void run(Out o) {
        List<Integer> n = Arrays.asList(5, 3, 8, 1, 9, 3, 7, 5, 2);
        List<Person> p = Arrays.asList(new Person("Ani", "Metro", 30), new Person("Budi", "Kotabumi", 25), new Person("Citra", "Metro", 41), new Person("Dedi", "Liwa", 25), new Person("Eka", "Liwa", 19));
        o.p("steps", n.stream().filter(x -> x > 2).map(x -> x * 10).sorted().distinct().skip(1).limit(4).collect(Collectors.toList()));
        o.p("sorted", n.stream().sorted(Comparator.reverseOrder()).collect(Collectors.toList()) + "" + p.stream().sorted(Comparator.comparing((Person x) -> x.town).thenComparing(x -> x.age)).collect(Collectors.toList()));
        StringBuilder trace = new StringBuilder();
        o.p("lazy", n.stream().peek(x -> trace.append('a').append(x)).filter(x -> x % 2 == 1).peek(x -> trace.append('b').append(x)).map(x -> x + 1).limit(3).collect(Collectors.toList()) + " " + trace);
        trace.setLength(0);
        o.p("first", n.stream().peek(trace::append).filter(x -> x > 7).findFirst() + " " + trace);
        trace.setLength(0);
        o.p("sorted late", n.stream().peek(trace::append).sorted().peek(x -> trace.append('s').append(x)).anyMatch(x -> x > 2) + " " + trace);
        trace.setLength(0);
        Stream<Integer> idle = n.stream().peek(trace::append).map(x -> x + 1);
        o.p("nothing yet", trace.length() + "");
        o.p("now", idle.reduce(0, Integer::sum) + " " + trace);
        o.t("twice", () -> idle.count());
        o.t("twice too", () -> { Stream<Integer> s = n.stream(); s.map(x -> x); return s.filter(x -> true); });
        ArrayList<Integer> grows = new ArrayList<>(Arrays.asList(1, 2)); Stream<Integer> late = grows.stream(); grows.add(3); o.p("late", late.count());
        o.p("endless", Stream.iterate(1, x -> x * 2).limit(12).collect(Collectors.toList()) + "" + Stream.iterate(1, x -> x < 50, x -> x * 3).collect(Collectors.toList()) + Stream.generate(new Supplier<Integer>() { int k; public Integer get() { return k++; } }).skip(3).limit(4).collect(Collectors.toList()));
        o.p("while", n.stream().takeWhile(x -> x != 9).collect(Collectors.toList()) + "" + n.stream().dropWhile(x -> x != 9).collect(Collectors.toList()) + n.stream().dropWhile(x -> x != 9).skip(1).findFirst() + n.stream().takeWhile(x -> x > 100).findAny());
        o.p("flat", Stream.of("a b", "", "c d e").flatMap(x -> x.isEmpty() ? null : Arrays.stream(x.split(" "))).collect(Collectors.joining("|", "<", ">")) + Stream.of(1, 2, 3).flatMap(x -> Stream.iterate(x, y -> y + 1)).limit(4).collect(Collectors.toList()));
        o.p("multi", Stream.of(1, 2, 3).<String>mapMulti((x, c) -> { for (int i = 0; i < x; i++) c.accept(x + "" + i); }).collect(Collectors.toList()) + "" + Stream.of(1, 2, 3).mapMulti((Integer x, Consumer<Integer> c) -> { c.accept(x); c.accept(-x); }).limit(3).collect(Collectors.toList()) + IntStream.of(4, 5).mapMulti((x, c) -> { c.accept(x); c.accept(x * x); }).sum());
        o.p("concat", Stream.concat(Stream.of(1, 2), Stream.concat(Stream.empty(), Stream.of(3))).collect(Collectors.toList()) + "" + Stream.concat(n.stream(), n.stream()).count() + IntStream.concat(IntStream.range(0, 3), IntStream.of(9)).sum());
        o.p("builder", Stream.builder().add("x").add("y").build().collect(Collectors.toList()) + "" + IntStream.builder().add(3).add(4).build().sum());
        o.t("built", () -> { Stream.Builder<Integer> b = Stream.builder(); b.build(); b.add(1); return 0; });
        o.p("of", Stream.of(7).count() + "" + Stream.of(1, 2, 3).count() + Stream.ofNullable(null).count() + Stream.ofNullable("x").count() + Stream.empty().count());
        o.p("match", n.stream().anyMatch(x -> x > 8) + "" + n.stream().allMatch(x -> x > 0) + n.stream().noneMatch(x -> x > 9) + Stream.empty().allMatch(x -> false) + Stream.empty().anyMatch(x -> true));
        o.p("extremes", n.stream().min(Comparator.naturalOrder()) + "" + n.stream().max(Integer::compare) + p.stream().min(Comparator.comparingInt(x -> x.age)) + p.stream().max(Comparator.comparing(x -> x.town)) + Stream.<Integer>empty().max(Integer::compare));
        o.p("equal ones", p.stream().filter(x -> x.age == 25 || x.age == 19).max(Comparator.comparingInt(x -> x.age / 10)) + "" + p.stream().min(Comparator.comparing(x -> x.town.length() > 3)));
        o.p("reduce", n.stream().reduce(Integer::sum) + "" + n.stream().reduce(100, Integer::sum) + n.stream().reduce("", (s, x) -> s + x, String::concat) + Stream.<Integer>empty().reduce(Integer::sum));
        o.p("collect", n.stream().collect(StringBuilder::new, StringBuilder::append, StringBuilder::append) + "" + n.stream().collect(Collectors.toCollection(TreeSet::new)));
        o.p("arrays", Arrays.toString(n.stream().toArray()) + n.stream().toArray(Integer[]::new).length + Arrays.toString(n.stream().mapToInt(x -> x).toArray()) + Arrays.toString(n.stream().map(x -> "" + x).toArray(String[]::new)));
        o.p("list", n.stream().toList() + "" + Stream.of("a", null).toList());
        o.e("fixed list", () -> n.stream().toList().add(3));
        o.e("null first", () -> Stream.of((Object) null, 1).findFirst());
        o.t("negative", () -> n.stream().limit(-1));
        o.t("negative too", () -> n.stream().skip(-2));
        o.e("no order", () -> Stream.of(new Object(), new Object()).sorted().count() + "" + Stream.of(new Object(), new Object()).sorted().collect(Collectors.toList()));
        StringBuilder ends = new StringBuilder();
        try (Stream<Integer> s = n.stream().onClose(() -> ends.append("one ")).map(x -> x).onClose(() -> ends.append("two "))) { ends.append(s.count()).append(' '); }
        Stream.concat(Stream.of(1).onClose(() -> ends.append("a ")), Stream.of(2).onClose(() -> ends.append("b "))).close();
        Stream.of(1, 2).flatMap(x -> Stream.of(x).onClose(() -> ends.append("in").append(x).append(' '))).forEach(x -> ends.append(x).append(' '));
        o.p("closed", ends);
        o.t("bad ends", () -> { Stream<Integer> s = Stream.of(1).onClose(() -> { throw new IllegalStateException("first"); }).onClose(() -> { throw new IllegalArgumentException("second"); }); try { s.close(); } catch (IllegalStateException e) { return e.getMessage() + e.getSuppressed().length + e.getSuppressed()[0].getMessage(); } return 0; });
        o.t("closed already", () -> { Stream<Integer> s = Stream.of(1); s.close(); return s.count(); });
        o.p("parallel", n.parallelStream().isParallel() + "" + n.stream().isParallel() + n.stream().parallel().map(x -> x).isParallel() + n.parallelStream().sequential().isParallel() + n.parallelStream().mapToInt(x -> x).sum() + n.parallelStream().unordered().count());
        Iterator<Integer> it = n.stream().filter(x -> x > 4).iterator(); o.p("iterator", it.next() + "" + it.hasNext() + it.next() + it.next() + it.next() + it.next() + it.hasNext());
        o.e("iterator over", it::next);
        o.p("spliterator", n.stream().map(x -> x).spliterator().estimateSize() + "" + n.stream().filter(x -> true).spliterator().tryAdvance(x -> { }) + n.spliterator().getExactSizeIfKnown());

        // numbers
        o.p("range", IntStream.range(0, 5).boxed().collect(Collectors.toList()) + "" + IntStream.rangeClosed(1, 5).sum() + IntStream.range(5, 1).count() + LongStream.rangeClosed(1, 20).reduce(1, (a, b) -> a * b) + IntStream.rangeClosed(Integer.MAX_VALUE - 1, Integer.MAX_VALUE).count() + LongStream.rangeClosed(Long.MAX_VALUE - 1, Long.MAX_VALUE).count());
        o.p("ints", IntStream.of(4, 1, 7).map(x -> x * x).filter(x -> x > 1).max() + "" + IntStream.of(4, 1, 7).average() + IntStream.empty().average() + IntStream.of(1, 2, 3).mapToObj(x -> "n" + x).collect(Collectors.joining(",")) + IntStream.of(3, 1, 2).sorted().boxed().collect(Collectors.toList()) + IntStream.of(1, 1, 2).distinct().count());
        o.p("wide", IntStream.of(Integer.MAX_VALUE, 1).sum() + " " + IntStream.of(Integer.MAX_VALUE, 1).asLongStream().sum() + " " + IntStream.of(Integer.MAX_VALUE, 1).average() + LongStream.of(1, 2).asDoubleStream().sum() + IntStream.of(65, 66).mapToObj(c -> (char) c).collect(Collectors.toList()));
        o.p("doubles", DoubleStream.of(0.1, 0.2, 0.3).sum() + " " + DoubleStream.of(0.1, 0.2, 0.3, 1e20, -1e20).sum() + " " + DoubleStream.of(1, Double.POSITIVE_INFINITY).sum() + DoubleStream.of(1, Double.NaN).max() + DoubleStream.of(2, 1).min() + DoubleStream.empty().sum() + DoubleStream.iterate(1, x -> x / 3).limit(9).sum() + " " + DoubleStream.iterate(0.1, x -> x * 1.1).limit(50).average());
        double[] many = new Random(42).doubles(1000).map(x -> x * 1e6 - 3e5).toArray(); o.p("many", Arrays.stream(many).sum() + " " + Arrays.stream(many).average().getAsDouble() + " " + Arrays.stream(many).boxed().collect(Collectors.summingDouble(x -> x)) + " " + Arrays.stream(many).boxed().collect(Collectors.averagingDouble(x -> x / 7)));
        o.p("random", new Random(7).ints(5).boxed().collect(Collectors.toList()) + "" + new Random(7).ints(5, 10, 20).boxed().collect(Collectors.toList()) + new Random(7).ints(-5, 5).limit(6).boxed().collect(Collectors.toList()) + new Random(7).longs(2, 0, 100).boxed().collect(Collectors.toList()) + new Random(7).doubles(1, 5, 6).sum() + new Random(7).longs().skip(2).findFirst());
        o.p("statistics", IntStream.of(4, 1, 7).summaryStatistics() + "" + IntStream.empty().summaryStatistics() + LongStream.of(4, 1L << 40).summaryStatistics() + DoubleStream.of(1.5, 2.25).summaryStatistics() + p.stream().collect(Collectors.summarizingInt(x -> x.age)).getAverage() + DoubleStream.empty().summaryStatistics());
        IntSummaryStatistics both = IntStream.of(1, 2).summaryStatistics(); both.combine(IntStream.of(10).summaryStatistics()); o.p("combined", both);
        o.p("arrays of numbers", Arrays.stream(new int[] {1, 2, 3, 4}, 1, 3).sum() + "" + Arrays.stream(new long[] {5}).sum() + Arrays.stream(new String[] {"a", "b", "c"}, 1, 3).collect(Collectors.toList()));
        o.e("arrays too far", () -> Arrays.stream(new int[3], 1, 4).sum());
        PrimitiveIterator.OfInt pi = IntStream.of(1, 2, 3).iterator(); int sum = pi.nextInt(); while (pi.hasNext()) sum = sum * 10 + pi.nextInt(); o.p("primitive iterator", sum);
        int[] seen = {0}; Spliterator.OfInt si = IntStream.of(1, 2, 3).spliterator(); si.tryAdvance((IntConsumer) x -> seen[0] += x); si.forEachRemaining((Consumer<Integer>) x -> seen[0] += 10 * x); o.p("primitive spliterator", seen[0] + "" + si.tryAdvance((IntConsumer) x -> { }));
        o.p("text", "héllo 😀".chars().sum() + " " + "héllo 😀".codePoints().max() + "a\nb\r\nc".lines().collect(Collectors.toList()) + new BitSet() {{ set(3); set(70); }}.stream().sum());

        // collectors
        o.p("group", in(p.stream().collect(Collectors.groupingBy(x -> x.town))) + "" + p.stream().collect(Collectors.groupingBy(x -> x.town, TreeMap::new, Collectors.counting())) + in(p.stream().collect(Collectors.groupingBy(x -> x.age / 10, Collectors.mapping(x -> x.name, Collectors.joining("+"))))));
        o.p("partition", n.stream().collect(Collectors.partitioningBy(x -> x > 4)) + "" + Stream.<Integer>empty().collect(Collectors.partitioningBy(x -> x > 4, Collectors.counting())) + n.stream().collect(Collectors.partitioningBy(x -> x > 4)).get(true));
        o.p("map", in(p.stream().collect(Collectors.toMap(x -> x.name, x -> x.age))) + "" + in(p.stream().collect(Collectors.toMap(x -> x.town, x -> x.age, Integer::sum))) + p.stream().collect(Collectors.toMap(x -> x.town, x -> x.name, (a, b) -> a + b, LinkedHashMap::new)));
        o.t("same key", () -> p.stream().collect(Collectors.toMap(x -> x.town, x -> x.age)));
        o.e("null value", () -> p.stream().collect(Collectors.toMap(x -> x.name, x -> (String) null)));
        o.t("null key", () -> p.stream().collect(Collectors.groupingBy(x -> (String) null)));
        o.p("numbers", p.stream().collect(Collectors.averagingInt(x -> x.age)) + "" + p.stream().collect(Collectors.summingInt(x -> x.age)) + p.stream().collect(Collectors.summingLong(x -> x.age)) + p.stream().collect(Collectors.averagingLong(x -> x.age)) + p.stream().map(x -> x.age).collect(Collectors.reducing(0, Integer::sum)) + p.stream().map(x -> x.age).collect(Collectors.reducing(Math::max)) + p.stream().collect(Collectors.reducing(0, x -> x.age, Integer::max)) + p.stream().collect(Collectors.minBy(Comparator.comparingInt(x -> x.age))) + p.stream().collect(Collectors.maxBy(Comparator.comparingInt(x -> x.age))));
        o.p("nested", in(p.stream().collect(Collectors.groupingBy(x -> x.town, Collectors.maxBy(Comparator.comparingInt(x -> x.age))))) + "" + in(p.stream().collect(Collectors.groupingBy(x -> x.town, Collectors.filtering(x -> x.age > 24, Collectors.toList())))) + in(p.stream().collect(Collectors.groupingBy(x -> x.town, Collectors.flatMapping(x -> x.name.chars().mapToObj(c -> (char) c), Collectors.toCollection(TreeSet::new))))) + p.stream().collect(Collectors.collectingAndThen(Collectors.toList(), List::size)));
        o.p("tee", n.stream().collect(Collectors.teeing(Collectors.counting(), Collectors.averagingInt(x -> x), (a, b) -> a + "/" + b)));
        o.p("unmodifiable", n.stream().collect(Collectors.toUnmodifiableList()) + "" + new TreeSet<>(n.stream().collect(Collectors.toUnmodifiableSet())) + in(p.stream().collect(Collectors.toUnmodifiableMap(x -> x.name, x -> x.age))));
        o.e("unmodifiable indeed", () -> n.stream().collect(Collectors.toUnmodifiableList()).add(1));
        o.e("unmodifiable null", () -> Stream.of(1, null).collect(Collectors.toUnmodifiableList()));
        o.p("concurrent", in(p.stream().collect(Collectors.groupingByConcurrent(x -> x.town, Collectors.counting()))) + "" + in(p.stream().collect(Collectors.toConcurrentMap(x -> x.name, x -> x.age))));
        Collector<String, ?, String> own = Collector.of(StringBuilder::new, StringBuilder::append, StringBuilder::append, StringBuilder::toString); o.p("own collector", Stream.of("x", "y").collect(own) + own.characteristics() + new TreeSet<>(Collectors.toSet().characteristics()) + Collectors.toList().characteristics() + Collector.<Integer, List<Integer>>of(ArrayList::new, List::add, (a, b) -> a).characteristics());

        // Optional
        o.p("optional", Optional.of(3).map(x -> x + 1) + "" + Optional.empty() + Optional.ofNullable(null).isPresent() + Optional.of("a").filter(x -> x.equals("b")) + Optional.of(1).flatMap(x -> Optional.of(x + "!")).get() + Optional.empty().or(() -> Optional.of(9)) + Optional.empty().orElse(4) + Optional.of(5).orElseGet(() -> 6) + Optional.of(1).equals(Optional.of(1)) + Optional.of("x").hashCode() + Optional.of(2).stream().count() + OptionalInt.of(3) + OptionalInt.empty() + OptionalLong.of(4).getAsLong() + OptionalDouble.of(1.5) + OptionalDouble.of(1.5).equals(OptionalDouble.of(1.5)) + OptionalInt.empty().orElse(8));
        o.t("optional empty", () -> Optional.empty().get()); o.t("optional throws", () -> Optional.empty().orElseThrow(() -> new IllegalStateException("none"))); o.t("no int", () -> OptionalInt.empty().getAsInt()); o.e("null in it", () -> Optional.of(null));
        StringBuilder w = new StringBuilder(); Optional.of(1).ifPresent(w::append); Optional.empty().ifPresentOrElse(x -> w.append("no"), () -> w.append("else")); OptionalInt.of(4).ifPresent(w::append); o.p("if present", w);

        // functions
        Function<Integer, Integer> twice = x -> x * 2, plus = x -> x + 3; Predicate<Integer> even = x -> x % 2 == 0, big = x -> x > 10;
        o.p("functions", twice.andThen(plus).apply(5) + "" + twice.compose(plus).apply(5) + Function.identity().apply("i") + even.and(big).test(12) + even.or(big).test(9) + even.negate().test(3) + Predicate.not(even).test(3) + Predicate.isEqual(null).test(null) + Predicate.isEqual("a").test("a") + BinaryOperator.minBy(Comparator.<Integer>naturalOrder()).apply(4, 2) + UnaryOperator.identity().apply(1));
        BiFunction<Integer, Integer, Integer> times = (a, b) -> a * b; BiPredicate<Integer, Integer> less = (a, b) -> a < b; IntUnaryOperator inc = x -> x + 1; IntPredicate odd = x -> x % 2 != 0; StringBuilder c = new StringBuilder(); Consumer<String> put = c::append; put.andThen(x -> c.append(x.length())).accept("abc"); BiConsumer<Integer, Integer> two = (a, b) -> c.append(a - b); two.andThen((a, b) -> c.append(b)).accept(9, 4);
        o.p("more functions", times.andThen(twice).apply(3, 4) + "" + less.negate().test(1, 2) + less.or((a, b) -> a == 2).test(2, 1) + inc.andThen(x -> x * 10).applyAsInt(1) + inc.compose(x -> x * 10).applyAsInt(1) + IntUnaryOperator.identity().applyAsInt(6) + odd.negate().and(x -> x > 3).test(4) + c);
        o.e("no function", () -> twice.andThen(null));

        // what collections do with functions
        ArrayList<Integer> l = new ArrayList<>(n); boolean r = l.removeIf(x -> x % 2 == 1); l.replaceAll(x -> -x); StringBuilder f = new StringBuilder(); l.forEach(f::append); o.p("list", r + "" + l + f + l.removeIf(x -> x > 0));
        LinkedList<Integer> ll = new LinkedList<>(n); ll.removeIf(x -> x < 5); ll.replaceAll(x -> x + 1); o.p("linked list", ll);
        TreeSet<Integer> ts = new TreeSet<>(n); ts.removeIf(x -> x > 5); o.p("set", ts);
        o.e("changed on the way", () -> { ArrayList<Integer> q = new ArrayList<>(n); q.forEach(x -> q.add(1)); return 0; });
        o.e("no consumer", () -> { n.forEach(null); return 0; });
        o.p("to array", n.toArray(Integer[]::new).length + "" + n.toArray(new Integer[0]).length);
        Map<String, Integer> m = new TreeMap<>(); for (String x : "satu dua tiga dua satu dua".split(" ")) m.merge(x, 1, Integer::sum); m.computeIfAbsent("nol", x -> 0); m.computeIfPresent("tiga", (k, v) -> null); m.compute("satu", (k, v) -> v + 10); m.replaceAll((k, v) -> v * 2); StringBuilder g = new StringBuilder(); m.forEach((k, v) -> g.append(k).append(v)); m.entrySet().removeIf(e -> e.getValue() == 0); o.p("map", g + "" + m);
        LinkedHashMap<Integer, Integer> lru = new LinkedHashMap<Integer, Integer>(8, 0.75f, true) { @Override protected boolean removeEldestEntry(Map.Entry<Integer, Integer> e) { return size() > 3; } };
        for (int i = 0; i < 5; i++) { int k = i; lru.computeIfAbsent(k, x -> x * x); } lru.get(2); lru.putIfAbsent(9, 9); lru.merge(3, 1, Integer::sum); o.p("eldest", lru);

        // a value is worked out once, however many threads ask for it
        o.t("once", () -> {
            ConcurrentHashMap<Integer, Integer> cm = new ConcurrentHashMap<>(); int[] made = new int[4]; Thread[] t = new Thread[6]; StringBuffer bad = new StringBuffer();
            for (int i = 0; i < t.length; i++) { t[i] = new Thread(() -> { for (int k = 0; k < 4; k++) { int kk = k; int v = cm.computeIfAbsent(k, x -> { synchronized (made) { made[kk]++; } try { Thread.sleep(5); } catch (InterruptedException e) { } return kk * 7; }); if (v != kk * 7) bad.append(v); } for (int k = 0; k < 200; k++) cm.merge(100, 1, Integer::sum); }); t[i].start(); }
            for (Thread x : t) x.join();
            return Arrays.toString(made) + new TreeMap<>(cm) + bad;
        });
        o.t("recursive", () -> { ConcurrentHashMap<String, Integer> cm = new ConcurrentHashMap<>(); return cm.computeIfAbsent("a", x -> cm.computeIfAbsent("a", y -> 1)); });
        ConcurrentHashMap<String, Integer> cm = new ConcurrentHashMap<>(); cm.put("a", 1); o.p("concurrent map", cm.compute("a", (k, v) -> v + 1) + "" + cm.compute("b", (k, v) -> v == null ? 5 : 6) + cm.computeIfPresent("c", (k, v) -> 1) + cm.merge("a", 5, (x, y) -> null) + cm.replace("b", 5, 7) + cm.replace("b", 5, 8) + cm.remove("b", 1) + cm.remove("b", 7) + cm);
        o.e("null for it", () -> cm.merge("x", null, (x, y) -> x));
    }
}
