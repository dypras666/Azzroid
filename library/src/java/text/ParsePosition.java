package java.text;

/** Where reading goes on, or where it went wrong. */
public class ParsePosition {
    // Azzroid's date formats set these.
    int index, error = -1;
    public ParsePosition(int i) { index = i; }
    public int getIndex() { return index; }
    public void setIndex(int i) { index = i; }
    public int getErrorIndex() { return error; }
    public void setErrorIndex(int i) { error = i; }
    @Override public boolean equals(Object o) { return o instanceof ParsePosition && ((ParsePosition) o).index == index && ((ParsePosition) o).error == error; }
    @Override public int hashCode() { return error << 16 | index; }
    @Override public String toString() { return getClass().getName() + "[index=" + index + ",errorIndex=" + error + ']'; }
}
