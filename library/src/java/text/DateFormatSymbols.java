package java.text;

import azz.time.DateNames;
import java.util.Arrays;
import java.util.Locale;

/** The words in dates. */
public class DateFormatSymbols implements java.io.Serializable, Cloneable {
    private String[] eras, amPm, months, shortMonths, days, shortDays;
    /** The months when they stand alone, as in the title of a calendar. */
    String[] alone, shortAlone;
    private String[][] zones = {};
    private String letters = "GyMdkHmsSEDFwWahKzZYuXLc";

    public DateFormatSymbols() { this(Locale.getDefault()); }
    public DateFormatSymbols(Locale l) {
        String[] w = DateNames.of(l);
        months = part(w, 1, 12, 0);
        shortMonths = part(w, 13, 12, 0);
        alone = part(w, 25, 12, 0);
        shortAlone = part(w, 37, 12, 0);
        days = part(w, 49, 7, 1);
        shortDays = part(w, 56, 7, 1);
        amPm = Arrays.copyOfRange(w, 63, 65);
        eras = Arrays.copyOfRange(w, 65, 67);
    }
    /** Months have an empty one after them, and days one before them. */
    private static String[] part(String[] w, int from, int n, int skip) { String[] a = new String[n + 1]; a[0] = a[n] = ""; System.arraycopy(w, from, a, skip, n); return a; }
    public static final DateFormatSymbols getInstance() { return new DateFormatSymbols(); }
    public static final DateFormatSymbols getInstance(Locale l) { return new DateFormatSymbols(l); }
    public static Locale[] getAvailableLocales() { return Locale.getAvailableLocales(); }
    public String[] getEras() { return eras.clone(); }
    public void setEras(String[] a) { eras = a.clone(); }
    public String[] getMonths() { return months.clone(); }
    public void setMonths(String[] a) { months = a.clone(); alone = months; }
    public String[] getShortMonths() { return shortMonths.clone(); }
    public void setShortMonths(String[] a) { shortMonths = a.clone(); shortAlone = shortMonths; }
    public String[] getWeekdays() { return days.clone(); }
    public void setWeekdays(String[] a) { days = a.clone(); }
    public String[] getShortWeekdays() { return shortDays.clone(); }
    public void setShortWeekdays(String[] a) { shortDays = a.clone(); }
    public String[] getAmPmStrings() { return amPm.clone(); }
    public void setAmPmStrings(String[] a) { amPm = a.clone(); }
    public String[][] getZoneStrings() { return zones.clone(); }
    public void setZoneStrings(String[][] a) { for (String[] z : a) if (z.length < 5) throw new IllegalArgumentException(); zones = a.clone(); }
    public String getLocalPatternChars() { return letters; }
    public void setLocalPatternChars(String s) { letters = s.toString(); }
    @Override public Object clone() { try { return super.clone(); } catch (CloneNotSupportedException e) { throw new InternalError(e); } }
    @Override public int hashCode() { return Arrays.hashCode(months) * 31 + Arrays.hashCode(days); }
    @Override public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        DateFormatSymbols s = (DateFormatSymbols) o;
        return Arrays.equals(eras, s.eras) && Arrays.equals(months, s.months) && Arrays.equals(shortMonths, s.shortMonths) && Arrays.equals(days, s.days) && Arrays.equals(shortDays, s.shortDays) && Arrays.equals(amPm, s.amPm) && Arrays.deepEquals(zones, s.zones) && letters.equals(s.letters);
    }
}
