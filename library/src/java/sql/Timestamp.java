package java.sql;

/** A moment to the nanosecond. */
public class Timestamp extends java.util.Date {
    private int nanos;

    public Timestamp(long ms) { super(Math.floorDiv(ms, 1000L) * 1000); nanos = (int) Math.floorMod(ms, 1000L) * 1000000; }
    @Deprecated public Timestamp(int year, int month, int day, int hour, int minute, int second, int nano) { super(year, month, day, hour, minute, second); setNanos(nano); }
    public static Timestamp valueOf(String s) {
        s = s.trim();
        int dot = s.indexOf('.');
        java.text.ParsePosition at = new java.text.ParsePosition(0);
        String whole = dot < 0 ? s : s.substring(0, dot);
        java.util.Date d = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).parse(whole, at);
        if (d == null || at.getIndex() != whole.length() || dot >= 0 && s.length() - dot > 10) throw new IllegalArgumentException("Timestamp format must be yyyy-mm-dd hh:mm:ss[.fffffffff]");
        Timestamp t = new Timestamp(d.getTime());
        if (dot >= 0 && dot + 1 < s.length()) t.nanos = Integer.parseInt((s.substring(dot + 1) + "00000000").substring(0, 9));
        return t;
    }
    public static Timestamp from(java.time.Instant i) { Timestamp t = new Timestamp(i.getEpochSecond() * 1000); t.nanos = i.getNano(); return t; }
    @Override public java.time.Instant toInstant() { return java.time.Instant.ofEpochSecond(super.getTime() / 1000, nanos); }
    @Override public long getTime() { return super.getTime() + nanos / 1000000; }
    @Override public void setTime(long ms) { super.setTime(Math.floorDiv(ms, 1000L) * 1000); nanos = (int) Math.floorMod(ms, 1000L) * 1000000; }
    public int getNanos() { return nanos; }
    public void setNanos(int n) { if (n < 0 || n > 999999999) throw new IllegalArgumentException("nanos > 999999999 or < 0"); nanos = n; }
    public boolean equals(Timestamp t) { return t != null && super.getTime() == t.whole() && nanos == t.nanos; }
    private long whole() { return super.getTime(); }
    @Override public boolean equals(Object o) { return o instanceof Timestamp && equals((Timestamp) o); }
    @Override public int hashCode() { return super.hashCode(); }
    public boolean before(Timestamp t) { return compareTo(t) < 0; }
    public boolean after(Timestamp t) { return compareTo(t) > 0; }
    public int compareTo(Timestamp t) { return whole() != t.whole() ? Long.compare(whole(), t.whole()) : Integer.compare(nanos, t.nanos); }
    @Override public int compareTo(java.util.Date d) { return d instanceof Timestamp ? compareTo((Timestamp) d) : compareTo(new Timestamp(d.getTime())); }
    @Override public String toString() {
        String s = String.format("%09d", nanos);
        int n = 9;
        while (n > 1 && s.charAt(n - 1) == '0') n--;
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(new java.util.Date(whole())) + "." + s.substring(0, n);
    }
}
