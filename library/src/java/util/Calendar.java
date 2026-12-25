package java.util;

import azz.time.DateNames;

/** A moment and the numbers that people write for it. What is set last counts, and nothing is worked out before it is asked for. */
public abstract class Calendar implements java.io.Serializable, Cloneable, Comparable<Calendar> {
    public static final int ERA = 0, YEAR = 1, MONTH = 2, WEEK_OF_YEAR = 3, WEEK_OF_MONTH = 4, DATE = 5, DAY_OF_MONTH = 5, DAY_OF_YEAR = 6, DAY_OF_WEEK = 7, DAY_OF_WEEK_IN_MONTH = 8, AM_PM = 9, HOUR = 10, HOUR_OF_DAY = 11, MINUTE = 12, SECOND = 13, MILLISECOND = 14, ZONE_OFFSET = 15, DST_OFFSET = 16, FIELD_COUNT = 17;
    public static final int SUNDAY = 1, MONDAY = 2, TUESDAY = 3, WEDNESDAY = 4, THURSDAY = 5, FRIDAY = 6, SATURDAY = 7;
    public static final int JANUARY = 0, FEBRUARY = 1, MARCH = 2, APRIL = 3, MAY = 4, JUNE = 5, JULY = 6, AUGUST = 7, SEPTEMBER = 8, OCTOBER = 9, NOVEMBER = 10, DECEMBER = 11, UNDECIMBER = 12;
    public static final int AM = 0, PM = 1, ALL_STYLES = 0, SHORT = 1, LONG = 2, NARROW_FORMAT = 4, NARROW_STANDALONE = 0x8004, SHORT_FORMAT = 1, LONG_FORMAT = 2, SHORT_STANDALONE = 0x8001, LONG_STANDALONE = 0x8002;
    static final String[] NAMES = {"ERA", "YEAR", "MONTH", "WEEK_OF_YEAR", "WEEK_OF_MONTH", "DAY_OF_MONTH", "DAY_OF_YEAR", "DAY_OF_WEEK", "DAY_OF_WEEK_IN_MONTH", "AM_PM", "HOUR", "HOUR_OF_DAY", "MINUTE", "SECOND", "MILLISECOND", "ZONE_OFFSET", "DST_OFFSET"};

    protected int[] fields = new int[FIELD_COUNT];
    protected boolean[] isSet = new boolean[FIELD_COUNT];
    protected long time;
    protected boolean isTimeSet, areFieldsSet;
    boolean all;
    /** When each field was set: 0 for never, 1 if it was worked out from the others. */
    int[] stamp = new int[FIELD_COUNT];
    private int next = 2;
    private boolean lenient = true;
    private TimeZone zone;
    private int firstDay, minimalDays;

    protected Calendar() { this(TimeZone.getDefault(), Locale.getDefault()); }
    protected Calendar(TimeZone z, Locale l) { int w = DateNames.week(l); firstDay = w / 10; minimalDays = w % 10; zone = Objects.requireNonNull(z); }
    public static Calendar getInstance() { return new GregorianCalendar(); }
    public static Calendar getInstance(TimeZone z) { return new GregorianCalendar(z); }
    public static Calendar getInstance(Locale l) { return new GregorianCalendar(l); }
    public static Calendar getInstance(TimeZone z, Locale l) { return new GregorianCalendar(z, l); }
    public static synchronized Locale[] getAvailableLocales() { return Locale.getAvailableLocales(); }
    public static Set<String> getAvailableCalendarTypes() { return Collections.singleton("gregory"); }
    public String getCalendarType() { return getClass().getName(); }

    protected abstract void computeTime();
    protected abstract void computeFields();
    public abstract void add(int field, int amount);
    public abstract void roll(int field, boolean up);
    public void roll(int field, int amount) { while (amount > 0) { roll(field, true); amount--; } while (amount < 0) { roll(field, false); amount++; } }
    public abstract int getMinimum(int field);
    public abstract int getMaximum(int field);
    public abstract int getGreatestMinimum(int field);
    public abstract int getLeastMaximum(int field);

    public final Date getTime() { return new Date(getTimeInMillis()); }
    public final void setTime(Date d) { setTimeInMillis(d.getTime()); }
    public long getTimeInMillis() { if (!isTimeSet) work(); return time; }
    private void work() { computeTime(); isTimeSet = true; }
    public void setTimeInMillis(long ms) {
        if (time == ms && isTimeSet && areFieldsSet && all) return;
        time = ms;
        isTimeSet = true;
        areFieldsSet = false;
        computeFields();
        all = areFieldsSet = true;
    }
    protected void complete() {
        if (!isTimeSet) work();
        if (!areFieldsSet || !all) { computeFields(); all = areFieldsSet = true; }
    }
    public int get(int field) { complete(); return fields[field]; }
    protected final int internalGet(int field) { return fields[field]; }
    /** For what was worked out, not set. */
    final void put(int field, int v) { fields[field] = v; isSet[field] = true; stamp[field] = 1; }
    public void set(int field, int v) {
        if (areFieldsSet && !all) computeFields();
        fields[field] = v;
        isTimeSet = areFieldsSet = false;
        isSet[field] = true;
        stamp[field] = next++;
        if (next == Integer.MAX_VALUE) renumber();
    }
    private void renumber() {
        int[] s = stamp.clone();
        Arrays.sort(s);
        for (int i = 0; i < stamp.length; i++) if (stamp[i] > 1) stamp[i] = 2 + Arrays.binarySearch(s, stamp[i]);
        next = 2 + stamp.length;
    }
    public final void set(int year, int month, int day) { set(YEAR, year); set(MONTH, month); set(DATE, day); }
    public final void set(int year, int month, int day, int hour, int minute) { set(year, month, day); set(HOUR_OF_DAY, hour); set(MINUTE, minute); }
    public final void set(int year, int month, int day, int hour, int minute, int second) { set(year, month, day, hour, minute); set(SECOND, second); }
    public final void clear() { for (int i = 0; i < FIELD_COUNT; i++) { fields[i] = stamp[i] = 0; isSet[i] = false; } all = areFieldsSet = isTimeSet = false; }
    public final void clear(int field) { fields[field] = stamp[field] = 0; isSet[field] = false; all = areFieldsSet = isTimeSet = false; }
    public final boolean isSet(int field) { return stamp[field] != 0; }
    /** Set by the app, not worked out. */
    final boolean given(int field) { return stamp[field] > 1; }

    public void setTimeZone(TimeZone z) { zone = z; all = areFieldsSet = false; }
    public TimeZone getTimeZone() { return zone; }
    public void setLenient(boolean b) { lenient = b; }
    public boolean isLenient() { return lenient; }
    public void setFirstDayOfWeek(int d) { if (firstDay == d) return; firstDay = d; weeks(); }
    public int getFirstDayOfWeek() { return firstDay; }
    public void setMinimalDaysInFirstWeek(int n) { if (minimalDays == n) return; minimalDays = n; weeks(); }
    public int getMinimalDaysInFirstWeek() { return minimalDays; }
    /** Weeks begin elsewhere now, so their numbers are others, unless the app has set one. */
    private void weeks() { if (isTimeSet && (stamp[WEEK_OF_MONTH] == 1 || stamp[WEEK_OF_YEAR] == 1)) all = areFieldsSet = false; }
    public boolean isWeekDateSupported() { return false; }
    public int getWeekYear() { throw new UnsupportedOperationException(); }
    public void setWeekDate(int year, int week, int day) { throw new UnsupportedOperationException(); }
    public int getWeeksInWeekYear() { throw new UnsupportedOperationException(); }
    public int getActualMinimum(int field) {
        int v = getGreatestMinimum(field), end = getMinimum(field);
        if (v == end) return v;
        Calendar c = (Calendar) clone();
        c.setLenient(true);
        int r = v;
        do { c.set(field, v); if (c.get(field) != v) break; r = v--; } while (v >= end);
        return r;
    }
    public int getActualMaximum(int field) {
        int v = getLeastMaximum(field), end = getMaximum(field);
        if (v == end) return v;
        Calendar c = (Calendar) clone();
        c.setLenient(true);
        if (field == WEEK_OF_YEAR || field == WEEK_OF_MONTH) c.set(DAY_OF_WEEK, firstDay);
        int r = v;
        do { c.set(field, v); if (c.get(field) != v) break; r = v++; } while (v <= end);
        return r;
    }

    private static void check(int field, int style, int least) { int n = style & ~0x8000; if (field < 0 || field >= FIELD_COUNT || n < least || n > 4 || n == 3) throw new IllegalArgumentException(); }
    /** The words for the values of a field from its lowest value on, or null. */
    private static String[] words(int field, int style, Locale l) {
        String[] w = DateNames.of(l);
        boolean alone = style >= 0x8000;
        int n = style & 7, from, count;
        switch (field) {
            case ERA: from = 65; count = 2; break;
            case AM_PM: from = 63; count = 2; break;
            case MONTH: from = (alone ? 25 : 1) + (n == LONG ? 0 : 12); count = 12; break;
            case DAY_OF_WEEK: from = n == LONG ? 49 : 56; count = 7; break;
            default: return null;
        }
        String[] r = Arrays.copyOfRange(w, from, from + count);
        if (n == 4) for (int i = 0; i < count; i++) r[i] = r[i].isEmpty() ? "" : r[i].substring(0, 1).toUpperCase(l);
        return r;
    }
    public String getDisplayName(int field, int style, Locale l) {
        check(field, style, SHORT);
        Objects.requireNonNull(l);
        String[] w = words(field, style, l);
        if (w == null) return null;
        int v = get(field) - (field == DAY_OF_WEEK ? 1 : 0);
        return v >= 0 && v < w.length ? w[v] : null;
    }
    public Map<String, Integer> getDisplayNames(int field, int style, Locale l) {
        check(field, style, ALL_STYLES);
        Objects.requireNonNull(l);
        complete();
        if (words(field, LONG, l) == null) return null;
        Map<String, Integer> m = new HashMap<>();
        for (int s : style == ALL_STYLES ? new int[] {SHORT_FORMAT, LONG_FORMAT, SHORT_STANDALONE, LONG_STANDALONE} : new int[] {style}) {
            String[] w = words(field, s, l);
            for (int i = 0; i < w.length; i++) m.put(w[i], field == DAY_OF_WEEK ? i + 1 : i);
        }
        return m;
    }

    private static long of(Calendar c) { return c.getTimeInMillis(); }
    public boolean before(Object o) { return o instanceof Calendar && compareTo((Calendar) o) < 0; }
    public boolean after(Object o) { return o instanceof Calendar && compareTo((Calendar) o) > 0; }
    @Override public int compareTo(Calendar c) { return Long.compare(of(this), of(c)); }
    @Override public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof Calendar)) return false;
        Calendar c = (Calendar) o;
        return of(this) == of(c) && lenient == c.lenient && firstDay == c.firstDay && minimalDays == c.minimalDays && zone.equals(c.zone);
    }
    @Override public int hashCode() { long t = of(this); return (int) t ^ (int) (t >> 32) ^ ((lenient ? 1 : 0) | firstDay << 1 | minimalDays << 4 | zone.hashCode() << 7); }
    @Override public Object clone() {
        try {
            Calendar c = (Calendar) super.clone();
            c.fields = fields.clone();
            c.isSet = isSet.clone();
            c.stamp = stamp.clone();
            c.zone = (TimeZone) zone.clone();
            return c;
        } catch (CloneNotSupportedException e) { throw new InternalError(e); }
    }
    @Override public String toString() {
        StringBuilder b = new StringBuilder(800).append(getClass().getName()).append("[time=").append(isTimeSet ? String.valueOf(time) : "?").append(",areFieldsSet=").append(areFieldsSet).append(",areAllFieldsSet=").append(all).append(",lenient=").append(lenient).append(",zone=").append(zone).append(",firstDayOfWeek=").append(firstDay).append(",minimalDaysInFirstWeek=").append(minimalDays);
        for (int i = 0; i < FIELD_COUNT; i++) b.append(',').append(NAMES[i]).append('=').append(isSet(i) ? String.valueOf(fields[i]) : "?");
        return b.append(']').toString();
    }
    public final java.time.Instant toInstant() { return java.time.Instant.ofEpochMilli(getTimeInMillis()); }

    public static class Builder {
        private final int[] order = new int[FIELD_COUNT], values = new int[FIELD_COUNT];
        private int next = 1, week = -1, weekYear, weekDay, firstDay = -1, minimalDays = -1;
        private Long instant;
        private Boolean lenient;
        private TimeZone zone;
        private Locale locale;
        private String type;
        public Builder() { }
        public Builder setInstant(long ms) { if (next > 1 || week >= 0) throw new IllegalStateException(); instant = ms; return this; }
        public Builder setInstant(Date d) { return setInstant(d.getTime()); }
        public Builder set(int field, int v) {
            if (field < 0 || field >= FIELD_COUNT) throw new IllegalArgumentException("field is invalid");
            if (instant != null) throw new IllegalStateException("instant has been set");
            order[field] = next++;
            values[field] = v;
            return this;
        }
        public Builder setFields(int... pairs) {
            if (pairs.length % 2 != 0) throw new IllegalArgumentException();
            for (int i = 0; i < pairs.length; i += 2) set(pairs[i], pairs[i + 1]);
            return this;
        }
        public Builder setDate(int year, int month, int day) { return setFields(YEAR, year, MONTH, month, DAY_OF_MONTH, day); }
        public Builder setTimeOfDay(int hour, int minute, int second) { return setTimeOfDay(hour, minute, second, 0); }
        public Builder setTimeOfDay(int hour, int minute, int second, int ms) { return setFields(HOUR_OF_DAY, hour, MINUTE, minute, SECOND, second, MILLISECOND, ms); }
        public Builder setWeekDate(int year, int week, int day) { if (instant != null) throw new IllegalStateException(); weekYear = year; this.week = week; weekDay = day; return this; }
        public Builder setTimeZone(TimeZone z) { zone = Objects.requireNonNull(z); return this; }
        public Builder setLenient(boolean b) { lenient = b; return this; }
        public Builder setLocale(Locale l) { locale = Objects.requireNonNull(l); return this; }
        public Builder setCalendarType(String s) {
            if (s.equals("gregorian")) s = "gregory";
            if (!s.equals("gregory") && !s.equals("iso8601")) throw new IllegalArgumentException("unknown calendar type: " + s);
            if (type != null && !type.equals(s)) throw new IllegalStateException("calendar type has been set");
            type = s;
            return this;
        }
        public Builder setWeekDefinition(int first, int minimal) {
            if (first < 1 || first > 7 || minimal < 1 || minimal > 7) throw new IllegalArgumentException();
            firstDay = first;
            minimalDays = minimal;
            return this;
        }
        public Calendar build() {
            GregorianCalendar c = new GregorianCalendar(zone == null ? TimeZone.getDefault() : zone, locale == null ? Locale.getDefault() : locale);
            if ("iso8601".equals(type)) { c.setGregorianChange(new Date(Long.MIN_VALUE)); firstDay = MONDAY; minimalDays = 4; }
            if (lenient != null) c.setLenient(lenient);
            if (firstDay > 0) { c.setFirstDayOfWeek(firstDay); c.setMinimalDaysInFirstWeek(minimalDays); }
            if (instant != null) { c.setTimeInMillis(instant); return c; }
            c.clear();
            for (int k = 1; k < next; k++) for (int i = 0; i < FIELD_COUNT; i++) if (order[i] == k) c.set(i, values[i]);
            if (week >= 0) c.setWeekDate(weekYear, week, weekDay);
            c.complete();
            return c;
        }
    }
}
