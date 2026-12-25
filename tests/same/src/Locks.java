package same;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.*;

/** Locks, conditions, monitors and everything else that threads wait for. The order comes from states and hand-overs, never from sleeping. */
class Locks {
    interface Work { void run() throws Exception; }
    /** A thread that keeps what it was stopped by. */
    static class T extends Thread {
        final Work w; volatile Throwable end;
        T(Work w) { this.w = w; setDaemon(true); }
        public void run() { try { w.run(); } catch (Throwable t) { end = t; } }
        static T go(Work w) { T t = new T(w); t.start(); return t; }
        /** Until it waits (or has ended). */
        T waits() throws Exception { while (true) { State s = getState(); if (s != State.RUNNABLE && s != State.NEW) return this; Thread.sleep(1); } }
        String over() throws Exception { join(20000); return isAlive() ? "still there: " + getState() : end == null ? "fine" : Out.text(end); }
    }
    static String name(Throwable t) { return t == null ? "none" : t.getClass().getName(); }

    static void run(Out o) throws Exception {
        monitors(o); reentrant(o); conditions(o); readWrite(o); stamped(o); support(o); latches(o); semaphores(o); barriers(o); phasers(o); exchangers(o); own(o);
    }

    static void monitors(Out o) throws Exception {
        Object m = new Object();
        o.p("without the monitor", name(thrown(() -> m.wait())) + " " + name(thrown(() -> m.wait(5))) + " " + name(thrown(() -> m.notify())) + " " + name(thrown(() -> m.notifyAll())));
        for (long[] a : new long[][] {{-1, 0}, {0, -1}, {0, 1000000}}) o.p("wait(" + a[0] + ", " + a[1] + ")", name(thrown(() -> { synchronized (m) { m.wait(a[0], (int) a[1]); } })));
        synchronized (m) { long t = System.nanoTime(); m.wait(20); o.p("wait(20) is long enough", System.nanoTime() - t >= 19_000_000L); t = System.nanoTime(); m.wait(0, 500_000); o.p("half a millisecond, too", System.nanoTime() - t >= 400_000L); }
        o.p("holdsLock", Thread.holdsLock(m)); synchronized (m) { synchronized (m) { o.p("holdsLock within", Thread.holdsLock(m)); } o.p("after the inner one", Thread.holdsLock(m)); }
        // notify wakes one, notifyAll the others; the lock is reentrant while waiting.
        List<Integer> l = Collections.synchronizedList(new ArrayList<>()); T[] t = new T[5];
        for (int i = 0; i < 5; i++) { int n = i; t[i] = T.go(() -> { synchronized (m) { synchronized (m) { m.wait(); l.add(n); if (!Thread.holdsLock(m)) l.add(-1); } if (!Thread.holdsLock(m)) l.add(-2); } }).waits(); }
        synchronized (m) { m.notify(); m.notify(); } while (l.size() < 2) Thread.sleep(1); Thread.sleep(5); o.p("two notified", l.size()); synchronized (m) { m.notifyAll(); } for (T x : t) x.join(); Collections.sort(l); o.p("all", l);
        T a = T.go(() -> { synchronized (m) { m.wait(); } }).waits(); a.interrupt(); o.p("interrupted while waiting", a.over().startsWith("java.lang.InterruptedException") + " " + a.isInterrupted());
        T b = T.go(() -> { Thread.currentThread().interrupt(); synchronized (m) { m.wait(); } }); o.p("interrupted before", b.over().startsWith("java.lang.InterruptedException"));
        synchronized (m) { a = T.go(() -> { synchronized (m) { l.add(99); } }).waits(); o.p("wants the monitor", a.getState()); a.interrupt(); Thread.sleep(5); o.p("an interrupt does not help", a.getState() + " " + a.isInterrupted()); } o.p("got it", a.over());
        // An exception gives the monitor back, and so does return.
        o.p("thrown out of", name(thrown(() -> { synchronized (m) { throw new IllegalStateException(); } })) + " " + Thread.holdsLock(m));
        o.p("free for others", T.go(() -> { synchronized (m) { l.add(1); } }).over());
        o.p("synchronized null", name(thrown(() -> { Object x = null; synchronized (x) { l.add(1); } })));
    }
    static Throwable thrown(Work w) { try { w.run(); return null; } catch (Throwable t) { return t; } }

    static void reentrant(Out o) throws Exception {
        for (boolean fair : new boolean[] {false, true}) {
            ReentrantLock k = new ReentrantLock(fair); String w = fair ? "fair " : "lock ";
            o.p(w + "new", k.isFair() + " " + k.isLocked() + " " + k.getHoldCount() + " " + k.hasQueuedThreads() + " " + k.getQueueLength() + " " + k.isHeldByCurrentThread());
            o.t(w + "unlock without", () -> { k.unlock(); return 0; });
            k.lock(); k.lock(); o.p(w + "twice", k.getHoldCount() + " " + k.isLocked() + " " + k.isHeldByCurrentThread() + " " + k.tryLock() + " " + k.getHoldCount()); k.unlock();
            T a = T.go(() -> { if (k.tryLock()) throw new Error("got it"); if (k.tryLock(2, TimeUnit.MILLISECONDS)) throw new Error("got it"); if (k.tryLock(0, TimeUnit.SECONDS)) throw new Error("got it"); if (k.tryLock(-5, TimeUnit.SECONDS)) throw new Error("got it"); if (k.isHeldByCurrentThread() || k.getHoldCount() != 0) throw new Error("not mine"); k.unlock(); }); o.p(w + "of another", a.over());
            o.p(w + "name", k.toString().replaceAll("@[0-9a-f]+", "@").replaceAll("Thread\\[.*", "Thread").replaceAll("by thread .*", "by thread"));
            List<String> l = Collections.synchronizedList(new ArrayList<>()); T[] t = new T[4];
            for (int i = 0; i < 4; i++) { String n = "t" + i; t[i] = T.go(() -> { k.lock(); try { l.add(n); } finally { k.unlock(); } }); t[i].waits(); }
            o.p(w + "waiting", k.getQueueLength() + " " + k.hasQueuedThreads() + " " + k.hasQueuedThread(t[2]) + " " + k.hasQueuedThread(Thread.currentThread()) + " " + t[0].getState());
            k.unlock(); o.p(w + "one left", k.getHoldCount() + " " + l); k.unlock(); for (T x : t) x.join(); o.p(w + "in order", l);
            k.lock(); a = T.go(() -> k.lockInterruptibly()).waits(); a.interrupt(); o.p(w + "interruptibly", name(a.over().startsWith("java.lang.Inter") ? null : a.end) + " " + a.isInterrupted() + " " + k.hasQueuedThreads());
            boolean[] was = new boolean[2]; a = T.go(() -> { k.lock(); was[0] = Thread.interrupted(); k.unlock(); }).waits(); a.interrupt(); Thread.sleep(3); o.p(w + "lock() goes on", a.getState()); k.unlock(); o.p(w + "and remembers", a.over() + " " + was[0]);
            a = T.go(() -> { Thread.currentThread().interrupt(); k.lockInterruptibly(); }); o.p(w + "interrupted before", name(a.over() == null ? null : a.end) + " " + k.isLocked());
            a = T.go(() -> { Thread.currentThread().interrupt(); k.tryLock(1, TimeUnit.SECONDS); }); o.p(w + "tryLock interrupted before", name(a.over() == null ? null : a.end) + " " + k.isLocked());
            a = T.go(() -> { Thread.currentThread().interrupt(); if (!k.tryLock()) throw new Error(); k.unlock(); }); o.p(w + "tryLock() does not mind", a.over());
            k.lock(); a = T.go(() -> { if (!k.tryLock(20, TimeUnit.SECONDS)) throw new Error("late"); k.unlock(); }).waits(); o.p(w + "waits with a time", a.getState()); k.unlock(); o.p(w + "and gets it", a.over());
            o.p(w + "no unit", name(thrown(() -> k.tryLock(1, null))));
        }
        // A fair lock does not let anybody in before those who wait.
        ReentrantLock f = new ReentrantLock(true); f.lock(); List<String> l = Collections.synchronizedList(new ArrayList<>());
        T a = T.go(() -> { f.lock(); l.add("a"); f.unlock(); }).waits(); f.unlock(); f.lock(); l.add("main"); f.unlock(); a.join(); o.p("fair", l);
    }

    static void conditions(Out o) throws Exception {
        ReentrantLock k = new ReentrantLock(); Condition c = k.newCondition(), d = k.newCondition(); List<Object> l = Collections.synchronizedList(new ArrayList<>());
        o.t("signal without the lock", () -> { c.signal(); return 0; }); o.t("await without the lock", () -> { c.await(); return 0; }); o.t("signalAll without the lock", () -> { c.signalAll(); return 0; }); o.t("awaitNanos without the lock", () -> c.awaitNanos(5));
        T[] t = new T[4];
        for (int i = 0; i < 4; i++) { int n = i; t[i] = T.go(() -> { k.lock(); k.lock(); try { c.await(); l.add(n + "/" + k.getHoldCount()); } finally { k.unlock(); k.unlock(); } }).waits(); }
        k.lock(); o.p("four wait", k.getWaitQueueLength(c) + " " + k.hasWaiters(c) + " " + k.hasWaiters(d) + " " + k.isLocked() + " " + t[0].getState()); c.signal(); c.signal(); o.p("two told", k.getWaitQueueLength(c) + " " + k.getQueueLength() + " " + l); k.unlock(); while (l.size() < 2) Thread.sleep(1);
        k.lock(); d.signalAll(); o.p("another condition", k.getWaitQueueLength(c)); c.signalAll(); k.unlock(); for (T x : t) x.join(); o.p("in order", l);
        o.p("of another lock", name(thrown(() -> new ReentrantLock().hasWaiters(c)))); o.p("null condition", name(thrown(() -> k.hasWaiters(null)))); o.p("hasWaiters without the lock", name(thrown(() -> k.hasWaiters(c))));
        k.lock(); long s = System.nanoTime(); o.p("await(10 ms)", c.await(10, TimeUnit.MILLISECONDS) + " " + (System.nanoTime() - s >= 10_000_000L)); o.p("awaitNanos(700000)", c.awaitNanos(700_000) <= 0); o.p("no time", c.await(0, TimeUnit.SECONDS) + " " + c.await(-1, TimeUnit.SECONDS) + " " + (c.awaitNanos(0) <= 0) + " " + (c.awaitNanos(-7) <= 0)); s = System.currentTimeMillis(); o.p("awaitUntil", c.awaitUntil(new Date(s + 10)) + " " + (System.currentTimeMillis() >= s + 9) + " " + c.awaitUntil(new Date(0)) + " " + k.getHoldCount()); k.unlock();
        T a = T.go(() -> { k.lock(); try { c.await(); } finally { l.add(k.isHeldByCurrentThread()); k.unlock(); } }).waits(); a.interrupt(); o.p("interrupted", a.over().startsWith("java.lang.InterruptedException") + " " + l.get(l.size() - 1) + " " + a.isInterrupted());
        a = T.go(() -> { k.lock(); Thread.currentThread().interrupt(); try { c.await(); } finally { l.add(k.getHoldCount()); k.unlock(); } }); o.p("interrupted before", a.over().startsWith("java.lang.InterruptedException") + " " + l.get(l.size() - 1));
        a = T.go(() -> { k.lock(); try { c.awaitUninterruptibly(); l.add(Thread.interrupted()); } finally { k.unlock(); } }).waits(); a.interrupt(); Thread.sleep(5); o.p("uninterruptibly", a.getState()); k.lock(); c.signal(); k.unlock(); o.p("told", a.over() + " " + l.get(l.size() - 1));
        // The signal counts, not the interrupt that comes after it.
        k.lock(); T b = T.go(() -> { k.lock(); try { c.await(); l.add("no exception " + Thread.interrupted()); } finally { k.unlock(); } }); k.unlock(); b.waits(); k.lock(); c.signal(); b.interrupt(); k.unlock(); o.p("told, then interrupted", b.over() + " " + l.get(l.size() - 1));
        // The interrupt counts, and the signal goes to the next one.
        T x = T.go(() -> { k.lock(); try { c.await(); } finally { k.unlock(); } }).waits(), y = T.go(() -> { k.lock(); try { c.await(); l.add("y"); } finally { k.unlock(); } }).waits(); k.lock(); x.interrupt(); while (k.getWaitQueueLength(c) > 1) Thread.sleep(1); c.signal(); k.unlock(); o.p("interrupted, then told", x.over().startsWith("java.lang.Inter") + " " + y.over() + " " + l.get(l.size() - 1));
        a = T.go(() -> { k.lock(); try { l.add(c.await(30, TimeUnit.SECONDS)); l.add(c.awaitNanos(TimeUnit.SECONDS.toNanos(30)) > TimeUnit.SECONDS.toNanos(5)); } finally { k.unlock(); } }).waits(); o.p("with a time", a.getState()); k.lock(); c.signal(); k.unlock(); while (true) { k.lock(); boolean w = k.hasWaiters(c); if (w) c.signal(); k.unlock(); if (w) break; Thread.sleep(1); } o.p("told in time", a.over() + " " + l.subList(l.size() - 2, l.size()));
        o.p("a condition's name", c.toString().replaceAll("@.*", "").length() > 0);
        // A buffer with two conditions, as in the documentation.
        Object[] buf = new Object[3]; int[] at = new int[3]; Condition full = k.newCondition(), empty = k.newCondition(); long[] sum = new long[2]; T[] p = new T[3], g = new T[3];
        for (int i = 0; i < 3; i++) { int n = i; p[i] = T.go(() -> { for (int j = 1; j <= 200; j++) { k.lock(); try { while (at[2] == 3) full.await(); buf[at[0]] = n * 1000 + j; at[0] = (at[0] + 1) % 3; at[2]++; empty.signal(); } finally { k.unlock(); } } }); g[i] = T.go(() -> { for (int j = 1; j <= 200; j++) { k.lock(); try { while (at[2] == 0) empty.await(); sum[0] += (Integer) buf[at[1]]; sum[1]++; at[1] = (at[1] + 1) % 3; at[2]--; full.signal(); } finally { k.unlock(); } } }); }
        for (int i = 0; i < 3; i++) o.p("buffer", p[i].over() + " " + g[i].over()); o.p("sum", sum[0] + " " + sum[1] + " " + at[2]);
    }

    static void readWrite(Out o) throws Exception {
        for (boolean fair : new boolean[] {false, true}) {
            ReentrantReadWriteLock k = new ReentrantReadWriteLock(fair); Lock r = k.readLock(), w = k.writeLock(); String n = fair ? "fair rw " : "rw ";
            o.p(n + "new", k.isFair() + " " + k.getReadLockCount() + " " + k.isWriteLocked() + " " + k.getReadHoldCount() + " " + k.getWriteHoldCount() + " " + k.getQueueLength() + " " + (k.readLock() == r));
            o.p(n + "name", k.toString().replaceAll("@[0-9a-f]+", "@") + " " + r.toString().replaceAll("@[0-9a-f]+", "@") + " " + w.toString().replaceAll("@[0-9a-f]+", "@"));
            r.lock(); r.lock(); CountDownLatch in = new CountDownLatch(3), out = new CountDownLatch(1); T[] t = new T[3]; for (int i = 0; i < 3; i++) t[i] = T.go(() -> { r.lock(); in.countDown(); out.await(); r.unlock(); }); in.await(); o.p(n + "readers together", k.getReadLockCount() + " " + k.getReadHoldCount() + " " + w.tryLock() + " " + w.tryLock(1, TimeUnit.MILLISECONDS)); out.countDown(); for (T x : t) x.join(); o.p(n + "they are gone", k.getReadLockCount());
            List<String> l = Collections.synchronizedList(new ArrayList<>()); T a = T.go(() -> { w.lock(); l.add("w"); w.unlock(); }).waits(), b = T.go(() -> { r.lock(); l.add("r"); r.unlock(); }).waits(); o.p(n + "a writer waits, so new readers wait", k.getQueueLength() + " " + a.getState() + " " + b.getState() + " " + k.hasQueuedThread(a) + " " + k.hasQueuedThread(b)); r.lock(); o.p(n + "but not who reads already", k.getReadHoldCount()); r.unlock(); r.unlock(); r.unlock(); a.join(); b.join(); o.p(n + "writer first", l);
            w.lock(); w.lock(); o.p(n + "writer", k.isWriteLocked() + " " + k.isWriteLockedByCurrentThread() + " " + k.getWriteHoldCount() + " " + ((ReentrantReadWriteLock.WriteLock) w).isHeldByCurrentThread() + " " + ((ReentrantReadWriteLock.WriteLock) w).getHoldCount()); r.lock(); o.p(n + "reads, too", k.getReadLockCount() + " " + k.getReadHoldCount()); w.unlock(); w.unlock(); o.p(n + "downgraded", k.isWriteLocked() + " " + k.getReadLockCount() + " " + T.go(() -> { if (!r.tryLock()) throw new Error("no"); r.unlock(); if (w.tryLock()) throw new Error("yes"); }).over()); r.unlock();
            o.t(n + "unlock read", () -> { r.unlock(); return 0; }); o.t(n + "unlock write", () -> { w.unlock(); return 0; }); o.t(n + "read condition", () -> r.newCondition());
            r.lock(); o.p(n + "no upgrading", w.tryLock()); r.unlock();
            Condition c = w.newCondition(); a = T.go(() -> { w.lock(); w.lock(); try { c.await(); l.add("c" + k.getWriteHoldCount()); } finally { w.unlock(); w.unlock(); } }).waits(); w.lock(); o.p(n + "condition", k.hasWaiters(c) + " " + k.getWaitQueueLength(c)); c.signalAll(); w.unlock(); o.p(n + "told", a.over() + " " + l); o.p(n + "condition without the lock", name(thrown(() -> c.await())));
            w.lock(); a = T.go(() -> r.lockInterruptibly()).waits(); a.interrupt(); o.p(n + "reader interrupted", a.over().startsWith("java.lang.Inter") + " " + k.getQueueLength()); a = T.go(() -> { l.add("" + r.tryLock()); l.add("" + r.tryLock(1, TimeUnit.MILLISECONDS)); }); o.p(n + "tryLock of a reader", a.over() + " " + l.subList(l.size() - 2, l.size())); T[] q = new T[3]; for (int i = 0; i < 3; i++) q[i] = T.go(() -> { r.lock(); r.unlock(); }).waits(); w.unlock(); for (T x : q) o.p(n + "all readers go on", x.over());
        }
    }

    static void stamped(Out o) throws Exception {
        StampedLock k = new StampedLock(); long s = k.tryOptimisticRead(); o.p("optimistic", (s != 0) + " " + k.validate(s) + " " + k.validate(0));
        long w = k.writeLock(); o.p("written meanwhile", k.validate(s) + " " + k.isWriteLocked() + " " + k.isReadLocked() + " " + k.tryOptimisticRead() + " " + k.tryReadLock() + " " + k.tryWriteLock() + " " + k.tryWriteLock(1, TimeUnit.MILLISECONDS) + " " + k.tryReadLock(1, TimeUnit.MILLISECONDS) + " " + k.validate(w));
        o.p("wrong stamp", name(thrown(() -> k.unlockWrite(w + 1))) + " " + name(thrown(() -> k.unlockRead(w))) + " " + name(thrown(() -> k.unlock(0)))); k.unlockWrite(w); o.p("again", name(thrown(() -> k.unlockWrite(w))) + " " + k.isWriteLocked());
        long r = k.readLock(), q = k.readLock(); o.p("two readers", k.getReadLockCount() + " " + k.isReadLocked() + " " + k.tryWriteLock() + " " + (k.tryConvertToWriteLock(r) == 0)); k.unlockRead(q); long u = k.tryConvertToWriteLock(r); o.p("upgraded", (u != 0) + " " + k.isWriteLocked() + " " + k.getReadLockCount()); long d = k.tryConvertToReadLock(u); o.p("downgraded", (d != 0) + " " + k.isWriteLocked() + " " + k.getReadLockCount()); long e = k.tryConvertToOptimisticRead(d); o.p("optimistic again", (e != 0) + " " + k.isReadLocked() + " " + k.validate(e));
        o.p("nothing to give back", k.tryUnlockRead() + " " + k.tryUnlockWrite()); k.readLock(); o.p("given back", k.tryUnlockRead() + " " + k.isReadLocked());
        long x = k.writeLock(); T a = T.go(() -> { long y = k.readLock(); k.unlockRead(y); }).waits(), b = T.go(() -> { long y = k.readLock(); k.unlockRead(y); }).waits(), c = T.go(() -> k.writeLockInterruptibly()).waits(); c.interrupt(); o.p("interrupted", c.over().startsWith("java.lang.Inter")); k.unlock(x); o.p("readers go on", a.over() + " " + b.over());
        Lock v = k.asReadLock(), z = k.asWriteLock(); v.lock(); o.p("views", k.isReadLocked() + " " + z.tryLock()); v.unlock(); z.lock(); o.p("views", k.isWriteLocked()); z.unlock(); o.p("not locked", name(thrown(() -> v.unlock())) + " " + name(thrown(() -> z.unlock())) + " " + name(thrown(() -> v.newCondition()))); o.p("name", k.toString().replaceAll("@[0-9a-f]+", "@")); ReadWriteLock rw = k.asReadWriteLock(); rw.readLock().lock(); o.p("both", k.getReadLockCount()); rw.readLock().unlock();
    }

    static void support(Out o) throws Exception {
        LockSupport.unpark(Thread.currentThread()); LockSupport.unpark(Thread.currentThread()); LockSupport.park(); long s = System.nanoTime(); LockSupport.parkNanos(5_000_000); o.p("one permit only", System.nanoTime() - s >= 4_000_000L); LockSupport.unpark(null);
        Thread.currentThread().interrupt(); LockSupport.park(); o.p("park leaves the interrupt", Thread.interrupted()); LockSupport.parkNanos(0); LockSupport.parkNanos(-5); LockSupport.parkUntil(0); o.p("no time at all", "back");
        Object why = "why"; boolean[] go = new boolean[1]; T a = T.go(() -> { while (!go[0]) LockSupport.park(why); }).waits(); o.p("parked", a.getState() + " " + LockSupport.getBlocker(a)); LockSupport.unpark(a); Thread.sleep(3); a.waits(); o.p("still not", a.getState()); go[0] = true; LockSupport.unpark(a); o.p("gone on", a.over() + " " + LockSupport.getBlocker(a));
        a = T.go(() -> { LockSupport.parkNanos(why, 30_000_000_000L); go[0] = Thread.interrupted(); }).waits(); o.p("with a time", a.getState()); a.interrupt(); o.p("interrupt ends it", a.over() + " " + go[0]); o.p("no thread", name(thrown(() -> LockSupport.getBlocker(null))));
        T n = new T(() -> LockSupport.park()); LockSupport.unpark(n); n.start(); n.waits(); LockSupport.unpark(n); o.p("a permit before the start may be lost", n.over());
    }

    static void latches(Out o) throws Exception {
        o.t("negative latch", () -> new CountDownLatch(-1)); CountDownLatch l = new CountDownLatch(2); o.p("latch", l.getCount() + " " + l.await(1, TimeUnit.MILLISECONDS) + " " + l.await(0, TimeUnit.SECONDS) + " " + l.await(-1, TimeUnit.SECONDS) + " " + l.toString().replaceAll("@[0-9a-f]+", "@"));
        T[] t = new T[3]; for (int i = 0; i < 3; i++) t[i] = T.go(() -> l.await()).waits(); T u = T.go(() -> l.await()).waits(); u.interrupt(); o.p("interrupted", u.over().startsWith("java.lang.Inter")); l.countDown(); o.p("one left", l.getCount() + " " + t[0].getState()); l.countDown(); for (T x : t) o.p("open", x.over()); l.countDown(); o.p("not below", l.getCount() + " " + l.await(1, TimeUnit.SECONDS)); l.await();
        Thread.currentThread().interrupt(); o.p("interrupted, though open", name(thrown(() -> l.await())) + " " + Thread.interrupted()); new CountDownLatch(0).await();
    }

    static void semaphores(Out o) throws Exception {
        for (boolean fair : new boolean[] {false, true}) {
            Semaphore s = new Semaphore(3, fair); String n = fair ? "fair sem " : "sem ";
            o.p(n + "new", s.availablePermits() + " " + s.isFair() + " " + s.hasQueuedThreads() + " " + s.getQueueLength() + " " + s.toString().replaceAll("@[0-9a-f]+", "@")); s.acquire(); s.acquire(2); o.p(n + "none", s.availablePermits() + " " + s.tryAcquire() + " " + s.tryAcquire(1, TimeUnit.MILLISECONDS) + " " + s.tryAcquire(0) + " " + s.tryAcquire(0, 1, TimeUnit.SECONDS));
            o.p(n + "negative", name(thrown(() -> s.acquire(-1))) + " " + name(thrown(() -> s.release(-1))) + " " + name(thrown(() -> s.tryAcquire(-1))) + " " + name(thrown(() -> s.acquireUninterruptibly(-1))) + " " + name(thrown(() -> s.tryAcquire(-1, 1, TimeUnit.SECONDS))));
            List<String> l = Collections.synchronizedList(new ArrayList<>()); T a = T.go(() -> { s.acquire(2); l.add("two"); }).waits(), b = T.go(() -> { s.acquire(1); l.add("one"); }).waits(); o.p(n + "queued", s.getQueueLength() + " " + s.hasQueuedThreads()); s.release(); Thread.sleep(5); o.p(n + "the first needs more", l + " " + s.availablePermits() + " " + s.getQueueLength()); s.release(2); a.join(); b.join(); Collections.sort(l); o.p(n + "both", l + " " + s.availablePermits());
            a = T.go(() -> s.acquire()).waits(); a.interrupt(); o.p(n + "interrupted", a.over().startsWith("java.lang.Inter") + " " + s.getQueueLength()); boolean[] w = new boolean[1]; a = T.go(() -> { s.acquireUninterruptibly(); w[0] = Thread.interrupted(); }).waits(); a.interrupt(); Thread.sleep(3); s.release(); o.p(n + "uninterruptibly", a.over() + " " + w[0]);
            s.release(5); o.p(n + "drained", s.drainPermits() + " " + s.availablePermits() + " " + s.drainPermits()); a = T.go(() -> { if (!s.tryAcquire(2, 30, TimeUnit.SECONDS)) throw new Error("late"); }).waits(); o.p(n + "with a time", a.getState()); s.release(); s.release(); o.p(n + "in time", a.over() + " " + s.availablePermits());
        }
        class Less extends Semaphore { Less(int n) { super(n); } void less(int n) { reducePermits(n); } Collection<Thread> who() { return getQueuedThreads(); } } Less s = new Less(1); s.less(3); o.p("reduced", s.availablePermits() + " " + s.tryAcquire() + " " + s.drainPermits() + " " + s.availablePermits()); o.p("reduce by less than nothing", name(thrown(() -> s.less(-1)))); T a = T.go(() -> s.acquire()).waits(); o.p("who", s.who().contains(a) + " " + s.who().size()); s.release(); o.p("ok", a.over());
        Semaphore m = new Semaphore(Integer.MAX_VALUE); o.t("too many", () -> { m.release(); return 0; }); Semaphore neg = new Semaphore(-1); neg.release(); o.p("from below", neg.availablePermits() + " " + neg.tryAcquire()); neg.release(); o.p("from below", neg.tryAcquire());
    }

    static void barriers(Out o) throws Exception {
        o.p("barrier of none", name(thrown(() -> new CyclicBarrier(0)))); List<Object> l = Collections.synchronizedList(new ArrayList<>()); CyclicBarrier b = new CyclicBarrier(3, () -> l.add("all")); o.p("barrier", b.getParties() + " " + b.getNumberWaiting() + " " + b.isBroken());
        for (int k = 0; k < 3; k++) { int[] place = new int[3]; T x = T.go(() -> place[0] = b.await()).waits(), y = T.go(() -> place[1] = b.await()).waits(); o.p("two wait", b.getNumberWaiting() + " " + x.getState() + " " + l); place[2] = b.await(); o.p("round " + k, x.over() + " " + y.over() + " " + Arrays.toString(place) + " " + l + " " + b.getNumberWaiting()); }
        T x = T.go(() -> b.await()).waits(), y = T.go(() -> b.await()).waits(); x.interrupt(); o.p("one interrupted", x.over().startsWith("java.lang.Inter") + " " + name(y.over() == null ? null : y.end) + " " + b.isBroken() + " " + b.getNumberWaiting() + " " + name(thrown(() -> b.await()))); b.reset(); o.p("reset", b.isBroken()); x = T.go(() -> b.await()).waits(); b.reset(); o.p("reset while waiting", name(x.over() == null ? null : x.end) + " " + b.isBroken() + " " + b.getNumberWaiting());
        x = T.go(() -> b.await()).waits(); o.p("too late", name(thrown(() -> b.await(3, TimeUnit.MILLISECONDS))) + " " + b.isBroken() + " " + name(x.over() == null ? null : x.end)); b.reset(); o.p("no time", name(thrown(() -> b.await(0, TimeUnit.SECONDS))));
        CyclicBarrier c = new CyclicBarrier(2, () -> { throw new IllegalStateException("action"); }); x = T.go(() -> c.await()).waits(); o.t("action throws", () -> c.await()); o.p("the other one", name(x.over() == null ? null : x.end) + " " + c.isBroken()); CyclicBarrier one = new CyclicBarrier(1); o.p("alone", one.await() + " " + one.await(0, TimeUnit.SECONDS)); Thread.currentThread().interrupt(); o.p("alone, interrupted", name(thrown(() -> one.await())) + " " + one.isBroken() + " " + Thread.interrupted());
        // Many rounds of many threads: nobody may see a round that is not complete.
        CyclicBarrier m = new CyclicBarrier(5); int[] count = new int[1]; T[] t = new T[5]; Object lock = new Object(); for (int i = 0; i < 5; i++) t[i] = T.go(() -> { for (int k = 1; k <= 100; k++) { synchronized (lock) { count[0]++; } m.await(); synchronized (lock) { if (count[0] < 5 * k || count[0] > 5 * k + 4) throw new Error(count[0] + " in round " + k); } } }); for (T z : t) o.p("rounds", z.over()); o.p("count", count[0]);
    }

    static void phasers(Out o) throws Exception {
        List<String> l = Collections.synchronizedList(new ArrayList<>()); Phaser p = new Phaser(1) { protected boolean onAdvance(int phase, int n) { l.add(phase + ":" + n); return super.onAdvance(phase, n); } };
        o.p("phaser", p.getPhase() + " " + p.getRegisteredParties() + " " + p.getArrivedParties() + " " + p.getUnarrivedParties() + " " + p.isTerminated() + " " + (p.getRoot() == p) + " " + p.getParent()); o.p("name", p.toString().replaceAll(".*@[0-9a-f]+", "@"));
        o.p("register", p.register() + " " + p.bulkRegister(2) + " " + p.bulkRegister(0) + " " + p.getRegisteredParties()); o.p("arrive", p.arrive() + " " + p.arrive() + " " + p.getUnarrivedParties() + " " + p.getArrivedParties()); o.p("goes away", p.arriveAndDeregister() + " " + p.getRegisteredParties()); int[] got = new int[2]; T a = T.go(() -> got[0] = p.arriveAndAwaitAdvance()); o.p("advanced", a.over() + " " + got[0] + " " + p.getPhase() + " " + l);
        a = T.go(() -> got[0] = p.awaitAdvance(1)).waits(); o.p("somebody watches", a.getState()); o.p("three arrive", p.arrive() + " " + p.arrive() + " " + p.arrive() + " " + a.over() + " " + got[0]); o.p("awaitAdvance of the past", p.awaitAdvance(0) + " " + p.awaitAdvance(-5)); o.p("interruptibly late", name(thrown(() -> p.awaitAdvanceInterruptibly(2, 2, TimeUnit.MILLISECONDS)))); a = T.go(() -> p.awaitAdvanceInterruptibly(2)).waits(); a.interrupt(); o.p("interrupted", a.over().startsWith("java.lang.Inter")); boolean[] w = new boolean[1]; a = T.go(() -> { p.awaitAdvance(2); w[0] = Thread.interrupted(); }).waits(); a.interrupt(); Thread.sleep(3); p.arriveAndDeregister(); p.arriveAndDeregister(); p.arriveAndDeregister(); o.p("ended", a.over() + " " + w[0] + " " + p.isTerminated() + " " + (p.getPhase() < 0) + " " + (p.register() < 0) + " " + (p.arrive() < 0) + " " + (p.arriveAndAwaitAdvance() < 0) + " " + l);
        o.p("wrong", name(thrown(() -> new Phaser(-1))) + " " + name(thrown(() -> new Phaser(65536))) + " " + name(thrown(() -> new Phaser().arrive())) + " " + name(thrown(() -> new Phaser(1).bulkRegister(-1))) + " " + name(thrown(() -> new Phaser(1).bulkRegister(65535)))); Phaser f = new Phaser(2); a = T.go(() -> got[1] = f.arriveAndAwaitAdvance()).waits(); f.forceTermination(); o.p("forced", a.over() + " " + (got[1] < 0) + " " + f.isTerminated());
        // A tree.
        Phaser root = new Phaser(), c1 = new Phaser(root, 2), c2 = new Phaser(root); o.p("tree", root.getRegisteredParties() + " " + c1.getRegisteredParties() + " " + c2.getRegisteredParties() + " " + (c1.getRoot() == root) + " " + (c1.getParent() == root)); c2.register(); o.p("child with a party", root.getRegisteredParties()); a = T.go(() -> got[0] = c2.arriveAndAwaitAdvance()).waits(); o.p("half", c1.arrive() + " " + root.getArrivedParties() + " " + a.getState()); c1.arrive(); o.p("whole", a.over() + " " + got[0] + " " + root.getPhase() + " " + c1.getPhase() + " " + c2.getPhase()); c2.arriveAndDeregister(); o.p("child without parties", root.getRegisteredParties() + " " + c2.getRegisteredParties()); c1.arriveAndDeregister(); c1.arriveAndDeregister(); o.p("over", root.isTerminated() + " " + c1.isTerminated());
        Phaser q = new Phaser(1); T[] t = new T[4]; int[] n = new int[1]; for (int i = 0; i < 4; i++) { q.register(); t[i] = T.go(() -> { for (int k = 0; k < 50; k++) { synchronized (n) { n[0]++; } q.arriveAndAwaitAdvance(); } q.arriveAndDeregister(); }); } for (int k = 0; k < 50; k++) q.arriveAndAwaitAdvance(); for (T z : t) o.p("phases", z.over()); o.p("done", n[0] + " " + q.getPhase() + " " + q.getRegisteredParties());
    }

    static void exchangers(Out o) throws Exception {
        Exchanger<String> e = new Exchanger<>(); String[] got = new String[1]; T a = T.go(() -> got[0] = e.exchange("a")).waits(); o.p("exchange", a.getState() + " " + e.exchange("b") + " " + a.over() + " " + got[0]); o.p("late", name(thrown(() -> e.exchange("x", 2, TimeUnit.MILLISECONDS)))); a = T.go(() -> e.exchange("c")).waits(); a.interrupt(); o.p("interrupted", a.over().startsWith("java.lang.Inter")); a = T.go(() -> got[0] = e.exchange(null)).waits(); o.p("null", e.exchange("d", 5, TimeUnit.SECONDS) + " " + a.over() + " " + got[0]);
        Exchanger<Integer> x = new Exchanger<>(); long[] sum = new long[2]; T[] t = new T[2]; for (int i = 0; i < 2; i++) { int n = i; t[i] = T.go(() -> { for (int k = 0; k < 300; k++) sum[n] += x.exchange(n * 1000 + k); }); } for (T z : t) z.over(); o.p("all exchanged", sum[0] + " " + sum[1]);
    }

    /** AbstractQueuedSynchronizer as apps use it. */
    static class Mutex extends AbstractQueuedSynchronizer {
        protected boolean tryAcquire(int n) { if (compareAndSetState(0, 1)) { setExclusiveOwnerThread(Thread.currentThread()); return true; } return false; }
        protected boolean tryRelease(int n) { if (getExclusiveOwnerThread() != Thread.currentThread()) throw new IllegalMonitorStateException(); setExclusiveOwnerThread(null); setState(0); return true; }
        protected boolean isHeldExclusively() { return getState() == 1 && getExclusiveOwnerThread() == Thread.currentThread(); }
        ConditionObject cond() { return new ConditionObject(); }
        int state() { return getState(); }
    }
    static class Gate extends AbstractQueuedSynchronizer { protected int tryAcquireShared(int n) { return getState() == 0 ? -1 : 1; } protected boolean tryReleaseShared(int n) { setState(n); return true; } }
    static class Wide extends AbstractQueuedLongSynchronizer { Wide(long n) { setState(n); } protected long tryAcquireShared(long n) { while (true) { long s = getState(), r = s - n; if (r < 0 || compareAndSetState(s, r)) return r; } } protected boolean tryReleaseShared(long n) { long s; do s = getState(); while (!compareAndSetState(s, s + n)); return true; } long left() { return getState(); } }
    static void own(Out o) throws Exception {
        Mutex m = new Mutex(); o.p("mutex", m.toString().replaceAll("@[0-9a-f]+", "@") + " " + m.hasQueuedThreads() + " " + m.hasContended() + " " + m.getFirstQueuedThread()); m.acquire(1); T a = T.go(() -> { m.acquire(1); m.release(1); }).waits(), b = T.go(() -> { if (m.tryAcquireNanos(1, 2_000_000)) throw new Error("got it"); }); o.p("late", b.over()); b = T.go(() -> m.acquireInterruptibly(1)).waits(); o.p("queue", m.getQueueLength() + " " + (m.getFirstQueuedThread() == a) + " " + m.isQueued(b) + " " + m.hasQueuedPredecessors() + " " + m.getExclusiveQueuedThreads().size() + " " + m.getSharedQueuedThreads().size() + " " + m.hasContended()); b.interrupt(); o.p("interrupted", b.over().startsWith("java.lang.Inter") + " " + m.getQueueLength()); m.release(1); o.p("gone on", a.over() + " " + m.state()); o.p("not mine", name(thrown(() -> m.release(1))));
        AbstractQueuedSynchronizer.ConditionObject c = m.cond(); List<String> l = Collections.synchronizedList(new ArrayList<>()); a = T.go(() -> { m.acquire(1); c.await(); l.add("told"); m.release(1); }).waits(); m.acquire(1); o.p("condition", m.owns(c) + " " + new Mutex().owns(c) + " " + m.hasWaiters(c) + " " + m.getWaitQueueLength(c) + " " + m.getWaitingThreads(c).contains(a)); c.signal(); o.p("in the queue now", m.hasWaiters(c) + " " + m.getQueueLength()); m.release(1); o.p("told", a.over() + " " + l); m.acquire(1); long s = System.nanoTime(); o.p("time", c.await(3, TimeUnit.MILLISECONDS) + " " + (System.nanoTime() - s > 2_900_000) + " " + (c.awaitNanos(1000) <= 0) + " " + c.awaitUntil(new Date(5)) + " " + m.isHeldExclusively()); m.release(1); o.p("without the lock", name(thrown(() -> c.signal())) + " " + name(thrown(() -> c.await())) + " " + m.state());
        a = T.go(() -> { m.acquire(1); try { c.await(); } finally { l.add("" + m.isHeldExclusively()); m.release(1); } }).waits(); a.interrupt(); o.p("condition interrupted", a.over().startsWith("java.lang.Inter") + " " + l);
        o.p("not supported", name(thrown(() -> new Gate().acquire(1))) + " " + name(thrown(() -> m.acquireShared(1))) + " " + name(thrown(() -> m.releaseShared(1))) + " " + name(thrown(() -> new Gate().release(1))));
        Gate g = new Gate(); T[] t = new T[3]; for (int i = 0; i < 3; i++) t[i] = T.go(() -> g.acquireShared(1)).waits(); o.p("gate", g.getQueueLength() + " " + g.getSharedQueuedThreads().size() + " " + g.tryAcquireSharedNanos(1, 1000)); g.releaseShared(1); for (T x : t) o.p("through", x.over()); g.acquireSharedInterruptibly(1); o.p("gate open", g.toString().replaceAll("@[0-9a-f]+", "@"));
        Wide w = new Wide(5_000_000_000L); w.acquireShared(4_000_000_000L); a = T.go(() -> w.acquireSharedInterruptibly(2_000_000_000L)).waits(); o.p("long", w.left() + " " + w.getQueueLength()); w.releaseShared(1_000_000_000L); o.p("long", a.over() + " " + w.left() + " " + w.toString().replaceAll("@[0-9a-f]+", "@"));
        // Many threads count together.
        int[] n = new int[1]; t = new T[6]; for (int i = 0; i < 6; i++) t[i] = T.go(() -> { for (int k = 0; k < 300; k++) { m.acquire(1); n[0]++; if (k % 7 == 0) Thread.yield(); m.release(1); } }); for (T x : t) o.p("count", x.over()); o.p("counted", n[0]);
    }
}
