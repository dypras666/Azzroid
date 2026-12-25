package azz.time;

import java.util.Locale;

/** What time zones are called. */
public final class ZoneNames {
    private ZoneNames() { }
    /** Zones, the name of standard time and of summer time, the short forms, and the language in which people use those ("" for all). */
    private static final String[] ALL = {
        "UTC Etc/UTC Etc/UCT Etc/Universal Etc/Zulu UCT Universal Zulu|Coordinated Universal Time||UTC||",
        "GMT Etc/GMT Etc/Greenwich Greenwich GMT0 Etc/GMT0 Africa/Abidjan Africa/Accra Atlantic/Reykjavik|Greenwich Mean Time||GMT||",
        "Europe/London Europe/Belfast GB|Greenwich Mean Time|British Summer Time|GMT|BST|en-GB",
        "Asia/Jakarta Asia/Pontianak|Western Indonesia Time||WIB||id",
        "Asia/Makassar Asia/Ujung_Pandang|Central Indonesia Time||WITA||id",
        "Asia/Jayapura|Eastern Indonesia Time||WIT||id",
        "Asia/Singapore Singapore|Singapore Standard Time||SGT||-", "Asia/Kuala_Lumpur Asia/Kuching|Malaysia Time||MYT||-", "Asia/Bangkok Asia/Ho_Chi_Minh Asia/Saigon Asia/Phnom_Penh Asia/Vientiane|Indochina Time||ICT||-", "Asia/Manila|Philippine Standard Time||PHT||-",
        "Asia/Shanghai PRC|China Standard Time||CST||-", "Asia/Hong_Kong Hongkong|Hong Kong Standard Time||HKT||-", "Asia/Tokyo Japan|Japan Standard Time||JST||ja", "Asia/Seoul ROK|Korean Standard Time||KST||-",
        "Asia/Kolkata Asia/Calcutta|India Standard Time||IST||hi", "Asia/Karachi|Pakistan Standard Time||PKT||-", "Asia/Dhaka|Bangladesh Standard Time||BST||-", "Asia/Dubai|Gulf Standard Time||GST||-", "Asia/Riyadh Asia/Kuwait Asia/Qatar Asia/Baghdad|Arabian Standard Time||AST||-",
        "Europe/Moscow W-SU|Moscow Standard Time||MSK||ru",
        "Europe/Berlin Europe/Paris Europe/Amsterdam Europe/Madrid Europe/Rome Europe/Vienna Europe/Zurich Europe/Brussels Europe/Stockholm Europe/Oslo Europe/Copenhagen Europe/Prague Europe/Budapest Europe/Warsaw CET MET|Central European Standard Time|Central European Summer Time|CET|CEST|de fr it es nl pl cs sv da nb hu",
        "Europe/Athens Europe/Helsinki Europe/Kiev Europe/Kyiv Europe/Bucharest Europe/Sofia EET Africa/Cairo|Eastern European Standard Time|Eastern European Summer Time|EET|EEST|el fi uk ro",
        "Europe/Lisbon WET|Western European Standard Time|Western European Summer Time|WET|WEST|pt",
        "America/New_York US/Eastern EST5EDT America/Detroit America/Toronto|Eastern Standard Time|Eastern Daylight Time|EST|EDT|en",
        "America/Chicago US/Central CST6CDT America/Winnipeg|Central Standard Time|Central Daylight Time|CST|CDT|en",
        "America/Denver US/Mountain MST7MDT America/Edmonton America/Boise|Mountain Standard Time|Mountain Daylight Time|MST|MDT|en", "America/Phoenix US/Arizona|Mountain Standard Time||MST||en",
        "America/Los_Angeles US/Pacific PST8PDT America/Vancouver|Pacific Standard Time|Pacific Daylight Time|PST|PDT|en",
        "America/Anchorage US/Alaska|Alaska Standard Time|Alaska Daylight Time|AKST|AKDT|en", "Pacific/Honolulu US/Hawaii|Hawaii-Aleutian Standard Time||HST||en",
        "America/Sao_Paulo|Brasilia Standard Time||BRT||-", "Australia/Sydney Australia/Melbourne Australia/Hobart|Australian Eastern Standard Time|Australian Eastern Daylight Time|AEST|AEDT|en-AU", "Australia/Brisbane|Australian Eastern Standard Time||AEST||en-AU", "Australia/Perth|Australian Western Standard Time||AWST||en-AU", "Pacific/Auckland NZ|New Zealand Standard Time|New Zealand Daylight Time|NZST|NZDT|en-NZ",
    };
    private static final String[] INDONESIAN = {"Asia/Jakarta", "Waktu Indonesia Barat", "Asia/Pontianak", "Waktu Indonesia Barat", "Asia/Makassar", "Waktu Indonesia Tengah", "Asia/Ujung_Pandang", "Waktu Indonesia Tengah", "Asia/Jayapura", "Waktu Indonesia Timur", "UTC", "Waktu Universal Terkoordinasi", "GMT", "Greenwich Mean Time"};

    /** Null if nobody in this language calls it by a name. */
    public static String of(String zone, boolean summer, boolean full, Locale l) {
        String language = l.getLanguage().equals("in") ? "id" : l.getLanguage();
        if (full && !summer && language.equals("id")) for (int i = 0; i < INDONESIAN.length; i += 2) if (INDONESIAN[i].equals(zone)) return INDONESIAN[i + 1];
        for (String s : ALL) {
            int n = s.indexOf('|');
            if (!(" " + s.substring(0, n) + " ").contains(" " + zone + " ")) continue;
            String[] p = s.split("\\|", -1);
            String name = p[(full ? 1 : 3) + (summer ? 1 : 0)];
            if (name.isEmpty()) return null;
            if (full || p[5].isEmpty()) return name;
            for (String k : p[5].split(" ")) if (k.equals(language) || k.equals(language + "-" + l.getCountry())) return name;
            return null;
        }
        return null;
    }
    /** The zone that a text at some place begins with, as {standard time, what summer time adds, length}, or null. */
    public static int[] read(String s, int at) {
        int best = 0;
        int[] found = null;
        for (String z : ALL) {
            String[] p = z.split("\\|", -1);
            for (int k = 1; k < 5; k++) {
                int n = p[k].length();
                if (n <= best || !s.regionMatches(true, at, p[k], 0, n)) continue;
                java.util.TimeZone t = java.util.TimeZone.getTimeZone(p[0].substring(0, (p[0] + " ").indexOf(' ')));
                best = n;
                found = new int[] {t.getRawOffset(), k % 2 == 0 ? t.getDSTSavings() : 0, n};
            }
        }
        return found;
    }
    /** GMT+07:00, +07:00 or +0700. */
    public static String gmt(int ms, boolean gmt, boolean colon) {
        int m = Math.abs(ms) / 60000;
        StringBuilder b = new StringBuilder(9);
        if (gmt) b.append("GMT");
        b.append(ms < 0 ? '-' : '+').append((char) ('0' + m / 600)).append((char) ('0' + m / 60 % 10));
        if (colon) b.append(':');
        return b.append((char) ('0' + m % 60 / 10)).append((char) ('0' + m % 10)).toString();
    }
}
