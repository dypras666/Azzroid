package same;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

/** Lists, queues and sets, and what Collections and Arrays do with them. */
class Lists {
    /** Like a list that an app writes itself: with the least that a list must have. */
    static class Plain extends AbstractList<String> {
        final ArrayList<String> l = new ArrayList<>();
        @Override public String get(int i) { return l.get(i); }
        @Override public int size() { return l.size(); }
        @Override public void add(int i, String s) { l.add(i, s); modCount++; }
        @Override public String set(int i, String s) { return l.set(i, s); }
        @Override public String remove(int i) { modCount++; return l.remove(i); }
    }
    static class Fixed extends AbstractList<Integer> { @Override public Integer get(int i) { return i * i; } @Override public int size() { return 5; } }
    static class Bag extends AbstractCollection<Integer> {
        final int[] a = {3, 1, 2, 3};
        @Override public Iterator<Integer> iterator() { return IntStream.of(a).iterator(); }
        @Override public int size() { return a.length; }
    }

    static void list(Out o, List<String> l) {
        o.p(l.getClass().getSimpleName(), l.add("b") + " " + l.addAll(Arrays.asList("d", "a", "c", "a")) + " " + l + " " + l.size() + " " + l.indexOf("a") + l.lastIndexOf("a") + l.indexOf("x") + " " + l.contains("d") + l.contains(null));
        l.add(1, "x"); l.addAll(2, Arrays.asList("y", "z")); o.p("in the middle", l + " " + l.set(0, "B") + " " + l.remove(1) + " " + l.remove("a") + l.remove("nothing") + " " + l);
        ListIterator<String> i = l.listIterator(2);
        StringBuilder b = new StringBuilder(i.nextIndex() + "" + i.previousIndex() + i.next() + i.previous() + i.next());
        i.set("SET"); i.add("ADDED"); b.append(i.next()); i.remove();
        while (i.hasPrevious()) b.append(' ').append(i.previous());
        o.p("iterator", b + " " + l);
        o.e("too often", () -> { ListIterator<String> k = l.listIterator(); k.next(); k.remove(); k.remove(); return 0; });
        o.e("no more", () -> { Iterator<String> k = l.iterator(); while (true) k.next(); });
        l.sort(null); o.p("sorted", l); l.sort(Comparator.reverseOrder()); l.replaceAll(s -> s + s.length()); o.p("reversed", l + " " + l.removeIf(s -> s.startsWith("z")) + " " + l);
        List<String> s = l.subList(1, 3); o.p("part", s + " " + s.size() + " " + s.contains("c1") + " " + s.set(0, "in part") + " " + l); s.add("new"); s.remove(0); o.p("part changed", s + " " + l); s.clear(); o.p("part gone", s + " " + l);
        o.p("same", l.equals(new ArrayList<>(l)) + " " + new LinkedList<>(l).equals(l) + " " + (l.hashCode() == new ArrayList<>(l).hashCode()) + " " + l.equals(new HashSet<>(l)) + " " + l.retainAll(Arrays.asList("SET3")) + " " + l + " " + l.addAll(new ArrayList<>()) + l.containsAll(Arrays.asList("SET3")) + " " + Arrays.toString(l.toArray()) + Arrays.toString(l.toArray(new String[0])) + Arrays.toString(l.toArray(new String[]{"1", "2", "3"})));
        o.e("get", () -> l.get(5).length()); o.e("remove", () -> l.remove(7)); o.e("add", () -> { l.add(9, ""); return 0; }); o.e("part", () -> l.subList(0, 9));
        l.clear(); o.p("cleared", l + " " + l.isEmpty() + " " + l.iterator().hasNext());
    }
    static void queue(Out o, Deque<Integer> q) {
        q.add(3); q.offer(4); q.addFirst(2); q.push(1); q.offerLast(5); q.offerFirst(0);
        o.p(q.getClass().getSimpleName(), q + " " + q.peek() + q.element() + q.peekFirst() + q.getFirst() + q.peekLast() + q.getLast() + " " + q.poll() + q.pop() + q.remove() + q.pollLast() + q.removeLast() + " " + q + " " + q.size());
        q.addAll(Arrays.asList(7, 8, 7, 9)); o.p("more", q + " " + q.removeFirstOccurrence(7) + q.removeLastOccurrence(100) + " " + q + " " + q.contains(8) + q.remove(8) + q.contains(8) + " " + q);
        StringBuilder b = new StringBuilder(); for (Iterator<Integer> i = q.descendingIterator(); i.hasNext(); ) b.append(i.next()); o.p("backwards", b);
        q.clear(); o.p("empty", q.poll() + " " + q.peek() + " " + q.pollLast() + " " + q.isEmpty()); o.e("pop", q::pop); o.e("getLast", q::getLast); o.e("remove", () -> q.remove()); o.e("element", q::element);
    }
    static void set(Out o, String what, Set<String> s, boolean ordered) {
        o.p(what, s.add("b") + "" + s.add("a") + s.add("b") + s.addAll(Arrays.asList("c", "a")) + " " + s.size() + s.contains("a") + s.contains("z") + " " + (ordered ? s.toString() : new TreeSet<>(s).toString()) + " " + s.remove("a") + s.remove("a") + " " + s.equals(new HashSet<>(Arrays.asList("c", "b"))) + " " + (s.hashCode() == new HashSet<>(s).hashCode()));
        if (s instanceof CopyOnWriteArraySet) s.remove("b"); else { Iterator<String> i = s.iterator(); while (i.hasNext()) if (i.next().equals("b")) i.remove(); }
        o.p("left", s + " " + s.retainAll(Collections.singleton("c")) + s.removeAll(Collections.singleton("c")) + " " + s.isEmpty());
    }

    static void run(Out o) throws Exception {
        copies(o);
        for (List<String> l : Arrays.asList(new ArrayList<String>(), new LinkedList<String>(), new Vector<String>(), new Plain(), new Stack<String>())) list(o, l);
        queue(o, new ArrayDeque<>()); queue(o, new LinkedList<>());
        set(o, "hash set", new HashSet<>(), false); set(o, "linked set", new LinkedHashSet<>(), true); set(o, "tree set", new TreeSet<>(), true); set(o, "concurrent set", ConcurrentHashMap.newKeySet(), false); set(o, "set of a map", Collections.newSetFromMap(new HashMap<>()), false); set(o, "copied set", new CopyOnWriteArraySet<>(), true); set(o, "skip list", new ConcurrentSkipListSet<>(), true); set(o, "synchronized", Collections.synchronizedSet(new LinkedHashSet<>()), true);
        Set<String> same = Collections.newSetFromMap(new IdentityHashMap<>()); String k1 = new String("x"), k2 = new String("x"); o.p("set of objects", same.add(k1) + "" + same.add(k1) + same.add(k2) + same.size() + same.contains("x") + same.contains(k2) + same.remove("x") + same.remove(k1) + same);
        Fixed f = new Fixed(); o.p("computed", f + " " + f.indexOf(9) + " " + f.contains(16) + " " + f.subList(1, 4) + " " + f.stream().mapToInt(x -> x).sum() + " " + new ArrayList<>(f)); o.e("cannot add", () -> f.add(1)); o.e("cannot set", () -> f.set(0, 1)); o.e("cannot remove", () -> f.remove(0));
        Bag bag = new Bag(); o.p("bag", bag + " " + bag.contains(2) + bag.contains(9) + " " + bag.isEmpty() + " " + Arrays.toString(bag.toArray()) + " " + new TreeSet<>(bag) + " " + bag.containsAll(Arrays.asList(1, 2))); o.e("cannot add", () -> bag.add(1)); o.e("cannot remove from it", () -> bag.remove(3));

        PriorityQueue<Integer> p = new PriorityQueue<>(Arrays.asList(5, 1, 4, 1, 3)); StringBuilder b = new StringBuilder(p.peek() + " " + p.size() + " " + p.remove(4) + " "); while (!p.isEmpty()) b.append(p.poll()); o.p("priority", b);
        PriorityQueue<String> ps = new PriorityQueue<>(11, Comparator.comparing(String::length).reversed()); ps.addAll(Arrays.asList("a", "ccc", "bb")); o.p("longest", ps.poll() + ps.poll() + ps.poll() + ps.poll());
        TreeSet<Integer> t = new TreeSet<>(Arrays.asList(10, 20, 30, 40, 50));
        o.p("tree", t.first() + " " + t.last() + " " + t.floor(25) + t.floor(20) + t.floor(5) + " " + t.lower(20) + " " + t.ceiling(25) + t.ceiling(30) + t.ceiling(55) + " " + t.higher(30) + " " + t.headSet(30) + t.headSet(30, true) + t.tailSet(30) + t.tailSet(30, false) + t.subSet(20, 40) + t.subSet(20, false, 40, true) + " " + t.descendingSet() + " " + t.pollFirst() + t.pollLast() + " " + t);
        t.headSet(30).clear(); o.p("part of a tree", t); SortedSet<Integer> tail = t.tailSet(35); t.add(37); o.p("a view", tail + " " + tail.size()); tail.add(36); o.p("a view back", t); o.e("outside", () -> tail.add(3));
        TreeMap<String, Integer> tm = new TreeMap<>(String.CASE_INSENSITIVE_ORDER); tm.put("b", 1); tm.put("A", 2); tm.put("B", 3); tm.put("c", 4);
        o.p("tree map", tm + " " + tm.firstKey() + tm.lastKey() + " " + tm.firstEntry() + tm.lastEntry() + " " + tm.floorKey("bb") + tm.ceilingKey("bb") + tm.lowerKey("a") + tm.higherKey("a") + " " + tm.floorEntry("z") + tm.higherEntry("z") + " " + tm.headMap("c") + tm.tailMap("b", false) + tm.subMap("a", "c") + " " + tm.descendingMap() + tm.descendingKeySet() + " " + tm.navigableKeySet().headSet("c") + " " + tm.pollFirstEntry() + tm.pollLastEntry() + tm);
        SortedMap<String, Integer> head = tm.headMap("m"); tm.put("k", 9); head.put("d", 5); o.p("a view of a map", head + " " + tm + " " + head.size()); head.clear(); o.p("cleared", tm);

        List<Integer> n = new ArrayList<>(Arrays.asList(5, 2, 9, 1));
        Collections.sort(n); o.p("collections", n + " " + Collections.binarySearch(n, 5) + Collections.binarySearch(n, 3) + Collections.binarySearch(n, 100) + " " + Collections.max(n) + Collections.min(n) + Collections.max(n, Comparator.reverseOrder()) + " " + Collections.frequency(Arrays.asList(1, 2, 1), 1) + " " + Collections.disjoint(n, Arrays.asList(7, 8)) + " " + Collections.nCopies(3, "x") + Collections.emptyList() + Collections.singletonList(1) + Collections.emptyMap());
        Collections.reverse(n); Collections.swap(n, 0, 3); o.p("swapped", n); Collections.addAll(n, 7, 8); Collections.fill(n.subList(0, 2), 0); o.p("filled", n); Collections.shuffle(n, new Random(42)); o.p("shuffled", n); Collections.shuffle(n, new Random(7)); o.p("again", n);
        for (Collection<Integer> c : Arrays.<Collection<Integer>>asList(Collections.unmodifiableList(n), Collections.singleton(1), Collections.unmodifiableSet(new HashSet<>(n)), Arrays.asList(1, 2), List.of(1, 2), Collections.emptyList(), Collections.unmodifiableCollection(n))) { o.e("fixed", () -> c.add(1)); o.e("fixed too", () -> { c.clear(); return c.size(); }); }
        o.e("fixed map", () -> Collections.unmodifiableMap(new HashMap<>()).put("a", 1)); o.e("null in a list", () -> List.of(1, null)); o.e("map of twice", () -> Map.of("a", 1, "a", 2));
        o.t("set of twice", () -> Set.of("a", "b", "a")); o.e("null in a set", () -> Set.of(1, null)); o.e("null in a map", () -> Map.of("a", null)); o.e("copy with null", () -> List.copyOf(Arrays.asList(1, null))); o.e("copy of none", () -> List.copyOf(null)); o.e("entry of null", () -> Map.entry("a", null)); o.t("entries twice", () -> Map.ofEntries(Map.entry("a", 1), Map.entry("a", 2)));
        o.p("of", List.of() + "" + List.of(1).size() + Set.of() + new TreeSet<>(Set.of(3, 1, 2)) + new TreeSet<>(Set.copyOf(Arrays.asList(4, 4, 5))) + Map.of() + new TreeMap<>(Map.of("b", 2, "a", 1)) + new TreeMap<>(Map.ofEntries(Map.entry("z", 26), Map.entry("y", 25))) + List.of(new Integer[] {7, 8}) + List.copyOf(new TreeSet<>(Arrays.asList(9, 8))) + Set.of(1, 2).contains(2) + Map.of(1, 2).equals(new HashMap<>(Map.of(1, 2))) + Set.of(1, 2).hashCode() + List.of(1, 2, 3).equals(Arrays.asList(1, 2, 3)));
        for (Set<Integer> x : Arrays.asList(Set.of(1, 2), Set.copyOf(Arrays.asList(1)))) { o.e("fixed set", () -> x.add(3)); o.e("fixed set", () -> x.remove(1)); o.e("fixed set", () -> { Iterator<Integer> i = x.iterator(); i.next(); i.remove(); return 0; }); o.e("fixed set", () -> { x.clear(); return 0; }); }
        for (Map<Integer, Integer> x : Arrays.asList(Map.of(1, 2), Map.copyOf(new HashMap<>(Map.of(3, 4))))) { o.e("fixed map", () -> x.put(3, 3)); o.e("fixed map", () -> x.remove(1)); o.e("fixed map", () -> { x.entrySet().iterator().next().setValue(4); return 0; }); o.e("fixed map", () -> x.merge(1, 1, Integer::sum)); o.e("fixed map", () -> x.keySet().removeIf(k -> true)); o.e("fixed map", () -> { x.clear(); return 0; }); }
        List<Integer> sync = Collections.synchronizedList(new ArrayList<>(n)), checked = Collections.checkedList(new ArrayList<>(n), Integer.class); sync.add(1); checked.add(2); o.p("wrapped", sync + " " + checked + " " + sync.equals(checked) + " " + Collections.unmodifiableList(n).equals(n) + " " + Collections.unmodifiableMap(tm));

        int[] a = {5, 3, 9, 1}; int[] c = a.clone(); Arrays.sort(c); Integer[] boxed = {5, 3, 9, 1}; Arrays.sort(boxed, Collections.reverseOrder()); Arrays.sort(a, 1, 3);
        o.p("arrays", Arrays.toString(a) + Arrays.toString(c) + Arrays.toString(boxed) + " " + Arrays.binarySearch(c, 9) + Arrays.binarySearch(c, 4) + " " + Arrays.equals(a, c) + Arrays.equals(c, new int[]{1, 3, 5, 9}) + " " + Arrays.hashCode(a) + " " + Arrays.toString(Arrays.copyOf(a, 6)) + Arrays.toString(Arrays.copyOfRange(a, 2, 5)) + " " + Arrays.deepToString(new int[][]{{1}, {2, 3}, null}) + Arrays.deepEquals(new int[][]{{1}}, new int[][]{{1}}) + Arrays.deepHashCode(new Object[]{1, new int[]{2}}));
        Arrays.fill(a, 7); Arrays.fill(a, 1, 2, 0); Integer[] set = new Integer[4]; Arrays.setAll(set, i -> i * 2); o.p("filled", Arrays.toString(a) + Arrays.toString(set) + Arrays.stream(c).sum() + Arrays.stream(set, 1, 3).map(String::valueOf).collect(Collectors.joining("/")) + " " + Arrays.asList(set).indexOf(4)); List<Integer> through = Arrays.asList(set); through.set(0, 99); o.p("written through", set[0] + " " + through); o.e("no room", () -> through.add(1));
        o.e("changed meanwhile", () -> { List<Integer> x = new ArrayList<>(Arrays.asList(1, 2, 3)); for (Integer y : x) x.remove(y); return x; });
        List<Integer> cow = new CopyOnWriteArrayList<>(Arrays.asList(1, 2, 3)); for (Integer y : cow) cow.add(y * 10); o.p("copy on write", cow); o.e("its iterator", () -> { Iterator<Integer> i = cow.iterator(); i.next(); i.remove(); return 0; });
        LinkedHashMap<String, Integer> lru = new LinkedHashMap<String, Integer>(16, .75f, true) { @Override protected boolean removeEldestEntry(Map.Entry<String, Integer> e) { return size() > 3; } }; for (String s : "a b c".split(" ")) lru.put(s, 1); lru.get("a"); lru.put("d", 2); lru.getOrDefault("c", 0); o.p("least used", lru);
        IdentityHashMap<Object, Integer> id = new IdentityHashMap<>(); String s1 = new String("k"), s2 = new String("k"); id.put(s1, 1); id.put(s2, 2); o.p("identity", id.size() + " " + id.get(s1) + id.get(s2) + id.get(new String("k")) + " " + id.containsKey(s1));
        Hashtable<String, Integer> ht = new Hashtable<>(); ht.put("a", 1); o.p("hashtable", ht + " " + ht.contains(1) + ht.containsKey("a") + " " + ht.keys().nextElement() + ht.elements().nextElement()); o.e("null in it", () -> ht.put("a", null)); o.e("null key", () -> new ConcurrentHashMap<String, String>().put(null, "")); o.e("null in a deque", () -> new ArrayDeque<>().add(null)); o.e("null in a tree", () -> new TreeMap<String, String>().put(null, ""));
        o.p("random", new Random(1).ints(5, 0, 100).boxed().collect(Collectors.toList()) + " " + new Random(5).nextLong() + " " + new Random(5).nextGaussian() + " " + new Random(5).nextDouble() + " " + new Random(5).nextFloat() + " " + new Random(5).nextBoolean() + " " + new Random(5).nextInt() + " " + new Random(5).nextInt(1000)); byte[] rb = new byte[7]; new Random(9).nextBytes(rb); o.p("random bytes", Arrays.toString(rb));
        queue(o, new LinkedBlockingDeque<>()); queue(o, new ConcurrentLinkedDeque<>());
    }
    static void copies(Out o) {
        Object[] a = {"a", "b", null};
        o.p("typed copy", Arrays.copyOf(a, 4, String[].class).getClass() + " " + Arrays.copyOfRange(a, 1, 3, CharSequence[].class).getClass() + " " + Arrays.copyOf(new String[] {"a"}, 2).getClass() + " " + Arrays.copyOf(new String[] {"a"}, 2, Object[].class).getClass());
        o.e("wrong type", () -> Arrays.copyOf(a, 2, Integer[].class));
        o.t("negative", () -> Arrays.copyOf(a, -1));
        o.e("from after the end", () -> Arrays.copyOfRange(a, 4, 5));
        o.e("from before the start", () -> Arrays.copyOfRange(a, -1, 2));
        o.t("the wrong way round", () -> Arrays.copyOfRange(a, 2, 1));
        o.p("past the end", Arrays.copyOfRange(new int[] {1, 2, 3}, 3, 5));
    }
}
