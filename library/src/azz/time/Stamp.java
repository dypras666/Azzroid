package azz.time;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** What `%t` and a letter mean in String.format. */
public final class Stamp {
    private Stamp() { }
    private static String pad(long v, int n) { StringBuilder s = new StringBuilder(Long.toString(v)); while (s.length() < n) s.insert(0, '0'); return s.toString(); }
    /** The text, or null if there is no such letter. */
    public static String of(char c, Object o, Locale l) {
        Calendar k;
        if (o instanceof Calendar) k = (Calendar) o;
        else if (o instanceof Date) { k = Calendar.getInstance(); k.setTime((Date) o); }
        else if (o instanceof Long) { k = Calendar.getInstance(); k.setTimeInMillis((Long) o); }
        else throw new java.util.IllegalFormatConversionException(c, o.getClass());
        if (l == null) l = Locale.US;
        return of(c, k, l);
    }
    private static String all(String letters, Calendar k, Locale l) { StringBuilder b = new StringBuilder(); for (char c : letters.toCharArray()) b.append(Character.isLetter(c) ? of(c, k, l) : String.valueOf(c)); return b.toString(); }
    private static String of(char c, Calendar k, Locale l) {
        String[] w = DateNames.of(l);
        switch (c) {
            case 'H': return pad(k.get(Calendar.HOUR_OF_DAY), 2);
            case 'k': return pad(k.get(Calendar.HOUR_OF_DAY), 1);
            case 'I': return pad((k.get(Calendar.HOUR) + 11) % 12 + 1, 2);
            case 'l': return pad((k.get(Calendar.HOUR) + 11) % 12 + 1, 1);
            case 'M': return pad(k.get(Calendar.MINUTE), 2);
            case 'S': return pad(k.get(Calendar.SECOND), 2);
            case 'L': return pad(k.get(Calendar.MILLISECOND), 3);
            case 'N': return pad(k.get(Calendar.MILLISECOND) * 1000000L, 9);
            case 'p': return w[63 + k.get(Calendar.AM_PM)].toLowerCase(l);
            case 'z': return ZoneNames.gmt(k.get(Calendar.ZONE_OFFSET) + k.get(Calendar.DST_OFFSET), false, false);
            case 'Z': return k.getTimeZone().getDisplayName(k.get(Calendar.DST_OFFSET) != 0, java.util.TimeZone.SHORT, l);
            case 's': return Long.toString(Math.floorDiv(k.getTimeInMillis(), 1000L));
            case 'Q': return Long.toString(k.getTimeInMillis());
            case 'B': return w[1 + k.get(Calendar.MONTH)];
            case 'b': case 'h': return w[13 + k.get(Calendar.MONTH)];
            case 'A': return w[48 + k.get(Calendar.DAY_OF_WEEK)];
            case 'a': return w[55 + k.get(Calendar.DAY_OF_WEEK)];
            case 'C': return pad(k.get(Calendar.YEAR) / 100, 2);
            case 'Y': return pad(k.get(Calendar.YEAR), 4);
            case 'y': return pad(k.get(Calendar.YEAR) % 100, 2);
            case 'j': return pad(k.get(Calendar.DAY_OF_YEAR), 3);
            case 'm': return pad(k.get(Calendar.MONTH) + 1, 2);
            case 'd': return pad(k.get(Calendar.DATE), 2);
            case 'e': return pad(k.get(Calendar.DATE), 1);
            case 'R': return all("H:M", k, l);
            case 'T': return all("H:M:S", k, l);
            case 'r': return all("I:M:S ", k, l) + of('p', k, l).toUpperCase(l);
            case 'D': return all("m/d/y", k, l);
            case 'F': return all("Y-m-d", k, l);
            case 'c': return all("a b d H:M:S Z Y", k, l);
            default: throw new java.util.UnknownFormatConversionException("t" + c);
        }
    }
}
