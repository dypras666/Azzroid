package id.azzura.test.retrofit;

import java.util.Objects;

/** Counts results and remembers the wrong ones. */
class Checks {
    final StringBuilder wrong = new StringBuilder();
    int count;
    interface Part { void run() throws Throwable; }
    interface Value { Object get() throws Throwable; }

    synchronized void eq(String what, Object want, Object got) { count++; if (!Objects.equals(want, got)) wrong.append(what).append(": wanted ").append(want).append(", got ").append(got).append('\n'); }
    /** The class of an exception and its message, as "IOException: no". */
    void fails(String what, String want, Value v) {
        String got;
        try { got = "nothing, but " + v.get(); } catch (Throwable t) { got = t.getClass().getSimpleName() + ": " + t.getMessage(); }
        eq(what, want, got);
    }
    /** Only the class of an exception. */
    void refuses(String what, String want, Value v) {
        String got;
        try { got = "nothing, but " + v.get(); } catch (Throwable t) { got = t.getClass().getSimpleName(); }
        eq(what, want, got);
    }
    void part(String name, Part p) { try { p.run(); } catch (Throwable t) { synchronized (this) { count++; wrong.append(name).append(": ").append(t).append('\n'); } t.printStackTrace(); } }
    String text() { return wrong.length() == 0 ? "ALL " + count + " CHECKS PASS" : wrong.toString(); }
}
