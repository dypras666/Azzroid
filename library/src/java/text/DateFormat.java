package java.text;

import azz.time.DateNames;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;
import java.util.TimeZone;

/** Turns dates into text and text into dates. */
public abstract class DateFormat extends Format {
    public static final int ERA_FIELD = 0, YEAR_FIELD = 1, MONTH_FIELD = 2, DATE_FIELD = 3, HOUR_OF_DAY1_FIELD = 4, HOUR_OF_DAY0_FIELD = 5, MINUTE_FIELD = 6, SECOND_FIELD = 7, MILLISECOND_FIELD = 8, DAY_OF_WEEK_FIELD = 9, DAY_OF_YEAR_FIELD = 10, DAY_OF_WEEK_IN_MONTH_FIELD = 11, WEEK_OF_YEAR_FIELD = 12, WEEK_OF_MONTH_FIELD = 13, AM_PM_FIELD = 14, HOUR1_FIELD = 15, HOUR0_FIELD = 16, TIMEZONE_FIELD = 17;
    public static final int FULL = 0, LONG = 1, MEDIUM = 2, SHORT = 3, DEFAULT = MEDIUM;
    protected Calendar calendar;
    protected NumberFormat numberFormat;

    protected DateFormat() { }
    public abstract StringBuffer format(Date d, StringBuffer b, FieldPosition p);
    public abstract Date parse(String s, ParsePosition p);
    @Override public final StringBuffer format(Object o, StringBuffer b, FieldPosition p) {
        if (o instanceof Date) return format((Date) o, b, p);
        if (o instanceof Number) return format(new Date(((Number) o).longValue()), b, p);
        throw new IllegalArgumentException("Cannot format given Object as a Date");
    }
    public final String format(Date d) { return format(d, new StringBuffer(), new FieldPosition(0)).toString(); }
    public Date parse(String s) throws ParseException {
        ParsePosition p = new ParsePosition(0);
        Date d = parse(s, p);
        if (p.getIndex() == 0) throw new ParseException("Unparseable date: \"" + s + "\"", p.getErrorIndex());
        return d;
    }
    @Override public Object parseObject(String s, ParsePosition p) { return parse(s, p); }
    @Override public Object parseObject(String s) throws ParseException { return parse(s); }

    /** The pattern of a date or a time in one of the four forms, or of both. A form that is not wanted is -1. */
    static String pattern(int date, int time, Locale l) {
        String[] w = DateNames.of(l);
        String d = date < 0 ? null : w[67 + date], t = time < 0 ? null : w[71 + time];
        return d == null ? t : t == null ? d : w[75 + date].replace("{1}", d).replace("{0}", t);
    }
    private static DateFormat of(int date, int time, Locale l) {
        if (date < -1 || date > 3) throw new IllegalArgumentException("Illegal date style " + date);
        if (time < -1 || time > 3) throw new IllegalArgumentException("Illegal time style " + time);
        return new SimpleDateFormat(pattern(date, time, l), l);
    }
    private static int style(int s, String what) { if (s < 0 || s > 3) throw new IllegalArgumentException("Illegal " + what + " style " + s); return s; }
    public static final DateFormat getInstance() { return getDateTimeInstance(SHORT, SHORT); }
    public static final DateFormat getDateInstance() { return getDateInstance(DEFAULT); }
    public static final DateFormat getDateInstance(int s) { return getDateInstance(s, Locale.getDefault()); }
    public static final DateFormat getDateInstance(int s, Locale l) { return of(style(s, "date"), -1, l); }
    public static final DateFormat getTimeInstance() { return getTimeInstance(DEFAULT); }
    public static final DateFormat getTimeInstance(int s) { return getTimeInstance(s, Locale.getDefault()); }
    public static final DateFormat getTimeInstance(int s, Locale l) { return of(-1, style(s, "time"), l); }
    public static final DateFormat getDateTimeInstance() { return getDateTimeInstance(DEFAULT, DEFAULT); }
    public static final DateFormat getDateTimeInstance(int d, int t) { return getDateTimeInstance(d, t, Locale.getDefault()); }
    public static final DateFormat getDateTimeInstance(int d, int t, Locale l) { return of(style(d, "date"), style(t, "time"), l); }
    public static Locale[] getAvailableLocales() { return Locale.getAvailableLocales(); }

    public void setCalendar(Calendar c) { calendar = c; }
    public Calendar getCalendar() { return calendar; }
    public void setNumberFormat(NumberFormat f) { numberFormat = f; }
    public NumberFormat getNumberFormat() { return numberFormat; }
    public void setTimeZone(TimeZone z) { calendar.setTimeZone(z); }
    public TimeZone getTimeZone() { return calendar.getTimeZone(); }
    public void setLenient(boolean b) { calendar.setLenient(b); }
    public boolean isLenient() { return calendar.isLenient(); }
    @Override public int hashCode() { return numberFormat == null ? 0 : numberFormat.hashCode(); }
    @Override public boolean equals(Object o) {
        if (o == this) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Calendar a = calendar, b = ((DateFormat) o).calendar;
        return a.getFirstDayOfWeek() == b.getFirstDayOfWeek() && a.getMinimalDaysInFirstWeek() == b.getMinimalDaysInFirstWeek() && a.isLenient() == b.isLenient() && a.getTimeZone().equals(b.getTimeZone());
    }
    @Override public Object clone() {
        DateFormat f = (DateFormat) super.clone();
        f.calendar = (Calendar) calendar.clone();
        return f;
    }
}
