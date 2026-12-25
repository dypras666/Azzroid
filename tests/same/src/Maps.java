package same;

import java.util.*;
import java.util.function.*;

/** Maps that only have the least that a map must have, and small functions put together. */
class Maps {
    /** Like a map that an app or a library writes itself. */
    static class Plain extends AbstractMap<String, Integer> {
        final TreeMap<String, Integer> m = new TreeMap<>();
        @Override public Integer put(String k, Integer v) { return m.put(k, v); }
        @Override public Set<Map.Entry<String, Integer>> entrySet() { return m.entrySet(); }
    }
    static void run(Out o) {
        for (Map<String, Integer> m : Arrays.asList(new Plain(), new HashMap<String, Integer>(), new TreeMap<String, Integer>(), new LinkedHashMap<String, Integer>(), new java.util.concurrent.ConcurrentHashMap<String, Integer>())) {
            String n = m.getClass().getSimpleName();
            o.p(n, m.put("a", 1) + " " + m.putIfAbsent("a", 2) + " " + m.putIfAbsent("b", 3) + " " + m.getOrDefault("c", 9) + " " + m.containsKey("a") + m.containsValue(3) + m.containsKey("z"));
            o.p("merge", m.merge("a", 5, Integer::sum) + " " + m.merge("d", 5, Integer::sum) + " " + m.merge("d", 5, (x, y) -> null) + " " + new TreeMap<>(m));
            o.p("compute", m.compute("a", (k, v) -> v * 2) + " " + m.compute("e", (k, v) -> v == null ? 7 : 8) + " " + m.compute("e", (k, v) -> null) + " " + m.computeIfAbsent("f", String::length) + " " + m.computeIfAbsent("f", k -> 100) + " " + m.computeIfPresent("f", (k, v) -> v + 1) + " " + m.computeIfPresent("q", (k, v) -> v + 1) + " " + new TreeMap<>(m));
            o.p("replace", m.replace("a", 0) + " " + m.replace("zz", 0) + " " + m.replace("b", 3, 4) + m.replace("b", 3, 5) + " " + m.remove("b", 9) + m.remove("b", 4) + " " + new TreeMap<>(m));
            m.replaceAll((k, v) -> v + 10);
            o.p("all", new TreeMap<>(m) + " " + m.size() + " " + m.remove("a") + " " + m.remove("a") + " " + m.equals(new HashMap<>(m)) + " " + (m.hashCode() == new HashMap<>(m).hashCode()));
            m.entrySet().removeIf(e -> e.getValue() > 5); o.p("removed", m + " " + m.isEmpty());
        }
        Function<Integer, Integer> twice = x -> x * 2, more = x -> x + 1;
        o.p("functions", twice.andThen(more).apply(5) + " " + twice.compose(more).apply(5) + " " + Function.<Integer>identity().apply(3) + " " + ((BiFunction<Integer, Integer, Integer>) Math::max).andThen(twice).apply(3, 4) + " " + BinaryOperator.minBy(Comparator.<Integer>naturalOrder()).apply(3, 4) + " " + BinaryOperator.maxBy(Comparator.<Integer>naturalOrder()).apply(3, 4));
        Predicate<String> empty = String::isEmpty;
        IntPredicate even = x -> x % 2 == 0;
        o.p("predicates", empty.negate().test("") + " " + empty.or(s -> s.length() > 2).test("abc") + " " + empty.and(s -> true).test("") + " " + Predicate.not(empty).test("") + " " + Predicate.isEqual("a").test("a") + " " + even.negate().and(x -> x > 3).test(5) + even.or(x -> x == 3).test(3) + " " + ((BiPredicate<Integer, Integer>) (a, b) -> a > b).negate().test(1, 2));
        StringBuilder b = new StringBuilder();
        ((Consumer<String>) b::append).andThen(s -> b.append(s.length())).accept("ab"); ((IntConsumer) b::append).andThen(x -> b.append(-x)).accept(7); ((BiConsumer<String, Integer>) (s, k) -> b.append(s).append(k)).andThen((s, k) -> b.append('.')).accept("q", 1);
        o.p("consumers", b + " " + ((IntUnaryOperator) x -> x + 1).andThen(x -> x * 3).compose(x -> x - 4).applyAsInt(10) + " " + IntUnaryOperator.identity().applyAsInt(4) + " " + LongUnaryOperator.identity().applyAsLong(5) + " " + ((DoubleUnaryOperator) Math::sqrt).andThen(Math::floor).applyAsDouble(10));
        List<String> l = new ArrayList<>(Arrays.asList("bb", "a", "cc", "dddd", "b"));
        l.sort(Comparator.comparing(String::length).thenComparing(Function.identity(), Comparator.reverseOrder())); o.p("sorted", l);
        l.sort(Comparator.comparingInt((String s) -> s.length() % 2).thenComparingLong(String::length).thenComparingDouble(s -> -s.charAt(0))); o.p("sorted again", l);
        o.p("texts", CharSequence.compare("a", new StringBuilder("b")) + " " + ((CharSequence) new StringBuilder("ab")).chars().sum() + " " + Map.copyOf(Collections.singletonMap("a", 1)));
        o.t("null value", () -> new Plain().merge("a", null, Integer::sum));
    }
}
