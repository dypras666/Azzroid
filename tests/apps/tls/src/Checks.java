package id.azzura.test.tls;

import java.io.*;
import java.net.*;
import java.util.*;
import org.json.JSONObject;

/** What all parts share: the ports of the server, and a list of what went wrong. */
class Checks {
    interface Part { Object get() throws Exception; }
    static final StringBuilder wrong = new StringBuilder();
    static int count;
    static JSONObject ports;

    static synchronized void eq(String what, Object want, Object got) { count++; if (!Objects.equals(want, got)) wrong.append(what).append(": wanted ").append(shown(want)).append(", got ").append(shown(got)).append('\n'); }
    static synchronized void has(String what, String want, String got) { count++; if (got == null || !got.contains(want)) wrong.append(what).append(": wanted ").append(shown(want)).append(" in ").append(shown(got)).append('\n'); }
    static synchronized void yes(String what, boolean fine) { count++; if (!fine) wrong.append(what).append('\n'); }
    static String shown(Object o) { String s = String.valueOf(o); if (s.length() > 700) s = s.substring(0, 700) + "..."; return s.replace("\r", "\\r").replace("\n", "\\n").replace("\0", "\\0"); }
    static long now() { return System.nanoTime() / 1000000; }
    static void took(String what, long since, long least, long most) { long t = now() - since; yes(what + " took " + t + " ms and not " + least + " to " + most, t >= least && t <= most); }
    static void nap(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { throw new RuntimeException("interrupted"); } }
    /** The result, or the exception as text. */
    static String of(Part p) { try { return String.valueOf(p.get()); } catch (Throwable t) { return t.getClass().getSimpleName() + ": " + t.getMessage(); } }

    static int port(String name) { try { return ports.getInt(name); } catch (Exception e) { throw new RuntimeException(e); } }
    static byte[] bytes(InputStream s) throws IOException { ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] x = new byte[8192]; int n; while ((n = s.read(x)) >= 0) b.write(x, 0, n); s.close(); return b.toByteArray(); }
    static String text(InputStream s) throws IOException { return new String(bytes(s), "UTF-8"); }
    static byte[] pattern(int n) { byte[] b = new byte[n]; for (int i = 0; i < n; i++) b[i] = (byte) ((i * 7 + (i >> 8)) % 251); return b; }
}
