package same;

import java.text.*;
import java.util.*;

/** Calendars, time zones and dates as text. Many random ones are put together into one number each. */
class Dates {
    static final String[] ZONES = {"UTC", "Asia/Jakarta", "America/New_York", "Europe/London", "Australia/Sydney", "America/Los_Angeles", "Asia/Tokyo", "Asia/Kolkata", "America/Sao_Paulo", "Europe/Berlin", "Asia/Makassar", "Asia/Jayapura"};
    static long mix(long h, long v) { return (h ^ v) * 0x100000001b3L + (v >>> 7); }
    static String all(Calendar c) { StringBuilder b = new StringBuilder(); for (int i = 0; i < Calendar.FIELD_COUNT; i++) b.append(c.get(i)).append(i == 16 ? "" : " "); return b.toString(); }
    static long sum(Calendar c) { long h = c.getTimeInMillis(); for (int i = 0; i < Calendar.FIELD_COUNT; i++) h = mix(h, c.get(i)); return h; }
    static SimpleDateFormat f(String p, String zone) { SimpleDateFormat f = new SimpleDateFormat(p, Locale.US); f.setTimeZone(TimeZone.getTimeZone(zone)); return f; }

    static void run(Out o) throws Exception {
        // what a moment looks like in many places
        for (String z : ZONES) {
            Random r = new Random(z.hashCode());
            long h = 0;
            Calendar c = Calendar.getInstance(TimeZone.getTimeZone(z), Locale.US);
            for (int i = 0; i < 300; i++) { c.setTimeInMillis((long) (r.nextDouble() * 4e12) - 1000000000000L); h = mix(h, sum(c)); }
            o.p("fields " + z, h);
            c.setTimeInMillis(1711853999000L); o.p("a moment", all(c));
        }
        // and back, also from numbers that are far too large or too small
        for (String z : ZONES) {
            Random r = new Random(z.hashCode() + 1);
            long h = 0;
            for (int i = 0; i < 200; i++) {
                Calendar c = new GregorianCalendar(TimeZone.getTimeZone(z), Locale.US);
                c.clear();
                c.set(1970 + r.nextInt(80), r.nextInt(40) - 14, r.nextInt(90) - 30, r.nextInt(60) - 20, r.nextInt(200) - 70, r.nextInt(200) - 70);
                h = mix(h, sum(c));
            }
            o.p("set " + z, h);
        }
        // which of the fields that were set counts
        int[] days = {Calendar.DAY_OF_MONTH, Calendar.DAY_OF_YEAR, Calendar.DAY_OF_WEEK, Calendar.WEEK_OF_YEAR, Calendar.WEEK_OF_MONTH, Calendar.DAY_OF_WEEK_IN_MONTH, Calendar.MONTH, Calendar.YEAR, Calendar.HOUR, Calendar.HOUR_OF_DAY, Calendar.AM_PM, Calendar.MINUTE};
        int[] most = {31, 365, 7, 52, 5, 4, 11, 0, 11, 23, 1, 59};
        for (int start = 1; start <= 2; start++) for (int least = 1; least <= 4; least += 3) {
            Random r = new Random(start * 10 + least);
            long h = 0;
            for (int i = 0; i < 400; i++) {
                Calendar c = new GregorianCalendar(TimeZone.getTimeZone("Asia/Jakarta"), Locale.US);
                c.setFirstDayOfWeek(start); c.setMinimalDaysInFirstWeek(least);
                if (i % 3 == 0) c.clear(); else c.setTimeInMillis(1700000000000L + i * 86400000L * 17);
                int n = 1 + r.nextInt(4);
                for (int k = 0; k < n; k++) { int w = r.nextInt(days.length); c.set(days[w], days[w] == Calendar.YEAR ? 1990 + r.nextInt(50) : r.nextInt(most[w] + 1)); if (r.nextInt(4) == 0) c.get(Calendar.YEAR); }
                h = mix(h, sum(c));
            }
            o.p("which " + start + least, h);
        }
        // adding, rolling and the largest values
        for (String z : ZONES) {
            Random r = new Random(z.hashCode() + 2);
            long h = 0, g = 0, m = 0;
            for (int i = 0; i < 300; i++) {
                Calendar c = new GregorianCalendar(TimeZone.getTimeZone(z), Locale.US);
                c.setTimeInMillis((long) (r.nextDouble() * 3e12));
                int f = r.nextInt(15), n = r.nextInt(60) - 30;
                Calendar d = (Calendar) c.clone();
                if (f != Calendar.ERA || z.equals("UTC")) { c.add(f, n); h = mix(h, sum(c)); }
                if (f != Calendar.ERA) { d.roll(f, n % 11); g = mix(g, sum(d)); }
                for (int k : new int[] {Calendar.DATE, Calendar.DAY_OF_YEAR, Calendar.WEEK_OF_YEAR, Calendar.WEEK_OF_MONTH, Calendar.DAY_OF_WEEK_IN_MONTH, Calendar.MONTH, Calendar.HOUR}) m = mix(m, d.getActualMaximum(k) * 100 + d.getActualMinimum(k));
            }
            o.p("add " + z, h); o.p("roll " + z, g); o.p("most " + z, m);
        }
        Calendar c = new GregorianCalendar(2024, Calendar.JANUARY, 31); c.add(Calendar.MONTH, 1); o.p("end of a month", c.get(Calendar.DATE) + "/" + c.get(Calendar.MONTH)); c.add(Calendar.MONTH, 1); o.p("and on", c.get(Calendar.DATE));
        c = new GregorianCalendar(2024, Calendar.JANUARY, 31); c.set(Calendar.MONTH, Calendar.FEBRUARY); o.p("set only the month", f("yyyy-MM-dd", "UTC").format(c.getTime()));
        c = new GregorianCalendar(2024, Calendar.JANUARY, 31); c.set(Calendar.MONTH, Calendar.FEBRUARY); c.set(Calendar.DATE, 3); o.p("then the day", f("yyyy-MM-dd", "UTC").format(c.getTime()));
        c = new GregorianCalendar(2023, 0, 1); c.setTimeZone(TimeZone.getTimeZone("Asia/Tokyo")); o.p("zone after fields", c.getTimeInMillis());
        c = new GregorianCalendar(1582, Calendar.OCTOBER, 4); c.add(Calendar.DATE, 1); o.p("1582", all(c)); c.add(Calendar.DATE, -400); o.p("before", all(c)); c = new GregorianCalendar(-5, 2, 3); o.p("long ago", all(c)); o.p("leap", new GregorianCalendar().isLeapYear(1500) + "" + new GregorianCalendar().isLeapYear(1900) + new GregorianCalendar().isLeapYear(2000));
        c = new GregorianCalendar(2024, 11, 30); c.setFirstDayOfWeek(Calendar.MONDAY); c.setMinimalDaysInFirstWeek(4); o.p("week year", c.getWeekYear() + " " + c.get(Calendar.WEEK_OF_YEAR) + " " + c.getWeeksInWeekYear()); c.setWeekDate(2020, 53, Calendar.FRIDAY); o.p("week date", f("yyyy-MM-dd", "UTC").format(c.getTime()));
        Calendar strict = new GregorianCalendar(2023, 1, 1); strict.setLenient(false); strict.set(Calendar.DATE, 30); o.t("strict", strict::getTime); strict = new GregorianCalendar(2023, 1, 1); strict.setLenient(false); strict.set(Calendar.MONTH, 12); o.t("strict month", strict::getTime);
        c = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US); c.setTimeInMillis(0); Calendar d = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US); d.setTimeInMillis(1); o.p("compare", c.compareTo(d) + "" + c.before(d) + c.after(d) + c.equals(d) + c.equals(c.clone()) + c.isSet(Calendar.YEAR)); c.clear(Calendar.YEAR); o.p("cleared", c.isSet(Calendar.YEAR) + "" + c.isSet(Calendar.MONTH) + c.getTimeInMillis());
        c.setTimeInMillis(1700000000000L); o.p("names", c.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US) + c.getDisplayName(Calendar.MONTH, Calendar.SHORT, Locale.US) + c.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.LONG, Locale.US) + c.getDisplayName(Calendar.AM_PM, Calendar.SHORT, Locale.US) + c.getDisplayName(Calendar.YEAR, Calendar.LONG, Locale.US) + c.getDisplayName(Calendar.ERA, Calendar.SHORT, Locale.US)); o.p("all names", new TreeMap<>(c.getDisplayNames(Calendar.DAY_OF_WEEK, Calendar.LONG, Locale.US)) + "" + new TreeMap<>(c.getDisplayNames(Calendar.MONTH, Calendar.ALL_STYLES, new Locale("id", "ID"))));
        o.p("first days", Calendar.getInstance(Locale.US).getFirstDayOfWeek() + "" + Calendar.getInstance(Locale.GERMANY).getFirstDayOfWeek() + Calendar.getInstance(Locale.GERMANY).getMinimalDaysInFirstWeek() + Calendar.getInstance(new Locale("id", "ID")).getFirstDayOfWeek() + Calendar.getInstance(new Locale("ar", "EG")).getFirstDayOfWeek());
        o.p("builder", new Calendar.Builder().setDate(2024, 1, 29).setTimeOfDay(23, 59, 58, 7).setTimeZone(TimeZone.getTimeZone("Asia/Jakarta")).build().getTimeInMillis() + " " + new Calendar.Builder().setInstant(5).build().getTimeInMillis() + " " + new Calendar.Builder().setTimeZone(TimeZone.getTimeZone("UTC")).setCalendarType("iso8601").setWeekDate(2024, 1, Calendar.MONDAY).build().getTimeInMillis());
        c = new GregorianCalendar(TimeZone.getTimeZone("America/New_York"), Locale.US); c.clear(); c.set(2024, 2, 10, 2, 30, 0); o.p("an hour left out", all(c)); c.clear(); c.set(2024, 10, 3, 1, 30, 0); o.p("an hour twice", all(c)); c.add(Calendar.HOUR, -1); o.p("the first of them", all(c)); c.add(Calendar.DATE, 1); o.p("a day more", all(c));
        c.clear(); c.set(2024, 5, 1, 12, 0, 0); c.set(Calendar.ZONE_OFFSET, 3600000); c.set(Calendar.DST_OFFSET, 0); o.p("own offset", c.getTimeInMillis() + " " + c.get(Calendar.HOUR_OF_DAY) + " " + c.get(Calendar.ZONE_OFFSET));

        // zones
        for (String z : new String[] {"GMT+7", "GMT+07:00", "GMT-0330", "GMT+930", "GMT+24:00", "GMT+7:5", "Nowhere/City", "GMT", "UTC", "GMT+00:00", "gmt+7", "America/New_York", "Asia/Jakarta"}) { TimeZone t = TimeZone.getTimeZone(z); o.p("zone " + z, t.getID() + " " + t.getRawOffset() + " " + t.useDaylightTime() + " " + t.getDSTSavings() + " " + t.getOffset(1720000000000L) + " " + t.inDaylightTime(new Date(1720000000000L)) + " " + t.getOffset(-1000000000000L)); }
        o.p("zone names", TimeZone.getTimeZone("America/New_York").getDisplayName(true, TimeZone.SHORT, Locale.US) + " " + TimeZone.getTimeZone("America/New_York").getDisplayName(false, TimeZone.LONG, Locale.US) + " " + TimeZone.getTimeZone("Asia/Jakarta").getDisplayName(false, TimeZone.LONG, Locale.US) + " " + TimeZone.getTimeZone("UTC").getDisplayName(false, TimeZone.SHORT, Locale.US) + " " + TimeZone.getTimeZone("GMT+3").getDisplayName(false, TimeZone.SHORT, Locale.US));
        o.p("rules", TimeZone.getTimeZone("Asia/Jakarta").hasSameRules(TimeZone.getTimeZone("America/New_York")) + "" + TimeZone.getTimeZone("UTC").hasSameRules(TimeZone.getTimeZone("GMT")) + TimeZone.getTimeZone("UTC").equals(TimeZone.getTimeZone("UTC")) + TimeZone.getTimeZone("UTC").equals(TimeZone.getTimeZone("GMT")) + (TimeZone.getAvailableIDs().length > 400) + Arrays.asList(TimeZone.getAvailableIDs(25200000)).contains("Asia/Jakarta"));
        o.p("by fields", TimeZone.getTimeZone("America/New_York").getOffset(GregorianCalendar.AD, 2024, 6, 1, Calendar.MONDAY, 0) + " " + TimeZone.getTimeZone("America/New_York").getOffset(GregorianCalendar.AD, 2024, 0, 1, Calendar.MONDAY, 0));
        SimpleTimeZone[] own = {new SimpleTimeZone(-28800000, "a", Calendar.APRIL, 1, -Calendar.SUNDAY, 7200000, Calendar.OCTOBER, -1, Calendar.SUNDAY, 7200000, 3600000), new SimpleTimeZone(3600000, "b", Calendar.MARCH, -1, Calendar.SUNDAY, 3600000, SimpleTimeZone.UTC_TIME, Calendar.OCTOBER, -1, Calendar.SUNDAY, 3600000, SimpleTimeZone.UTC_TIME, 3600000), new SimpleTimeZone(36000000, "c", Calendar.OCTOBER, 1, Calendar.SUNDAY, 7200000, SimpleTimeZone.STANDARD_TIME, Calendar.APRIL, -20, -Calendar.SUNDAY, 7200000, SimpleTimeZone.STANDARD_TIME, 1800000), new SimpleTimeZone(0, "d", 2, 15, 0, 0, 8, 15, 0, 0)};
        for (SimpleTimeZone z : own) { Random r = new Random(5); long h = 0; for (int i = 0; i < 1500; i++) { long t = (long) (r.nextDouble() * 2.5e12); h = mix(h, z.getOffset(t)); } o.p("own zone " + z.getID(), h + " " + z.getOffset(GregorianCalendar.AD, 2024, 6, 1, Calendar.MONDAY, 5)); }
        TimeZone before = TimeZone.getDefault(); TimeZone.setDefault(TimeZone.getTimeZone("America/New_York")); o.p("default", new Date(0) + " " + new Date(100, 1, 2, 3, 4, 5).getTime() + " " + new Date(0).getHours() + " " + new Date(0).getTimezoneOffset()); TimeZone.setDefault(before);

        // text
        Date t = new Date(1700000000123L);
        for (String p : new String[] {"yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSZ", "EEE, dd MMM yyyy HH:mm:ss 'GMT'", "EEEE, dd-MMM-yy HH:mm:ss", "EEE MMM d HH:mm:ss yyyy", "h:mm a", "hh 'o''clock' a", "K:mm k:mm", "D F w W u", "yy yyy yyyyy y", "M MM MMM MMMM", "G", "YYYY-'W'ww-u", "X XX XXX", "''yyyy''", "dd.MM.yyyy", "S SSS".substring(2), "E EE EEE EEEE", "L LL LLLL", "Z"})
            for (String z : new String[] {"UTC", "Asia/Jakarta", "America/New_York"}) o.p(p + " " + z, f(p, z).format(t));
        for (String l : new String[] {"id-ID", "de-DE", "fr-FR", "es-ES", "ms-MY", "en-GB", "ja-JP", "ru-RU"}) { SimpleDateFormat x = new SimpleDateFormat("EEEE d MMMM yyyy, EEE d MMM; LLLL a", Locale.forLanguageTag(l)); x.setTimeZone(TimeZone.getTimeZone("UTC")); o.p(l, x.format(t).replace('\u202f', ' ').replace('\u00a0', ' ')); }
        for (int s = 0; s < 4; s++) for (String l : new String[] {"en-US", "id-ID", "de-DE"}) o.p("style " + s + l, (((SimpleDateFormat) DateFormat.getDateInstance(s, Locale.forLanguageTag(l))).toPattern() + " | " + ((SimpleDateFormat) DateFormat.getTimeInstance(s, Locale.forLanguageTag(l))).toPattern() + " | " + ((SimpleDateFormat) DateFormat.getDateTimeInstance(s, 3, Locale.forLanguageTag(l))).toPattern()).replace('\u202f', ' '));
        String[][] read = {
            {"EEE, dd MMM yyyy HH:mm:ss 'GMT'", "Tue, 14 Nov 2023 22:13:20 GMT"}, {"EEE, dd MMM yyyy HH:mm:ss zzz", "Tue, 14 Nov 2023 22:13:20 GMT"}, {"EEEE, dd-MMM-yy HH:mm:ss zzz", "Tuesday, 14-Nov-23 22:13:20 GMT"}, {"EEE MMM d HH:mm:ss yyyy", "Tue Nov 14 22:13:20 2023"}, {"EEE MMM d HH:mm:ss yyyy", "Tue Nov  4 22:13:20 2023"},
            {"EEE, dd-MMM-yyyy HH:mm:ss z", "Tue, 14-Nov-2023 22:13:20 PST"}, {"EEE dd MMM yyyy HH:mm:ss z", "Tue 14 Nov 2023 22:13:20 EDT"}, {"yyyy-MM-dd'T'HH:mm:ssX", "2023-11-14T22:13:20+07"}, {"yyyy-MM-dd'T'HH:mm:ssXXX", "2023-11-14T22:13:20+07:00"}, {"yyyy-MM-dd'T'HH:mm:ssXXX", "2023-11-14T22:13:20Z"}, {"yyyy-MM-dd'T'HH:mm:ssXX", "2023-11-14T22:13:20+0700"}, {"yyyy-MM-dd'T'HH:mm:ssZ", "2023-11-14T22:13:20-0330"},
            {"yyyyMMdd", "20231114"}, {"yyyyMMddHHmmss", "20231114221320"}, {"yyyyMMdd", "2023-11-14"}, {"yyyy-MM-dd", "2023-1-4"}, {"yyyy-MM-dd", "2023-13-45"}, {"yyyy-MM-dd", "2023/11/14"}, {"yyyy-MM-dd", "2023-11-14 and more"}, {"yyyy-MM-dd", ""}, {"yyyy-MM-dd", "today"}, {"yyyy-MM-dd HH:mm", "2023-11-14"}, {"dd/MM/yy", "14/11/23"}, {"dd/MM/yy", "14/11/2023"}, {"dd/MM/yy", "14/11/75"}, {"dd/MM/yyyy", "14/11/23"}, {"d MMMM yyyy", "14 november 2023"}, {"d MMM yyyy", "14 November 2023"}, {"d MMMM yyyy", "14 Nov 2023"},
            {"h:mm a", "10:13 pm"}, {"h:mm a", "12:13 AM"}, {"hh:mm a", "13:00 PM"}, {"HH:mm", "24:00"}, {"kk:mm", "24:30"}, {"KK:mm a", "0:30 PM"}, {"D yyyy", "300 2023"}, {"w yyyy EEE", "46 2023 Tue"}, {"YYYY ww u", "2023 46 2"}, {"yyyy G", "44 BC"}, {"z", "GMT+07:00"}, {"z", "GMT+7"}, {"z", "+0700"}, {"Z", "GMT"}, {"X", "0700"}, {"z", "WIB"}, {"z", "nothing"}, {"yyyy  MM", "2023 11"}, {"yyyy MM", "2023   11"}, {"yyyy-MM", "-5-03"},
        };
        for (String[] a : read) for (int strict2 = 0; strict2 < 2; strict2++) {
            SimpleDateFormat x = f(a[0], "Asia/Tokyo"); x.setLenient(strict2 == 0); x.set2DigitYearStart(new Date(-800000000000L));
            ParsePosition p = new ParsePosition(0); Date got = x.parse(a[1], p);
            o.p("read " + a[0] + " | " + a[1], (got == null ? "null" : "" + got.getTime()) + " " + p.getIndex() + " " + p.getErrorIndex());
        }
        o.t("exception", () -> f("yyyy-MM-dd", "UTC").parse("nonsense"));
        for (String p : new String[] {"yyyy-bb".replace('b', 'j'), "'open", "XXXX", "qq"}) o.t("bad pattern " + p, () -> new SimpleDateFormat(p));
        for (String p : new String[] {"yyyy-MM-dd HH:mm:ss Z", "EEE, d MMM yyyy h:mm:ss a Z", "yyyyMMddHHmmss", "MMMM d, yyyy 'at' HH:mm:ss XXX", "D yyyy HH:mm:ss", "YYYY w u HH mm ss"}) for (String z : new String[] {"UTC", "America/New_York", "Asia/Jakarta"}) {
            SimpleDateFormat x = f(p, z); Random r = new Random(p.hashCode()); int same = 0; long h = 0;
            for (int i = 0; i < 60; i++) { Date a = new Date((long) (r.nextDouble() * 3e12) / 1000 * 1000); String s = x.format(a); Date b = x.parse(s); if (b.equals(a)) same++; h = mix(h, s.hashCode()); h = mix(h, b.getTime()); }
            o.p("round trip " + p + " " + z, same + " " + h);
        }
        FieldPosition at = new FieldPosition(DateFormat.MONTH_FIELD); StringBuffer b = new StringBuffer("On "); f("dd MMMM yyyy", "UTC").format(t, b, at); o.p("field", b + " " + at.getBeginIndex() + " " + at.getEndIndex());
        SimpleDateFormat one = f("yyyy", "UTC"), two = (SimpleDateFormat) one.clone(); two.applyPattern("MM"); two.setTimeZone(TimeZone.getTimeZone("Asia/Tokyo")); o.p("clone", one.toPattern() + two.toPattern() + one.getTimeZone().getID() + one.equals(two) + one.equals(one.clone()));
        o.p("object", ((Format) f("yyyy", "UTC")).format(t) + f("yyyy", "UTC").format((Object) 0L)); o.e("not a date", () -> f("yyyy", "UTC").format("x")); o.p("symbols", Arrays.toString(new DateFormatSymbols(Locale.US).getShortMonths()) + Arrays.toString(new DateFormatSymbols(Locale.US).getWeekdays()) + new DateFormatSymbols(Locale.US).getMonths().length);

        // Date
        Date e = new Date(0); o.p("date", e + " " + e.toGMTString() + " " + e.hashCode() + new Date(-1).hashCode() + e.compareTo(t) + e.before(t) + e.equals(new Date(0)) + new Date(123, 1, 29).getTime() + " " + Date.UTC(99, 11, 31, 23, 59, 59)); e.setMonth(5); e.setDate(31); e.setHours(25); o.p("set", e.getTime() + " " + e.getDay() + e.getMonth() + e.getYear());
        o.e("no date", () -> Date.parse("nonsense")); o.e("not this one", () -> Date.parse("2023-11-14"));
        for (String s : new String[] {"Tue, 14 Nov 2023 22:13:20 GMT", "Nov 14, 2023", "14 November 2023 10:13 pm", "11/14/2023 22:13", "Tue Nov 14 22:13:20 UTC 2023", "Sat, 12 Aug 1995 13:30:00 GMT+0430", "14 Nov 2023 22:13:20 EST", "Aug 5 (a comment) 1999 3:04:05"}) o.p("Date.parse " + s, Date.parse(s));
        c = new GregorianCalendar(TimeZone.getTimeZone("America/New_York"), Locale.US); c.setTimeInMillis(1700000000123L);
        for (char k : "HIklMSLNpzZsQBbhAaCYyjmdeRTrDFc".toCharArray()) o.p("%t" + k, String.format(Locale.US, "%1$t" + k + " %1$T" + k, c) + " " + String.format(Locale.US, "%t" + k, 0L));
        o.t("%tq", () -> String.format("%tq", new Date())); o.t("%t", () -> String.format("%t", new Date())); o.t("%tY of text", () -> String.format("%tY", "x")); o.p("%tY in a sentence", String.format(Locale.US, "On %1$tA the %1$te. of %1$tB at %1$tR, %2$s", c, "done"));
    }
}
