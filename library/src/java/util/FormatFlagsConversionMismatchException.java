package java.util;

public class FormatFlagsConversionMismatchException extends IllegalFormatException {
    private final String flags;
    private final char c;
    public FormatFlagsConversionMismatchException(String flags, char c) { this.flags = Objects.requireNonNull(flags); this.c = c; }
    public String getFlags() { return flags; }
    public char getConversion() { return c; }
    @Override public String getMessage() { return "Conversion = " + c + ", Flags = " + flags; }
}
