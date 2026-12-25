package java.time.temporal;

import java.time.*;

public enum ChronoUnit implements TemporalUnit {
    NANOS(0), MICROS(0), MILLIS(1), SECONDS(1000), MINUTES(60000), HOURS(3600000), HALF_DAYS(43200000), DAYS(86400000), WEEKS(604800000), MONTHS(-1), YEARS(-12);

    public final long azzMs;
    ChronoUnit(long ms) { azzMs = ms; }
    public Duration getDuration() { return Duration.ofMillis(azzMs); }
    public long between(Temporal a, Temporal b) {
        long x = a.azzMillis(), y = b.azzMillis();
        if (azzMs > 0) return (y - x) / azzMs;
        if (azzMs == 0) return (y - x) * (this == NANOS ? 1000000 : 1000);
        LocalDateTime p = LocalDateTime.azzOf(x), q = LocalDateTime.azzOf(y);
        long n = (q.getYear() - p.getYear()) * 12L + q.getMonthValue() - p.getMonthValue();
        if (n > 0 && p.plusMonths(n).isAfter(q)) n--;
        if (n < 0 && p.plusMonths(n).isBefore(q)) n++;
        return n / -azzMs;
    }
}
