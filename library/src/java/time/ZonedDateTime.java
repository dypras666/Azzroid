package java.time;

import java.time.format.DateTimeFormatter;
import java.time.temporal.Temporal;

public final class ZonedDateTime implements Temporal, Comparable<ZonedDateTime> {
    private final LocalDateTime local;
    private final ZoneId zone;
    private ZonedDateTime(LocalDateTime l, ZoneId z) { local = l; zone = z; }
    public static ZonedDateTime of(LocalDateTime l, ZoneId z) { return new ZonedDateTime(l, z); }
    public static ZonedDateTime ofInstant(Instant i, ZoneId z) { return new ZonedDateTime(LocalDateTime.ofInstant(i, z), z); }
    public static ZonedDateTime now() { return now(ZoneId.systemDefault()); }
    public static ZonedDateTime now(ZoneId z) { return ofInstant(Instant.now(), z); }
    public long azzMillis() { return local.azzMillis(); }
    public Instant toInstant() { return Instant.ofEpochMilli(zone.utc(local.azzMillis())); }
    public long toEpochSecond() { return toInstant().getEpochSecond(); }
    public ZonedDateTime withZoneSameInstant(ZoneId z) { return ofInstant(toInstant(), z); }
    public ZoneId getZone() { return zone; }
    public LocalDateTime toLocalDateTime() { return local; }
    public LocalDate toLocalDate() { return local.toLocalDate(); }
    public LocalTime toLocalTime() { return local.toLocalTime(); }
    public int getYear() { return local.getYear(); }
    public int getMonthValue() { return local.getMonthValue(); }
    public int getDayOfMonth() { return local.getDayOfMonth(); }
    public DayOfWeek getDayOfWeek() { return local.getDayOfWeek(); }
    public int getHour() { return local.getHour(); }
    public int getMinute() { return local.getMinute(); }
    public int getSecond() { return local.getSecond(); }
    public ZonedDateTime plusDays(long n) { return new ZonedDateTime(local.plusDays(n), zone); }
    public ZonedDateTime minusDays(long n) { return plusDays(-n); }
    public ZonedDateTime plusHours(long n) { return ofInstant(toInstant().plusSeconds(n * 3600), zone); }
    public String format(DateTimeFormatter f) { return f.format(this); }
    public int compareTo(ZonedDateTime o) { return toInstant().compareTo(o.toInstant()); }
    public boolean equals(Object o) { return o instanceof ZonedDateTime && compareTo((ZonedDateTime) o) == 0; }
    public int hashCode() { return local.hashCode(); }
    public String toString() { return local + "[" + zone + "]"; }
}
