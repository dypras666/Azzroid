package java.util.concurrent;

import java.time.Duration;
import java.time.temporal.ChronoUnit;

public enum TimeUnit {
    NANOSECONDS(1), MICROSECONDS(1000), MILLISECONDS(1000000), SECONDS(1000000000), MINUTES(60000000000L), HOURS(3600000000000L), DAYS(86400000000000L);

    private final long ns;
    TimeUnit(long ns) { this.ns = ns; }

    /** Round towards zero, and stay at the largest and the smallest number instead of running over. */
    private long to(long d, long unit) {
        if (ns <= unit) return d / (unit / ns);
        long f = ns / unit, most = Long.MAX_VALUE / f;
        return d > most ? Long.MAX_VALUE : d < -most ? Long.MIN_VALUE : d * f;
    }
    public long convert(long d, TimeUnit from) { return from.to(d, ns); }
    public long convert(Duration d) {
        // Below zero the seconds are rounded down and the rest is added to them.
        long s = d.getSeconds(), n = d.getNano();
        if (s < 0 && n > 0) { s++; n -= 1000000000; }
        if (ns >= 1000000000) return s / (ns / 1000000000);
        long a = SECONDS.to(s, ns);
        if (a == Long.MAX_VALUE || a == Long.MIN_VALUE) return a;
        long r = a + n / ns;
        return s > 0 && r < 0 ? Long.MAX_VALUE : s < 0 && r > 0 ? Long.MIN_VALUE : r;
    }
    public long toNanos(long d) { return to(d, 1); }
    public long toMicros(long d) { return to(d, 1000); }
    public long toMillis(long d) { return to(d, 1000000); }
    public long toSeconds(long d) { return to(d, 1000000000); }
    public long toMinutes(long d) { return to(d, 60000000000L); }
    public long toHours(long d) { return to(d, 3600000000000L); }
    public long toDays(long d) { return to(d, 86400000000000L); }

    public void sleep(long t) throws InterruptedException { if (t > 0) { long n = toNanos(t); Thread.sleep(n / 1000000, (int) (n % 1000000)); } }
    public void timedJoin(Thread t, long time) throws InterruptedException { if (time > 0) { long n = toNanos(time); t.join(n / 1000000, (int) (n % 1000000)); } }
    public void timedWait(Object o, long time) throws InterruptedException { if (time > 0) { long n = toNanos(time); o.wait(n / 1000000, (int) (n % 1000000)); } }

    public ChronoUnit toChronoUnit() {
        switch (this) {
            case NANOSECONDS: return ChronoUnit.NANOS;
            case MICROSECONDS: return ChronoUnit.MICROS;
            case MILLISECONDS: return ChronoUnit.MILLIS;
            case SECONDS: return ChronoUnit.SECONDS;
            case MINUTES: return ChronoUnit.MINUTES;
            case HOURS: return ChronoUnit.HOURS;
            default: return ChronoUnit.DAYS;
        }
    }
    public static TimeUnit of(ChronoUnit u) {
        switch (u) {
            case NANOS: return NANOSECONDS;
            case MICROS: return MICROSECONDS;
            case MILLIS: return MILLISECONDS;
            case SECONDS: return SECONDS;
            case MINUTES: return MINUTES;
            case HOURS: return HOURS;
            case DAYS: return DAYS;
            default: throw new IllegalArgumentException("No TimeUnit equivalent for " + u);
        }
    }
}
