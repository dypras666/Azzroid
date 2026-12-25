package java.util;

public class IllegalFormatCodePointException extends IllegalFormatException {
    private final int s;
    public IllegalFormatCodePointException(int s) { this.s = s; }
    public int getCodePoint() { return s; }
    @Override public String getMessage() { return "Code point = 0x" + Integer.toHexString(s); }
}
