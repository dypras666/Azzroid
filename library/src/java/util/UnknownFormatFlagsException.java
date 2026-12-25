package java.util;

public class UnknownFormatFlagsException extends IllegalFormatException {
    private final String s;
    public UnknownFormatFlagsException(String s) { this.s = Objects.requireNonNull(s); }
    public String getFlags() { return s; }
    @Override public String getMessage() { return "Flags = " + s; }
}
