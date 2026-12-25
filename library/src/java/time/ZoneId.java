package java.time;

import java.util.Map;
import java.util.TimeZone;

public class ZoneId {
    public static final Map<String, String> SHORT_IDS = Map.ofEntries(Map.entry("ACT", "Australia/Darwin"), Map.entry("AET", "Australia/Sydney"), Map.entry("AGT", "America/Argentina/Buenos_Aires"), Map.entry("ART", "Africa/Cairo"), Map.entry("AST", "America/Anchorage"), Map.entry("BET", "America/Sao_Paulo"), Map.entry("BST", "Asia/Dhaka"), Map.entry("CAT", "Africa/Harare"), Map.entry("CNT", "America/St_Johns"), Map.entry("CST", "America/Chicago"), Map.entry("CTT", "Asia/Shanghai"), Map.entry("EAT", "Africa/Addis_Ababa"), Map.entry("ECT", "Europe/Paris"), Map.entry("IET", "America/Indiana/Indianapolis"), Map.entry("IST", "Asia/Kolkata"), Map.entry("JST", "Asia/Tokyo"), Map.entry("MIT", "Pacific/Apia"), Map.entry("NET", "Asia/Yerevan"), Map.entry("NST", "Pacific/Auckland"), Map.entry("PLT", "Asia/Karachi"), Map.entry("PNT", "America/Phoenix"), Map.entry("PRT", "America/Puerto_Rico"), Map.entry("PST", "America/Los_Angeles"), Map.entry("SST", "Pacific/Guadalcanal"), Map.entry("VST", "Asia/Ho_Chi_Minh"), Map.entry("EST", "-05:00"), Map.entry("MST", "-07:00"), Map.entry("HST", "-10:00"));
    final TimeZone zone;
    ZoneId(TimeZone z) { zone = z; }
    public static ZoneId systemDefault() { return new ZoneId(TimeZone.getDefault()); }
    public static ZoneId of(String id) { return id.equals("Z") ? ZoneOffset.UTC : new ZoneId(TimeZone.getTimeZone(id)); }
    public static ZoneId of(String id, Map<String, String> others) { return of(others.getOrDefault(id, id)); }
    public String getId() { return zone.getID(); }
    public String toString() { return getId(); }
    long offset(long utc) { return zone.getOffset(utc); }
    /** The moment at which clocks in this zone show a local time. */
    long utc(long local) { long g = local - offset(local); return local - offset(g); }
}
