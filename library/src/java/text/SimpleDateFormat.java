package java.text;

import azz.time.ZoneNames;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.Objects;
import java.util.TimeZone;

/** Dates by a pattern, such as `EEE, dd MMM yyyy HH:mm:ss z`. */
public class SimpleDateFormat extends DateFormat {
    /** What can stand in a pattern; the first ones in the order of the fields of DateFormat. */
    private static final String LETTERS = "GyMdkHmsSEDFwWahKzYuXZLcbB";
    /** The pattern in pieces: a letter and how often it stands there, or 0 and a text. */
    private char[] letters;
    private int[] counts;
    private String[] texts;
    private int size;
    private String pattern;
    private DateFormatSymbols names;
    private Locale locale;
    /** Years of two digits lie in the hundred years from here on. */
    private Date century;
    private int centuryYear;

    public SimpleDateFormat() { this(pattern(SHORT, SHORT, Locale.getDefault())); }
    public SimpleDateFormat(String p) { this(p, Locale.getDefault()); }
    public SimpleDateFormat(String p, Locale l) { this(p, new DateFormatSymbols(l), l); }
    public SimpleDateFormat(String p, DateFormatSymbols s) { this(p, (DateFormatSymbols) s.clone(), Locale.getDefault()); }
    private SimpleDateFormat(String p, DateFormatSymbols s, Locale l) {
        applyPattern(p);
        names = s;
        locale = l;
        calendar = new GregorianCalendar(l);
        numberFormat = NumberFormat.getIntegerInstance(l);
        numberFormat.setGroupingUsed(false);
        calendar.add(Calendar.YEAR, -80);
        century(calendar.getTime());
    }
    private void century(Date d) { century = d; calendar.setTime(d); centuryYear = calendar.get(Calendar.YEAR); }
    public void set2DigitYearStart(Date d) { century(new Date(d.getTime())); }
    public Date get2DigitYearStart() { return (Date) century.clone(); }
    public String toPattern() { return pattern; }
    public String toLocalizedPattern() { return pattern; }
    public void applyLocalizedPattern(String p) { applyPattern(p); }
    public DateFormatSymbols getDateFormatSymbols() { return (DateFormatSymbols) names.clone(); }
    public void setDateFormatSymbols(DateFormatSymbols s) { names = (DateFormatSymbols) s.clone(); }
    @Override public Object clone() { SimpleDateFormat f = (SimpleDateFormat) super.clone(); f.names = (DateFormatSymbols) names.clone(); return f; }
    @Override public int hashCode() { return pattern.hashCode(); }
    @Override public boolean equals(Object o) { return super.equals(o) && pattern.equals(((SimpleDateFormat) o).pattern) && names.equals(((SimpleDateFormat) o).names); }

    public void applyPattern(String p) {
        int n = p.length(), k = 0, i = 0;
        char[] l = new char[n];
        int[] c = new int[n];
        String[] t = new String[n];
        StringBuilder text = new StringBuilder();
        boolean quoted = false;
        while (i < n) {
            char x = p.charAt(i);
            if (x == '\'') {
                if (i + 1 < n && p.charAt(i + 1) == '\'') { text.append('\''); i += 2; continue; }
                quoted = !quoted;
                i++;
                continue;
            }
            if (quoted || !(x >= 'a' && x <= 'z' || x >= 'A' && x <= 'Z')) { text.append(x); i++; continue; }
            if (LETTERS.indexOf(x) < 0) throw new IllegalArgumentException("Illegal pattern character '" + x + "'");
            if (text.length() > 0) { t[k++] = text.toString(); text.setLength(0); }
            int from = i;
            while (i < n && p.charAt(i) == x) i++;
            if (x == 'X' && i - from > 3) throw new IllegalArgumentException("invalid ISO 8601 format: length=" + (i - from));
            l[k] = x;
            c[k++] = i - from;
        }
        if (quoted) throw new IllegalArgumentException("Unterminated quote");
        if (text.length() > 0) t[k++] = text.toString();
        pattern = p;
        letters = l;
        counts = c;
        texts = t;
        size = k;
    }

    @Override public StringBuffer format(Date d, StringBuffer b, FieldPosition at) {
        at.setBeginIndex(0);
        at.setEndIndex(0);
        calendar.setTime(d);
        for (int i = 0; i < size; i++) {
            if (letters[i] == 0) { b.append(texts[i]); continue; }
            int from = b.length();
            put(b, letters[i], counts[i]);
            if (at.getEndIndex() == 0 && field(letters[i]) == at.getField()) { at.setBeginIndex(from); at.setEndIndex(b.length()); }
        }
        return b;
    }
    private static int field(char c) { switch (c) { case 'Y': return YEAR_FIELD; case 'L': return MONTH_FIELD; case 'u': case 'c': return DAY_OF_WEEK_FIELD; case 'X': case 'Z': return TIMEZONE_FIELD; case 'b': case 'B': return AM_PM_FIELD; default: return LETTERS.indexOf(c); } }
    private static void number(StringBuffer b, int v, int digits) {
        if (v < 0) { b.append('-'); v = -v; }
        if (digits == 2 && v < 100) { b.append((char) ('0' + v / 10)).append((char) ('0' + v % 10)); return; }
        String s = Integer.toString(v);
        for (int i = s.length(); i < digits; i++) b.append('0');
        b.append(s);
    }
    private void put(StringBuffer b, char c, int n) {
        Calendar k = calendar;
        switch (c) {
            case 'G': { int v = k.get(Calendar.ERA); String[] w = names.getEras(); if (v < w.length) b.append(w[v]); return; }
            case 'y': case 'Y': { int v = c == 'Y' && k.isWeekDateSupported() ? k.getWeekYear() : k.get(Calendar.YEAR); if (n == 2) number(b, v % 100, 2); else number(b, v, n); return; }
            case 'M': case 'L': {
                int v = k.get(Calendar.MONTH);
                if (n < 3) { number(b, v + 1, n); return; }
                String s = (c == 'L' ? n == 3 ? names.shortAlone : names.alone : n == 3 ? names.getShortMonths() : names.getMonths())[v];
                b.append(n == 5 && !s.isEmpty() ? s.substring(0, 1).toUpperCase() : s);
                return;
            }
            case 'd': number(b, k.get(Calendar.DATE), n); return;
            case 'k': { int v = k.get(Calendar.HOUR_OF_DAY); number(b, v == 0 ? 24 : v, n); return; }
            case 'H': number(b, k.get(Calendar.HOUR_OF_DAY), n); return;
            case 'm': number(b, k.get(Calendar.MINUTE), n); return;
            case 's': number(b, k.get(Calendar.SECOND), n); return;
            // Android sees the digits after the point here, not a number of milliseconds.
            case 'S': { int v = k.get(Calendar.MILLISECOND); if (n < 3) number(b, n == 1 ? v / 100 : v / 10, n); else { number(b, v, 3); for (int i = 3; i < n; i++) b.append('0'); } return; }
            case 'E': case 'c': { int v = k.get(Calendar.DAY_OF_WEEK); String s = (n == 4 || n == 5 ? names.getWeekdays() : names.getShortWeekdays())[v]; b.append(n == 5 && !s.isEmpty() ? s.substring(0, 1).toUpperCase() : s); return; }
            case 'u': { int v = k.get(Calendar.DAY_OF_WEEK); number(b, v == Calendar.SUNDAY ? 7 : v - 1, n); return; }
            case 'D': number(b, k.get(Calendar.DAY_OF_YEAR), n); return;
            case 'F': number(b, k.get(Calendar.DAY_OF_WEEK_IN_MONTH), n); return;
            case 'w': number(b, k.get(Calendar.WEEK_OF_YEAR), n); return;
            case 'W': number(b, k.get(Calendar.WEEK_OF_MONTH), n); return;
            case 'a': case 'b': case 'B': b.append(names.getAmPmStrings()[k.get(Calendar.AM_PM)]); return;
            case 'h': { int v = k.get(Calendar.HOUR); number(b, v == 0 ? 12 : v, n); return; }
            case 'K': number(b, k.get(Calendar.HOUR), n); return;
            default: break;
        }
        int summer = k.get(Calendar.DST_OFFSET), ms = k.get(Calendar.ZONE_OFFSET) + summer;
        if (c == 'z') {
            TimeZone z = k.getTimeZone();
            for (String[] s : names.getZoneStrings()) if (s[0].equals(z.getID())) { b.append(s[(n < 4 ? 2 : 1) + (summer != 0 ? 2 : 0)]); return; }
            String s = ZoneNames.of(z.getID(), summer != 0, n > 3, locale);
            b.append(s != null ? s : ZoneNames.gmt(ms, true, true));
        } else if (c == 'Z') b.append(ZoneNames.gmt(ms, n == 4, n >= 4));
        else if (ms == 0) b.append('Z');
        else { String s = ZoneNames.gmt(ms, false, n == 3); b.append(n == 1 ? s.substring(0, 3) : s); }
    }

    /** What has been read: fields with their values, in the order in which they came. */
    private static final class Found {
        final String s;
        final int[] fields, values;
        int n, wrong, weekYear = Integer.MIN_VALUE;
        boolean twoYears;
        Found(String s, int size) { this.s = s; fields = new int[2 * size]; values = new int[2 * size]; }
        int put(int field, int v, int end) { fields[n] = field; values[n++] = v; return end; }
        int fail(int at) { wrong = at; return -1; }
        Date date(Calendar c, int more) {
            c.clear();
            int week = 1, day = c.getFirstDayOfWeek();
            for (int i = 0; i < n; i++) {
                if (fields[i] == Calendar.WEEK_OF_YEAR) week = values[i]; else if (fields[i] == Calendar.DAY_OF_WEEK) day = values[i]; else if (fields[i] == Calendar.YEAR) weekYear = Integer.MIN_VALUE;
                c.set(fields[i], fields[i] == Calendar.YEAR ? values[i] + more : values[i]);
            }
            if (weekYear != Integer.MIN_VALUE) c.setWeekDate(weekYear + more, week, day);
            return c.getTime();
        }
    }
    @Override public Date parse(String s, ParsePosition at) {
        int from = at.getIndex(), i = from, n = s.length();
        Found f = new Found(s, size);
        for (int p = 0; p < size; p++) {
            if (letters[p] == 0) {
                String t = texts[p];
                for (int k = 0; k < t.length(); k++, i++) if (i >= n || s.charAt(i) != t.charAt(k)) { at.setErrorIndex(i); return null; }
                continue;
            }
            int j = i;
            while (j < n && (s.charAt(j) == ' ' || s.charAt(j) == '\t')) j++;
            if (j >= n) { at.setErrorIndex(i); return null; }
            // Where one field follows the other without anything between them, each has as many digits as letters.
            int e = read(f, letters[p], counts[p], j, p + 1 < size && letters[p + 1] != 0 ? counts[p] : Integer.MAX_VALUE);
            if (e < 0) { at.setErrorIndex(f.wrong); return null; }
            i = e;
        }
        at.setIndex(i);
        try {
            Date d = f.date(calendar, 0);
            if (f.twoYears && d.before(century)) d = f.date(calendar, 100);
            return d;
        } catch (IllegalArgumentException e) {
            at.setErrorIndex(i);
            at.setIndex(from);
            return null;
        }
    }
    /** The place after the longest of the words that stands here, times the number of words, plus which one it is; or -1. */
    private static long word(String s, int at, String[] words) {
        int best = 0, which = -1;
        for (int i = 0; i < words.length; i++) {
            int n = words[i].length();
            if (n > best && s.regionMatches(true, at, words[i], 0, n)) { best = n; which = i; }
        }
        return which < 0 ? -1 : (long) (at + best) * words.length + which;
    }
    private static int words(Found f, int at, int field, int less, String[]... all) {
        for (String[] w : all) { long r = word(f.s, at, w); if (r >= 0) return f.put(field, (int) (r % w.length) - less, (int) (r / w.length)); }
        return f.fail(at);
    }
    private int read(Found f, char c, int n, int at, int most) {
        String s = f.s;
        switch (c) {
            case 'G': return words(f, at, Calendar.ERA, 0, names.getEras());
            case 'M': case 'L': if (n < 3) break; return words(f, at, Calendar.MONTH, 0, names.getMonths(), names.alone, names.getShortMonths(), names.shortAlone);
            case 'E': case 'c': return words(f, at, Calendar.DAY_OF_WEEK, 0, names.getWeekdays(), names.getShortWeekdays());
            case 'a': case 'b': case 'B': return words(f, at, Calendar.AM_PM, 0, names.getAmPmStrings());
            case 'z': case 'Z': case 'X': return zone(f, c, n, at);
            default: break;
        }
        if (most != Integer.MAX_VALUE && at + most > s.length()) return f.fail(at);
        int i = at, end = most == Integer.MAX_VALUE ? s.length() : at + most;
        boolean minus = i < end && s.charAt(i) == '-';
        if (minus) i++;
        int from = i;
        long v = 0;
        for (int d; i < end && (d = Character.digit(s.charAt(i), 10)) >= 0; i++) v = Math.min(v * 10 + d, Long.MAX_VALUE / 20);
        if (i == from) return f.fail(at);
        int x = (int) (minus ? -v : v);
        switch (c) {
            case 'y': case 'Y':
                if (n <= 2 && i - at == 2 && !minus) {
                    int two = centuryYear % 100;
                    f.twoYears = x == two;
                    x += centuryYear / 100 * 100 + (x < two ? 100 : 0);
                }
                if (c == 'Y') { f.weekYear = x; return i; }
                return f.put(Calendar.YEAR, x, i);
            case 'M': case 'L': return f.put(Calendar.MONTH, x - 1, i);
            case 'k': if (!isLenient() && (x < 1 || x > 24)) return f.fail(i); return f.put(Calendar.HOUR_OF_DAY, x == 24 ? 0 : x, i);
            case 'h': if (!isLenient() && (x < 1 || x > 12)) return f.fail(i); return f.put(Calendar.HOUR, x == 12 ? 0 : x, i);
            case 'S': { double part = (minus ? -v : v) / Math.pow(10, i - from); return f.put(Calendar.MILLISECOND, (int) (part * 1000 + (minus ? -1e-6 : 1e-6)), i); }
            case 'u': return f.put(Calendar.DAY_OF_WEEK, x == 7 ? Calendar.SUNDAY : x + 1, i);
            case 'd': return f.put(Calendar.DATE, x, i);
            case 'H': return f.put(Calendar.HOUR_OF_DAY, x, i);
            case 'm': return f.put(Calendar.MINUTE, x, i);
            case 's': return f.put(Calendar.SECOND, x, i);
            case 'D': return f.put(Calendar.DAY_OF_YEAR, x, i);
            case 'F': return f.put(Calendar.DAY_OF_WEEK_IN_MONTH, x, i);
            case 'w': return f.put(Calendar.WEEK_OF_YEAR, x, i);
            case 'W': return f.put(Calendar.WEEK_OF_MONTH, x, i);
            default: return f.put(Calendar.HOUR, x, i);
        }
    }
    private int zone(Found f, char c, int n, int at) {
        String s = f.s;
        int i = at;
        if (c == 'X') { if (s.charAt(i) == 'Z') return offset(f, 0, 0, i + 1); }
        else if (s.regionMatches(true, i, "GMT", 0, 3)) {
            i += 3;
            if (i >= s.length() || s.charAt(i) != '+' && s.charAt(i) != '-') return offset(f, 0, 0, i);
        } else if (s.charAt(i) != '+' && s.charAt(i) != '-') {
            for (String[] z : names.getZoneStrings()) for (int k = 1; k < 5; k++) if (!z[k].isEmpty() && s.regionMatches(true, i, z[k], 0, z[k].length())) { TimeZone t = TimeZone.getTimeZone(z[0]); return offset(f, t.getRawOffset(), k > 2 ? t.getDSTSavings() : 0, i + z[k].length()); }
            int[] z = ZoneNames.read(s, i);
            if (z != null) return offset(f, z[0], z[1], i + z[2]);
            return s.charAt(i) == 'Z' ? offset(f, 0, 0, i + 1) : f.fail(at);
        }
        char sign = s.charAt(i);
        if (sign != '+' && sign != '-') return f.fail(i + (c == 'X' ? 1 : 0));
        int from = ++i, h = 0, m = 0;
        while (i < s.length() && i < from + 2 && s.charAt(i) >= '0' && s.charAt(i) <= '9') h = h * 10 + s.charAt(i++) - '0';
        // GMT+7 will do, but +7 will not.
        if (i == from || i - from == 1 && (c == 'X' || s.charAt(at) == sign) || h > 23) return f.fail(from);
        if (c != 'X' || n > 1) {
            int k = i;
            if (k < s.length() && s.charAt(k) == ':') k++; else if (c == 'X' && n == 3) return f.fail(k);
            if (k + 2 > s.length() || Character.digit(s.charAt(k), 10) < 0 || Character.digit(s.charAt(k + 1), 10) < 0) return f.fail(k);
            m = (s.charAt(k) - '0') * 10 + s.charAt(k + 1) - '0';
            if (m > 59) return f.fail(k);
            i = k + 2;
        }
        int ms = (h * 60 + m) * 60000;
        return offset(f, sign == '-' ? -ms : ms, 0, i);
    }
    private static int offset(Found f, int raw, int summer, int end) { f.put(Calendar.ZONE_OFFSET, raw, end); return f.put(Calendar.DST_OFFSET, summer, end); }
}
