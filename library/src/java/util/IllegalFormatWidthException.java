package java.util;

public class IllegalFormatWidthException extends IllegalFormatException {
    private final int s;
    public IllegalFormatWidthException(int s) { this.s = s; }
    public int getWidth() { return s; }
    @Override public String getMessage() { return Integer.toString(s); }
}
