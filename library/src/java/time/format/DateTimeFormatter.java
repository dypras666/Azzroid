package java.time.format;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.ZoneId;
import java.time.temporal.TemporalAccessor;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public final class DateTimeFormatter {
    public static final DateTimeFormatter ISO_LOCAL_DATE = ofPattern("yyyy-MM-dd"), ISO_DATE = ISO_LOCAL_DATE, ISO_LOCAL_TIME = new DateTimeFormatter("", null), ISO_LOCAL_DATE_TIME = new DateTimeFormatter("T", null), ISO_DATE_TIME = ISO_LOCAL_DATE_TIME;
    private final String pattern;
    private final Locale locale;
    private DateTimeFormatter(String p, Locale l) { pattern = p; locale = l; }
    public static DateTimeFormatter ofPattern(String p) { return new DateTimeFormatter(p.replace('u', 'y'), null); }
    public static DateTimeFormatter ofPattern(String p, Locale l) { return new DateTimeFormatter(p.replace('u', 'y'), l); }
    public DateTimeFormatter withLocale(Locale l) { return new DateTimeFormatter(pattern, l); }
    public DateTimeFormatter withZone(ZoneId z) { return this; }
    private SimpleDateFormat maker(String p) { SimpleDateFormat f = locale == null ? new SimpleDateFormat(p) : new SimpleDateFormat(p, locale); f.setTimeZone(TimeZone.getTimeZone("UTC")); f.setLenient(false); return f; }
    public String format(TemporalAccessor t) {
        long ms = t.azzMillis();
        String p = pattern;
        if (p.equals("T")) p = "yyyy-MM-dd'T'HH:mm:ss"; else if (p.isEmpty()) p = "HH:mm:ss";
        return maker(p).format(new Date(ms));
    }
    /** Milliseconds in UTC of what a text says. */
    public long azzParse(CharSequence text) {
        String s = text.toString(), p = pattern;
        // The standard forms may leave out seconds and may have a fraction.
        if (p.equals("T") || p.isEmpty()) {
            int at = s.indexOf('T') + 1;
            String time = s.substring(at);
            p = (p.isEmpty() ? "" : "yyyy-MM-dd'T'") + (time.length() <= 5 ? "HH:mm" : "HH:mm:ss");
            int dot = s.indexOf('.');
            if (dot > 0) { try { return maker(p).parse(s.substring(0, dot)).getTime() + (long) (Double.parseDouble("0" + s.substring(dot)) * 1000); } catch (ParseException | NumberFormatException e) { throw bad(s); } }
        }
        try { Date d = maker(p).parse(s); if (!maker(p).format(d).equalsIgnoreCase(s)) throw bad(s); return d.getTime(); } catch (ParseException e) { throw bad(s); }
    }
    private static DateTimeParseException bad(String s) { return new DateTimeParseException("Text '" + s + "' could not be parsed at index 0", s, 0); }
}
