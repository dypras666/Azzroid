package java.time;

import java.time.format.DateTimeFormatter;
import java.time.temporal.*;

public final class LocalTime implements Temporal, Comparable<LocalTime> {
    public static final LocalTime MIDNIGHT = new LocalTime(0), MIN = MIDNIGHT, NOON = new LocalTime(43200000), MAX = new LocalTime(86399999);
    final int ms;
    private LocalTime(int ms) { this.ms = ms; }
    static LocalTime azzOf(long ms) { return new LocalTime((int) Math.floorMod(ms, 86400000L)); }
    public static LocalTime of(int h, int m) { return of(h, m, 0); }
    public static LocalTime of(int h, int m, int s) {
        if (h < 0 || h > 23 || m < 0 || m > 59 || s < 0 || s > 59) throw new DateTimeException("Invalid time: " + h + ":" + m + ":" + s);
        return new LocalTime(((h * 60 + m) * 60 + s) * 1000);
    }
    public static LocalTime of(int h, int m, int s, int ns) { return new LocalTime(of(h, m, s).ms + ns / 1000000); }
    public static LocalTime ofSecondOfDay(long s) { return azzOf(s * 1000); }
    public static LocalTime now() { return LocalDateTime.now().toLocalTime(); }
    public static LocalTime parse(CharSequence s) { return parse(s, DateTimeFormatter.ISO_LOCAL_TIME); }
    public static LocalTime parse(CharSequence s, DateTimeFormatter f) { return azzOf(f.azzParse(s)); }
    public long azzMillis() { return ms; }
    public int getHour() { return ms / 3600000; }
    public int getMinute() { return ms / 60000 % 60; }
    public int getSecond() { return ms / 1000 % 60; }
    public int getNano() { return ms % 1000 * 1000000; }
    public int toSecondOfDay() { return ms / 1000; }
    public LocalTime plusSeconds(long n) { return azzOf(ms + n * 1000); }
    public LocalTime plusMinutes(long n) { return azzOf(ms + n * 60000); }
    public LocalTime plusHours(long n) { return azzOf(ms + n * 3600000); }
    public LocalTime minusSeconds(long n) { return plusSeconds(-n); }
    public LocalTime minusMinutes(long n) { return plusMinutes(-n); }
    public LocalTime minusHours(long n) { return plusHours(-n); }
    public LocalTime withSecond(int n) { return of(getHour(), getMinute(), n); }
    public LocalTime withNano(int n) { return of(getHour(), getMinute(), getSecond(), n); }
    public LocalDateTime atDate(LocalDate d) { return LocalDateTime.of(d, this); }
    public String format(DateTimeFormatter f) { return f.format(this); }
    public boolean isAfter(LocalTime o) { return ms > o.ms; }
    public boolean isBefore(LocalTime o) { return ms < o.ms; }
    public int compareTo(LocalTime o) { return Integer.compare(ms, o.ms); }
    public boolean equals(Object o) { return o instanceof LocalTime && ((LocalTime) o).ms == ms; }
    public int hashCode() { return ms; }
    String text(boolean seconds) { String s = String.format("%02d:%02d", getHour(), getMinute()); if (seconds || ms % 60000 != 0) s += String.format(":%02d", getSecond()); return ms % 1000 != 0 ? s + String.format(".%03d", ms % 1000) : s; }
    public String toString() { return text(false); }
}
