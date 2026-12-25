package azz;

/** What Android does when nobody has caught an exception: the app stops. */
public final class LastHandler implements Thread.UncaughtExceptionHandler {
    public void uncaughtException(Thread t, Throwable e) { Line.stop(e); }
}
