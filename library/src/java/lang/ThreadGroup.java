package java.lang;

import java.util.ArrayList;

/** Threads that belong together. A group does not hold them: they know their group. */
public class ThreadGroup implements Thread.UncaughtExceptionHandler {
    static final ThreadGroup system = new ThreadGroup();
    static final ThreadGroup main = new ThreadGroup(system, "main");

    private final ThreadGroup parent;
    private final String name;
    private int most = Thread.MAX_PRIORITY;
    private boolean daemon, destroyed;
    private final ArrayList<ThreadGroup> groups = new ArrayList<>();

    private ThreadGroup() { parent = null; name = "system"; }
    public ThreadGroup(String name) { this(Thread.currentThread().getThreadGroup(), name); }
    public ThreadGroup(ThreadGroup parent, String name) {
        if (parent == null) throw new NullPointerException();
        this.parent = parent;
        this.name = name;
        most = parent.most;
        daemon = parent.daemon;
        synchronized (parent.groups) {
            if (parent.destroyed) throw new IllegalThreadStateException();
            parent.groups.add(this);
        }
    }

    public final String getName() { return name; }
    public final ThreadGroup getParent() { return parent; }
    public final int getMaxPriority() { return most; }
    public final void setMaxPriority(int p) {
        if (p < Thread.MIN_PRIORITY || p > Thread.MAX_PRIORITY) return;
        most = parent == null ? p : Math.min(p, parent.most);
        for (ThreadGroup g : groups()) g.setMaxPriority(p);
    }
    public final boolean isDaemon() { return daemon; }
    public final void setDaemon(boolean on) { daemon = on; }
    public boolean isDestroyed() { return destroyed; }
    public final void destroy() {
        if (destroyed || activeCount() > 0) throw new IllegalThreadStateException();
        for (ThreadGroup g : groups()) g.destroy();
        if (parent == null) return;
        destroyed = true;
        synchronized (parent.groups) { parent.groups.remove(this); }
    }
    public final boolean parentOf(ThreadGroup g) { for (; g != null; g = g.parent) if (g == this) return true; return false; }
    public final void checkAccess() { }

    private ThreadGroup[] groups() { synchronized (groups) { return groups.toArray(new ThreadGroup[0]); } }
    private ArrayList<Thread> threads(boolean deep) {
        ArrayList<Thread> l = new ArrayList<>();
        for (Thread t : Thread.all()) { ThreadGroup g = t.getThreadGroup(); if (g == this || deep && g != null && parentOf(g)) l.add(t); }
        return l;
    }
    private void below(ArrayList<ThreadGroup> l, boolean deep) { for (ThreadGroup g : groups()) { l.add(g); if (deep) g.below(l, true); } }
    private static <T> int fill(ArrayList<T> from, T[] to) { int n = Math.min(from.size(), to.length); for (int i = 0; i < n; i++) to[i] = from.get(i); return n; }

    public int activeCount() { return threads(true).size(); }
    public int enumerate(Thread[] to) { return enumerate(to, true); }
    public int enumerate(Thread[] to, boolean deep) { return fill(threads(deep), to); }
    public int activeGroupCount() { ArrayList<ThreadGroup> l = new ArrayList<>(); below(l, true); return l.size(); }
    public int enumerate(ThreadGroup[] to) { return enumerate(to, true); }
    public int enumerate(ThreadGroup[] to, boolean deep) { ArrayList<ThreadGroup> l = new ArrayList<>(); below(l, deep); return fill(l, to); }
    public final void interrupt() { for (Thread t : threads(true)) t.interrupt(); }
    @Deprecated public final void stop() { throw new UnsupportedOperationException(); }
    @Deprecated public final void suspend() { throw new UnsupportedOperationException(); }
    @Deprecated public final void resume() { throw new UnsupportedOperationException(); }

    public void uncaughtException(Thread t, Throwable e) {
        if (parent != null) { parent.uncaughtException(t, e); return; }
        Thread.UncaughtExceptionHandler h = Thread.getDefaultUncaughtExceptionHandler();
        if (h != null) h.uncaughtException(t, e);
        else { System.err.print("Exception in thread \"" + t.getName() + "\" "); e.printStackTrace(System.err); }
    }
    public void list() { list("", System.out); }
    private void list(String indent, java.io.PrintStream out) {
        out.println(indent + this);
        for (Thread t : threads(false)) out.println(indent + "    " + t);
        for (ThreadGroup g : groups()) g.list(indent + "    ", out);
    }
    public String toString() { return getClass().getName() + "[name=" + getName() + ",maxpri=" + most + "]"; }
}
