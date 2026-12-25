package java.util;

/** Cuts a text at the given characters. */
public class StringTokenizer implements Enumeration<Object> {
    private final String text;
    private String cuts;
    private final boolean give;
    private int at;

    public StringTokenizer(String s) { this(s, " \t\n\r\f", false); }
    public StringTokenizer(String s, String cuts) { this(s, cuts, false); }
    /** With `give` the characters between are tokens too. */
    public StringTokenizer(String s, String cuts, boolean give) { text = Objects.requireNonNull(s); this.cuts = cuts; this.give = give; }
    private boolean cut(int i) { return cuts.indexOf(text.charAt(i)) >= 0; }
    private int start(int i) { while (!give && i < text.length() && cut(i)) i++; return i; }
    private int end(int i) { int e = i; while (e < text.length() && !cut(e)) e++; return give && e == i && e < text.length() ? e + 1 : e; }
    public boolean hasMoreTokens() { return start(at) < text.length(); }
    public String nextToken() {
        int i = start(at);
        if (i >= text.length()) throw new NoSuchElementException();
        at = end(i);
        return text.substring(i, at);
    }
    public String nextToken(String s) { cuts = s; return nextToken(); }
    public int countTokens() { int n = 0; for (int i = start(at); i < text.length(); i = start(end(i))) n++; return n; }
    @Override public boolean hasMoreElements() { return hasMoreTokens(); }
    @Override public Object nextElement() { return nextToken(); }
}
