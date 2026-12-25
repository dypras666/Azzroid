package java.util;

import azz.Zones;
import azz.time.ZoneNames;
import libcore.util.ZoneInfo;

/** How far clocks are ahead of UTC, in some part of the world. */
public abstract class TimeZone implements java.io.Serializable, Cloneable {
    public static final int SHORT = 0, LONG = 1;
    private static TimeZone chosen, own;
    private String id;

    public abstract int getOffset(int era, int year, int month, int day, int dayOfWeek, int milliseconds);
    public abstract int getRawOffset();
    public abstract void setRawOffset(int ms);
    public abstract boolean useDaylightTime();
    public abstract boolean inDaylightTime(Date d);
    public int getOffset(long ms) { return inDaylightTime(new Date(ms)) ? getRawOffset() + getDSTSavings() : getRawOffset(); }
    /** Standard time at a moment and what summer time adds then, in the upper and the lower half. */
    public long azzOffsets(long ms) { int o = getOffset(ms), raw = getRawOffset(), summer = o == raw || !inDaylightTime(new Date(ms)) ? 0 : o - raw; return (long) (o - summer) << 32 | summer & 0xffffffffL; }
    public int getDSTSavings() { return useDaylightTime() ? 3600000 : 0; }
    public boolean observesDaylightTime() { return useDaylightTime() || inDaylightTime(new Date()); }
    public String getID() { return id; }
    public void setID(String s) { id = Objects.requireNonNull(s); }
    public final String getDisplayName() { return getDisplayName(false, LONG, Locale.getDefault()); }
    public final String getDisplayName(Locale l) { return getDisplayName(false, LONG, l); }
    public final String getDisplayName(boolean summer, int style) { return getDisplayName(summer, style, Locale.getDefault()); }
    public String getDisplayName(boolean summer, int style, Locale l) {
        if (style != SHORT && style != LONG) throw new IllegalArgumentException("Illegal style: " + style);
        String s = ZoneNames.of(getID(), summer, style == LONG, Objects.requireNonNull(l));
        return s != null ? s : ZoneNames.gmt(getRawOffset() + (summer ? getDSTSavings() : 0), true, true);
    }
    public boolean hasSameRules(TimeZone z) { return z != null && getRawOffset() == z.getRawOffset() && useDaylightTime() == z.useDaylightTime(); }
    public java.time.ZoneId toZoneId() { return java.time.ZoneId.of(id, java.time.ZoneId.SHORT_IDS); }
    @Override public Object clone() { try { return super.clone(); } catch (CloneNotSupportedException e) { throw new InternalError(e); } }

    /** The zone with this name, or a fixed one like GMT+07:00; GMT if the name says nothing. */
    public static synchronized TimeZone getTimeZone(String id) {
        TimeZone z = ZoneInfo.of(id);
        if (z == null) z = custom(id);
        return z != null ? z : ZoneInfo.of("GMT");
    }
    public static TimeZone getTimeZone(java.time.ZoneId z) {
        String id = z.getId();
        char c = id.charAt(0);
        return getTimeZone(c == '+' || c == '-' ? "GMT" + id : id.equals("Z") ? "UTC" : id);
    }
    /** GMT+h, GMT+hh, GMT+hmm, GMT+hhmm or GMT+h:mm. */
    private static TimeZone custom(String id) {
        int n = id.length();
        if (n < 5 || !id.startsWith("GMT")) return null;
        char sign = id.charAt(3);
        if (sign != '+' && sign != '-') return null;
        int at = 4, h = 0, m = 0;
        while (at < n && at < 6 && Character.isDigit(id.charAt(at))) h = h * 10 + id.charAt(at++) - '0';
        if (at == 4) return null;
        if (at < n) {
            // Of three digits only the first one is the hour.
            if (at == 6 && n == 7 && Character.isDigit(id.charAt(6))) { h /= 10; at = 5; }
            if (id.charAt(at) == ':') at++;
            if (n - at != 2 || !Character.isDigit(id.charAt(at)) || !Character.isDigit(id.charAt(at + 1))) return null;
            m = (id.charAt(at) - '0') * 10 + id.charAt(at + 1) - '0';
        }
        if (h > 23 || m > 59) return null;
        int ms = (h * 60 + m) * 60000;
        return new SimpleTimeZone(sign == '-' ? -ms : ms, "GMT" + sign + (char) ('0' + h / 10) + (char) ('0' + h % 10) + ':' + (char) ('0' + m / 10) + (char) ('0' + m % 10));
    }
    public static String[] getAvailableIDs() { return Zones.names(); }
    public static String[] getAvailableIDs(int raw) {
        ArrayList<String> l = new ArrayList<>();
        for (String s : Zones.names()) if (Zones.raw(Zones.find(s)) == raw) l.add(s);
        return l.toArray(new String[0]);
    }
    public static synchronized TimeZone getDefault() {
        if (chosen != null) return (TimeZone) chosen.clone();
        if (own == null) own = getTimeZone(Zones.own());
        return (TimeZone) own.clone();
    }
    /** For this app only. With null it is again the zone that the computer is in. */
    public static synchronized void setDefault(TimeZone z) { chosen = z == null ? null : (TimeZone) z.clone(); }
}
