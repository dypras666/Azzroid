package android.util;

import java.io.Closeable;
import java.io.IOException;
import java.io.Writer;
import java.util.Arrays;

/** Writes JSON piece by piece. */
public final class JsonWriter implements Closeable {
    private static final int START = 0, DONE = 1, EMPTY_ARRAY = 2, ARRAY = 3, EMPTY_OBJECT = 4, NAMED = 5, OBJECT = 6;
    private final Writer out;
    private int[] around = new int[16];
    private int depth = 1;
    private String indent, separator = ":";
    private boolean lenient;

    public JsonWriter(Writer out) { if (out == null) throw new NullPointerException("out == null"); this.out = out; }
    /** What each level is moved in by; nothing puts all on one line. */
    public void setIndent(String indent) { this.indent = indent.isEmpty() ? null : indent; separator = indent.isEmpty() ? ":" : ": "; }
    public void setLenient(boolean lenient) { this.lenient = lenient; }
    public boolean isLenient() { return lenient; }

    public JsonWriter beginArray() throws IOException { return open(EMPTY_ARRAY, "["); }
    public JsonWriter endArray() throws IOException { return close(EMPTY_ARRAY, ARRAY, "]"); }
    public JsonWriter beginObject() throws IOException { return open(EMPTY_OBJECT, "{"); }
    public JsonWriter endObject() throws IOException { return close(EMPTY_OBJECT, OBJECT, "}"); }
    private JsonWriter open(int empty, String s) throws IOException {
        before(true);
        if (depth == around.length) around = Arrays.copyOf(around, depth * 2);
        around[depth++] = empty;
        out.write(s);
        return this;
    }
    private JsonWriter close(int empty, int some, String s) throws IOException {
        int c = around[depth - 1];
        if (c != some && c != empty) throw new IllegalStateException("Nesting problem: " + words());
        depth--;
        if (c == some) line();
        out.write(s);
        return this;
    }
    private String words() {
        String[] n = {"EMPTY_DOCUMENT", "NONEMPTY_DOCUMENT", "EMPTY_ARRAY", "NONEMPTY_ARRAY", "EMPTY_OBJECT", "DANGLING_NAME", "NONEMPTY_OBJECT"};
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < depth; i++) b.append(i == 0 ? "" : ", ").append(n[around[i]]);
        return b.append(']').toString();
    }

    public JsonWriter name(String name) throws IOException {
        if (name == null) throw new NullPointerException("name == null");
        int c = around[depth - 1];
        if (c == OBJECT) out.write(','); else if (c != EMPTY_OBJECT) throw new IllegalStateException("Nesting problem: " + words());
        line();
        around[depth - 1] = NAMED;
        text(name);
        return this;
    }
    public JsonWriter value(String value) throws IOException { if (value == null) return nullValue(); before(false); text(value); return this; }
    public JsonWriter nullValue() throws IOException { before(false); out.write("null"); return this; }
    public JsonWriter value(boolean value) throws IOException { before(false); out.write(value ? "true" : "false"); return this; }
    public JsonWriter value(double value) throws IOException {
        if (!lenient && (Double.isNaN(value) || Double.isInfinite(value))) throw new IllegalArgumentException("Numeric values must be finite, but was " + value);
        before(false);
        out.append(Double.toString(value));
        return this;
    }
    public JsonWriter value(long value) throws IOException { before(false); out.write(Long.toString(value)); return this; }
    public JsonWriter value(Number value) throws IOException {
        if (value == null) return nullValue();
        String s = value.toString();
        if (!lenient && (s.equals("-Infinity") || s.equals("Infinity") || s.equals("NaN"))) throw new IllegalArgumentException("Numeric values must be finite, but was " + value);
        before(false);
        out.append(s);
        return this;
    }
    public void flush() throws IOException { out.flush(); }
    @Override public void close() throws IOException {
        out.close();
        if (depth != 1 || around[0] != DONE) throw new IOException("Incomplete document");
    }

    private void line() throws IOException { if (indent == null) return; out.write('\n'); for (int i = 1; i < depth; i++) out.write(indent); }
    private void before(boolean root) throws IOException {
        switch (around[depth - 1]) {
            case START: if (!lenient && !root) throw new IllegalStateException("JSON must start with an array or an object."); around[depth - 1] = DONE; break;
            case EMPTY_ARRAY: around[depth - 1] = ARRAY; line(); break;
            case ARRAY: out.append(','); line(); break;
            case NAMED: out.append(separator); around[depth - 1] = OBJECT; break;
            case DONE: throw new IllegalStateException("JSON must have only one top-level value.");
            default: throw new IllegalStateException("Nesting problem: " + words());
        }
    }
    private void text(String s) throws IOException {
        StringBuilder b = new StringBuilder(s.length() + 2).append('"');
        int from = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            String e;
            if (c == '"') e = "\\\""; else if (c == '\\') e = "\\\\"; else if (c == '\t') e = "\\t"; else if (c == '\b') e = "\\b"; else if (c == '\n') e = "\\n"; else if (c == '\r') e = "\\r"; else if (c == '\f') e = "\\f";
            else if (c < 32) e = "\\u00" + (c < 16 ? "0" : "1") + "0123456789abcdef".charAt(c & 15);
            // JavaScript takes these two for line ends.
            else if (c == '\u2028') e = "\\u2028"; else if (c == '\u2029') e = "\\u2029";
            else continue;
            b.append(s, from, i).append(e);
            from = i + 1;
        }
        out.append(b.append(s, from, s.length()).append('"'));
    }
}
