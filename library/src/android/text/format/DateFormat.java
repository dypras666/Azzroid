package android.text.format;

import android.content.Context;
import android.text.Spanned;
import android.text.SpannedString;
import android.text.SpannableStringBuilder;
import azz.time.DateNames;
import azz.time.ZoneNames;
import java.text.DateFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Dates and times in the way of the user's language. */
public class DateFormat {
    @Deprecated public static final char QUOTE = '\'', AM_PM = 'a', CAPITAL_AM_PM = 'A', DATE = 'd', DAY = 'E', HOUR = 'h', HOUR_OF_DAY = 'k', MINUTE = 'm', MONTH = 'M', STANDALONE_MONTH = 'L', SECONDS = 's', TIME_ZONE = 'z', YEAR = 'y';

    static boolean day24(Locale l) { return DateNames.of(l)[74].indexOf('H') >= 0; }
    public static boolean is24HourFormat(Context c) { return day24(Locale.getDefault()); }
    public static java.text.DateFormat getTimeFormat(Context c) { return new SimpleDateFormat(getBestDateTimePattern(Locale.getDefault(), "jm")); }
    public static java.text.DateFormat getDateFormat(Context c) { return java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT); }
    public static java.text.DateFormat getLongDateFormat(Context c) { return java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG); }
    public static java.text.DateFormat getMediumDateFormat(Context c) { return java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM); }
    /** The day, the month and the year in the order in which this language has them. */
    public static char[] getDateFormatOrder(Context c) {
        char[] r = new char[3];
        int n = 0;
        for (char x : DateNames.of(Locale.getDefault())[70].toCharArray()) {
            if (x == 'L') x = 'M';
            if ((x == 'd' || x == 'M' || x == 'y') && (n == 0 || r[n - 1] != x) && n < 3) r[n++] = x;
        }
        return r;
    }

    /** One part of a pattern: a letter that stands there so often, and the text before it. */
    private static final class Part { char letter; int count; String before, all; }
    private static java.util.ArrayList<Part> parts(String p, StringBuilder after) {
        java.util.ArrayList<Part> r = new java.util.ArrayList<>();
        StringBuilder text = after;
        for (int i = 0; i < p.length(); ) {
            char c = p.charAt(i);
            if (c == '\'') { int e = p.indexOf('\'', i + 1); if (e < 0) e = p.length() - 1; text.append(p, i, e + 1); i = e + 1; continue; }
            if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z')) { text.append(c); i++; continue; }
            Part a = new Part();
            a.letter = c;
            while (i < p.length() && p.charAt(i) == c) { i++; a.count++; }
            a.before = text.toString();
            text.setLength(0);
            r.add(a);
        }
        return r;
    }
    private static int field(char c) { return c == 'L' ? 'M' : c == 'c' || c == 'e' ? 'E' : c == 'k' || c == 'h' || c == 'K' ? 'H' : c; }
    /** What is left of a pattern when only some fields are wanted, each as wide as asked for. */
    private static String only(String pattern, int[] want) {
        StringBuilder r = new StringBuilder(), after = new StringBuilder();
        java.util.ArrayList<Part> all = parts(pattern, after);
        String gap = null;
        boolean last = false;
        for (Part a : all) {
            int f = field(a.letter), n = want[f];
            boolean keep = f == 'a' || n > 0;
            if (keep) {
                // Between two fields stands what stood before the later one, or before the one that is gone.
                if (r.length() > 0) r.append(last || gap == null ? a.before : a.before.trim().isEmpty() ? gap : a.before);
                int k = f == 'H' || f == 'm' || f == 's' ? Math.max(a.count, n) : f == 'a' ? 1 : f == 'd' ? Math.max(n, a.count > 1 && want['M'] < 3 ? 2 : 1) : f == 'M' ? (n > 2 ? n : Math.max(n, a.count == 2 ? 2 : 1)) : f == 'y' ? n : Math.max(n, 3);
                for (int i = 0; i < k; i++) r.append(a.letter);
                gap = null;
            } else gap = a.before;
            last = keep;
        }
        if (last && after.toString().trim().length() > 0) r.append(after);
        return r.toString();
    }
    /** The pattern for the fields that `skeleton` names, such as `yMMMd` or `jm`. */
    public static String getBestDateTimePattern(Locale l, String skeleton) {
        String[] w = DateNames.of(l);
        int[] want = new int[128];
        boolean twelve = skeleton.indexOf('h') >= 0 || skeleton.indexOf('K') >= 0, day = skeleton.indexOf('H') >= 0 || skeleton.indexOf('k') >= 0;
        for (char c : skeleton.toCharArray()) if (c < 128) want[field(c == 'j' || c == 'J' || c == 'C' ? 'H' : c)]++;
        if (!twelve && !day) twelve = !day24(l);
        String date = "", time = "";
        if (want['y'] + want['M'] + want['d'] + want['E'] > 0) date = want['M'] == 0 && want['d'] == 0 && want['E'] == 0 ? only("y", want) : want['M'] > 0 && want['M'] < 3 ? (want['E'] > 0 ? only("EEE, " + w[70], want) : only(w[70], want)) : only(want['E'] > 0 ? w[67] : w[68], want);
        if (want['H'] > 0) {
            // In a language that has the other clock, that of English.
            String p = w[73];
            if (twelve && p.indexOf('H') >= 0) p = p.replace("HH", "h").replace("H", "h") + " a"; else if (!twelve && p.indexOf('H') < 0) p = p.replace("hh", "HH").replace("h", "HH").replaceAll("\\s*a\\s*", "");
            if (want['H'] == 1 && w[73].indexOf("HH") < 0 && !twelve && skeleton.indexOf('H') < 0) want['H'] = 1;
            time = only(p, want);
            if (!twelve) time = time.replaceAll("\\s*a\\s*", "");
        } else if (want['m'] > 0) time = want['s'] > 0 ? "mm:ss" : "m";
        else if (want['s'] > 0) time = "s";
        if (want['z'] > 0) time += (time.isEmpty() ? "" : " ") + (want['z'] > 3 ? "zzzz" : "z");
        return date.isEmpty() ? time : time.isEmpty() ? date : date + (want['M'] > 3 ? w[77].contains(",") || !l.getLanguage().equals("en") ? ", " : " 'at' " : ", ") + time;
    }

    public static boolean hasSeconds(CharSequence f) { return hasDesignator(f, 's'); }
    /** Whether a letter stands in a pattern outside of quotes. */
    public static boolean hasDesignator(CharSequence f, char c) {
        if (f == null) return false;
        boolean quoted = false;
        for (int i = 0; i < f.length(); i++) { char x = f.charAt(i); if (x == '\'') quoted = !quoted; else if (!quoted && x == c) return true; }
        return false;
    }
    public static CharSequence format(CharSequence f, long ms) { return format(f, new Date(ms)); }
    public static CharSequence format(CharSequence f, Date d) { Calendar c = Calendar.getInstance(); c.setTime(d); return format(f, c); }
    private static String pad(int v, int n) { StringBuilder s = new StringBuilder(Integer.toString(v)); while (s.length() < n) s.insert(0, '0'); return s.toString(); }
    private static String one(String s) { return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(); }
    public static CharSequence format(CharSequence f, Calendar d) {
        SpannableStringBuilder s = new SpannableStringBuilder(f);
        DateFormatSymbols w = DateFormatSymbols.getInstance();
        for (int i = 0; i < s.length(); ) {
            char c = s.charAt(i);
            if (c == '\'') {
                if (i + 1 < s.length() && s.charAt(i + 1) == '\'') { s.delete(i, i + 1); i++; continue; }
                s.delete(i, i + 1);
                while (i < s.length()) {
                    if (s.charAt(i) != '\'') { i++; continue; }
                    s.delete(i, i + 1);
                    if (i < s.length() && s.charAt(i) == '\'') i++; else break;
                }
                continue;
            }
            int n = 1;
            while (i + n < s.length() && s.charAt(i + n) == c) n++;
            String r;
            switch (c) {
                case 'A': case 'a': r = w.getAmPmStrings()[d.get(Calendar.AM_PM)]; break;
                case 'd': r = pad(d.get(Calendar.DATE), n); break;
                case 'c': case 'E': { int v = d.get(Calendar.DAY_OF_WEEK); r = n == 4 ? w.getWeekdays()[v] : n == 5 ? one(w.getWeekdays()[v]) : w.getShortWeekdays()[v]; break; }
                case 'K': r = pad(d.get(Calendar.HOUR), n); break;
                case 'h': { int v = d.get(Calendar.HOUR); r = pad(v == 0 ? 12 : v, n); break; }
                // Here `k` has always been the hour from 0 to 23.
                case 'H': case 'k': r = pad(d.get(Calendar.HOUR_OF_DAY), n); break;
                case 'L': case 'M': { int v = d.get(Calendar.MONTH); r = n >= 5 ? one(w.getMonths()[v]) : n == 4 ? w.getMonths()[v] : n == 3 ? w.getShortMonths()[v] : pad(v + 1, n); break; }
                case 'm': r = pad(d.get(Calendar.MINUTE), n); break;
                case 's': r = pad(d.get(Calendar.SECOND), n); break;
                case 'y': { int v = d.get(Calendar.YEAR); r = n <= 2 ? pad(v % 100, 2) : Integer.toString(v); break; }
                case 'z': { int o = d.get(Calendar.DST_OFFSET); TimeZone z = d.getTimeZone(); r = n < 2 ? ZoneNames.gmt(d.get(Calendar.ZONE_OFFSET) + o, false, false) : z.getDisplayName(o != 0, TimeZone.SHORT); break; }
                default: r = null;
            }
            if (r == null) { i += n; continue; }
            s.replace(i, i + n, r);
            i += r.length();
        }
        return f instanceof Spanned ? new SpannedString(s) : s.toString();
    }
}
