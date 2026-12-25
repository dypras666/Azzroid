package java.sql;

/** A time of day. */
public class Time extends java.util.Date {
    public Time(long ms) { super(ms); }
    @Deprecated public Time(int hour, int minute, int second) { super(70, 0, 1, hour, minute, second); }
    public static Time valueOf(String s) {
        String[] p = s.split(":");
        if (p.length != 3) throw new IllegalArgumentException();
        return new Time(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
    }
    public static Time valueOf(java.time.LocalTime t) { return new Time(t.getHour(), t.getMinute(), t.getSecond()); }
    public java.time.LocalTime toLocalTime() { return java.time.LocalTime.of(getHours(), getMinutes(), getSeconds()); }
    @Override public java.time.Instant toInstant() { throw new UnsupportedOperationException(); }
    @Override public String toString() { return new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date(getTime())); }
}
