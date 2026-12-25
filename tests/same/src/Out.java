package same;

import java.lang.reflect.Array;

/** Collects lines of text. */
public class Out {
    interface Check { void run(Out o) throws Exception; }
    interface Part { Object get() throws Exception; }
    private final StringBuilder b = new StringBuilder();

    static String of(String name, Check c) {
        Out o = new Out();
        o.b.append("== ").append(name).append('\n');
        try { c.run(o); } catch (Throwable t) { o.p("stopped by", t); }
        return o.b.toString();
    }
    /** One result. What it is comes first, so that a difference says where it is. */
    void p(String what, Object v) { b.append(what).append(": ").append(text(v)).append('\n'); }
    /** The result of something that may throw: then the exception is the result. */
    void t(String what, Part p) { Object v; try { v = p.get(); } catch (Throwable t) { v = t; } p(what, v); }
    /** The same, for exceptions whose text is not the same in each version of Java. */
    void e(String what, Part p) { Object v; try { v = p.get(); } catch (Throwable t) { v = t.getClass(); } p(what, v); }

    static String text(Object v) {
        if (v == null) return "null";
        if (v instanceof Throwable) return v.getClass().getName() + (((Throwable) v).getMessage() == null ? "" : ": " + ((Throwable) v).getMessage());
        if (v.getClass().isArray()) {
            StringBuilder s = new StringBuilder("[");
            for (int i = 0; i < Array.getLength(v); i++) s.append(i == 0 ? "" : ", ").append(text(Array.get(v, i)));
            return s.append("]").toString();
        }
        String s = v.toString();
        StringBuilder t = new StringBuilder();
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c == '\\') t.append("\\\\"); else if (c == '\n') t.append("\\n"); else if (c == '\r') t.append("\\r"); else if (c < 32 || c > 126) t.append(String.format("\\u%04x", (int) c)); else t.append(c); }
        return t.toString();
    }
}
