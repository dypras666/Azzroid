package java.util;

import azz.time.Days;
import java.text.DateFormat;

/** A moment, as milliseconds since 1970 in UTC. */
public class Date implements java.io.Serializable, Cloneable, Comparable<Date> {
    private long ms;
    public Date() { this(System.currentTimeMillis()); }
    public Date(long ms) { this.ms = ms; }
    @Deprecated public Date(int year, int month, int day) { this(year, month, day, 0, 0, 0); }
    @Deprecated public Date(int year, int month, int day, int hour, int minute) { this(year, month, day, hour, minute, 0); }
    @Deprecated public Date(int year, int month, int day, int hour, int minute, int second) { ms = new GregorianCalendar(year + 1900, month, day, hour, minute, second).getTimeInMillis(); }
    @Deprecated public Date(String s) { this(parse(s)); }
    public long getTime() { return ms; }
    public void setTime(long t) { ms = t; }
    public boolean before(Date d) { return ms < d.ms; }
    public boolean after(Date d) { return ms > d.ms; }
    @Override public int compareTo(Date d) { return Long.compare(ms, d.ms); }
    @Override public boolean equals(Object o) { return o instanceof Date && getTime() == ((Date) o).getTime(); }
    @Override public int hashCode() { return (int) ms ^ (int) (ms >> 32); }
    @Override public Object clone() { try { return super.clone(); } catch (CloneNotSupportedException e) { throw new InternalError(e); } }

    private int get(int field) { GregorianCalendar c = new GregorianCalendar(); c.setTimeInMillis(ms); return c.get(field); }
    private void set(int field, int v) { GregorianCalendar c = new GregorianCalendar(); c.setTimeInMillis(ms); c.set(field, v); ms = c.getTimeInMillis(); }
    @Deprecated public int getYear() { return get(Calendar.YEAR) - 1900; }
    @Deprecated public void setYear(int v) { set(Calendar.YEAR, v + 1900); }
    @Deprecated public int getMonth() { return get(Calendar.MONTH); }
    @Deprecated public void setMonth(int v) { set(Calendar.MONTH, v); }
    @Deprecated public int getDate() { return get(Calendar.DATE); }
    @Deprecated public void setDate(int v) { set(Calendar.DATE, v); }
    @Deprecated public int getDay() { return get(Calendar.DAY_OF_WEEK) - 1; }
    @Deprecated public int getHours() { return get(Calendar.HOUR_OF_DAY); }
    @Deprecated public void setHours(int v) { set(Calendar.HOUR_OF_DAY, v); }
    @Deprecated public int getMinutes() { return get(Calendar.MINUTE); }
    @Deprecated public void setMinutes(int v) { set(Calendar.MINUTE, v); }
    @Deprecated public int getSeconds() { return get(Calendar.SECOND); }
    @Deprecated public void setSeconds(int v) { set(Calendar.SECOND, v); }
    @Deprecated public int getTimezoneOffset() { return -TimeZone.getDefault().getOffset(ms) / 60000; }
    @Deprecated public static long UTC(int year, int month, int day, int hour, int minute, int second) { return Days.of(year + 1900, month, day) * 86400000L + hour * 3600000L + minute * 60000L + second * 1000L; }

    private static StringBuilder two(StringBuilder b, int v) { return b.append((char) ('0' + v / 10)).append((char) ('0' + v % 10)); }
    @Override public String toString() {
        GregorianCalendar c = new GregorianCalendar();
        c.setTimeInMillis(ms);
        String[] w = azz.time.DateNames.of(Locale.US);
        StringBuilder b = new StringBuilder(28).append(w[55 + c.get(Calendar.DAY_OF_WEEK)]).append(' ').append(w[13 + c.get(Calendar.MONTH)]).append(' ');
        two(b, c.get(Calendar.DATE)).append(' ');
        two(b, c.get(Calendar.HOUR_OF_DAY)).append(':');
        two(b, c.get(Calendar.MINUTE)).append(':');
        TimeZone z = c.getTimeZone();
        return two(b, c.get(Calendar.SECOND)).append(' ').append(z.getDisplayName(c.get(Calendar.DST_OFFSET) != 0, TimeZone.SHORT, Locale.US)).append(' ').append(c.get(Calendar.YEAR)).toString();
    }
    @Deprecated public String toLocaleString() { return DateFormat.getDateTimeInstance().format(this); }
    @Deprecated public String toGMTString() {
        GregorianCalendar c = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        c.setTimeInMillis(ms);
        StringBuilder b = new StringBuilder().append(c.get(Calendar.DATE)).append(' ').append(azz.time.DateNames.of(Locale.US)[13 + c.get(Calendar.MONTH)]).append(' ').append(c.get(Calendar.YEAR)).append(' ');
        two(b, c.get(Calendar.HOUR_OF_DAY)).append(':');
        two(b, c.get(Calendar.MINUTE)).append(':');
        return two(b, c.get(Calendar.SECOND)).append(" GMT").toString();
    }
    public static Date from(java.time.Instant i) { try { return new Date(i.toEpochMilli()); } catch (ArithmeticException e) { throw new IllegalArgumentException(e); } }
    public java.time.Instant toInstant() { return java.time.Instant.ofEpochMilli(getTime()); }

    private static final String[] WORDS = "am pm sunday monday tuesday wednesday thursday friday saturday january february march april may june july august september october november december gmt ut utc est edt cst cdt mst mdt pst pdt".split(" ");
    private static final int[] HOURS = {0, 0, 0, -5, -4, -6, -5, -7, -6, -8, -7};
    /** Reads dates as people wrote them before there were formats: words and numbers in nearly any order. */
    @Deprecated public static long parse(String s) {
        int year = Integer.MIN_VALUE, month = -1, day = -1, hour = -1, minute = -1, second = -1, zone = Integer.MIN_VALUE, i = 0, n = s.length();
        char before = 0;
        while (i < n) {
            char c = s.charAt(i);
            if (c <= ' ' || c == ',') { i++; continue; }
            if (c == '(') { int depth = 1; i++; while (i < n && depth > 0) { c = s.charAt(i++); if (c == '(') depth++; else if (c == ')') depth--; } continue; }
            if (c >= '0' && c <= '9') {
                int v = 0, from = i;
                while (i < n && (c = s.charAt(i)) >= '0' && c <= '9') { if (i - from > 8) throw bad(s); v = v * 10 + c - '0'; i++; }
                if (i >= n) c = 0;
                if (before == '+' || before == '-' && year != Integer.MIN_VALUE) {
                    if (zone != 0 && zone != Integer.MIN_VALUE) throw bad(s);
                    // +7 and +07 are hours, +0700 has minutes too, and so has +07:00.
                    if (v < 24) { v *= 60; if (c == ':') { int m = 0; i++; while (i < n && (c = s.charAt(i)) >= '0' && c <= '9') { m = m * 10 + c - '0'; i++; } v += m; } } else v = v % 100 + v / 100 * 60;
                    zone = before == '+' ? v : -v;
                } else if (v >= 70) {
                    if (year != Integer.MIN_VALUE || c > ' ' && c != ',' && c != '/' && c != '-' && c != 0) throw bad(s);
                    year = v;
                } else if (c == ':') { if (hour < 0) hour = v; else if (minute < 0) minute = v; else throw bad(s); }
                else if (c == '/') { if (month < 0) month = v - 1; else if (day < 0) day = v; else throw bad(s); }
                else if (i < n && c != ',' && c > ' ' && c != '-') throw bad(s);
                else if (hour >= 0 && minute < 0) minute = v;
                else if (minute >= 0 && second < 0) second = v;
                else if (day < 0) day = v;
                else if (year == Integer.MIN_VALUE && month >= 0) year = v;
                else throw bad(s);
                before = 0;
                continue;
            }
            if (c == '/' || c == ':' || c == '+' || c == '-') { before = c; i++; continue; }
            int from = i;
            while (i < n && Character.isLetter(s.charAt(i))) i++;
            String w = s.substring(from, i).toLowerCase(Locale.ROOT);
            if (w.length() <= 1) { if (w.isEmpty()) throw bad(s); if (w.equals("z")) zone = 0; else if (!w.equals("t")) throw bad(s); before = 0; continue; }
            // Any beginning of a word will do.
            int at = WORDS.length - 1;
            while (at >= 0 && !WORDS[at].startsWith(w)) at--;
            if (at < 0) throw bad(s);
            if (at == 0) { if (hour > 12 || hour < 1) throw bad(s); if (hour == 12) hour = 0; }
            else if (at == 1) { if (hour > 12 || hour < 1) throw bad(s); if (hour < 12) hour += 12; }
            else if (at >= 9 && at < 21) { if (month >= 0) throw bad(s); month = at - 9; }
            else if (at >= 21) zone = HOURS[at - 21] * 60;
            before = 0;
        }
        if (year == Integer.MIN_VALUE || month < 0 || day < 0) throw bad(s);
        if (year < 100) { int now = new GregorianCalendar().get(Calendar.YEAR); year += (now - 80) / 100 * 100; if (year < now - 80) year += 100; }
        if (hour < 0) hour = 0;
        if (minute < 0) minute = 0;
        if (second < 0) second = 0;
        if (zone == Integer.MIN_VALUE) return new GregorianCalendar(year, month, day, hour, minute, second).getTimeInMillis();
        return UTC(year - 1900, month, day, hour, minute, second) - zone * 60000L;
    }
    private static IllegalArgumentException bad(String s) { return new IllegalArgumentException("Parse error: " + s); }
}
