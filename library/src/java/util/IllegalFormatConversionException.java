package java.util;

public class IllegalFormatConversionException extends IllegalFormatException {
    private final char c;
    private final Class<?> type;
    public IllegalFormatConversionException(char c, Class<?> type) { this.c = c; this.type = Objects.requireNonNull(type); }
    public char getConversion() { return c; }
    public Class<?> getArgumentClass() { return type; }
    @Override public String getMessage() { return c + " != " + type.getName(); }
}
