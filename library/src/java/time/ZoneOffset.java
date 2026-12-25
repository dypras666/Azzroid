package java.time;

import java.util.TimeZone;

public class ZoneOffset extends ZoneId {
    public static final ZoneOffset UTC = new ZoneOffset(0);
    private final int seconds;
    private ZoneOffset(int s) { super(TimeZone.getTimeZone("UTC")); seconds = s; }
    public static ZoneOffset ofHours(int h) { return new ZoneOffset(h * 3600); }
    public static ZoneOffset ofTotalSeconds(int s) { return new ZoneOffset(s); }
    public int getTotalSeconds() { return seconds; }
    public String getId() { int m = Math.abs(seconds) / 60; return seconds == 0 ? "Z" : String.format("%s%02d:%02d", seconds < 0 ? "-" : "+", m / 60, m % 60); }
    long offset(long utc) { return seconds * 1000L; }
}
