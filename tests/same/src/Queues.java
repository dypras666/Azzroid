package same;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;

/** The queues of java.util.concurrent. */
class Queues {
    interface Work { void run() throws Exception; }
    /** A thread that keeps what it was stopped by. */
    static class T extends Thread {
        final Work w; volatile Throwable end;
        T(Work w) { this.w = w; setDaemon(true); }
        public void run() { try { w.run(); } catch (Throwable t) { end = t; } }
        static T go(Work w) { T t = new T(w); t.start(); return t; }
        /** Until it waits (or has ended). */
        T waits() throws Exception { while (true) { State s = getState(); if (s != State.RUNNABLE && s != State.NEW) return this; Thread.sleep(1); } }
        String over() throws Exception { join(20000); return isAlive() ? "still there: " + getState() : end == null ? "fine" : end.getClass().getName(); }
    }
    static String no(Work w) { try { w.run(); return "nothing thrown"; } catch (Throwable t) { return t.getClass().getName(); } }

    static class Late implements Delayed {
        final String name; final long at;
        Late(String name, long ms) { this.name = name; at = System.nanoTime() + ms * 1_000_000; }
        public long getDelay(TimeUnit u) { return u.convert(at - System.nanoTime(), TimeUnit.NANOSECONDS); }
        public int compareTo(Delayed d) { return Long.compare(at, ((Late) d).at); }
        public String toString() { return name; }
    }

    static void run(Out o) throws Exception {
        Map<String, Supplier<Queue<Integer>>> all = new LinkedHashMap<>();
        all.put("LBQ", LinkedBlockingQueue::new); all.put("LBQ4", () -> new LinkedBlockingQueue<>(4)); all.put("ABQ4", () -> new ArrayBlockingQueue<>(4)); all.put("ABQ fair", () -> new ArrayBlockingQueue<>(4, true)); all.put("LBD", LinkedBlockingDeque::new); all.put("LBD4", () -> new LinkedBlockingDeque<>(4)); all.put("PBQ", PriorityBlockingQueue::new); all.put("LTQ", LinkedTransferQueue::new); all.put("CLQ", ConcurrentLinkedQueue::new); all.put("CLD", ConcurrentLinkedDeque::new);
        for (String n : all.keySet()) { plain(o, n, all.get(n)); if (all.get(n).get() instanceof BlockingQueue) blocking(o, n, () -> (BlockingQueue<Integer>) all.get(n).get()); if (all.get(n).get() instanceof Deque) deque(o, n, (Deque<Integer>) all.get(n).get()); }
        limits(o); synchronous(o, false); synchronous(o, true); transfer(o); delays(o); priorities(o); iterators(o); many(o, all);
    }

    static void plain(Out o, String n, Supplier<Queue<Integer>> make) throws Exception {
        Queue<Integer> q = make.get(); if (n.equals("PBQ")) { heap(o, (PriorityBlockingQueue<Integer>) q); return; } n += " ";
        o.p(n + "empty", q.isEmpty() + " " + q.size() + " " + q.peek() + " " + q.poll() + " " + q + " " + no(q::element) + " " + no(q::remove) + " " + q.contains(1) + " " + q.remove((Object) 1) + " " + q.iterator().hasNext() + " " + no(() -> q.iterator().next()) + " " + Arrays.toString(q.toArray()));
        o.p(n + "null", no(() -> q.offer(null)) + " " + no(() -> q.add(null)) + " " + q.contains(null) + " " + no(() -> q.remove(null)) + " " + no(() -> q.addAll(null)) + " " + no(() -> q.addAll(Arrays.asList(1, null))) + " " + q); q.clear();
        o.p(n + "filled", q.offer(3) + " " + q.add(1) + " " + q.offer(2) + " " + q + " " + q.size() + " " + q.peek() + " " + q.element() + " " + q.contains(2) + " " + q.contains(9));
        o.p(n + "arrays", Arrays.toString(q.toArray()) + " " + Arrays.toString(q.toArray(new Integer[0])) + " " + Arrays.toString(q.toArray(new Integer[] {7, 7, 7, 7, 7})));
        o.p(n + "taken", q.poll() + " " + q.remove() + " " + q + " " + q.size()); q.add(5); q.add(5); q.add(6); o.p(n + "removed", q.remove(5) + " " + q + " " + q.remove(77) + " " + q.removeAll(Arrays.asList(6, 2)) + " " + q + " " + q.retainAll(Arrays.asList(8)) + " " + q);
        o.p(n + "addAll", q.addAll(Arrays.asList(9, 8, 7)) + " " + q + " " + q.addAll(new ArrayList<>()) + " " + no(() -> q.addAll(q)) + " " + q.containsAll(Arrays.asList(7, 9)) + " " + q.removeIf(x -> x == 8) + " " + q); int[] s = new int[1]; q.forEach(x -> s[0] += x); for (int x : q) s[0] += x; o.p(n + "each", s[0] + " " + q.stream().mapToInt(x -> x).sum()); q.clear(); o.p(n + "cleared", q + " " + q.isEmpty());
        Iterator<Integer> i = q.iterator(); for (int k = 0; k < 4; k++) q.add(k); i = q.iterator(); i.next(); int second = i.next(); i.remove(); Iterator<Integer> f = i; o.p(n + "iterator removes", second + " " + q + " " + no(f::remove)); while (i.hasNext()) i.next(); o.p(n + "at the end", no(f::next));
    }

    static List<Integer> sorted(Collection<Integer> c) { List<Integer> l = new ArrayList<>(c); Collections.sort(l); return l; }
    /** The order inside of a heap is nobody's business. */
    static void heap(Out o, PriorityBlockingQueue<Integer> q) {
        o.p("PBQ empty", q.isEmpty() + " " + q.peek() + " " + q.poll() + " " + q + " " + no(q::element) + " " + no(q::remove) + " " + q.contains(1) + " " + q.remove((Object) 1) + " " + no(() -> q.offer(null)) + " " + no(() -> q.addAll(q)) + " " + no(() -> q.iterator().next())); q.addAll(Arrays.asList(5, 3, 9, 1, 7)); o.p("PBQ", sorted(q) + " " + q.size() + " " + q.peek() + " " + q.contains(9) + " " + q.remove(9) + " " + q.remove(9) + " " + q.poll() + " " + sorted(q) + " " + q.toArray().length + " " + q.toArray(new Integer[0]).length); Iterator<Integer> i = q.iterator(); int gone = i.next(); i.remove(); o.p("PBQ iterator", q.contains(gone) + " " + q.size() + " " + no(i::remove)); q.removeIf(x -> x > 1); o.p("PBQ removeIf", q); q.addAll(Arrays.asList(2, 1)); o.p("PBQ retained", q.retainAll(Arrays.asList(1)) + " " + q); q.clear(); o.p("PBQ cleared", q);
    }

    static void blocking(Out o, String n, Supplier<BlockingQueue<Integer>> make) throws Exception {
        BlockingQueue<Integer> q = make.get(); n += " blocking ";
        long s = System.nanoTime(); o.p(n + "too late", q.poll(3, TimeUnit.MILLISECONDS) + " " + (System.nanoTime() - s >= 3_000_000) + " " + q.poll(0, TimeUnit.SECONDS) + " " + q.poll(-1, TimeUnit.SECONDS)); int[] got = new int[3]; T a = T.go(() -> got[0] = q.take()).waits(); o.p(n + "take waits", a.getState()); q.put(4); o.p(n + "and gets", a.over() + " " + got[0] + " " + q.size());
        a = T.go(() -> got[0] = q.poll(30, TimeUnit.SECONDS)).waits(); o.p(n + "poll waits", a.getState()); q.add(5); o.p(n + "and gets", a.over() + " " + got[0]); a = T.go(q::take).waits(); a.interrupt(); o.p(n + "interrupted", a.over() + " " + q.size()); a = T.go(() -> q.poll(30, TimeUnit.SECONDS)).waits(); a.interrupt(); o.p(n + "poll interrupted", a.over()); q.add(1); a = T.go(() -> { Thread.currentThread().interrupt(); q.take(); }); o.p(n + "interrupted before", a.over() + " " + q.size()); a = T.go(() -> { Thread.currentThread().interrupt(); if (q.poll() == null) throw new Error(); q.offer(1); }); o.p(n + "poll() does not mind", a.over() + " " + q.size());
        List<Integer> l = new ArrayList<>(); q.add(2); q.add(3); o.p(n + "drained", q.drainTo(l, 2) + " " + l + " " + q + " " + q.drainTo(l) + " " + l + " " + q.drainTo(l) + " " + q.drainTo(l, 0) + " " + q.drainTo(l, -1) + " " + no(() -> q.drainTo(null)) + " " + no(() -> q.drainTo(q)) + " " + no(() -> q.drainTo(null, 1)));
        // In order: who waits first is served first.
        List<Integer> r = Collections.synchronizedList(new ArrayList<>()); T[] t = new T[3]; for (int i = 0; i < 3; i++) { int k = i; t[i] = T.go(() -> r.add(q.take() * 10 + k)).waits(); } for (int i = 0; i < 3; i++) { q.put(i); while (r.size() <= i) Thread.sleep(1); } for (T x : t) x.join(); o.p(n + "first come, first served", r); o.p(n + "null", no(() -> q.put(null)) + " " + no(() -> q.offer(null, 1, TimeUnit.SECONDS)) + " " + no(() -> q.poll(1, null)));
    }

    static void deque(Out o, String n, Deque<Integer> q) throws Exception {
        n += " deque "; q.addFirst(2); q.addLast(3); q.push(1); o.p(n + "filled", q + " " + q.getFirst() + " " + q.getLast() + " " + q.peekFirst() + " " + q.peekLast() + " " + q.offerFirst(0)); q.pollLast(); q.offerLast(2); Iterator<Integer> d = q.descendingIterator(); StringBuilder b = new StringBuilder(); while (d.hasNext()) { int x = d.next(); b.append(x); if (x == 1) d.remove(); } o.p(n + "backwards", b + " " + q); o.p(n + "occurrences", q.removeLastOccurrence(2) + " " + q + " " + q.removeFirstOccurrence(2) + " " + q + " " + q.removeFirstOccurrence(2) + " " + no(() -> q.removeLastOccurrence(null)) + " " + no(() -> q.removeFirstOccurrence(null))); q.clear(); o.p(n + "empty", no(q::getFirst) + " " + no(q::getLast) + " " + no(q::removeFirst) + " " + no(q::removeLast) + " " + no(q::pop) + " " + q.pollFirst() + " " + q.pollLast() + " " + q.peekFirst() + " " + q.peekLast() + " " + no(() -> q.addFirst(null)) + " " + no(() -> q.offerLast(null)));
        if (!(q instanceof BlockingDeque)) return;
        BlockingDeque<Integer> q2 = (BlockingDeque<Integer>) q; int[] got = new int[2]; T a = T.go(() -> got[0] = q2.takeLast()).waits(), c = T.go(() -> got[1] = q2.takeFirst()).waits(); q2.putFirst(1); q2.putLast(2); o.p(n + "takes", a.over() + " " + c.over() + " " + (got[0] + got[1]) + " " + q2.pollFirst(1, TimeUnit.MILLISECONDS) + " " + q2.pollLast(1, TimeUnit.MILLISECONDS) + " " + q2.offerFirst(5, 1, TimeUnit.SECONDS) + " " + q2.offerLast(6, 1, TimeUnit.SECONDS) + " " + q2);
    }

    static void limits(Out o) throws Exception {
        o.p("no room at all", no(() -> new ArrayBlockingQueue<>(0)) + " " + no(() -> new LinkedBlockingQueue<>(0)) + " " + no(() -> new LinkedBlockingDeque<>(-1)) + " " + no(() -> new PriorityBlockingQueue<>(0)) + " " + no(() -> new ArrayBlockingQueue<>(1, false, Arrays.asList(1, 2))) + " " + new ArrayBlockingQueue<>(3, false, Arrays.asList(1, 2)) + " " + new LinkedBlockingQueue<>(Arrays.asList(1, 2)) + " " + new LinkedBlockingDeque<>(Arrays.asList(1, 2)) + " " + new ConcurrentLinkedQueue<>(Arrays.asList(1, 2)) + " " + new ConcurrentLinkedDeque<>(Arrays.asList(1, 2)) + " " + new LinkedTransferQueue<>(Arrays.asList(1, 2)) + " " + new PriorityBlockingQueue<>(Arrays.asList(2, 1)) + " " + no(() -> new LinkedBlockingQueue<>((Collection<Integer>) null)));
        o.p("room without end", new LinkedBlockingQueue<>().remainingCapacity() + " " + new LinkedBlockingDeque<>().remainingCapacity() + " " + new PriorityBlockingQueue<>().remainingCapacity() + " " + new LinkedTransferQueue<>().remainingCapacity() + " " + new DelayQueue<Late>().remainingCapacity() + " " + new SynchronousQueue<>().remainingCapacity());
        for (BlockingQueue<Integer> q : Arrays.asList(new ArrayBlockingQueue<Integer>(2), new LinkedBlockingQueue<Integer>(2), new LinkedBlockingDeque<Integer>(2))) {
            String n = q.getClass().getSimpleName() + " of two "; q.put(1); o.p(n + "room", q.remainingCapacity()); q.put(2); o.p(n + "full", q.remainingCapacity() + " " + q.offer(3) + " " + q.offer(3, 2, TimeUnit.MILLISECONDS) + " " + q.offer(3, 0, TimeUnit.SECONDS)); o.t(n + "add", () -> q.add(3));
            T a = T.go(() -> q.put(3)).waits(), b = T.go(() -> { if (!q.offer(4, 30, TimeUnit.SECONDS)) throw new Error(); }).waits(); o.p(n + "two wait", a.getState() + " " + b.getState() + " " + q); q.take(); o.p(n + "one goes on", a.over() + " " + b.getState() + " " + q); q.poll(); o.p(n + "the other, too", b.over() + " " + q); a = T.go(() -> q.put(5)).waits(); a.interrupt(); o.p(n + "interrupted", a.over() + " " + q); a = T.go(() -> { q.put(5); q.put(6); }).waits(); q.clear(); o.p(n + "cleared", a.over() + " " + q); a = T.go(() -> q.put(7)).waits(); q.remove(5); o.p(n + "removed", a.over() + " " + q); a = T.go(() -> { q.put(8); q.put(9); }).waits(); List<Integer> l = new ArrayList<>(); q.drainTo(l); o.p(n + "drained", a.over() + " " + l + " " + q); a = T.go(() -> q.put(10)).waits(); Iterator<Integer> i = q.iterator(); i.next(); i.remove(); o.p(n + "iterator", a.over() + " " + q);
        }
    }

    static void synchronous(Out o, boolean fair) throws Exception {
        SynchronousQueue<Integer> q = new SynchronousQueue<>(fair); String n = fair ? "fair sync " : "sync ";
        o.p(n + "alone", q.offer(1) + " " + q.poll() + " " + q.offer(1, 1, TimeUnit.MILLISECONDS) + " " + q.poll(1, TimeUnit.MILLISECONDS) + " " + q.peek() + " " + q.isEmpty() + " " + q.size() + " " + q.contains(1) + " " + q.remove(1) + " " + q + " " + q.iterator().hasNext() + " " + q.toArray().length + " " + no(() -> q.offer(null)) + " " + no(() -> q.put(null)) + " " + no(q::remove) + " " + no(q::element)); o.t(n + "add", () -> q.add(1));
        int[] got = new int[2]; T a = T.go(() -> got[0] = q.take()).waits(); o.p(n + "somebody waits", q.offer(5) + " " + a.over() + " " + got[0] + " " + q.offer(6)); a = T.go(() -> q.put(7)).waits(); o.p(n + "somebody brings", a.getState() + " " + q.poll() + " " + a.over() + " " + q.poll()); a = T.go(() -> got[0] = q.poll(30, TimeUnit.SECONDS)).waits(); q.put(8); o.p(n + "put", a.over() + " " + got[0]); a = T.go(() -> { if (!q.offer(9, 30, TimeUnit.SECONDS)) throw new Error(); }).waits(); o.p(n + "take", q.take() + " " + a.over()); a = T.go(q::take).waits(); a.interrupt(); o.p(n + "take interrupted", a.over() + " " + q.offer(1)); a = T.go(() -> q.put(1)).waits(); a.interrupt(); o.p(n + "put interrupted", a.over() + " " + q.poll()); a = T.go(() -> q.poll(2, TimeUnit.MILLISECONDS)); o.p(n + "gone", a.over() + " " + q.offer(1));
        T[] t = new T[3]; List<Integer> l = Collections.synchronizedList(new ArrayList<>()); for (int i = 0; i < 3; i++) { int k = i; t[i] = T.go(() -> q.put(k)).waits(); } for (int i = 0; i < 3; i++) l.add(q.take()); for (T x : t) x.join(); o.p(n + "order of those who bring", l); l.clear(); for (int i = 0; i < 3; i++) { int k = i; t[i] = T.go(() -> { q.take(); l.add(k); }).waits(); } for (int i = 0; i < 3; i++) { q.put(i); while (l.size() <= i) Thread.sleep(1); } o.p(n + "order of those who want", l); List<Integer> d = new ArrayList<>(); for (int i = 0; i < 2; i++) { int k = i; t[i] = T.go(() -> q.put(k)).waits(); } o.p(n + "drained", q.drainTo(d) + " " + d.size() + " " + t[0].over() + " " + t[1].over() + " " + no(() -> q.drainTo(q)));
        long[] sum = new long[2]; T p = T.go(() -> { for (int i = 1; i <= 500; i++) { q.put(i); sum[0] += i; } }), g = T.go(() -> { for (int i = 1; i <= 500; i++) { sum[1] += q.take(); } }); o.p(n + "500", p.over() + " " + g.over() + " " + sum[0] + " " + sum[1]);
    }

    static void transfer(Out o) throws Exception {
        LinkedTransferQueue<Integer> q = new LinkedTransferQueue<>(); o.p("transfer: nobody", q.tryTransfer(1) + " " + q.tryTransfer(1, 2, TimeUnit.MILLISECONDS) + " " + q + " " + q.hasWaitingConsumer() + " " + q.getWaitingConsumerCount() + " " + no(() -> q.transfer(null)) + " " + no(() -> q.tryTransfer(null))); int[] got = new int[1]; T a = T.go(() -> got[0] = q.take()).waits(); o.p("transfer: somebody", q.hasWaitingConsumer() + " " + q.getWaitingConsumerCount() + " " + q.size() + " " + q.peek() + " " + q.tryTransfer(5) + " " + a.over() + " " + got[0]); a = T.go(() -> q.transfer(6)).waits(); o.p("transfer waits", a.getState() + " " + q + " " + q.size() + " " + q.peek()); o.p("transfer taken", q.poll() + " " + a.over()); q.put(1); a = T.go(() -> q.transfer(2)).waits(); o.p("after another", q + " " + q.poll() + " " + a.getState() + " " + q.poll() + " " + a.over()); a = T.go(() -> q.transfer(3)).waits(); a.interrupt(); o.p("transfer interrupted", a.over() + " " + q); a = T.go(() -> { if (!q.tryTransfer(4, 30, TimeUnit.SECONDS)) throw new Error(); }).waits(); o.p("transfer in time", q.take() + " " + a.over()); a = T.go(q::take).waits(); a.interrupt(); o.p("take interrupted", a.over() + " " + q.hasWaitingConsumer() + " " + q.tryTransfer(1));
    }

    static void delays(Out o) throws Exception {
        DelayQueue<Late> q = new DelayQueue<>(); o.p("delays: empty", q.poll() + " " + q.peek() + " " + q.poll(1, TimeUnit.MILLISECONDS)); q.add(new Late("c", 40)); q.add(new Late("a", 10)); q.add(new Late("b", 25)); q.add(new Late("z", 100000)); o.p("not yet", q.poll() + " " + q.peek() + " " + q.size() + " " + q.poll(1, TimeUnit.MILLISECONDS) + " " + no(() -> q.offer(null))); long s = System.nanoTime(); o.p("in order", q.take() + " " + q.take() + " " + q.take() + " " + (System.nanoTime() - s >= 25_000_000L) + " " + q); T a = T.go(q::take).waits(); o.p("waits", a.getState()); q.put(new Late("n", 3)); o.p("a new first one", a.over() + " " + q); a = T.go(q::take).waits(); a.interrupt(); o.p("interrupted", a.over()); q.add(new Late("d", 0)); q.add(new Late("e", -5)); List<Late> l = new ArrayList<>(); o.p("drained", q.drainTo(l) + " " + l + " " + q); T[] t = new T[3]; for (int i = 0; i < 3; i++) t[i] = T.go(q::take).waits(); for (int i = 0; i < 3; i++) q.add(new Late("m" + i, 2)); o.p("three wait", t[0].over() + " " + t[1].over() + " " + t[2].over() + " " + q); q.clear(); o.p("cleared", q.isEmpty() + " " + q.remainingCapacity());
    }

    static void priorities(Out o) throws Exception {
        PriorityBlockingQueue<String> q = new PriorityBlockingQueue<>(5, Comparator.comparing(String::length).thenComparing(Comparator.reverseOrder())); for (String s : "ccc a bb dddd b aa".split(" ")) q.add(s); StringBuilder b = new StringBuilder(); while (!q.isEmpty()) b.append(q.take()).append(' '); o.p("priorities", b + " " + (q.comparator() != null) + " " + new PriorityBlockingQueue<Integer>().comparator() + " " + no(() -> { PriorityBlockingQueue<Object> x = new PriorityBlockingQueue<>(); x.add(new Object()); x.add(new Object()); })); PriorityBlockingQueue<Integer> r = new PriorityBlockingQueue<>(new TreeSet<>(Collections.<Integer>reverseOrder()) {{ add(1); add(5); add(3); }}); o.p("order of a set", r.poll() + " " + r.poll() + " " + r.poll());
        PriorityBlockingQueue<Integer> p = new PriorityBlockingQueue<>(); Random x = new Random(5); List<Integer> l = new ArrayList<>(); for (int i = 0; i < 300; i++) { int v = x.nextInt(1000); p.add(v); l.add(v); if (i % 3 == 0) { Integer w = p.poll(); Integer m = Collections.min(l); l.remove(m); if (!w.equals(m)) o.p("wrong", w + " " + m); } } Collections.sort(l); List<Integer> g = new ArrayList<>(); p.drainTo(g); o.p("sorted", g.equals(l));
    }

    static void iterators(Out o) throws Exception {
        // Weakly consistent: no exception, whatever happens meanwhile.
        for (Queue<Integer> q : Arrays.asList(new ConcurrentLinkedQueue<Integer>(), new ConcurrentLinkedDeque<Integer>(), new LinkedBlockingQueue<Integer>(), new LinkedBlockingDeque<Integer>(), new ArrayBlockingQueue<Integer>(50))) { for (int i = 0; i < 10; i++) q.add(i); int n = 0, last = -1; boolean up = true; Iterator<Integer> i = q.iterator(); while (i.hasNext()) { int v = i.next(); up &= v > last; last = v; n++; if (v == 3) { q.remove(5); q.remove(3); q.add(10); } if (v == 7) { q.poll(); q.poll(); } } o.p(q.getClass().getSimpleName() + " changes", up + " " + (n >= 9) + " " + q); i = q.iterator(); q.clear(); o.p("cleared behind it", i.hasNext() + " " + i.next()); }
    }

    static void many(Out o, Map<String, Supplier<Queue<Integer>>> all) throws Exception {
        // Three bring, three take: nothing gets lost, nothing comes twice, and what one brings stays in order.
        for (String n : all.keySet()) {
            Queue<Integer> q = all.get(n).get(); BlockingQueue<Integer> b = q instanceof BlockingQueue ? (BlockingQueue<Integer>) q : null; int each = 200; Set<Integer> seen = Collections.synchronizedSet(new HashSet<>()); boolean[] bad = new boolean[1]; T[] t = new T[6];
            for (int i = 0; i < 3; i++) { int k = i; t[i] = T.go(() -> { for (int j = 0; j < each; j++) if (b != null) b.put(j * 10 + k); else q.add(j * 10 + k); }); t[i + 3] = T.go(() -> { int[] last = {-1, -1, -1}; for (int j = 0; j < each; j++) { Integer v; if (b != null) v = b.take(); else while ((v = q.poll()) == null) Thread.yield(); if (!seen.add(v)) bad[0] = true; if (!n.equals("PBQ") && v <= last[v % 10]) bad[0] = true; last[v % 10] = v; } }); }
            StringBuilder s = new StringBuilder(); for (T x : t) s.append(x.over()).append(' '); o.p(n + " many", s + "" + seen.size() + " " + bad[0] + " " + q.size());
        }
        ConcurrentLinkedDeque<Integer> d = new ConcurrentLinkedDeque<>(); for (int i = 0; i < 100_000; i++) d.addLast(i); long sum = 0; while (d.size() > 1) { sum += d.pollFirst(); sum -= d.pollLast(); } o.p("both ends", sum + " " + d.size());
    }
}
