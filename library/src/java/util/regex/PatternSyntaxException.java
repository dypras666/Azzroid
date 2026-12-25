package java.util.regex;

public class PatternSyntaxException extends IllegalArgumentException {
    private final String desc, pattern;
    private final int index;
    public PatternSyntaxException(String desc, String regex, int index) { this.desc = desc; pattern = regex; this.index = index; }
    public int getIndex() { return index; }
    public String getDescription() { return desc; }
    public String getPattern() { return pattern; }
    /** With the pattern on a line of its own, and below it a mark at the place of the mistake. */
    @Override public String getMessage() {
        StringBuilder b = new StringBuilder().append(desc);
        if (index >= 0) b.append(" near index ").append(index);
        b.append('\n').append(pattern);
        if (index >= 0 && pattern != null && index < pattern.length()) {
            b.append('\n');
            for (int i = 0; i < index; i++) b.append(pattern.charAt(i) == '\t' ? '\t' : ' ');
            b.append('^');
        }
        return b.toString();
    }
}
