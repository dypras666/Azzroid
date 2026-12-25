package java.time;

import java.time.temporal.*;

public final class Instant implements Temporal, Comparable<Instant> {
    public static final Instant EPOCH = new Instant(0);
    private final long ms;
    private Instant(long ms) { this.ms = ms; }
    public static Instant now() { return new Instant(System.currentTimeMillis()); }
    public static Instant ofEpochMilli(long ms) { return new Instant(ms); }
    public static Instant ofEpochSecond(long s) { return new Instant(s * 1000); }
    /** Kept to the millisecond. */
    public static Instant ofEpochSecond(long s, long nanos) { return new Instant(s * 1000 + Math.floorDiv(nanos, 1000000L)); }
    public static Instant parse(CharSequence s) { String t = s.toString(); return new Instant(LocalDateTime.parse(t.endsWith("Z") ? t.substring(0, t.length() - 1) : t).azzMillis()); }
    public long azzMillis() { return ms; }
    public long toEpochMilli() { return ms; }
    public long getEpochSecond() { return Math.floorDiv(ms, 1000L); }
    public int getNano() { return (int) Math.floorMod(ms, 1000L) * 1000000; }
    public Instant plusMillis(long n) { return new Instant(ms + n); }
    public Instant plusSeconds(long n) { return new Instant(ms + n * 1000); }
    public Instant minusMillis(long n) { return new Instant(ms - n); }
    public Instant minusSeconds(long n) { return new Instant(ms - n * 1000); }
    public Instant plus(Duration d) { return new Instant(ms + d.toMillis()); }
    public Instant minus(Duration d) { return new Instant(ms - d.toMillis()); }
    public Instant plus(long n, TemporalUnit u) { return new Instant(ms + n * ((ChronoUnit) u).azzMs); }
    public Instant minus(long n, TemporalUnit u) { return plus(-n, u); }
    public ZonedDateTime atZone(ZoneId z) { return ZonedDateTime.ofInstant(this, z); }
    public boolean isAfter(Instant o) { return ms > o.ms; }
    public boolean isBefore(Instant o) { return ms < o.ms; }
    public int compareTo(Instant o) { return Long.compare(ms, o.ms); }
    public boolean equals(Object o) { return o instanceof Instant && ((Instant) o).ms == ms; }
    public int hashCode() { return Long.hashCode(ms); }
    public String toString() { return LocalDateTime.azzOf(ms).azzText(true) + "Z"; }
}
