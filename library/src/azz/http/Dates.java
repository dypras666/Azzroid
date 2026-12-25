package azz.http;

/** Dates in headers and cookies: milliseconds since 1970, always in GMT. */
public final class Dates {
    public static final long NONE = Long.MIN_VALUE;
    private static final String DAYS = "ThuFriSatSunMonTueWed", MONTHS = "JanFebMarAprMayJunJulAugSepOctNovDec";

    /** The days since 1970 up to the first of March of a year that begins in March, and from there. */
    private static long days(int y, int m, int d) {
        if (m <= 2) { y--; m += 12; }
        long era = Math.floorDiv(y, 400), rest = y - era * 400;
        return era * 146097 + rest * 365 + rest / 4 - rest / 100 + (153 * (m - 3) + 2) / 5 + d - 719469;
    }
    /** As RFC 6265 reads the dates of cookies: the parts are known by their looks, so that every form that servers use is understood. */
    public static long parse(String s) {
        int day = -1, month = -1, year = -1, time = -1, zone = 0;
        for (int i = 0, n = s.length(); i < n; ) {
            int from = i;
            while (i < n && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == ':' || (s.charAt(i) == '+' || s.charAt(i) == '-') && time >= 0 && i + 1 < n && Character.isDigit(s.charAt(i + 1)))) i++;
            if (from == i) { i++; continue; }
            String w = s.substring(from, i);
            char c = w.charAt(0);
            if (w.indexOf(':') > 0 && time < 0) time = time(w);
            else if (c >= '0' && c <= '9') {
                int v = number(w);
                if (v < 0) continue;
                if (day < 0 && w.length() <= 2) day = v; else if (year < 0) year = w.length() > 2 ? v : v < 70 ? v + 2000 : v + 1900;
            } else if (month < 0 && w.length() >= 3) {
                int at = MONTHS.toLowerCase(java.util.Locale.ROOT).indexOf(w.substring(0, 3).toLowerCase(java.util.Locale.ROOT));
                if (at >= 0 && at % 3 == 0) month = at / 3 + 1;
            }
            int sign = Math.max(w.lastIndexOf('+'), w.lastIndexOf('-'));
            if (sign >= 0 && w.length() == sign + 5 && number(w.substring(sign + 1)) >= 0) { int v = number(w.substring(sign + 1)); zone = (v / 100 * 60 + v % 100) * (w.charAt(sign) == '-' ? -60 : 60); }
        }
        if (day < 1 || day > 31 || month < 0 || year < 1601 || time < 0) return NONE;
        return (days(year, month, day) * 86400 + time - zone) * 1000;
    }
    private static int number(String s) {
        if (s.length() > 5) return -1;
        int v = 0;
        for (int i = 0; i < s.length(); i++) { int d = s.charAt(i) - '0'; if (d < 0 || d > 9) return -1; v = v * 10 + d; }
        return v;
    }
    /** Seconds of the day, or -1. */
    private static int time(String s) {
        int[] v = new int[3];
        int k = 0, digits = 0;
        for (int i = 0; i < s.length(); i++) {
            int d = s.charAt(i) - '0';
            if (d >= 0 && d <= 9 && ++digits <= 2) v[k] = v[k] * 10 + d; else if (s.charAt(i) == ':' && digits > 0 && ++k < 3) digits = 0; else return -1;
        }
        return digits == 0 || v[0] > 23 || v[1] > 59 || v[2] > 60 ? -1 : v[0] * 3600 + v[1] * 60 + v[2];
    }

    private static void two(StringBuilder b, long v) { if (v < 10) b.append('0'); b.append(v); }
    /** "Sun, 06 Nov 1994 08:49:37 GMT" */
    public static String format(long ms) {
        long s = Math.floorDiv(ms, 1000L), day = Math.floorDiv(s, 86400L), z = day + 719468;
        s -= day * 86400;
        long era = Math.floorDiv(z, 146097L), of = z - era * 146097, y = (of - of / 1460 + of / 36524 - of / 146096) / 365, left = of - (365 * y + y / 4 - y / 100), m = (5 * left + 2) / 153;
        int month = (int) (m < 10 ? m + 2 : m - 10), week = (int) Math.floorMod(day, 7L) * 3;
        StringBuilder b = new StringBuilder(29).append(DAYS, week, week + 3).append(", ");
        two(b, left - (153 * m + 2) / 5 + 1);
        b.append(' ').append(MONTHS, month * 3, month * 3 + 3).append(' ').append(y + era * 400 + (month < 2 ? 1 : 0)).append(' ');
        two(b, s / 3600);
        two(b.append(':'), s / 60 % 60);
        two(b.append(':'), s % 60);
        return b.append(" GMT").toString();
    }
}
