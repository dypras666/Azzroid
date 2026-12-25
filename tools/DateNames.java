import java.text.*;
import java.util.*;

/** Writes library/src/azz/time/DateNames.java from the locale data (CLDR) of this JDK:
 *  java tools/DateNames.java > library/src/azz/time/DateNames.java */
class DateNames {
    static final String[] TAGS = "en-US id-ID ms-MY es-ES fr-FR de-DE pt-BR it-IT nl-NL ru-RU uk-UA pl-PL cs-CZ ro-RO hu-HU tr-TR sv-SE da-DK nb-NO fi-FI el-GR vi-VN ja-JP ko-KR zh-CN hi-IN jv-ID su-ID".split(" ");
    static String clean(String s) { return s.replace('\u202f', ' ').replace('\u00a0', ' ').replace("\u200f", "").replace("\u200e", ""); }
    static String pattern(DateFormat f) { return clean(((SimpleDateFormat) f).toPattern()); }
    static void add(StringBuilder b, String... a) { for (String s : a) b.append(s == null ? "" : clean(s)).append('|'); }
    static String[] standalone(Locale l, String p) {
        String[] r = new String[12];
        for (int i = 0; i < 12; i++) r[i] = new SimpleDateFormat(p, l).format(new GregorianCalendar(2023, i, 15).getTime());
        return r;
    }
    public static void main(String[] args) throws Exception {
        System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8"));
        System.out.println("package azz.time;\n\nimport java.util.Locale;\n\n/** Words and patterns for dates, from CLDR. Written by tools/DateNames.java; do not edit. */\npublic final class DateNames {\n    private DateNames() { }");
        System.out.println("    /** For each language: 12 months, 12 short ones, the same 24 when they stand alone, 7 days from Sunday on, 7 short ones, AM, PM, BC, AD,\n     *  the patterns of a full, long, medium and short date, the same of a time, and how a date ({1}) and a time ({0}) go together in these forms. */\n    private static final String[] ALL = {");
        for (String tag : TAGS) {
            Locale l = Locale.forLanguageTag(tag);
            DateFormatSymbols s = DateFormatSymbols.getInstance(l);
            StringBuilder b = new StringBuilder();
            String[] m = Arrays.copyOf(s.getMonths(), 12), n = Arrays.copyOf(s.getShortMonths(), 12), ms = standalone(l, "LLLL"), ns = standalone(l, "LLL");
            add(b, m); add(b, n); add(b, ms); add(b, ns);
            add(b, Arrays.copyOfRange(s.getWeekdays(), 1, 8)); add(b, Arrays.copyOfRange(s.getShortWeekdays(), 1, 8)); add(b, s.getAmPmStrings()[0], s.getAmPmStrings()[1]); add(b, s.getEras());
            for (int k = 0; k < 4; k++) add(b, pattern(DateFormat.getDateInstance(k, l)));
            for (int k = 0; k < 4; k++) add(b, pattern(DateFormat.getTimeInstance(k, l)));
            for (int k = 0; k < 4; k++) add(b, pattern(DateFormat.getDateTimeInstance(k, DateFormat.SHORT, l)).replace(pattern(DateFormat.getDateInstance(k, l)), "{1}").replace(pattern(DateFormat.getTimeInstance(DateFormat.SHORT, l)), "{0}"));
            String t = b.toString();
            if (t.split("\\|", -1).length != 79) throw new Error(tag + " has " + t.split("\\|", -1).length + " parts");
            System.out.println("        \"" + l.getLanguage() + "|" + t.replace("\\", "\\\\").replace("\"", "\\\"") + "\",");
        }
        System.out.println("    };");
        System.out.println("    private static final java.util.HashMap<String, String[]> known = new java.util.HashMap<>();");
        System.out.println("    /** The words of a language, or the English ones; the first entry is the language. */\n    public static synchronized String[] of(Locale l) {\n        String c = l.getLanguage();\n        if (c.equals(\"in\")) c = \"id\"; else if (c.equals(\"no\")) c = \"nb\";\n        // Outside America, English has the day before the month, and am and pm in small letters.\n        String land = l.getCountry();\n        boolean other = c.equals(\"en\") && !land.isEmpty() && !\"US CA PH PR GU VI AS UM MH MP\".contains(land), day = other && \"GB IE BE NL DE AT CH SE DK FI IL SI\".contains(land);\n        if (other) c = day ? \"en 24\" : \"en 12\";\n        String[] a = known.get(c);\n        if (a != null) return a;\n        String of = ALL[0];\n        for (String s : ALL) if (s.startsWith(c + \"|\")) { of = s; break; }\n        a = of.split(\"\\\\|\", -1);\n        if (other) {\n            a[63] = \"am\"; a[64] = \"pm\"; a[67] = \"EEEE, d MMMM y\"; a[68] = \"d MMMM y\"; a[69] = \"d MMM y\"; a[70] = \"dd/MM/y\";\n            if (day) { a[71] = \"HH:mm:ss zzzz\"; a[72] = \"HH:mm:ss z\"; a[73] = \"HH:mm:ss\"; a[74] = \"HH:mm\"; }\n        }\n        known.put(c, a);\n        return a;\n    }");
        TreeMap<Integer, StringBuilder> weeks = new TreeMap<>();
        for (String c : Locale.getISOCountries()) { Calendar x = Calendar.getInstance(new Locale("en", c)); weeks.computeIfAbsent(x.getFirstDayOfWeek() * 10 + x.getMinimalDaysInFirstWeek(), k -> new StringBuilder(" ")).append(c).append(' '); }
        System.out.println("    /** Countries by the first day of the week (1 for Sunday) and by how many days the first week of a year needs. The others have Monday and 1. */\n    private static final String[] WEEKS = {");
        for (Map.Entry<Integer, StringBuilder> e : weeks.entrySet()) if (e.getKey() != 21) System.out.println("        \"" + e.getKey() + e.getValue() + "\",");
        System.out.println("    };");
        System.out.println("    /** The first day of the week times ten, plus the days that the first week needs. */\n    public static int week(Locale l) {\n        String c = l.getCountry();\n        if (c.isEmpty()) { String n = l.getLanguage(); c = n.equals(\"en\") ? \"US\" : n.equals(\"ja\") ? \"JP\" : n.equals(\"ko\") ? \"KR\" : n.equals(\"hi\") ? \"IN\" : n.equals(\"id\") || n.equals(\"in\") || n.equals(\"jv\") || n.equals(\"su\") ? \"ID\" : n.equals(\"da\") ? \"DK\" : n.equals(\"sv\") ? \"SE\" : n.equals(\"nb\") || n.equals(\"no\") ? \"NO\" : n.equals(\"cs\") ? \"CZ\" : n.equals(\"el\") ? \"GR\" : n.toUpperCase(Locale.ROOT); }\n        for (String s : WEEKS) if (s.contains(\" \" + c + \" \")) return (s.charAt(0) - '0') * 10 + s.charAt(1) - '0';\n        return 21;\n    }\n}");
    }
}
