package java.time;

import java.time.temporal.*;

public final class Duration implements Comparable<Duration> {
    public static final Duration ZERO = new Duration(0);
    private final long ns;
    private Duration(long ns) { this.ns = ns; }
    public static Duration ofNanos(long n) { return new Duration(n); }
    public static Duration ofMillis(long n) { return new Duration(n * 1000000); }
    public static Duration ofSeconds(long n) { return new Duration(n * 1000000000L); }
    public static Duration ofSeconds(long n, long nanos) { return new Duration(n * 1000000000L + nanos); }
    public static Duration ofMinutes(long n) { return ofSeconds(n * 60); }
    public static Duration ofHours(long n) { return ofSeconds(n * 3600); }
    public static Duration ofDays(long n) { return ofSeconds(n * 86400); }
    public static Duration of(long n, TemporalUnit u) { return ofMillis(n * ((ChronoUnit) u).azzMs); }
    public static Duration between(Temporal a, Temporal b) { return ofMillis(b.azzMillis() - a.azzMillis()); }
    public long toNanos() { return ns; }
    public long toMillis() { return ns / 1000000; }
    public long getSeconds() { return Math.floorDiv(ns, 1000000000L); }
    public long toSeconds() { return getSeconds(); }
    public int getNano() { return (int) Math.floorMod(ns, 1000000000L); }
    public long toMinutes() { return getSeconds() / 60; }
    public long toHours() { return getSeconds() / 3600; }
    public long toDays() { return getSeconds() / 86400; }
    public int toMinutesPart() { return (int) (toMinutes() % 60); }
    public int toSecondsPart() { return (int) (getSeconds() % 60); }
    public int toHoursPart() { return (int) (toHours() % 24); }
    public int toMillisPart() { return getNano() / 1000000; }
    public Duration plus(Duration d) { return new Duration(ns + d.ns); }
    public Duration minus(Duration d) { return new Duration(ns - d.ns); }
    public Duration plusMillis(long n) { return new Duration(ns + n * 1000000); }
    public Duration plusSeconds(long n) { return new Duration(ns + n * 1000000000L); }
    public Duration plusMinutes(long n) { return plusSeconds(n * 60); }
    public Duration minusSeconds(long n) { return plusSeconds(-n); }
    public Duration multipliedBy(long n) { return new Duration(ns * n); }
    public Duration dividedBy(long n) { return new Duration(ns / n); }
    public Duration abs() { return new Duration(Math.abs(ns)); }
    public Duration negated() { return new Duration(-ns); }
    public boolean isZero() { return ns == 0; }
    public boolean isNegative() { return ns < 0; }
    public int compareTo(Duration o) { return Long.compare(ns, o.ns); }
    public boolean equals(Object o) { return o instanceof Duration && ((Duration) o).ns == ns; }
    public int hashCode() { return Long.hashCode(ns); }
    public String toString() {
        if (ns == 0) return "PT0S";
        long s = ns / 1000000000, f = Math.abs(ns % 1000000000);
        StringBuilder b = new StringBuilder("PT");
        if (s / 3600 != 0) b.append(s / 3600).append('H');
        if (s / 60 % 60 != 0) b.append(s / 60 % 60).append('M');
        if (s % 60 != 0 || f != 0) { if (ns < 0 && s % 60 == 0) b.append('-'); b.append(s % 60); if (f != 0) b.append('.').append(String.format("%09d", f).replaceAll("0+$", "")); b.append('S'); }
        return b.toString();
    }
}
