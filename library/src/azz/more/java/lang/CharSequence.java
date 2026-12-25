package azz.more.java.lang;

final class CharSequence {
    private CharSequence() { }
    static java.util.stream.IntStream chars(java.lang.CharSequence s) { return s.toString().chars(); }
    static java.util.stream.IntStream codePoints(java.lang.CharSequence s) { return s.toString().codePoints(); }
    static int compare(java.lang.CharSequence a, java.lang.CharSequence b) { return a.toString().compareTo(b.toString()); }
}
