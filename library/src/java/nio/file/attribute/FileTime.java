package java.nio.file.attribute;

import java.time.Instant;
import java.util.concurrent.TimeUnit;

public final class FileTime implements Comparable<FileTime> {
    private final long seconds;
    private final int nanos;

    private FileTime(long seconds, long nanos) { this.seconds = seconds; this.nanos = (int) nanos; }
    /** So many of them in a second. */
    private static FileTime of(long v, long parts) { return new FileTime(Math.floorDiv(v, parts), Math.floorMod(v, parts) * (1000000000 / parts)); }
    public static FileTime from(long v, TimeUnit unit) {
        switch (unit) {
            case NANOSECONDS: return of(v, 1000000000);
            case MICROSECONDS: return of(v, 1000000);
            case MILLISECONDS: return of(v, 1000);
            default: return new FileTime(unit.toSeconds(v), 0);
        }
    }
    public static FileTime fromMillis(long v) { return of(v, 1000); }
    public static FileTime from(Instant i) { return new FileTime(i.getEpochSecond(), i.getNano()); }

    public long to(TimeUnit unit) {
        // What is less than one goes towards zero, also before 1970.
        boolean before = seconds < 0 && nanos > 0;
        long s = unit.convert(before ? seconds + 1 : seconds, TimeUnit.SECONDS);
        return s == Long.MIN_VALUE || s == Long.MAX_VALUE ? s : s + unit.convert(before ? nanos - 1000000000L : nanos, TimeUnit.NANOSECONDS);
    }
    public long toMillis() { return to(TimeUnit.MILLISECONDS); }
    /** Instants have no more than milliseconds here. */
    public Instant toInstant() { return Instant.ofEpochMilli(toMillis()); }

    @Override public int compareTo(FileTime t) { return seconds != t.seconds ? Long.compare(seconds, t.seconds) : Integer.compare(nanos, t.nanos); }
    @Override public boolean equals(Object o) { return o instanceof FileTime && compareTo((FileTime) o) == 0; }
    @Override public int hashCode() { return Long.hashCode(seconds) * 31 + nanos; }
    /** As Instant has it, but with no more digits after the point than are needed. */
    @Override public String toString() {
        String s = Instant.ofEpochSecond(seconds).toString();
        if (nanos == 0) return s;
        String f = Long.toString(1000000000L + nanos).substring(1);
        while (f.endsWith("0")) f = f.substring(0, f.length() - 1);
        return s.substring(0, s.length() - 1) + "." + f + "Z";
    }
}
