package java.util;

public class DuplicateFormatFlagsException extends IllegalFormatException {
    private final String s;
    public DuplicateFormatFlagsException(String s) { this.s = Objects.requireNonNull(s); }
    public String getFlags() { return s; }
    @Override public String getMessage() { return "Flags = '" + s + "'"; }
}
