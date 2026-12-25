package android.os;

public class HandlerThread extends Thread {
    private int tid = -1;
    private Looper looper;
    private Handler handler;

    public HandlerThread(String name) { super(name); }
    public HandlerThread(String name, int priority) { super(name); }

    protected void onLooperPrepared() { }
    public void run() {
        tid = (int) getId();
        Looper.prepare();
        synchronized (this) { looper = Looper.myLooper(); notifyAll(); }
        onLooperPrepared();
        Looper.loop();
        tid = -1;
    }
    /** Waits until the thread has got so far. Null if it does not run. */
    public Looper getLooper() {
        if (!isAlive()) return null;
        boolean interrupted = false;
        synchronized (this) {
            while (isAlive() && looper == null) try { wait(); } catch (InterruptedException e) { interrupted = true; }
        }
        if (interrupted) Thread.currentThread().interrupt();
        return looper;
    }
    public Handler getThreadHandler() { if (handler == null) handler = new Handler(getLooper()); return handler; }
    public boolean quit() { Looper l = getLooper(); if (l == null) return false; l.quit(); return true; }
    public boolean quitSafely() { Looper l = getLooper(); if (l == null) return false; l.quitSafely(); return true; }
    public int getThreadId() { return tid; }
}
