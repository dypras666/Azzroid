package java.util.concurrent;

/** Threads wait until something has happened so many times. The native methods are in src/rt/conc.rs. */
public class CountDownLatch {
    private int count;
    public CountDownLatch(int count) { if (count < 0) throw new IllegalArgumentException("count < 0"); this.count = count; }
    public native void await() throws InterruptedException;
    public native boolean await(long time, TimeUnit unit) throws InterruptedException;
    public native void countDown();
    public native long getCount();
    public String toString() { return super.toString() + "[Count = " + getCount() + "]"; }
}
