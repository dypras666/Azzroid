package java.text;

/** Where a part of a formatted text is. */
public class FieldPosition {
    private final int field;
    private int begin, end;
    public FieldPosition(int field) { this.field = field; }
    public int getField() { return field; }
    public int getBeginIndex() { return begin; }
    public int getEndIndex() { return end; }
    public void setBeginIndex(int i) { begin = i; }
    public void setEndIndex(int i) { end = i; }
    @Override public boolean equals(Object o) { return o instanceof FieldPosition && ((FieldPosition) o).field == field && ((FieldPosition) o).begin == begin && ((FieldPosition) o).end == end; }
    @Override public int hashCode() { return field << 24 | begin << 16 | end; }
    @Override public String toString() { return getClass().getName() + "[field=" + field + ",beginIndex=" + begin + ",endIndex=" + end + ']'; }
}
