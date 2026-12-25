package id.azzura.test.http;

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
    static String url(String path) { return "http://127.0.0.1:" + port("http") + path; }
    static HttpURLConnection open(String path) throws IOException { HttpURLConnection c = (HttpURLConnection) new URL(path.contains("://") ? path : url(path)).openConnection(); c.setReadTimeout(20000); return c; }
    static byte[] bytes(InputStream s) throws IOException { ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] x = new byte[8192]; int n; while ((n = s.read(x)) >= 0) b.write(x, 0, n); s.close(); return b.toByteArray(); }
    static String text(InputStream s) throws IOException { return new String(bytes(s), "UTF-8"); }
    /** "200 the body" */
    static String result(HttpURLConnection c) throws IOException { int code = c.getResponseCode(); InputStream s = code < 400 ? c.getInputStream() : c.getErrorStream(); return code + " " + (s == null ? "null" : text(s)); }
    static String get(String path) throws IOException { return result(open(path)); }
    static String fails(String path) { return of(() -> get(path)); }
    /** An answer made of exactly these bytes. */
    static String raw(String bytes) { StringBuilder b = new StringBuilder("/raw?b="); for (int i = 0; i < bytes.length(); i++) b.append(String.format("%%%02x", (int) bytes.charAt(i))); return b.toString(); }
    static String header(String request, String name) { StringBuilder b = new StringBuilder(); for (String l : request.split("\n\n")[0].split("\n")) if (l.toLowerCase(Locale.ROOT).startsWith(name.toLowerCase(Locale.ROOT) + ":")) b.append(b.length() == 0 ? "" : "|").append(l.substring(name.length() + 1).trim()); return b.toString(); }
    static byte[] pattern(int n) { byte[] b = new byte[n]; for (int i = 0; i < n; i++) b[i] = (byte) ((i * 7 + (i >> 8)) % 251); return b; }
}
