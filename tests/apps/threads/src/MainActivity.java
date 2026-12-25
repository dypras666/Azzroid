package id.azzura.test.threads;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.widget.TextView;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/** Checks threads that wait, above all in the middle of a call that Azzroid carries out itself. The screen must go on meanwhile. */
public class MainActivity extends Activity {
    private final StringBuilder wrong = new StringBuilder();
    private int count;
    private TextView view;
    private final Handler main = new Handler();
    private volatile int ticks;
    private final Runnable tick = new Runnable() { public void run() { ticks++; main.postDelayed(this, 10); } };

    private synchronized void eq(String what, Object want, Object got) { count++; if (!Objects.equals(want, got)) wrong.append(what).append(": wanted ").append(want).append(", got ").append(got).append('\n'); }
    /** Between the two, in milliseconds. */
    private void took(String what, long since, long least, long most) { long t = SystemClock.elapsedRealtime() - since; count++; if (t < least || t > most) wrong.append(what).append(" took ").append(t).append(" ms\n"); }
    private static long now() { return SystemClock.elapsedRealtime(); }
    private static void nap(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { throw new RuntimeException("interrupted"); } }
    interface Part { void run() throws Exception; }
    private void part(String name, Part p) { try { p.run(); } catch (Throwable t) { synchronized (this) { wrong.append(name).append(": ").append(t).append('\n'); } t.printStackTrace(); } }

    /** The wait ends as soon as what it waits for has happened, not when its time is over. */
    private void early() throws Exception {
        ExecutorService ex = Executors.newCachedThreadPool();
        long t = now(); Future<Integer> f = ex.submit(() -> { nap(30); return 7; }); eq("future", 7, f.get(5, TimeUnit.SECONDS)); took("future", t, 25, 400);
        t = now(); CountDownLatch l = new CountDownLatch(1); ex.execute(() -> { nap(30); l.countDown(); }); eq("latch", true, l.await(5, TimeUnit.SECONDS)); took("latch", t, 25, 400);
        t = now(); Semaphore s = new Semaphore(0); ex.execute(() -> { nap(30); s.release(); }); eq("semaphore", true, s.tryAcquire(5, TimeUnit.SECONDS)); took("semaphore", t, 25, 400);
        t = now(); BlockingQueue<String> q = new LinkedBlockingQueue<>(); ex.execute(() -> { nap(30); q.add("x"); }); eq("queue", "x", q.poll(5, TimeUnit.SECONDS)); took("queue", t, 25, 400);
        t = now(); Thread j = new Thread(() -> nap(30)); j.start(); j.join(5000); took("join", t, 25, 400);
        ReentrantLock k = new ReentrantLock(); CountDownLatch held = new CountDownLatch(1); ex.execute(() -> { k.lock(); held.countDown(); nap(40); k.unlock(); }); held.await(); t = now(); eq("tryLock", true, k.tryLock(5, TimeUnit.SECONDS)); took("tryLock", t, 10, 400); k.unlock();
        t = now(); eq("too late", null, q.poll(50, TimeUnit.MILLISECONDS)); took("too late", t, 45, 300);
        t = now(); eq("no latch", false, new CountDownLatch(1).await(50, TimeUnit.MILLISECONDS)); took("no latch", t, 45, 300);
        Condition c = k.newCondition(); k.lock(); t = now(); long left = c.awaitNanos(40_000_000L); k.unlock(); eq("awaitNanos", true, left <= 0); took("awaitNanos", t, 35, 300);
        k.lock(); ex.execute(() -> { nap(20); k.lock(); c.signalAll(); k.unlock(); }); left = c.awaitNanos(5_000_000_000L); k.unlock(); eq("awaitNanos left", true, left > 4_000_000_000L && left < 5_000_000_000L);
        t = now(); Thread sleeper = new Thread(() -> { try { Thread.sleep(5000); eq("sleeper", 0, 1); } catch (InterruptedException e) { eq("sleeper", false, Thread.currentThread().isInterrupted()); } }); sleeper.start(); nap(20); sleeper.interrupt(); sleeper.join(); took("interrupt", t, 15, 400);
        ex.shutdown(); eq("terminated", true, ex.awaitTermination(2, TimeUnit.SECONDS));
    }

    /** Waits inside forEach, computeIfAbsent, a comparator, a static initialiser. The main thread goes on. */
    static class Slow { static final int VALUE; static { nap(120); VALUE = 5; } }
    private void nested() throws Exception {
        List<Integer> got = Collections.synchronizedList(new ArrayList<>());
        int before = ticks; long t = now();
        Thread[] ts = new Thread[6];
        for (int i = 0; i < ts.length; i++) { final int n = i; ts[i] = new Thread(() -> Arrays.asList(1, 2, 3).forEach(x -> { nap(50); got.add(n * 10 + x); })); ts[i].start(); }
        for (Thread x : ts) x.join();
        took("side by side", t, 145, 700); eq("all of them", 18, got.size()); Collections.sort(got); eq("each once", 18, new HashSet<>(got).size()); eq("last", 53, got.get(17));
        count++; if (ticks - before < 5) wrong.append("the screen stood still: ").append(ticks - before).append(" ticks\n");
        Map<String, String> m = new HashMap<>(); eq("computeIfAbsent", "v", m.computeIfAbsent("k", k -> { nap(30); return "v"; }));
        List<String> v = new ArrayList<>(Arrays.asList("c", "a", "b")); v.sort((a, b) -> { nap(5); return a.compareTo(b); }); eq("sort", "[a, b, c]", v.toString());
        int[] seen = new int[2]; Thread a = new Thread(() -> seen[0] = Slow.VALUE), b = new Thread(() -> { nap(20); seen[1] = Slow.VALUE; }); a.start(); b.start(); a.join(); b.join(); eq("class made once", "[5, 5]", Arrays.toString(seen));
        Object lock = new Object(); StringBuilder order = new StringBuilder();
        Thread w = new Thread(() -> Collections.singletonList(1).forEach(x -> { synchronized (lock) { order.append("w"); try { lock.wait(5000); } catch (InterruptedException e) { order.append("!"); } order.append("W"); } }));
        w.start(); nap(30); synchronized (lock) { order.append("n"); lock.notifyAll(); nap(20); order.append("N"); } w.join(); eq("wait inside", "wnNW", order.toString());
        AtomicInteger spun = new AtomicInteger(); Thread busy = new Thread(() -> Collections.singletonList(1).forEach(x -> { for (int i = 0; i < 3_000_000; i++) spun.incrementAndGet(); })); before = ticks; busy.start(); busy.join(); eq("spun", 3_000_000, spun.get()); count++; if (ticks - before < 3) wrong.append("work inside a call held up the screen\n");
        // Deep recursion on a thread of its own ends with an error, not with the end of the program.
        Throwable[] deep = new Throwable[1]; Thread d = new Thread(() -> { try { dive(0); } catch (Throwable e) { deep[0] = e; } }); d.start(); d.join(); eq("dive", "java.lang.StackOverflowError", deep[0].getClass().getName());
    }
    private static void dive(int n) { Collections.singletonList(n).forEach(x -> dive(x + 1)); }

    /** Garbage is collected although threads wait: 300 MB pass through here. */
    private void garbage() throws Exception {
        CountDownLatch stop = new CountDownLatch(1); Thread[] ts = new Thread[8]; int[] sums = new int[8];
        for (int i = 0; i < ts.length; i++) { final int n = i; ts[i] = new Thread(() -> { List<int[]> mine = new ArrayList<>(); for (int k = 0; k < 50; k++) mine.add(new int[] { n, k }); try { stop.await(); } catch (InterruptedException e) { } for (int[] x : mine) sums[n] += x[0] * 1000 + x[1]; }); ts[i].start(); }
        HandlerThread h = new HandlerThread("h"); h.start(); Handler hh = new Handler(h.getLooper()); String[] kept = new String[1]; hh.post(() -> { String s = "kept " + ticks; int n = ticks; try { stop.await(); } catch (InterruptedException e) { } kept[0] = s.equals("kept " + n) ? "yes" : s; });
        long sum = 0; for (int i = 0; i < 300; i++) { byte[] b = new byte[1 << 20]; b[i] = 1; sum += b[i]; String s = "x" + i; sum += s.length(); }
        Runtime r = Runtime.getRuntime(); eq("sum", true, sum > 300); stop.countDown(); for (Thread t : ts) t.join(); h.quitSafely(); h.join(2000);
        for (int n = 0; n < 8; n++) eq("sum " + n, 50 * n * 1000 + 1225, sums[n]); eq("kept", "yes", kept[0]);
    }

    /** What repeats keeps its pace and can be stopped, also from inside. */
    private void timers() throws Exception {
        ScheduledExecutorService ex = Executors.newScheduledThreadPool(1); AtomicInteger n = new AtomicInteger(); long t = now(); CountDownLatch five = new CountDownLatch(5);
        ScheduledFuture<?> f = ex.scheduleAtFixedRate(() -> { n.incrementAndGet(); five.countDown(); }, 20, 20, TimeUnit.MILLISECONDS); eq("five", true, five.await(3, TimeUnit.SECONDS)); took("five", t, 90, 500); f.cancel(false); int at = n.get(); nap(80); eq("cancelled", true, n.get() <= at + 1);
        Timer timer = new Timer(); CountDownLatch once = new CountDownLatch(1); t = now(); timer.schedule(new TimerTask() { public void run() { once.countDown(); } }, 40); eq("timer", true, once.await(3, TimeUnit.SECONDS)); took("timer", t, 35, 400); timer.cancel(); ex.shutdownNow();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        view = new TextView(this); view.setText("running"); setContentView(view);
        main.post(tick);
        new Thread(() -> {
            long t = now();
            part("early", this::early); part("nested", this::nested); part("garbage", this::garbage); part("timers", this::timers);
            String s = wrong.length() == 0 ? "ALL " + count + " CHECKS PASS" : wrong.toString(); long d = now() - t;
            main.post(() -> { view.setText(s + "\n" + d + " ms"); main.removeCallbacks(tick); });
        }).start();
    }
}
