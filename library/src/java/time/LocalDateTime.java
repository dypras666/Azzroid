package java.time;

import java.time.format.DateTimeFormatter;
import java.time.temporal.*;

public final class LocalDateTime implements Temporal, Comparable<LocalDateTime> {
    private final LocalDate date;
    private final LocalTime time;
    private LocalDateTime(LocalDate d, LocalTime t) { date = d; time = t; }
    /** The date and time that a clock in UTC shows. */
    public static LocalDateTime azzOf(long ms) { return new LocalDateTime(LocalDate.ofEpochDay(Math.floorDiv(ms, 86400000L)), LocalTime.azzOf(ms)); }
    public static LocalDateTime of(LocalDate d, LocalTime t) { return new LocalDateTime(d, t); }
    public static LocalDateTime of(int y, int mo, int d, int h, int m) { return new LocalDateTime(LocalDate.of(y, mo, d), LocalTime.of(h, m)); }
    public static LocalDateTime of(int y, int mo, int d, int h, int m, int s) { return new LocalDateTime(LocalDate.of(y, mo, d), LocalTime.of(h, m, s)); }
    public static LocalDateTime now() { return now(ZoneId.systemDefault()); }
    public static LocalDateTime now(ZoneId z) { return ofInstant(Instant.now(), z); }
    public static LocalDateTime ofInstant(Instant i, ZoneId z) { return azzOf(i.toEpochMilli() + z.offset(i.toEpochMilli())); }
    public static LocalDateTime ofEpochSecond(long s, int ns, ZoneOffset z) { return azzOf(s * 1000 + ns / 1000000 + z.offset(0)); }
    public static LocalDateTime parse(CharSequence s) { return parse(s, DateTimeFormatter.ISO_LOCAL_DATE_TIME); }
    public static LocalDateTime parse(CharSequence s, DateTimeFormatter f) { return azzOf(f.azzParse(s)); }
    public long azzMillis() { return date.azzMillis() + time.ms; }
    public LocalDate toLocalDate() { return date; }
    public LocalTime toLocalTime() { return time; }
    public int getYear() { return date.getYear(); }
    public int getMonthValue() { return date.getMonthValue(); }
    public Month getMonth() { return date.getMonth(); }
    public int getDayOfMonth() { return date.getDayOfMonth(); }
    public int getDayOfYear() { return date.getDayOfYear(); }
    public DayOfWeek getDayOfWeek() { return date.getDayOfWeek(); }
    public int getHour() { return time.getHour(); }
    public int getMinute() { return time.getMinute(); }
    public int getSecond() { return time.getSecond(); }
    public int getNano() { return time.getNano(); }
    private LocalDateTime add(long ms) { return azzOf(azzMillis() + ms); }
    public LocalDateTime plusSeconds(long n) { return add(n * 1000); }
    public LocalDateTime plusMinutes(long n) { return add(n * 60000); }
    public LocalDateTime plusHours(long n) { return add(n * 3600000); }
    public LocalDateTime plusDays(long n) { return new LocalDateTime(date.plusDays(n), time); }
    public LocalDateTime plusWeeks(long n) { return plusDays(n * 7); }
    public LocalDateTime plusMonths(long n) { return new LocalDateTime(date.plusMonths(n), time); }
    public LocalDateTime plusYears(long n) { return plusMonths(n * 12); }
    public LocalDateTime minusSeconds(long n) { return plusSeconds(-n); }
    public LocalDateTime minusMinutes(long n) { return plusMinutes(-n); }
    public LocalDateTime minusHours(long n) { return plusHours(-n); }
    public LocalDateTime minusDays(long n) { return plusDays(-n); }
    public LocalDateTime minusWeeks(long n) { return plusWeeks(-n); }
    public LocalDateTime minusMonths(long n) { return plusMonths(-n); }
    public LocalDateTime minusYears(long n) { return plusYears(-n); }
    public LocalDateTime plus(Duration d) { return add(d.toMillis()); }
    public LocalDateTime minus(Duration d) { return add(-d.toMillis()); }
    public LocalDateTime plus(long n, TemporalUnit u) { long ms = ((ChronoUnit) u).azzMs; return ms < 0 ? plusMonths(n * -ms) : add(n * ms); }
    public LocalDateTime minus(long n, TemporalUnit u) { return plus(-n, u); }
    public LocalDateTime withHour(int n) { return new LocalDateTime(date, LocalTime.of(n, getMinute(), getSecond())); }
    public LocalDateTime withMinute(int n) { return new LocalDateTime(date, LocalTime.of(getHour(), n, getSecond())); }
    public LocalDateTime withSecond(int n) { return new LocalDateTime(date, LocalTime.of(getHour(), getMinute(), n)); }
    public LocalDateTime withNano(int n) { return new LocalDateTime(date, time.withNano(n)); }
    public LocalDateTime withDayOfMonth(int n) { return new LocalDateTime(date.withDayOfMonth(n), time); }
    public ZonedDateTime atZone(ZoneId z) { return ZonedDateTime.of(this, z); }
    public Instant toInstant(ZoneOffset z) { return Instant.ofEpochMilli(z.utc(azzMillis())); }
    public long toEpochSecond(ZoneOffset z) { return toInstant(z).getEpochSecond(); }
    public String format(DateTimeFormatter f) { return f.format(this); }
    public boolean isAfter(LocalDateTime o) { return compareTo(o) > 0; }
    public boolean isBefore(LocalDateTime o) { return compareTo(o) < 0; }
    public boolean isEqual(LocalDateTime o) { return compareTo(o) == 0; }
    public int compareTo(LocalDateTime o) { return Long.compare(azzMillis(), o.azzMillis()); }
    public boolean equals(Object o) { return o instanceof LocalDateTime && compareTo((LocalDateTime) o) == 0; }
    public int hashCode() { return Long.hashCode(azzMillis()); }
    String azzText(boolean seconds) { return date + "T" + time.text(seconds); }
    public String toString() { return azzText(false); }
}
