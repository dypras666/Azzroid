package java.sql;

/** A day. */
public class Date extends java.util.Date {
    public Date(long ms) { super(ms); }
    @Deprecated public Date(int year, int month, int day) { super(year, month, day); }
    public static Date valueOf(String s) {
        String[] p = s.split("-");
        if (p.length != 3 || p[0].length() != 4) throw new IllegalArgumentException();
        int y = Integer.parseInt(p[0]), m = Integer.parseInt(p[1]), d = Integer.parseInt(p[2]);
        if (m < 1 || m > 12 || d < 1 || d > 31) throw new IllegalArgumentException();
        return new Date(y - 1900, m - 1, d);
    }
    public static Date valueOf(java.time.LocalDate d) { return new Date(d.getYear() - 1900, d.getMonthValue() - 1, d.getDayOfMonth()); }
    public java.time.LocalDate toLocalDate() { return java.time.LocalDate.of(getYear() + 1900, getMonth() + 1, getDate()); }
    @Override public java.time.Instant toInstant() { throw new UnsupportedOperationException(); }
    @Override public String toString() { return new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date(getTime())); }
}
