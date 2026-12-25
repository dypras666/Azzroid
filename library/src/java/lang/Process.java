package java.lang;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;

/** Another program. Apps cannot start any here, so nobody ever gets one. */
public abstract class Process {
    public Process() { }
    public abstract OutputStream getOutputStream();
    public abstract InputStream getInputStream();
    public abstract InputStream getErrorStream();
    public abstract int waitFor() throws InterruptedException;
    public boolean waitFor(long n, TimeUnit u) throws InterruptedException {
        long end = System.nanoTime() + u.toNanos(n);
        while (isAlive()) { long left = end - System.nanoTime(); if (left <= 0) return false; Thread.sleep(Math.min(left / 1000000 + 1, 100)); }
        return true;
    }
    public abstract int exitValue();
    public abstract void destroy();
    public Process destroyForcibly() { destroy(); return this; }
    public boolean isAlive() { try { exitValue(); return false; } catch (IllegalThreadStateException e) { return true; } }
    public long pid() { throw new UnsupportedOperationException(); }
}
