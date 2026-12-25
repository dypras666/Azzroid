package java.lang;

import java.util.HashMap;
import java.util.Map;

/** A thread. What it needs from the machine is in src/rt/conc.rs; how threads take turns is in src/threads.rs. */
public class Thread implements Runnable {
    public enum State { NEW, RUNNABLE, BLOCKED, WAITING, TIMED_WAITING, TERMINATED }
    @FunctionalInterface
    public interface UncaughtExceptionHandler { void uncaughtException(Thread t, Throwable e); }

    public static final int MIN_PRIORITY = 1;
    public static final int NORM_PRIORITY = 5;
    public static final int MAX_PRIORITY = 10;

    private static int names, ids = 1;
    private static UncaughtExceptionHandler byDefault = new azz.LastHandler();

    /** Of the machine: its number of the thread, what LockSupport.park was given, and the Looper. No subclass has such names. */
    private int $num;
    private Object $blocker, $looper;

    private String name;
    private final long id;
    private ThreadGroup group;
    private Runnable target;
    private int priority = NORM_PRIORITY;
    private boolean daemon, over;
    private ClassLoader loader;
    /** Somebody has said which loader; else it is the one of the app. */
    private boolean chosen;
    private UncaughtExceptionHandler handler;
    /** The values that the thread gets from the one that made it: a ThreadLocal, its value, the next ThreadLocal ... */
    private Object[] legacy;

    public Thread() { this(null, null, unnamed(), 0); }
    public Thread(Runnable target) { this(null, target, unnamed(), 0); }
    public Thread(ThreadGroup group, Runnable target) { this(group, target, unnamed(), 0); }
    public Thread(String name) { this(null, null, name, 0); }
    public Thread(ThreadGroup group, String name) { this(group, null, name, 0); }
    public Thread(Runnable target, String name) { this(null, target, name, 0); }
    public Thread(ThreadGroup group, Runnable target, String name) { this(group, target, name, 0); }
    public Thread(ThreadGroup group, Runnable target, String name, long stackSize) { this(group, target, name, stackSize, true); }
    public Thread(ThreadGroup group, Runnable target, String name, long stackSize, boolean inherit) {
        if (name == null) throw new NullPointerException("name cannot be null");
        Thread maker = currentThread();
        this.name = name;
        this.target = target;
        this.group = group != null ? group : maker.group;
        id = ++ids;
        daemon = maker.daemon;
        priority = Math.min(maker.priority, this.group.getMaxPriority());
        loader = maker.loader;
        chosen = maker.chosen;
        if (inherit) legacy = ThreadLocal.legacy(inheritable());
    }
    /** The main thread. */
    private Thread(ThreadGroup main) { name = "main"; group = main; id = 1; }
    private static Thread main() { return new Thread(ThreadGroup.main); }
    private static String unnamed() { return "Thread-" + names++; }

    public static native Thread currentThread();
    public static native void yield();
    public static native void onSpinWait();
    public static native boolean interrupted();
    public static native boolean holdsLock(Object o);
    public final native boolean isAlive();
    /** On a thread that does not run, this does nothing. */
    public native void interrupt();
    public native boolean isInterrupted();
    private native void start0();
    private native int state0();
    private native void join0(long millis, int nanos) throws InterruptedException;
    private static native void sleep0(long nanos) throws InterruptedException;
    /** Where the thread is now. */
    private native StackTraceElement[] frames();
    /** All threads that run. */
    static native Thread[] all();
    private static native Object[] inheritable();

    public synchronized void start() {
        if ($num != 0) throw new IllegalThreadStateException();
        start0();
    }
    public void run() { if (target != null) target.run(); }
    /** The machine begins here. */
    private void begin() {
        try {
            if (legacy != null) ThreadLocal.inherit(legacy);
            legacy = null;
            run();
        } catch (Throwable e) { dispatchUncaughtException(e); }
        over = true;
        target = null;
        group = null;
        loader = null;
        chosen = false;
        handler = null;
    }
    /** Nobody has caught an exception: tell the thread's handler, or its group's, or the one for all. */
    public final void dispatchUncaughtException(Throwable e) {
        try { getUncaughtExceptionHandler().uncaughtException(this, e); } catch (Throwable ignored) { }
    }

    public static void sleep(long millis) throws InterruptedException { sleep(millis, 0); }
    public static void sleep(java.time.Duration d) throws InterruptedException { long n = Math.max(java.util.concurrent.TimeUnit.NANOSECONDS.convert(d), 0); sleep(n / 1_000_000, (int) (n % 1_000_000)); }
    public static void sleep(long millis, int nanos) throws InterruptedException {
        if (millis < 0) throw new IllegalArgumentException("millis < 0: " + millis);
        if (nanos < 0) throw new IllegalArgumentException("nanos < 0: " + nanos);
        if (nanos > 999999) throw new IllegalArgumentException("nanos > 999999: " + nanos);
        sleep0(millis > Long.MAX_VALUE / 1000000 - 1 ? Long.MAX_VALUE : millis * 1000000 + nanos);
    }
    public final void join() throws InterruptedException { join0(0, 0); }
    public final void join(long millis) throws InterruptedException { join0(millis, 0); }
    public final void join(long millis, int nanos) throws InterruptedException { join0(millis, nanos); }

    public State getState() { return State.values()[state0()]; }

    public long getId() { return id; }
    public final long threadId() { return id; }
    public final String getName() { return name; }
    public final synchronized void setName(String name) {
        if (name == null) throw new NullPointerException("name == null");
        this.name = name;
    }
    public final int getPriority() { return priority; }
    public final void setPriority(int p) {
        if (p > MAX_PRIORITY || p < MIN_PRIORITY) throw new IllegalArgumentException("Priority out of range: " + p);
        ThreadGroup g = group;
        if (g != null) priority = Math.min(p, g.getMaxPriority());
    }
    /** False if the time was over first. */
    public final boolean join(java.time.Duration d) throws InterruptedException {
        if (getState() == State.NEW) throw new IllegalThreadStateException("Thread not started");
        long n = java.util.concurrent.TimeUnit.NANOSECONDS.convert(d);
        if (n > 0) join0(n / 1_000_000, (int) (n % 1_000_000));
        return getState() == State.TERMINATED;
    }
    public final boolean isVirtual() { return false; }
    public final boolean isDaemon() { return daemon; }
    public final void setDaemon(boolean on) {
        if (isAlive()) throw new IllegalThreadStateException();
        daemon = on;
    }
    public final ThreadGroup getThreadGroup() { return group; }
    public final void checkAccess() { }

    public ClassLoader getContextClassLoader() { return chosen ? loader : ClassLoader.getSystemClassLoader(); }
    public void setContextClassLoader(ClassLoader l) { loader = l; chosen = true; }

    public static UncaughtExceptionHandler getDefaultUncaughtExceptionHandler() { return byDefault; }
    public static void setDefaultUncaughtExceptionHandler(UncaughtExceptionHandler h) { byDefault = h; }
    public UncaughtExceptionHandler getUncaughtExceptionHandler() { return handler != null ? handler : group; }
    public void setUncaughtExceptionHandler(UncaughtExceptionHandler h) { handler = h; }

    /** On Android the first two are the ones that made the list. Apps count on that when they look for who called them. */
    public StackTraceElement[] getStackTrace() {
        StackTraceElement[] all = frames();
        if (this != currentThread()) return all;
        StackTraceElement[] r = new StackTraceElement[all.length + 1];
        r[0] = new StackTraceElement("dalvik.system.VMStack", "getThreadStackTrace", "VMStack.java", -2);
        System.arraycopy(all, 0, r, 1, all.length);
        return r;
    }
    public static Map<Thread, StackTraceElement[]> getAllStackTraces() {
        Map<Thread, StackTraceElement[]> r = new HashMap<>();
        for (Thread t : all()) r.put(t, t.getStackTrace());
        return r;
    }
    public static void dumpStack() { new Exception("Stack trace").printStackTrace(); }
    public static int activeCount() { return currentThread().getThreadGroup().activeCount(); }
    public static int enumerate(Thread[] to) { return currentThread().getThreadGroup().enumerate(to); }

    public String toString() { ThreadGroup g = group; return "Thread[" + getName() + "," + getPriority() + "," + (g == null ? "" : g.getName()) + "]"; }
    protected Object clone() throws CloneNotSupportedException { throw new CloneNotSupportedException(); }

    @Deprecated public final void stop() { throw new UnsupportedOperationException(); }
    @Deprecated public final void stop(Throwable e) { throw new UnsupportedOperationException(); }
    @Deprecated public final void suspend() { throw new UnsupportedOperationException(); }
    @Deprecated public final void resume() { throw new UnsupportedOperationException(); }
    @Deprecated public void destroy() { throw new UnsupportedOperationException(); }
    @Deprecated public int countStackFrames() { return frames().length; }
}
