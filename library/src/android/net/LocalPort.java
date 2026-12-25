package android.net;

import android.system.ErrnoException;
import azz.Net;
import java.io.FileDescriptor;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** A name with somebody behind it whom local sockets can call. Names are only in the memory of the app: sockets of the system and of other programs cannot be reached with them. */
final class LocalPort {
    private static final int MOST = 50;
    private static final Map<String, LocalPort> all = new HashMap<>();
    final LocalSocketAddress address;
    /** Stands for it when an app wants a file. */
    final FileDescriptor file = new FileDescriptor();
    /** Our ends of the connections that nobody has accepted yet. */
    private final ArrayDeque<FileDescriptor> callers = new ArrayDeque<>();
    private boolean listens, closed;

    private LocalPort(LocalSocketAddress a) { address = a; }
    private static String key(LocalSocketAddress a) { return a.getNamespace() + " " + a.getName(); }
    static LocalPort open(LocalSocketAddress a) throws IOException {
        LocalPort p = new LocalPort(a);
        synchronized (all) { if (all.containsKey(key(a))) throw new IOException("Address already in use"); all.put(key(a), p); }
        return p;
    }
    static LocalPort of(FileDescriptor f) throws IOException {
        synchronized (all) { for (LocalPort p : all.values()) if (p.file == f) return p; }
        throw new IOException("Invalid argument");
    }
    synchronized void listen() { listens = true; }

    /** The caller's end of a new connection. */
    static FileDescriptor call(LocalSocketAddress a) throws IOException {
        LocalPort p;
        synchronized (all) { p = all.get(key(a)); }
        if (p == null && a.getNamespace() == LocalSocketAddress.Namespace.FILESYSTEM) throw new IOException("No such file or directory");
        if (p == null || !p.listens) throw new IOException("Connection refused");
        synchronized (p) {
            p.await(MOST);
            if (p.closed) throw new IOException("Connection refused");
            FileDescriptor[] ends;
            try { ends = Net.pair(); } catch (ErrnoException e) { throw e.rethrowAsIOException(); }
            p.callers.add(ends[0]);
            p.notifyAll();
            return ends[1];
        }
    }
    synchronized FileDescriptor accept() throws IOException {
        await(0);
        if (closed) throw new IOException("Socket closed");
        FileDescriptor f = callers.remove();
        notifyAll();
        return f;
    }
    /** While there are exactly so many callers. Nobody can interrupt this on Android. */
    private void await(int n) {
        boolean interrupted = false;
        while (callers.size() == n && !closed) try { wait(); } catch (InterruptedException e) { interrupted = true; }
        if (interrupted) Thread.currentThread().interrupt();
    }
    void close() {
        synchronized (all) { all.remove(key(address), this); }
        synchronized (this) {
            closed = true;
            for (FileDescriptor f : callers) Net.close(f);
            callers.clear();
            notifyAll();
        }
    }
}
