package libcore.util;

import azz.Zones;
import java.util.Date;
import java.util.TimeZone;

/** A time zone of the IANA database. */
public final class ZoneInfo extends TimeZone {
    private final int zone;
    private int raw, shift;
    private ZoneInfo(String id, int zone) { this.zone = zone; raw = Zones.raw(zone); setID(id); }
    /** Null if there is no such zone. */
    public static ZoneInfo of(String id) { int n = Zones.find(id); return n < 0 ? null : new ZoneInfo(id, n); }
    @Override public int getOffset(long ms) { long o = Zones.at(zone, ms); return (int) (o >> 32) + (int) o + shift; }
    @Override public long azzOffsets(long ms) { long o = Zones.at(zone, ms); return shift == 0 ? o : o + ((long) shift << 32); }
    @Override public int getOffset(int era, int year, int month, int day, int dayOfWeek, int ms) { return getOffset(azz.time.Days.of(era == 0 ? 1 - year : year, month, day) * 86400000L + ms - raw); }
    @Override public int getRawOffset() { return raw; }
    @Override public void setRawOffset(int ms) { shift += ms - raw; raw = ms; }
    @Override public boolean inDaylightTime(Date d) { return (int) Zones.at(zone, d.getTime()) != 0; }
    @Override public boolean useDaylightTime() { return Zones.savings(zone) != 0; }
    @Override public int getDSTSavings() { return Zones.savings(zone); }
    /** The next change of the clocks after a moment, or Long.MAX_VALUE; and the last one up to it, or Long.MIN_VALUE. */
    public long next(long ms) { return Zones.next(zone, ms); }
    public long last(long ms) { return Zones.last(zone, ms); }
    @Override public boolean hasSameRules(TimeZone z) { return z instanceof ZoneInfo ? ((ZoneInfo) z).zone == zone && ((ZoneInfo) z).shift == shift || fixed(z) : z != null && fixed(z); }
    /** Neither changes its clocks these days, and both show the same time. */
    private boolean fixed(TimeZone z) { return !useDaylightTime() && !z.useDaylightTime() && raw == z.getRawOffset(); }
    @Override public boolean equals(Object o) { return o instanceof ZoneInfo && getID().equals(((ZoneInfo) o).getID()) && hasSameRules((ZoneInfo) o); }
    @Override public int hashCode() { return 31 * getID().hashCode() + raw; }
    @Override public String toString() { return getClass().getName() + "[id=\"" + getID() + "\",mRawOffset=" + raw + ",mUseDst=" + useDaylightTime() + ",mDstSavings=" + getDSTSavings() + "]"; }
}
