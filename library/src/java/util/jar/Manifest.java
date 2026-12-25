package java.util.jar;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** What META-INF/MANIFEST.MF says about an archive and about the files in it. */
public class Manifest implements Cloneable {
    private final Attributes main = new Attributes();
    private final Map<String, Attributes> entries = new HashMap<>();

    public Manifest() {}
    public Manifest(InputStream in) throws IOException { read(in); }
    public Manifest(Manifest m) { main.putAll(m.main); entries.putAll(m.entries); }

    public Attributes getMainAttributes() { return main; }
    public Map<String, Attributes> getEntries() { return entries; }
    public Attributes getAttributes(String name) { return entries.get(name); }
    public void clear() { main.clear(); entries.clear(); }

    /** Lines of at most 72 bytes; what is longer goes on in the next, which begins with a space. */
    private static void line(OutputStream out, String name, Object value) throws IOException {
        byte[] b = (name + ": " + value).getBytes(StandardCharsets.UTF_8);
        for (int at = 0, n = 72; at < b.length; at += n, n = 71) {
            n = Math.min(n, b.length - at);
            if (at > 0) out.write(' ');
            out.write(b, at, n);
            out.write('\r'); out.write('\n');
        }
    }
    public void write(OutputStream out) throws IOException {
        // The version comes first. Without one, nothing else is said.
        Attributes.Name first = main.containsKey(Attributes.Name.MANIFEST_VERSION) ? Attributes.Name.MANIFEST_VERSION : Attributes.Name.SIGNATURE_VERSION;
        if (main.containsKey(first)) {
            line(out, first.toString(), main.get(first));
            for (Map.Entry<Object, Object> e : main.entrySet()) if (!e.getKey().equals(first)) line(out, e.getKey().toString(), e.getValue());
        }
        out.write('\r'); out.write('\n');
        for (Map.Entry<String, Attributes> s : entries.entrySet()) {
            line(out, "Name", s.getKey());
            for (Map.Entry<Object, Object> e : s.getValue().entrySet()) line(out, e.getKey().toString(), e.getValue());
            out.write('\r'); out.write('\n');
        }
        out.flush();
    }

    public void read(InputStream in) throws IOException {
        byte[] b = in.readAllBytes();
        Attributes to = main;
        // A long line is put together before it is made a text: it may be broken within a letter.
        byte[] line = new byte[b.length];
        for (int at = 0, n = 0; at < b.length || n > 0; ) {
            int end = at;
            while (end < b.length && b[end] != '\r' && b[end] != '\n') end++;
            System.arraycopy(b, at, line, n, end - at);
            n += end - at;
            at = end < b.length && b[end] == '\r' && end + 1 < b.length && b[end + 1] == '\n' ? end + 2 : end + 1;
            if (n > 0 && at < b.length && b[at] == ' ') { at++; continue; }
            if (n == 0) { to = null; continue; }
            String s = new String(line, 0, n, StandardCharsets.UTF_8);
            n = 0;
            int colon = s.indexOf(": ");
            if (s.startsWith(" ")) throw new IOException("misplaced continuation line");
            // A last line that has no end counts if it is a good one.
            if (colon < 0 && at > b.length) return;
            if (colon < 0) throw new IOException("invalid header field");
            String name = s.substring(0, colon), value = s.substring(colon + 2);
            if (to == null) {
                if (!name.equalsIgnoreCase("Name")) throw new IOException("invalid manifest format");
                to = entries.get(value);
                if (to == null) entries.put(value, to = new Attributes());
                continue;
            }
            try { to.putValue(name, value); } catch (IllegalArgumentException e) { throw new IOException("invalid header field name: " + name); }
        }
    }

    @Override public boolean equals(Object o) { return o instanceof Manifest && ((Manifest) o).main.equals(main) && ((Manifest) o).entries.equals(entries); }
    @Override public int hashCode() { return main.hashCode() + entries.hashCode(); }
    @Override public Object clone() { return new Manifest(this); }
}
