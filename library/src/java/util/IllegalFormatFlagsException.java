package java.util;

public class IllegalFormatFlagsException extends IllegalFormatException {
    private final String s;
    public IllegalFormatFlagsException(String s) { this.s = Objects.requireNonNull(s); }
    public String getFlags() { return s; }
    @Override public String getMessage() { return "Flags = '" + s + "'"; }
}
