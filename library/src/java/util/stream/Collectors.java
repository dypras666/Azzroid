package java.util.stream;

import azz.stream.Sum;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.*;
import java.util.stream.Collector.Characteristics;

public final class Collectors {
    private Collectors() { }
    private static final Set<Characteristics> SAME = Collections.unmodifiableSet(EnumSet.of(Characteristics.IDENTITY_FINISH)), NONE = Collections.emptySet(),
        ANY = Collections.unmodifiableSet(EnumSet.of(Characteristics.UNORDERED, Characteristics.IDENTITY_FINISH)), MANY = Collections.unmodifiableSet(EnumSet.of(Characteristics.CONCURRENT, Characteristics.UNORDERED, Characteristics.IDENTITY_FINISH));

    static final class Way<T, A, R> implements Collector<T, A, R> {
        private final Supplier<A> into;
        private final BiConsumer<A, T> add;
        private final BinaryOperator<A> both;
        private final Function<A, R> end;
        private final Set<Characteristics> kind;
        Way(Supplier<A> into, BiConsumer<A, T> add, BinaryOperator<A> both, Function<A, R> end, Set<Characteristics> kind) {
            this.into = Objects.requireNonNull(into); this.add = Objects.requireNonNull(add); this.both = Objects.requireNonNull(both); this.end = Objects.requireNonNull(end); this.kind = Collections.unmodifiableSet(kind);
        }
        @Override public Supplier<A> supplier() { return into; }
        @Override public BiConsumer<A, T> accumulator() { return add; }
        @Override public BinaryOperator<A> combiner() { return both; }
        @Override public Function<A, R> finisher() { return end; }
        @Override public Set<Characteristics> characteristics() { return kind; }
    }
    @SuppressWarnings("unchecked") private static <A, R> Function<A, R> same() { return x -> (R) x; }

    public static <T, C extends Collection<T>> Collector<T, ?, C> toCollection(Supplier<C> f) { return new Way<T, C, C>(f, Collection::add, (a, b) -> { a.addAll(b); return a; }, same(), SAME); }
    public static <T> Collector<T, ?, List<T>> toList() { return new Way<T, List<T>, List<T>>(ArrayList::new, List::add, (a, b) -> { a.addAll(b); return a; }, same(), SAME); }
    public static <T> Collector<T, ?, Set<T>> toSet() { return new Way<T, Set<T>, Set<T>>(HashSet::new, Set::add, (a, b) -> { a.addAll(b); return a; }, same(), ANY); }
    public static <T> Collector<T, ?, List<T>> toUnmodifiableList() { return new Way<T, List<T>, List<T>>(ArrayList::new, (l, x) -> l.add(Objects.requireNonNull(x)), (a, b) -> { a.addAll(b); return a; }, Collections::unmodifiableList, NONE); }
    public static <T> Collector<T, ?, Set<T>> toUnmodifiableSet() { return new Way<T, Set<T>, Set<T>>(HashSet::new, (l, x) -> l.add(Objects.requireNonNull(x)), (a, b) -> { a.addAll(b); return a; }, Collections::unmodifiableSet, Collections.singleton(Characteristics.UNORDERED)); }

    public static Collector<CharSequence, ?, String> joining() { return joining("", "", ""); }
    public static Collector<CharSequence, ?, String> joining(CharSequence between) { return joining(between, "", ""); }
    public static Collector<CharSequence, ?, String> joining(CharSequence between, CharSequence before, CharSequence after) { return new Way<CharSequence, StringJoiner, String>(() -> new StringJoiner(between, before, after), StringJoiner::add, StringJoiner::merge, StringJoiner::toString, NONE); }

    public static <T, U, A, R> Collector<T, ?, R> mapping(Function<? super T, ? extends U> f, Collector<? super U, A, R> c) { BiConsumer<A, ? super U> add = c.accumulator(); return new Way<T, A, R>(c.supplier(), (a, x) -> add.accept(a, f.apply(x)), c.combiner(), c.finisher(), c.characteristics()); }
    public static <T, U, A, R> Collector<T, ?, R> flatMapping(Function<? super T, ? extends Stream<? extends U>> f, Collector<? super U, A, R> c) {
        BiConsumer<A, ? super U> add = c.accumulator();
        return new Way<T, A, R>(c.supplier(), (a, x) -> { try (Stream<? extends U> s = f.apply(x)) { if (s != null) s.sequential().forEach(y -> add.accept(a, y)); } }, c.combiner(), c.finisher(), c.characteristics());
    }
    public static <T, A, R> Collector<T, ?, R> filtering(Predicate<? super T> p, Collector<? super T, A, R> c) { BiConsumer<A, ? super T> add = c.accumulator(); return new Way<T, A, R>(c.supplier(), (a, x) -> { if (p.test(x)) add.accept(a, x); }, c.combiner(), c.finisher(), c.characteristics()); }
    public static <T, A, R, S> Collector<T, A, S> collectingAndThen(Collector<T, A, R> c, Function<R, S> f) {
        EnumSet<Characteristics> k = EnumSet.noneOf(Characteristics.class);
        k.addAll(c.characteristics());
        k.remove(Characteristics.IDENTITY_FINISH);
        return new Way<>(c.supplier(), c.accumulator(), c.combiner(), c.finisher().andThen(f), k);
    }

    public static <T> Collector<T, ?, Long> counting() { return summingLong(x -> 1); }
    public static <T> Collector<T, ?, Optional<T>> minBy(Comparator<? super T> c) { return reducing(BinaryOperator.minBy(c)); }
    public static <T> Collector<T, ?, Optional<T>> maxBy(Comparator<? super T> c) { return reducing(BinaryOperator.maxBy(c)); }
    public static <T> Collector<T, ?, Integer> summingInt(ToIntFunction<? super T> f) { return new Way<T, int[], Integer>(() -> new int[1], (a, x) -> a[0] += f.applyAsInt(x), (a, b) -> { a[0] += b[0]; return a; }, a -> a[0], NONE); }
    public static <T> Collector<T, ?, Long> summingLong(ToLongFunction<? super T> f) { return new Way<T, long[], Long>(() -> new long[1], (a, x) -> a[0] += f.applyAsLong(x), (a, b) -> { a[0] += b[0]; return a; }, a -> a[0], NONE); }
    public static <T> Collector<T, ?, Double> summingDouble(ToDoubleFunction<? super T> f) { return collectingAndThen(summarizingDouble(f), DoubleSummaryStatistics::getSum); }
    public static <T> Collector<T, ?, Double> averagingInt(ToIntFunction<? super T> f) { return collectingAndThen(summarizingLong(x -> f.applyAsInt(x)), LongSummaryStatistics::getAverage); }
    public static <T> Collector<T, ?, Double> averagingLong(ToLongFunction<? super T> f) { return collectingAndThen(summarizingLong(f), LongSummaryStatistics::getAverage); }
    public static <T> Collector<T, ?, Double> averagingDouble(ToDoubleFunction<? super T> f) { return collectingAndThen(summarizingDouble(f), DoubleSummaryStatistics::getAverage); }
    public static <T> Collector<T, ?, IntSummaryStatistics> summarizingInt(ToIntFunction<? super T> f) { return new Way<T, IntSummaryStatistics, IntSummaryStatistics>(IntSummaryStatistics::new, (s, x) -> s.accept(f.applyAsInt(x)), (a, b) -> { a.combine(b); return a; }, same(), SAME); }
    public static <T> Collector<T, ?, LongSummaryStatistics> summarizingLong(ToLongFunction<? super T> f) { return new Way<T, LongSummaryStatistics, LongSummaryStatistics>(LongSummaryStatistics::new, (s, x) -> s.accept(f.applyAsLong(x)), (a, b) -> { a.combine(b); return a; }, same(), SAME); }
    public static <T> Collector<T, ?, DoubleSummaryStatistics> summarizingDouble(ToDoubleFunction<? super T> f) { return new Way<T, DoubleSummaryStatistics, DoubleSummaryStatistics>(DoubleSummaryStatistics::new, (s, x) -> s.accept(f.applyAsDouble(x)), (a, b) -> { a.combine(b); return a; }, same(), SAME); }

    public static <T> Collector<T, ?, T> reducing(T start, BinaryOperator<T> f) { return reducing(start, x -> x, f); }
    public static <T> Collector<T, ?, Optional<T>> reducing(BinaryOperator<T> f) {
        return new Way<T, List<T>, Optional<T>>(() -> new ArrayList<>(1), (l, x) -> { if (l.isEmpty()) l.add(x); else l.set(0, f.apply(l.get(0), x)); }, (a, b) -> { if (a.isEmpty()) return b; if (!b.isEmpty()) a.set(0, f.apply(a.get(0), b.get(0))); return a; }, l -> l.isEmpty() ? Optional.empty() : Optional.ofNullable(l.get(0)), NONE);
    }
    @SuppressWarnings("unchecked") public static <T, U> Collector<T, ?, U> reducing(U start, Function<? super T, ? extends U> f, BinaryOperator<U> g) { return new Way<T, Object[], U>(() -> new Object[] {start}, (a, x) -> a[0] = g.apply((U) a[0], f.apply(x)), (a, b) -> { a[0] = g.apply((U) a[0], (U) b[0]); return a; }, a -> (U) a[0], NONE); }
    public static <T, A, B, X, Y, R> Collector<T, ?, R> teeing(Collector<? super T, A, X> one, Collector<? super T, B, Y> two, BiFunction<? super X, ? super Y, R> f) { return tee(one, two, f); }
    private static <T, A, B, X, Y, R> Collector<T, ?, R> tee(Collector<? super T, A, X> one, Collector<? super T, B, Y> two, BiFunction<? super X, ? super Y, R> f) {
        Supplier<A> sa = one.supplier();
        Supplier<B> sb = two.supplier();
        BiConsumer<A, ? super T> fa = one.accumulator();
        BiConsumer<B, ? super T> fb = two.accumulator();
        BinaryOperator<A> ca = one.combiner();
        BinaryOperator<B> cb = two.combiner();
        return new Way<T, Map.Entry<A, B>, R>(() -> new AbstractMap.SimpleImmutableEntry<>(sa.get(), sb.get()), (p, x) -> { fa.accept(p.getKey(), x); fb.accept(p.getValue(), x); },
            (p, q) -> new AbstractMap.SimpleImmutableEntry<>(ca.apply(p.getKey(), q.getKey()), cb.apply(p.getValue(), q.getValue())), p -> f.apply(one.finisher().apply(p.getKey()), two.finisher().apply(p.getValue())), NONE);
    }

    private static <T, K, D, A, M extends Map<K, D>> Collector<T, ?, M> group(Function<? super T, ? extends K> f, Supplier<M> into, Collector<? super T, A, D> c, Set<Characteristics> kind) {
        Supplier<A> sa = c.supplier();
        BiConsumer<A, ? super T> add = c.accumulator();
        @SuppressWarnings("unchecked") Supplier<Map<K, A>> maps = (Supplier<Map<K, A>>) (Supplier<?>) into;
        boolean done = c.characteristics().contains(Characteristics.IDENTITY_FINISH);
        Set<Characteristics> k = EnumSet.noneOf(Characteristics.class);
        k.addAll(kind);
        if (!done) k.remove(Characteristics.IDENTITY_FINISH);
        return new Way<T, Map<K, A>, M>(maps, (m, x) -> add.accept(m.computeIfAbsent(Objects.requireNonNull(f.apply(x), "element cannot be mapped to a null key"), y -> sa.get()), x),
            (a, b) -> { b.forEach((x, y) -> a.merge(x, y, c.combiner())); return a; }, m -> finish(m, done ? null : c.finisher()), k);
    }
    /** The same map, with what the lower collector makes of each value. */
    @SuppressWarnings("unchecked") private static <K, A, D, M extends Map<K, D>> M finish(Map<K, A> m, Function<A, D> f) { if (f != null) m.replaceAll((k, v) -> (A) f.apply(v)); return (M) m; }
    public static <T, K> Collector<T, ?, Map<K, List<T>>> groupingBy(Function<? super T, ? extends K> f) { return groupingBy(f, toList()); }
    public static <T, K, A, D> Collector<T, ?, Map<K, D>> groupingBy(Function<? super T, ? extends K> f, Collector<? super T, A, D> c) { return group(f, (Supplier<Map<K, D>>) HashMap::new, c, SAME); }
    public static <T, K, D, A, M extends Map<K, D>> Collector<T, ?, M> groupingBy(Function<? super T, ? extends K> f, Supplier<M> into, Collector<? super T, A, D> c) { return group(f, into, c, SAME); }
    public static <T, K> Collector<T, ?, ConcurrentMap<K, List<T>>> groupingByConcurrent(Function<? super T, ? extends K> f) { return groupingByConcurrent(f, toList()); }
    public static <T, K, A, D> Collector<T, ?, ConcurrentMap<K, D>> groupingByConcurrent(Function<? super T, ? extends K> f, Collector<? super T, A, D> c) { return group(f, (Supplier<ConcurrentMap<K, D>>) ConcurrentHashMap::new, c, MANY); }
    public static <T, K, A, D, M extends ConcurrentMap<K, D>> Collector<T, ?, M> groupingByConcurrent(Function<? super T, ? extends K> f, Supplier<M> into, Collector<? super T, A, D> c) { return group(f, into, c, MANY); }

    /** Both answers are always there. */
    private static final class Halves<T> extends AbstractMap<Boolean, T> {
        T yes, no;
        Halves(T no, T yes) { this.no = no; this.yes = yes; }
        @Override public T get(Object k) { return k instanceof Boolean ? (Boolean) k ? yes : no : null; }
        @Override public Set<Map.Entry<Boolean, T>> entrySet() {
            return new AbstractSet<Map.Entry<Boolean, T>>() {
                @Override public int size() { return 2; }
                @Override public Iterator<Map.Entry<Boolean, T>> iterator() { return Arrays.<Map.Entry<Boolean, T>>asList(new SimpleImmutableEntry<>(false, no), new SimpleImmutableEntry<>(true, yes)).iterator(); }
            };
        }
    }
    public static <T> Collector<T, ?, Map<Boolean, List<T>>> partitioningBy(Predicate<? super T> p) { return partitioningBy(p, toList()); }
    public static <T, D, A> Collector<T, ?, Map<Boolean, D>> partitioningBy(Predicate<? super T> p, Collector<? super T, A, D> c) {
        BiConsumer<A, ? super T> add = c.accumulator();
        return new Way<T, Halves<A>, Map<Boolean, D>>(() -> new Halves<>(c.supplier().get(), c.supplier().get()), (h, x) -> add.accept(p.test(x) ? h.yes : h.no, x),
            (a, b) -> new Halves<>(c.combiner().apply(a.no, b.no), c.combiner().apply(a.yes, b.yes)), h -> new Halves<>(c.finisher().apply(h.no), c.finisher().apply(h.yes)), NONE);
    }

    private static <K, V> void once(Map<K, V> m, K k, V v) { V old = m.putIfAbsent(k, Objects.requireNonNull(v)); if (old != null) throw new IllegalStateException(String.format("Duplicate key %s (attempted merging values %s and %s)", k, old, v)); }
    private static <T, K, U, M extends Map<K, U>> Collector<T, ?, M> map(Function<? super T, ? extends K> key, Function<? super T, ? extends U> value, Supplier<M> into, Set<Characteristics> kind) {
        Objects.requireNonNull(key, "keyMapper");
        Objects.requireNonNull(value, "valueMapper");
        return new Way<T, M, M>(into, (m, x) -> Collectors.<K, U>once(m, key.apply(x), value.apply(x)), (a, b) -> { b.forEach((k, v) -> once(a, k, v)); return a; }, same(), kind);
    }
    private static <T, K, U, M extends Map<K, U>> Collector<T, ?, M> map(Function<? super T, ? extends K> key, Function<? super T, ? extends U> value, BinaryOperator<U> f, Supplier<M> into, Set<Characteristics> kind) { return new Way<T, M, M>(into, (m, x) -> m.merge(key.apply(x), value.apply(x), f), (a, b) -> { b.forEach((k, v) -> a.merge(k, v, f)); return a; }, same(), kind); }
    public static <T, K, U> Collector<T, ?, Map<K, U>> toMap(Function<? super T, ? extends K> key, Function<? super T, ? extends U> value) { return map(key, value, (Supplier<Map<K, U>>) HashMap::new, SAME); }
    public static <T, K, U> Collector<T, ?, Map<K, U>> toMap(Function<? super T, ? extends K> key, Function<? super T, ? extends U> value, BinaryOperator<U> f) { return map(key, value, f, (Supplier<Map<K, U>>) HashMap::new, SAME); }
    public static <T, K, U, M extends Map<K, U>> Collector<T, ?, M> toMap(Function<? super T, ? extends K> key, Function<? super T, ? extends U> value, BinaryOperator<U> f, Supplier<M> into) { return map(key, value, f, into, SAME); }
    public static <T, K, U> Collector<T, ?, Map<K, U>> toUnmodifiableMap(Function<? super T, ? extends K> key, Function<? super T, ? extends U> value) { return collectingAndThen(toMap(key, value), Collections::unmodifiableMap); }
    public static <T, K, U> Collector<T, ?, Map<K, U>> toUnmodifiableMap(Function<? super T, ? extends K> key, Function<? super T, ? extends U> value, BinaryOperator<U> f) { return collectingAndThen(toMap(key, value, f), Collections::unmodifiableMap); }
    public static <T, K, U> Collector<T, ?, ConcurrentMap<K, U>> toConcurrentMap(Function<? super T, ? extends K> key, Function<? super T, ? extends U> value) { return map(key, value, (Supplier<ConcurrentMap<K, U>>) ConcurrentHashMap::new, MANY); }
    public static <T, K, U> Collector<T, ?, ConcurrentMap<K, U>> toConcurrentMap(Function<? super T, ? extends K> key, Function<? super T, ? extends U> value, BinaryOperator<U> f) { return map(key, value, f, (Supplier<ConcurrentMap<K, U>>) ConcurrentHashMap::new, MANY); }
    public static <T, K, U, M extends ConcurrentMap<K, U>> Collector<T, ?, M> toConcurrentMap(Function<? super T, ? extends K> key, Function<? super T, ? extends U> value, BinaryOperator<U> f, Supplier<M> into) { return map(key, value, f, into, MANY); }
}
