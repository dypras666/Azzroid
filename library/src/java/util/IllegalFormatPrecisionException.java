package java.util;

public class IllegalFormatPrecisionException extends IllegalFormatException {
    private final int s;
    public IllegalFormatPrecisionException(int s) { this.s = s; }
    public int getPrecision() { return s; }
    @Override public String getMessage() { return Integer.toString(s); }
}
