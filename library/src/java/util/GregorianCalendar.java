package java.util;

import azz.time.Days;

/** The calendar of today, and the Julian one for the time before October 1582. */
public class GregorianCalendar extends Calendar {
    public static final int BC = 0, AD = 1;
    private static final int DAY = 86400000;
    private static final int[] LOW = {0, 1, 0, 1, 0, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, -13 * 3600000, 0};
    private static final int[] LEAST = {1, 292269054, 11, 52, 4, 28, 365, 7, 4, 1, 11, 23, 59, 59, 999, 14 * 3600000, 20 * 60000};
    private static final int[] HIGH = {1, 292278994, 11, 53, 6, 31, 366, 7, 6, 1, 11, 23, 59, 59, 999, 14 * 3600000, 2 * 3600000};
    private static final long CHANGE = -12219292800000L;
    /** The moment of the change to today's calendar, and the first day of it. */
    private long change = CHANGE, changeDay = CHANGE / DAY;

    public GregorianCalendar() { this(TimeZone.getDefault(), Locale.getDefault()); }
    public GregorianCalendar(TimeZone z) { this(z, Locale.getDefault()); }
    public GregorianCalendar(Locale l) { this(TimeZone.getDefault(), l); }
    public GregorianCalendar(TimeZone z, Locale l) { super(z, l); setTimeInMillis(System.currentTimeMillis()); }
    public GregorianCalendar(int year, int month, int day) { this(year, month, day, 0, 0, 0); }
    public GregorianCalendar(int year, int month, int day, int hour, int minute) { this(year, month, day, hour, minute, 0); }
    public GregorianCalendar(int year, int month, int day, int hour, int minute, int second) { set(year, month, day, hour, minute, second); set(MILLISECOND, 0); }

    public void setGregorianChange(Date d) { change = d.getTime(); changeDay = Math.floorDiv(change, (long) DAY); all = areFieldsSet = false; }
    public final Date getGregorianChange() { return new Date(change); }
    @Override public String getCalendarType() { return "gregory"; }
    public boolean isLeapYear(int year) { return first(year, 2) - first(year, 1) == 29; }

    /** The day on which a month begins; of a month that has the change in it, the one before. */
    private long first(long year, long month) { long d = Days.of(year, month, 1); return d >= changeDay ? d : Days.julian(year, month, 1); }
    private long day(long year, long month, long day) { long d = Days.of(year, month, day); if (d >= changeDay) return d; return Days.julian(year, month, day); }
    private int[] date(long day) { return day >= changeDay ? Days.date(day) : Days.julianDate(day); }
    /** The last day up to this one that is a certain day of the week. */
    private static long back(long day, int week) { return day - Math.floorMod(Days.week(day) - week, 7); }
    /** The first day of week 1 of the month or year that begins on a day. */
    private long firstWeek(long from) { long d = back(from + 6, getFirstDayOfWeek()); return d - from >= getMinimalDaysInFirstWeek() ? d - 7 : d; }
    private int week(long from, long day) { return (int) Math.floorDiv(day - firstWeek(from), 7L) + 1; }

    @Override protected void computeFields() { long o = getTimeZone().azzOffsets(time); fill((int) (o >> 32), (int) o); }
    private void fill(int raw, int summer) {
        long local = time + raw + summer, day = Math.floorDiv(local, (long) DAY);
        // Times so far away that they do not fit into 64 bits.
        if ((time ^ local) < 0 && (time > 0) == (raw + summer > 0) && raw + summer != 0) day = Math.floorDiv(time, (long) DAY) + Math.floorDiv(Math.floorMod(time, (long) DAY) + raw + summer, (long) DAY);
        int ms = (int) Math.floorMod(Math.floorMod(time, (long) DAY) + raw + summer, (long) DAY);
        int[] d = date(day);
        int year = d[0], hour = ms / 3600000;
        put(ERA, year > 0 ? AD : BC);
        put(YEAR, year > 0 ? year : 1 - year);
        put(MONTH, d[1]);
        put(DATE, d[2]);
        put(DAY_OF_WEEK, Days.week(day));
                put(HOUR_OF_DAY, hour);
        put(AM_PM, hour / 12);
        put(HOUR, hour % 12);
        put(MINUTE, ms / 60000 % 60);
        put(SECOND, ms / 1000 % 60);
        put(MILLISECOND, ms % 1000);
        put(ZONE_OFFSET, raw);
        put(DST_OFFSET, summer);
        long begin = first(year, 0), next = first(year + 1, 0);
        put(DAY_OF_YEAR, (int) (day - begin) + 1);
        long month = first(year, d[1]);
        put(DAY_OF_WEEK_IN_MONTH, (int) (day - month) / 7 + 1);
        put(WEEK_OF_MONTH, week(month, day));
        int w = week(begin, day);
        put(WEEK_OF_YEAR, w == 0 ? week(first(year - 1, 0), day) : w >= 52 && day >= firstWeek(next) ? 1 : w);
    }

    private static int both(int a, int b) { return a == 0 || b == 0 ? 0 : Math.max(a, b); }
    /** The day that the fields set last speak of. */
    private long day() {
        int[] s = stamp;
        long year = isSet(YEAR) ? fields[YEAR] : 1970;
        int era = isSet(ERA) ? fields[ERA] : AD;
        if (era == BC) year = 1 - year; else if (era != AD) throw new IllegalArgumentException("Invalid era");
        int week = s[DAY_OF_WEEK], date = s[DATE], weekOfMonth = both(s[WEEK_OF_MONTH], week), inMonth = both(s[DAY_OF_WEEK_IN_MONTH], week), ofYear = s[DAY_OF_YEAR], weekOfYear = both(s[WEEK_OF_YEAR], week);
        int best = Math.max(Math.max(Math.max(date, weekOfMonth), Math.max(inMonth, ofYear)), weekOfYear);
        if (best == 0) {
            // A week without its day, or a day without its week.
            weekOfMonth = s[WEEK_OF_MONTH];
            inMonth = Math.max(s[DAY_OF_WEEK_IN_MONTH], week);
            weekOfYear = s[WEEK_OF_YEAR];
            best = Math.max(Math.max(weekOfMonth, inMonth), weekOfYear);
            if (best == 0) best = date = s[MONTH];
        }
        int first = getFirstDayOfWeek();
        if (best == date) { long f = isSet(DATE) ? fields[DATE] : 1; return day(year, fields[MONTH], f); }
        if (best == weekOfMonth && s[WEEK_OF_MONTH] >= s[WEEK_OF_YEAR] || best == inMonth && s[DAY_OF_WEEK_IN_MONTH] >= s[WEEK_OF_YEAR]) {
            long f = first(year, fields[MONTH]);
            if (weekOfMonth == inMonth ? s[WEEK_OF_MONTH] >= s[DAY_OF_WEEK_IN_MONTH] : best == weekOfMonth) { long d = firstWeek(f); return (week != 0 ? back(d + 6, fields[DAY_OF_WEEK]) : d) + 7L * (fields[WEEK_OF_MONTH] - 1); }
            int w = week != 0 ? fields[DAY_OF_WEEK] : first, n = s[DAY_OF_WEEK_IN_MONTH] != 0 ? fields[DAY_OF_WEEK_IN_MONTH] : 1;
            return n >= 0 ? back(f + 7L * n - 1, w) : back(first(year, fields[MONTH] + 1L) - 1 + 7L * (n + 1), w);
        }
        long f = first(year, 0);
        if (best == ofYear) return f + fields[DAY_OF_YEAR] - 1;
        long d = firstWeek(f);
        if (week != 0 && fields[DAY_OF_WEEK] != first) d = back(d + 6, fields[DAY_OF_WEEK]);
        return d + 7L * (fields[WEEK_OF_YEAR] - 1);
    }
    @Override protected void computeTime() {
        int[] before = null;
        boolean[] mine = null;
        if (!isLenient()) {
            before = fields.clone();
            mine = new boolean[FIELD_COUNT];
            for (int i = 0; i < FIELD_COUNT; i++) if (mine[i] = given(i)) if (fields[i] < getMinimum(i) || fields[i] > getMaximum(i)) throw new IllegalArgumentException(NAMES[i]);
        }
        long day = day();
        int half = both(stamp[HOUR], stamp[AM_PM]);
        if (stamp[HOUR_OF_DAY] == 0 && half == 0) half = Math.max(stamp[HOUR], stamp[AM_PM]);
        long hour = half > stamp[HOUR_OF_DAY] ? fields[HOUR] + (isSet(AM_PM) ? 12L * fields[AM_PM] : 0) : fields[HOUR_OF_DAY];
        long ms = day * DAY + ((hour * 60 + fields[MINUTE]) * 60 + fields[SECOND]) * 1000 + fields[MILLISECOND];
        TimeZone z = getTimeZone();
        int raw, summer;
        if (given(ZONE_OFFSET) && given(DST_OFFSET)) { raw = fields[ZONE_OFFSET]; summer = fields[DST_OFFSET]; }
        else {
            // As if it were standard time, which also decides about an hour that comes twice.
            raw = given(ZONE_OFFSET) ? fields[ZONE_OFFSET] : z.getRawOffset();
            long t = ms - raw, o = z.azzOffsets(t);
            summer = (int) o;
            // An hour that the clocks leave out is one hour later in summer time.
            if (summer != 0 && (int) z.azzOffsets(t - summer) == 0) summer = 0;
            if (!given(ZONE_OFFSET)) raw = (int) (o >> 32);
            if (given(DST_OFFSET)) summer = fields[DST_OFFSET];
        }
        time = ms - raw - summer;
        boolean own = given(ZONE_OFFSET) || given(DST_OFFSET);
        if (own) fill(raw, summer); else computeFields();
        all = areFieldsSet = true;
        if (before != null) for (int i = 0; i < FIELD_COUNT; i++) if (mine[i] && before[i] != fields[i]) {
            String s = NAMES[i] + ": " + before[i] + " -> " + fields[i];
            System.arraycopy(before, 0, fields, 0, FIELD_COUNT);
            for (int k = 0; k < FIELD_COUNT; k++) if (mine[k]) stamp[k] = 2 + k;
            all = areFieldsSet = false;
            throw new IllegalArgumentException(s);
        }
    }

    private int year() { return fields[ERA] == BC ? 1 - fields[YEAR] : fields[YEAR]; }
    private long today() { return first(year(), 0) + fields[DAY_OF_YEAR] - 1; }
    private void year(long y) { if (y > 0) { set(YEAR, (int) y); if (fields[ERA] == BC) set(ERA, AD); } else { set(YEAR, (int) (1 - y)); set(ERA, BC); } }
    private int length(long year, long month) { return (int) (first(year, month + 1) - first(year, month)); }
    /** The 31st of a month that has none becomes its last day. */
    private void pin(long year, long month) { int n = length(year, month); if (Days.of(year, month + 1, 1) > changeDay && Days.of(year, month, 1) < changeDay) n = 31; if (fields[DATE] > n) set(DATE, n); }
    /** Another day at the same time of the day, as far as the clocks allow it. */
    private void move(long day, long ms) {
        int offset = fields[ZONE_OFFSET] + fields[DST_OFFSET];
        setTimeInMillis(day * DAY + ms - offset);
        int diff = offset - fields[ZONE_OFFSET] - fields[DST_OFFSET];
        if (diff == 0) return;
        setTimeInMillis(time + diff);
        if (today() != day) setTimeInMillis(time - diff);
    }
    private long clock() { return ((fields[HOUR_OF_DAY] * 60L + fields[MINUTE]) * 60 + fields[SECOND]) * 1000 + fields[MILLISECOND]; }
    @Override public void add(int field, int n) {
        if (n == 0) return;
        if (field < 0 || field >= ZONE_OFFSET) throw new IllegalArgumentException();
        complete();
        switch (field) {
            case YEAR: { long y = fields[ERA] == BC ? 1L - fields[YEAR] + n : fields[YEAR] + (long) n; int m = fields[MONTH]; year(y); pin(y, m); return; }
            case MONTH: { long m = fields[MONTH] + (long) n, y = year() + Math.floorDiv(m, 12L); m = Math.floorMod(m, 12L); if (y != year()) year(y); set(MONTH, (int) m); pin(y, m); return; }
            case ERA: { int e = Math.max(0, Math.min(1, fields[ERA] + n)); set(ERA, e); return; }
            case HOUR: case HOUR_OF_DAY: setTimeInMillis(time + n * 3600000L); return;
            case MINUTE: setTimeInMillis(time + n * 60000L); return;
            case SECOND: setTimeInMillis(time + n * 1000L); return;
            case MILLISECOND: setTimeInMillis(time + n); return;
            case AM_PM: { long ms = clock() + 12 * 3600000L * (n % 2); move(today() + n / 2 + Math.floorDiv(ms, (long) DAY), Math.floorMod(ms, (long) DAY)); return; }
            case WEEK_OF_YEAR: case WEEK_OF_MONTH: case DAY_OF_WEEK_IN_MONTH: move(today() + n * 7L, clock()); return;
            default: move(today() + n, clock());
        }
    }
    @Override public void roll(int field, boolean up) { roll(field, up ? 1 : -1); }
    private static int turn(int v, int n, int low, int high) { return low + (int) Math.floorMod((long) v - low + n, high - low + 1L); }
    @Override public void roll(int field, int n) {
        if (n == 0) return;
        if (field < 0 || field >= ZONE_OFFSET) throw new IllegalArgumentException();
        complete();
        int low = getMinimum(field), high = getMaximum(field), day = fields[DATE];
        long year = year(), month = first(year, fields[MONTH]), now = today();
        int length = length(year, fields[MONTH]);
        switch (field) {
            case YEAR: add(YEAR, n); return;
            case MONTH: { int m = turn(fields[MONTH], n, 0, 11); set(MONTH, m); pin(year, m); return; }
            case DATE: high = length; break;
            case DAY_OF_YEAR: high = (int) (first(year + 1, 0) - first(year, 0)); break;
            case HOUR: case HOUR_OF_DAY: { int h = turn(fields[field], n, low, high); set(HOUR_OF_DAY, field == HOUR ? h + 12 * fields[AM_PM] : h); complete(); return; }
            case WEEK_OF_YEAR: {
                int w = fields[WEEK_OF_YEAR], one = 1, last = getActualMaximum(WEEK_OF_YEAR), y = getWeekYear();
                if (y == year) {
                    // The first and the last week count only if their day is in this year.
                    if (w + n <= 1 || w + n >= last) { if (now - 7L * (w - 1) < first(year, 0)) one++; if (now + 7L * (last - w) >= first(year + 1, 0)) last--; }
                } else if (y > year) { if (n < 0) n++; w = last; } else { if (n > 0) n -= w - last; w = 1; }
                set(DAY_OF_WEEK, fields[DAY_OF_WEEK]);
                set(WEEK_OF_YEAR, turn(w, n, one, last));
                return;
            }
            case WEEK_OF_MONTH: {
                int weeks = getActualMaximum(WEEK_OF_MONTH), w = Math.floorMod(fields[DAY_OF_WEEK] - getFirstDayOfWeek(), 7);
                long d = firstWeek(month) + 7L * (turn(fields[WEEK_OF_MONTH], n, 1, weeks) - 1) + w;
                set(DATE, (int) (Math.max(month, Math.min(month + length - 1, d)) - month) + 1);
                return;
            }
            case DAY_OF_WEEK_IN_MONTH: { int one = (day - 1) % 7, count = length / 7 + (one < length % 7 ? 1 : 0); set(DATE, one + 1 + 7 * (turn((day - 1) / 7 + 1, n, 1, count) - 1)); return; }
            case DAY_OF_WEEK: { long from = back(now, getFirstDayOfWeek()); move(from + Math.floorMod(now - from + n, 7L), clock()); return; }
            default: break;
        }
        set(field, turn(fields[field], n, low, high));
    }
    @Override public int getMinimum(int field) { return LOW[field]; }
    @Override public int getMaximum(int field) { return HIGH[field]; }
    @Override public int getGreatestMinimum(int field) { return LOW[field]; }
    @Override public int getLeastMaximum(int field) { return LEAST[field]; }
    @Override public int getActualMinimum(int field) { return LOW[field]; }
    @Override public int getActualMaximum(int field) {
        complete();
        long year = year(), month = first(year, fields[MONTH]), end = first(year, fields[MONTH] + 1L);
        switch (field) {
            case DATE: return end - month < 28 ? 31 : (int) (end - month);
            case DAY_OF_YEAR: return (int) (first(year + 1, 0) - first(year, 0));
            case WEEK_OF_YEAR: { long next = first(year + 1, 0); return (int) ((firstWeek(next) - firstWeek(first(year, 0))) / 7); }
            case WEEK_OF_MONTH: return week(month, end - 1);
            case DAY_OF_WEEK_IN_MONTH: return ((int) (end - month) - (fields[DATE] - 1) % 7 + 6) / 7;
            case YEAR: return fields[ERA] == BC ? 292269055 : 292278994;
            default: return HIGH[field];
        }
    }
    @Override public final boolean isWeekDateSupported() { return true; }
    @Override public int getWeekYear() { complete(); int y = year(); return fields[MONTH] == JANUARY ? fields[WEEK_OF_YEAR] >= 52 ? y - 1 : y : fields[WEEK_OF_YEAR] == 1 ? y + 1 : y; }
    @Override public void setWeekDate(int year, int week, int day) {
        if (day < SUNDAY || day > SATURDAY) throw new IllegalArgumentException("invalid dayOfWeek: " + day);
        long d = firstWeek(first(year, 0)) + 7L * (week - 1) + Math.floorMod(day - getFirstDayOfWeek(), 7);
        if (!isLenient() && (week < 1 || d >= firstWeek(first(year + 1, 0)))) throw new IllegalArgumentException();
        int[] v = date(d);
        // The time of the day stays as it is, or as it has been set.
        if (!areFieldsSet && isTimeSet) complete();
        if (v[0] > 0) { if (isSet(ERA)) set(ERA, AD); set(YEAR, v[0]); } else { set(ERA, BC); set(YEAR, 1 - v[0]); }
        set(MONTH, v[1]);
        set(DATE, v[2]);
        put(WEEK_OF_YEAR, week);
        complete();
    }
    @Override public int getWeeksInWeekYear() { long y = getWeekYear(); return (int) ((firstWeek(first(y + 1, 0)) - firstWeek(first(y, 0))) / 7); }
    @Override public boolean equals(Object o) { return o instanceof GregorianCalendar && super.equals(o) && change == ((GregorianCalendar) o).change; }
    @Override public int hashCode() { return super.hashCode() ^ (int) changeDay; }
    public java.time.ZonedDateTime toZonedDateTime() { return java.time.ZonedDateTime.ofInstant(toInstant(), getTimeZone().toZoneId()); }
    public static GregorianCalendar from(java.time.ZonedDateTime z) {
        GregorianCalendar c = new GregorianCalendar(TimeZone.getTimeZone(z.getZone()));
        c.setGregorianChange(new Date(Long.MIN_VALUE));
        c.setFirstDayOfWeek(MONDAY);
        c.setMinimalDaysInFirstWeek(4);
        c.setTimeInMillis(z.toInstant().toEpochMilli());
        return c;
    }
}
