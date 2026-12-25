package java.time;

import java.time.format.TextStyle;
import java.util.Locale;

public enum DayOfWeek {
    MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY;

    public int getValue() { return ordinal() + 1; }
    public static DayOfWeek of(int n) { return values()[n - 1]; }
    public DayOfWeek plus(long n) { return values()[(int) Math.floorMod(ordinal() + n, 7L)]; }
    public DayOfWeek minus(long n) { return plus(-n); }
    /** 1 January 2024 was a Monday. */
    public String getDisplayName(TextStyle s, Locale l) { return java.time.format.DateTimeFormatter.ofPattern(s == TextStyle.FULL ? "EEEE" : "EEE", l).format(LocalDate.of(2024, 1, 1 + ordinal())); }
}
