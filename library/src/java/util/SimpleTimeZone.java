package java.util;

import azz.time.Days;

/** A time zone with one rule for summer time, for all years. */
public class SimpleTimeZone extends TimeZone {
    public static final int WALL_TIME = 0, STANDARD_TIME = 1, UTC_TIME = 2;
    private static final int DAY = 86400000;
    private int raw, savings = 3600000, startYear;
    private boolean summer;
    // Month, day, day of the week, time and what clock that time is on, for both changes.
    private int[] start = new int[5], end = new int[5];

    public SimpleTimeZone(int raw, String id) { this.raw = raw; setID(id); }
    public SimpleTimeZone(int raw, String id, int startMonth, int startDay, int startDayOfWeek, int startTime, int endMonth, int endDay, int endDayOfWeek, int endTime) { this(raw, id, startMonth, startDay, startDayOfWeek, startTime, WALL_TIME, endMonth, endDay, endDayOfWeek, endTime, WALL_TIME, 3600000); }
    public SimpleTimeZone(int raw, String id, int startMonth, int startDay, int startDayOfWeek, int startTime, int endMonth, int endDay, int endDayOfWeek, int endTime, int savings) { this(raw, id, startMonth, startDay, startDayOfWeek, startTime, WALL_TIME, endMonth, endDay, endDayOfWeek, endTime, WALL_TIME, savings); }
    public SimpleTimeZone(int raw, String id, int startMonth, int startDay, int startDayOfWeek, int startTime, int startMode, int endMonth, int endDay, int endDayOfWeek, int endTime, int endMode, int savings) {
        this(raw, id);
        start = rule(startMonth, startDay, startDayOfWeek, startTime, startMode);
        end = rule(endMonth, endDay, endDayOfWeek, endTime, endMode);
        summer = startDay != 0 && endDay != 0;
        if (savings <= 0) throw new IllegalArgumentException("Illegal daylight saving value: " + savings);
        this.savings = savings;
    }
    private static final int[] LENGTHS = {31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
    private static int[] rule(int month, int day, int week, int time, int mode) {
        if (day != 0) {
            if (month < 0 || month > 11) throw new IllegalArgumentException("Illegal month " + month);
            if (time < 0 || time > DAY) throw new IllegalArgumentException("Illegal time " + time);
            if (Math.abs(week) > 7) throw new IllegalArgumentException("Illegal day of week " + week);
            if (week > 0 ? day < -5 || day > 5 : day > LENGTHS[month] || week == 0 && day < 1 || day < -LENGTHS[month]) throw new IllegalArgumentException("Illegal day of month " + day);
        }
        return new int[] {month, day, week, time, mode};
    }
    public void setStartYear(int y) { startYear = y; }
    public void setStartRule(int month, int day, int dayOfWeek, int time) { start = rule(month, day, dayOfWeek, time, WALL_TIME); summer = start[1] != 0 && end[1] != 0; }
    public void setStartRule(int month, int day, int time) { setStartRule(month, day, 0, time); }
    public void setStartRule(int month, int day, int dayOfWeek, int time, boolean after) { setStartRule(month, after ? day : -day, -dayOfWeek, time); }
    public void setEndRule(int month, int day, int dayOfWeek, int time) { end = rule(month, day, dayOfWeek, time, WALL_TIME); summer = start[1] != 0 && end[1] != 0; }
    public void setEndRule(int month, int day, int time) { setEndRule(month, day, 0, time); }
    public void setEndRule(int month, int day, int dayOfWeek, int time, boolean after) { setEndRule(month, after ? day : -day, -dayOfWeek, time); }

    /** The day in a year on which a rule takes effect. */
    private static long day(int[] r, int year) {
        int month = r[0], day = r[1], week = r[2];
        if (week == 0) return Days.of(year, month, day);
        long d;
        if (week > 0) {
            // The day-th such weekday of the month, or counted from its end.
            if (day > 0) { d = Days.of(year, month, 1); return d + Math.floorMod(week - Days.week(d), 7) + (day - 1) * 7; }
            d = Days.of(year, month + 1, 0);
            return d - Math.floorMod(Days.week(d) - week, 7) + (day + 1) * 7;
        }
        // The first such weekday on or after a day, or the last one up to it.
        d = Days.of(year, month, Math.abs(day));
        return day > 0 ? d + Math.floorMod(-week - Days.week(d), 7) : d - Math.floorMod(Days.week(d) + week, 7);
    }
    private long change(int[] r, int year, int before) { return day(r, year) * DAY + r[3] - (r[4] == UTC_TIME ? 0 : r[4] == STANDARD_TIME ? raw : before); }
    private boolean summer(long ms) {
        if (!summer) return false;
        int year = Days.date(Math.floorDiv(ms + raw, (long) DAY))[0];
        if (year < startYear) return false;
        long a = change(start, year, raw), b = change(end, year, raw + savings);
        return a <= b ? ms >= a && ms < b : ms >= a || ms < b && year > startYear;
    }
    @Override public int getOffset(long ms) { return summer(ms) ? raw + savings : raw; }
    @Override public int getOffset(int era, int year, int month, int day, int dayOfWeek, int ms) {
        if (era != 0 && era != 1) throw new IllegalArgumentException("Illegal era " + era);
        return getOffset(Days.of(era == 0 ? 1 - year : year, month, day) * DAY + ms - raw);
    }
    @Override public int getRawOffset() { return raw; }
    @Override public void setRawOffset(int ms) { raw = ms; }
    public void setDSTSavings(int ms) { if (ms <= 0) throw new IllegalArgumentException("Illegal daylight saving value: " + ms); savings = ms; }
    @Override public int getDSTSavings() { return summer ? savings : 0; }
    @Override public boolean useDaylightTime() { return summer; }
    @Override public boolean observesDaylightTime() { return summer; }
    @Override public boolean inDaylightTime(Date d) { return summer(d.getTime()); }
    @Override public Object clone() { return super.clone(); }
    @Override public boolean hasSameRules(TimeZone o) {
        if (o == this) return true;
        if (!(o instanceof SimpleTimeZone)) return false;
        SimpleTimeZone z = (SimpleTimeZone) o;
        return raw == z.raw && summer == z.summer && (!summer || savings == z.savings && startYear == z.startYear && Arrays.equals(start, z.start) && Arrays.equals(end, z.end));
    }
    @Override public synchronized int hashCode() { return start[0] ^ start[1] ^ start[2] ^ start[3] ^ end[0] ^ end[1] ^ end[2] ^ end[3] ^ raw; }
    @Override public boolean equals(Object o) { return o instanceof SimpleTimeZone && getID().equals(((SimpleTimeZone) o).getID()) && hasSameRules((SimpleTimeZone) o); }
    @Override public String toString() { return getClass().getName() + "[id=" + getID() + ",offset=" + raw + ",dstSavings=" + savings + ",useDaylight=" + summer + ",startYear=" + startYear + ",startMonth=" + start[0] + ",startDay=" + start[1] + ",startDayOfWeek=" + start[2] + ",startTime=" + start[3] + ",endMonth=" + end[0] + ",endDay=" + end[1] + ",endDayOfWeek=" + end[2] + ",endTime=" + end[3] + ']'; }
}
