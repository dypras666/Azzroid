package android.text.format;

import android.content.Context;
import azz.time.DateNames;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Moments as people speak of them: "5 minutes ago", "Yesterday, 14:05". */
public class DateUtils {
    public static final long SECOND_IN_MILLIS = 1000, MINUTE_IN_MILLIS = 60000, HOUR_IN_MILLIS = 3600000, DAY_IN_MILLIS = 86400000, WEEK_IN_MILLIS = 604800000;
    @Deprecated public static final long YEAR_IN_MILLIS = WEEK_IN_MILLIS * 52;
    public static final int FORMAT_SHOW_TIME = 1, FORMAT_SHOW_WEEKDAY = 2, FORMAT_SHOW_YEAR = 4, FORMAT_NO_YEAR = 8, FORMAT_SHOW_DATE = 16, FORMAT_NO_MONTH_DAY = 32, FORMAT_12HOUR = 64, FORMAT_24HOUR = 128, FORMAT_CAP_AMPM = 256, FORMAT_NO_NOON = 512, FORMAT_CAP_NOON = 1024, FORMAT_NO_MIDNIGHT = 2048, FORMAT_CAP_MIDNIGHT = 4096, FORMAT_UTC = 8192, FORMAT_ABBREV_TIME = 16384, FORMAT_ABBREV_WEEKDAY = 32768, FORMAT_ABBREV_MONTH = 65536, FORMAT_NUMERIC_DATE = 131072, FORMAT_ABBREV_RELATIVE = 262144, FORMAT_ABBREV_ALL = 524288, FORMAT_CAP_NOON_MIDNIGHT = 5120, FORMAT_NO_NOON_MIDNIGHT = 2560;
    public static final int LENGTH_LONG = 10, LENGTH_MEDIUM = 20, LENGTH_SHORT = 30, LENGTH_SHORTER = 40, LENGTH_SHORTEST = 50;

    /** For each language: past, future, then the seconds, minutes, hours, days and weeks, one and many, long and short, then yesterday, today, tomorrow and a word for the time after a day. */
    private static final String[] WORDS = {
        "en|# ago|In #|second|seconds|minute|minutes|hour|hours|day|days|week|weeks|sec.|sec.|min.|min.|hr.|hr.|day|days|wk.|wk.|Yesterday|Today|Tomorrow",
        "id|# yang lalu|Dalam #|detik|detik|menit|menit|jam|jam|hari|hari|minggu|minggu|dtk|dtk|mnt|mnt|jam|jam|hari|hari|mgg|mgg|Kemarin|Hari ini|Besok",
        "ms|# lalu|Dalam #|saat|saat|minit|minit|jam|jam|hari|hari|minggu|minggu|saat|saat|min|min|jam|jam|hari|hari|mgu|mgu|Semalam|Hari ini|Esok",
        "es|Hace #|Dentro de #|segundo|segundos|minuto|minutos|hora|horas|día|días|semana|semanas|s|s|min|min|h|h|día|días|sem.|sem.|Ayer|Hoy|Mañana",
        "fr|Il y a #|Dans #|seconde|secondes|minute|minutes|heure|heures|jour|jours|semaine|semaines|s|s|min|min|h|h|j|j|sem.|sem.|Hier|Aujourd’hui|Demain",
        "de|Vor #|In #|Sekunde|Sekunden|Minute|Minuten|Stunde|Stunden|Tag|Tagen|Woche|Wochen|Sek.|Sek.|Min.|Min.|Std.|Std.|Tag|Tagen|Wo.|Wo.|Gestern|Heute|Morgen",
    };
    private static String[] words() {
        String c = DateNames.of(Locale.getDefault())[0];
        for (String s : WORDS) if (s.startsWith(c + "|")) return s.split("\\|");
        return WORDS[0].split("\\|");
    }
    private static String some(long n, int unit, boolean past, boolean brief) { String[] w = words(); return w[past ? 1 : 2].replace("#", n + " " + w[3 + unit * 2 + (n == 1 ? 0 : 1) + (brief ? 10 : 0)]); }

    private static long day(long ms, TimeZone z) { return Math.floorDiv(ms + z.getOffset(ms), DAY_IN_MILLIS); }
    public static boolean isToday(long ms) { TimeZone z = TimeZone.getDefault(); return day(ms, z) == day(System.currentTimeMillis(), z); }
    public static String formatElapsedTime(long seconds) { return formatElapsedTime(null, seconds); }
    public static String formatElapsedTime(StringBuilder b, long seconds) {
        StringBuilder r = b == null ? new StringBuilder(8) : b;
        r.setLength(0);
        long h = seconds / 3600, m = seconds / 60 % 60, s = seconds % 60;
        if (h > 0) r.append(h).append(':');
        return r.append(m < 10 ? "0" : "").append(m).append(s < 10 ? ":0" : ":").append(s).toString();
    }
    public static CharSequence getRelativeTimeSpanString(long t) { return getRelativeTimeSpanString(t, System.currentTimeMillis(), MINUTE_IN_MILLIS); }
    public static CharSequence getRelativeTimeSpanString(long t, long now, long least) { return getRelativeTimeSpanString(t, now, least, FORMAT_SHOW_DATE | FORMAT_SHOW_YEAR | FORMAT_ABBREV_MONTH); }
    public static CharSequence getRelativeTimeSpanString(long t, long now, long least, int flags) {
        boolean brief = (flags & (FORMAT_ABBREV_RELATIVE | FORMAT_ABBREV_ALL)) != 0, past = now >= t;
        long d = Math.abs(now - t);
        if (d < MINUTE_IN_MILLIS && least < MINUTE_IN_MILLIS) return some(d / SECOND_IN_MILLIS, 0, past, brief);
        if (d < HOUR_IN_MILLIS && least < HOUR_IN_MILLIS) return some(d / MINUTE_IN_MILLIS, 1, past, brief);
        if (d < DAY_IN_MILLIS && least < DAY_IN_MILLIS) return some(d / HOUR_IN_MILLIS, 2, past, brief);
        if (d < WEEK_IN_MILLIS && least < WEEK_IN_MILLIS) {
            TimeZone z = TimeZone.getDefault();
            long n = Math.abs(day(t, z) - day(now, z));
            return n < 2 ? words()[23 + (n == 0 ? 1 : past ? 0 : 2)] : some(n, 3, past, brief);
        }
        if (least >= WEEK_IN_MILLIS && d < WEEK_IN_MILLIS * 4) return some(d / WEEK_IN_MILLIS, 4, past, brief);
        return formatDateTime(null, t, flags);
    }
    public static CharSequence getRelativeTimeSpanString(Context c, long t) { return getRelativeTimeSpanString(c, t, false); }
    public static CharSequence getRelativeTimeSpanString(Context c, long t, boolean preposition) {
        long now = System.currentTimeMillis();
        TimeZone z = TimeZone.getDefault();
        if (day(t, z) == day(now, z)) return formatDateTime(c, t, FORMAT_SHOW_TIME);
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance();
        a.setTimeInMillis(t);
        b.setTimeInMillis(now);
        return formatDateTime(c, t, a.get(Calendar.YEAR) == b.get(Calendar.YEAR) ? FORMAT_SHOW_DATE | FORMAT_ABBREV_ALL : FORMAT_SHOW_DATE | FORMAT_SHOW_YEAR | FORMAT_NUMERIC_DATE);
    }
    public static CharSequence getRelativeDateTimeString(Context c, long t, long least, long most, int flags) {
        long now = System.currentTimeMillis(), d = Math.abs(now - t);
        most = Math.max(DAY_IN_MILLIS, Math.min(most, WEEK_IN_MILLIS));
        CharSequence day = d < most ? getRelativeTimeSpanString(t, now, least, flags) : getRelativeTimeSpanString(c, t, false);
        return day + ", " + formatDateTime(c, t, FORMAT_SHOW_TIME | flags & (FORMAT_12HOUR | FORMAT_24HOUR));
    }

    private static String skeleton(long from, long to, int f, TimeZone z) {
        Calendar a = Calendar.getInstance(z), b = Calendar.getInstance(z), now = Calendar.getInstance(z);
        a.setTimeInMillis(from);
        b.setTimeInMillis(to);
        if ((f & (FORMAT_SHOW_DATE | FORMAT_SHOW_TIME | FORMAT_SHOW_WEEKDAY)) == 0) f |= FORMAT_SHOW_DATE;
        boolean year = (f & FORMAT_SHOW_YEAR) != 0 || (f & FORMAT_NO_YEAR) == 0 && (a.get(Calendar.YEAR) != now.get(Calendar.YEAR) || b.get(Calendar.YEAR) != a.get(Calendar.YEAR));
        StringBuilder s = new StringBuilder();
        if ((f & (FORMAT_SHOW_DATE | FORMAT_NO_MONTH_DAY)) != 0) {
            if (year) s.append('y');
            s.append((f & FORMAT_NUMERIC_DATE) != 0 ? "M" : (f & (FORMAT_ABBREV_MONTH | FORMAT_ABBREV_ALL)) != 0 ? "MMM" : "MMMM");
            if ((f & FORMAT_NO_MONTH_DAY) == 0) s.append('d');
        }
        if ((f & FORMAT_SHOW_WEEKDAY) != 0) s.append((f & (FORMAT_ABBREV_WEEKDAY | FORMAT_ABBREV_ALL)) != 0 ? "EEE" : "EEEE");
        if ((f & FORMAT_SHOW_TIME) != 0) s.append((f & FORMAT_24HOUR) != 0 ? "H" : (f & FORMAT_12HOUR) != 0 ? "h" : "j").append((f & FORMAT_ABBREV_TIME) != 0 && a.get(Calendar.MINUTE) == 0 && b.get(Calendar.MINUTE) == 0 && !((f & FORMAT_24HOUR) != 0 || (f & FORMAT_12HOUR) == 0 && DateFormat.day24(Locale.getDefault())) ? "" : "m");
        return s.toString();
    }
    private static String show(long t, String skeleton, TimeZone z) { SimpleDateFormat f = new SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)); f.setTimeZone(z); return f.format(new Date(t)); }
    private static TimeZone zone(int flags, String zone) { return (flags & FORMAT_UTC) != 0 ? TimeZone.getTimeZone("UTC") : zone != null ? TimeZone.getTimeZone(zone) : TimeZone.getDefault(); }
    public static String formatDateTime(Context c, long t, int flags) { TimeZone z = zone(flags, null); return show(t, skeleton(t, t, flags, z), z); }
    public static String formatDateRange(Context c, long from, long to, int flags) { return range(from, to, flags, null); }
    public static java.util.Formatter formatDateRange(Context c, java.util.Formatter f, long from, long to, int flags) { return formatDateRange(c, f, from, to, flags, null); }
    public static java.util.Formatter formatDateRange(Context c, java.util.Formatter f, long from, long to, int flags, String zone) { return f.format("%s", range(from, to, flags, zone)); }
    private static String range(long from, long to, int flags, String zone) {
        TimeZone z = zone(flags, zone);
        String s = skeleton(from, to, flags, z);
        boolean time = (flags & FORMAT_SHOW_TIME) != 0;
        // A range up to midnight ends with the day before.
        if (!time && to > from && (to + z.getOffset(to)) % DAY_IN_MILLIS == 0) to--;
        String a = show(from, s, z);
        if (from == to || !time && day(from, z) == day(to, z)) return a;
        String b = show(to, day(from, z) == day(to, z) ? s.replaceAll("[yMdE]", "") : s, z);
        return a.equals(b) ? a : a + " – " + b;
    }
    @Deprecated public static String getDayOfWeekString(int day, int length) { String[] w = DateNames.of(Locale.getDefault()); String s = w[(length == LENGTH_LONG ? 49 : 56) + day - 1]; return length == LENGTH_SHORTEST ? s.substring(0, 1) : length == LENGTH_SHORTER ? s.substring(0, Math.min(2, s.length())) : s; }
    @Deprecated public static String getMonthString(int month, int length) { String[] w = DateNames.of(Locale.getDefault()); String s = w[(length == LENGTH_LONG ? 1 : 13) + month]; return length == LENGTH_SHORTEST ? s.substring(0, 1) : s; }
    @Deprecated public static String getAMPMString(int v) { return DateNames.of(Locale.getDefault())[63 + v]; }
}
