package java.util;

/** Puts texts together with something between them. */
public final class StringJoiner {
    private final String between, before, after;
    private StringBuilder text;
    private String empty;

    public StringJoiner(CharSequence between) { this(between, "", ""); }
    public StringJoiner(CharSequence between, CharSequence before, CharSequence after) {
        Objects.requireNonNull(before, "The prefix must not be null");
        Objects.requireNonNull(between, "The delimiter must not be null");
        Objects.requireNonNull(after, "The suffix must not be null");
        this.between = between.toString();
        this.before = before.toString();
        this.after = after.toString();
    }
    public StringJoiner setEmptyValue(CharSequence s) { empty = Objects.requireNonNull(s, "The empty value must not be null").toString(); return this; }
    private StringBuilder next() { if (text == null) text = new StringBuilder(); else text.append(between); return text; }
    public StringJoiner add(CharSequence s) { String t = String.valueOf(s); next().append(t); return this; }
    public StringJoiner merge(StringJoiner o) { if (o.text != null) { String s = o.text.toString(); next().append(s); } return this; }
    public int length() { return text == null && empty != null ? empty.length() : before.length() + after.length() + (text == null ? 0 : text.length()); }
    @Override public String toString() { return text == null ? empty != null ? empty : before + after : before + text + after; }
}
