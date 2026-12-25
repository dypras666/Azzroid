package azz.time;

/** Counting days from 1970-01-01, by the calendar in use today and by the one before it. */
public final class Days {
    private Days() { }
    /** The day of a date. Months count from 0 and may lie outside the year, and so may days. */
    public static long of(long year, long month, long day) {
        year += Math.floorDiv(month, 12L);
        int m = (int) Math.floorMod(month, 12L);
        // Years that begin in March have the 29th of February at their end.
        long y = m < 2 ? year - 1 : year;
        return y * 365 + Math.floorDiv(y, 4L) - Math.floorDiv(y, 100L) + Math.floorDiv(y, 400L) + ((m < 2 ? m + 10 : m - 2) * 153 + 2) / 5 + day - 719469;
    }
    public static long julian(long year, long month, long day) {
        year += Math.floorDiv(month, 12L);
        int m = (int) Math.floorMod(month, 12L);
        long y = m < 2 ? year - 1 : year;
        return y * 365 + Math.floorDiv(y, 4L) + ((m < 2 ? m + 10 : m - 2) * 153 + 2) / 5 + day - 719471;
    }
    /** Year, month from 0 and day of the month of a day. */
    public static int[] date(long day) {
        long z = day + 719468, era = Math.floorDiv(z, 146097L);
        int d = (int) (z - era * 146097), y = (d - d / 1460 + d / 36524 - d / 146096) / 365;
        return date(y + era * 400, d - (365 * y + y / 4 - y / 100));
    }
    public static int[] julianDate(long day) {
        long z = day + 719470, era = Math.floorDiv(z, 1461L);
        int d = (int) (z - era * 1461), y = (d - d / 1460) / 365;
        return date(y + era * 4, d - 365 * y);
    }
    private static int[] date(long year, int n) { int m = (5 * n + 2) / 153; return new int[] {(int) (m > 9 ? year + 1 : year), m > 9 ? m - 10 : m + 2, n - (153 * m + 2) / 5 + 1}; }
    public static boolean leap(long year) { return (year & 3) == 0 && (year % 100 != 0 || year % 400 == 0); }
    /** 1 for Sunday to 7 for Saturday. */
    public static int week(long day) { return (int) Math.floorMod(day + 4, 7L) + 1; }
}
