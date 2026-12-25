package azz.http;

import java.util.ArrayList;

/** Connections that wait for the next request to the same server. As on Android these are five, for five minutes, unless the app says otherwise with http.keepAlive, http.maxConnections and http.keepAliveDuration. */
final class Pool implements Runnable {
    private static final ArrayList<Link> idle = new ArrayList<>();
    private static boolean watched;

    private static long number(String name, long otherwise) { try { return Long.parseLong(System.getProperty(name)); } catch (NumberFormatException e) { return otherwise; } }
    private static long most() { String on = System.getProperty("http.keepAlive"); return on != null && !Boolean.parseBoolean(on) ? 0 : Math.max(number("http.maxConnections", 5), 0); }

    static Link take(Link.Key k) {
        while (true) {
            Link l = null;
            synchronized (idle) { for (int i = idle.size() - 1; i >= 0 && l == null; i--) if (idle.get(i).key.same(k)) l = idle.remove(i); }
            if (l == null || l.alive()) return l;
            l.close();
        }
    }
    static void put(Link l) {
        ArrayList<Link> out = new ArrayList<>();
        long most = most();
        synchronized (idle) {
            l.since = System.nanoTime();
            idle.add(l);
            while (idle.size() > most) out.add(idle.remove(0));
            if (!watched && !idle.isEmpty()) {
                watched = true;
                Thread t = new Thread(new Pool(), "http connections");
                t.setDaemon(true);
                t.start();
            }
        }
        for (Link x : out) x.close();
    }
    /** Closes what nobody has used for long, and ends with the last one. */
    @Override public void run() {
        while (true) {
            Link old = null;
            synchronized (idle) {
                if (idle.isEmpty()) { watched = false; return; }
                long left = number("http.keepAliveDuration", 5 * 60 * 1000) - (System.nanoTime() - idle.get(0).since) / 1000000;
                if (left <= 0) old = idle.remove(0); else try { idle.wait(left); } catch (InterruptedException e) { }
            }
            if (old != null) old.close();
        }
    }
}
