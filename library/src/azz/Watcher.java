package azz;

import java.io.FileDescriptor;

/** Waits for changes of the network while somebody wants to know about them. It costs nothing until there is one. */
public final class Watcher implements Runnable {
    /** A computer gets its address first, and the rest shortly after. */
    private static final int SETTLE = 400;
    private static FileDescriptor file;
    private final FileDescriptor f;
    private final Runnable look;

    private Watcher(FileDescriptor f, Runnable look) { this.f = f; this.look = look; }
    /** `look` runs in a thread of its own after every change. */
    public static synchronized void start(Runnable look) {
        if (file != null || (file = Status.open()) == null) return;
        // Not among the threads of the app.
        ThreadGroup g = Thread.currentThread().getThreadGroup();
        while (g != null && g.getParent() != null) g = g.getParent();
        Thread t = new Thread(g, new Watcher(file, look), "NetworkWatcher");
        t.setDaemon(true);
        t.start();
    }
    public static synchronized void stop() { if (file != null) Net.close(file); file = null; }

    @Override public void run() {
        while (Status.changed(f)) {
            look.run();
            try { Thread.sleep(SETTLE); } catch (InterruptedException e) { }
            look.run();
        }
    }
}
