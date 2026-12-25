package java.time;

import java.time.format.DateTimeFormatter;
import java.time.temporal.*;

public final class LocalDate implements Temporal, Comparable<LocalDate> {
    public static final LocalDate EPOCH = ofEpochDay(0);
    private final int y, m, d;
    private LocalDate(int y, int m, int d) { this.y = y; this.m = m; this.d = d; }
    public static LocalDate of(int y, int m, int d) {
        if (m < 1 || m > 12) throw new DateTimeException("Invalid value for MonthOfYear (valid values 1 - 12): " + m);
        if (d < 1 || d > 31) throw new DateTimeException("Invalid value for DayOfMonth (valid values 1 - 28/31): " + d);
        if (d > length(y, m)) throw new DateTimeException("Invalid date '" + Month.of(m) + " " + d + "'");
        return new LocalDate(y, m, d);
    }
    public static LocalDate of(int y, Month m, int d) { return of(y, m.getValue(), d); }
    public static LocalDate now() { return LocalDateTime.now().toLocalDate(); }
    public static LocalDate now(ZoneId z) { return LocalDateTime.now(z).toLocalDate(); }
    public static LocalDate parse(CharSequence s) { return parse(s, DateTimeFormatter.ISO_LOCAL_DATE); }
    public static LocalDate parse(CharSequence s, DateTimeFormatter f) { return LocalDateTime.azzOf(f.azzParse(s)).toLocalDate(); }
    public static LocalDate ofYearDay(int y, int n) { return of(y, 1, 1).plusDays(n - 1); }
    /** Days are counted from 1 March of the year 0, so that leap days come last. */
    public static LocalDate ofEpochDay(long n) {
        long z = n + 719468, e = Math.floorDiv(z, 146097L), a = Math.floorMod(z, 146097L);
        long yy = (a - a / 1460 + a / 36524 - a / 146096) / 365, k = a - (365 * yy + yy / 4 - yy / 100), q = (5 * k + 2) / 153;
        int month = (int) (q < 10 ? q + 3 : q - 9);
        return new LocalDate((int) (yy + e * 400 + (month <= 2 ? 1 : 0)), month, (int) (k - (153 * q + 2) / 5 + 1));
    }
    public long toEpochDay() {
        long yy = m <= 2 ? y - 1 : y, e = Math.floorDiv(yy, 400L), n = Math.floorMod(yy, 400L);
        return e * 146097 + n * 365 + n / 4 - n / 100 + (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1 - 719468;
    }
    static boolean leap(int y) { return y % 4 == 0 && (y % 100 != 0 || y % 400 == 0); }
    static int length(int y, int m) { return Month.of(m).length(leap(y)); }
    public long azzMillis() { return toEpochDay() * 86400000; }
    public int getYear() { return y; }
    public int getMonthValue() { return m; }
    public Month getMonth() { return Month.of(m); }
    public int getDayOfMonth() { return d; }
    public int getDayOfYear() { return (int) (toEpochDay() - of(y, 1, 1).toEpochDay()) + 1; }
    public DayOfWeek getDayOfWeek() { return DayOfWeek.of((int) Math.floorMod(toEpochDay() + 3, 7L) + 1); }
    public boolean isLeapYear() { return leap(y); }
    public int lengthOfMonth() { return length(y, m); }
    public int lengthOfYear() { return leap(y) ? 366 : 365; }
    public LocalDate plusDays(long n) { return n == 0 ? this : ofEpochDay(toEpochDay() + n); }
    public LocalDate plusWeeks(long n) { return plusDays(n * 7); }
    public LocalDate plusMonths(long n) { long k = y * 12L + m - 1 + n; int yy = (int) Math.floorDiv(k, 12L), mm = (int) Math.floorMod(k, 12L) + 1; return new LocalDate(yy, mm, Math.min(d, length(yy, mm))); }
    public LocalDate plusYears(long n) { return plusMonths(n * 12); }
    public LocalDate minusDays(long n) { return plusDays(-n); }
    public LocalDate minusWeeks(long n) { return plusWeeks(-n); }
    public LocalDate minusMonths(long n) { return plusMonths(-n); }
    public LocalDate minusYears(long n) { return plusYears(-n); }
    public LocalDate plus(long n, TemporalUnit u) { return LocalDateTime.azzOf(azzMillis()).plus(n, u).toLocalDate(); }
    public LocalDate minus(long n, TemporalUnit u) { return plus(-n, u); }
    public LocalDate withDayOfMonth(int n) { return of(y, m, n); }
    public LocalDate withMonth(int n) { return new LocalDate(y, n, Math.min(d, length(y, n))); }
    public LocalDate withYear(int n) { return new LocalDate(n, m, Math.min(d, length(n, m))); }
    public LocalDateTime atStartOfDay() { return LocalDateTime.of(this, LocalTime.MIDNIGHT); }
    public ZonedDateTime atStartOfDay(ZoneId z) { return atStartOfDay().atZone(z); }
    public LocalDateTime atTime(int h, int min) { return LocalDateTime.of(this, LocalTime.of(h, min)); }
    public LocalDateTime atTime(LocalTime t) { return LocalDateTime.of(this, t); }
    public long until(Temporal o, TemporalUnit u) { return u.between(this, o); }
    public String format(DateTimeFormatter f) { return f.format(this); }
    public boolean isAfter(LocalDate o) { return compareTo(o) > 0; }
    public boolean isBefore(LocalDate o) { return compareTo(o) < 0; }
    public boolean isEqual(LocalDate o) { return equals(o); }
    public int compareTo(LocalDate o) { return y != o.y ? y - o.y : m != o.m ? m - o.m : d - o.d; }
    public boolean equals(Object o) { return o instanceof LocalDate && compareTo((LocalDate) o) == 0; }
    public int hashCode() { return y & 0xFFFFF800 ^ (y << 11) + (m << 6) + d; }
    public String toString() { return String.format("%04d-%02d-%02d", y, m, d); }
}
