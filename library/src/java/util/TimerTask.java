package java.util;

public abstract class TimerTask implements Runnable {
    static final int NEW = 0, WAITS = 1, DONE = 2, CANCELLED = 3;
    int state;
    /** When it is due, and how long until it is due again: above 0 counted from that time, below 0 from when it really began. */
    long next, period, number;
    protected TimerTask() { }
    public abstract void run();
    /** At once, see azz.Line. */
    public boolean cancel() { boolean was = state == WAITS; state = CANCELLED; return was; }
    public long scheduledExecutionTime() { return period < 0 ? next + period : next - period; }
}
