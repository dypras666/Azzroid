package java.util;

import java.io.*;

/** Settings by name, and their usual form in a file. */
public class Properties extends Hashtable<Object, Object> {
    protected volatile Properties defaults;

    public Properties() { }
    public Properties(int size) { }
    public Properties(Properties p) { defaults = p; }
    public synchronized Object setProperty(String k, String v) { return put(Objects.requireNonNull(k), Objects.requireNonNull(v)); }
    public String getProperty(String k) { Object v = get(k); Properties p = defaults; return v instanceof String ? (String) v : p == null ? null : p.getProperty(k); }
    public String getProperty(String k, String other) { String v = getProperty(k); return v == null ? other : v; }
    private void names(Map<String, Object> to, boolean texts) {
        if (defaults != null) defaults.names(to, texts);
        for (Map.Entry<Object, Object> e : entrySet()) if (!texts || e.getKey() instanceof String && e.getValue() instanceof String) to.put((String) e.getKey(), e.getValue());
    }
    public Enumeration<?> propertyNames() { Map<String, Object> m = new LinkedHashMap<>(); names(m, false); return Collections.enumeration(m.keySet()); }
    public Set<String> stringPropertyNames() { Map<String, Object> m = new LinkedHashMap<>(); names(m, true); return Collections.unmodifiableSet(m.keySet()); }
    public void list(PrintStream out) { PrintWriter w = new PrintWriter(out, true); list(w); w.flush(); }
    public void list(PrintWriter out) {
        out.println("-- listing properties --");
        Map<String, Object> m = new LinkedHashMap<>();
        names(m, false);
        for (Map.Entry<String, Object> e : m.entrySet()) { String v = String.valueOf(e.getValue()); out.println(e.getKey() + "=" + (v.length() > 40 ? v.substring(0, 37) + "..." : v)); }
    }

    public synchronized void load(InputStream in) throws IOException { load(new InputStreamReader(Objects.requireNonNull(in), "ISO-8859-1")); }
    public synchronized void load(Reader r) throws IOException {
        BufferedReader in = new BufferedReader(Objects.requireNonNull(r));
        for (String s; (s = in.readLine()) != null; ) {
            int i = blank(s, 0);
            if (i == s.length() || s.charAt(i) == '#' || s.charAt(i) == '!') continue;
            StringBuilder line = new StringBuilder(s.substring(i));
            // A line that ends with an odd number of backslashes goes on in the next.
            while (open(line)) { line.setLength(line.length() - 1); String more = in.readLine(); if (more == null) break; line.append(more, blank(more, 0), more.length()); }
            String t = line.toString();
            int k = 0;
            while (k < t.length() && "=: \t\f".indexOf(t.charAt(k)) < 0) k += t.charAt(k) == '\\' ? 2 : 1;
            k = Math.min(k, t.length());
            int v = blank(t, k);
            if (v < t.length() && (t.charAt(v) == '=' || t.charAt(v) == ':')) v = blank(t, v + 1);
            put(plain(t.substring(0, k)), plain(t.substring(v)));
        }
    }
    private static int blank(String s, int i) { while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == '\t' || s.charAt(i) == '\f')) i++; return i; }
    private static boolean open(CharSequence s) { int n = 0; while (n < s.length() && s.charAt(s.length() - 1 - n) == '\\') n++; return n % 2 == 1; }
    private static String plain(String s) {
        if (s.indexOf('\\') < 0) return s;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\') { b.append(c); continue; }
            if (++i == s.length()) break;
            c = s.charAt(i);
            if (c == 'u') {
                if (i + 4 >= s.length()) throw new IllegalArgumentException("Malformed \\uxxxx encoding.");
                try { b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16)); } catch (NumberFormatException e) { throw new IllegalArgumentException("Malformed \\uxxxx encoding."); }
                i += 4;
            } else b.append(c == 't' ? '\t' : c == 'n' ? '\n' : c == 'r' ? '\r' : c == 'f' ? '\f' : c);
        }
        return b.toString();
    }

    public void store(OutputStream out, String comments) throws IOException { store(new BufferedWriter(new OutputStreamWriter(out, "ISO-8859-1")), comments, true); }
    public void store(Writer w, String comments) throws IOException { store(w instanceof BufferedWriter ? (BufferedWriter) w : new BufferedWriter(w), comments, false); }
    @Deprecated public void save(OutputStream out, String comments) { try { store(out, comments); } catch (IOException e) { /* That is why it is deprecated. */ } }
    private synchronized void store(BufferedWriter w, String comments, boolean ascii) throws IOException {
        if (comments != null) {
            String[] lines = comments.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
            for (int i = 0; i < lines.length; i++) w.write((i > 0 && (lines[i].startsWith("#") || lines[i].startsWith("!")) ? "" : "#") + escape(lines[i], 2, ascii) + "\n");
        }
        w.write("#" + new Date() + "\n");
        for (Map.Entry<Object, Object> e : entrySet()) w.write(escape((String) e.getKey(), 0, ascii) + "=" + escape((String) e.getValue(), 1, ascii) + "\n");
        w.flush();
    }
    /** `kind` 0 is a name, 1 a value, 2 a comment. */
    private static String escape(String s, int kind, boolean ascii) {
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (ascii && (kind == 2 ? c > 255 : c < 32 && "\t\n\r\f".indexOf(c) < 0 || c > 126)) { b.append("\\u").append(String.format("%04X", (int) c)); continue; }
            if (kind == 2) { b.append(c); continue; }
            switch (c) {
                case '\t': b.append("\\t"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\f': b.append("\\f"); break;
                case ' ': b.append(kind == 0 || i == 0 ? "\\ " : " "); break;
                case '\\': case '=': case ':': case '#': case '!': b.append('\\');
                default: b.append(c);
            }
        }
        return b.toString();
    }
}
