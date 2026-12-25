package java.time;

import java.time.format.TextStyle;
import java.util.Locale;

public enum Month {
    JANUARY, FEBRUARY, MARCH, APRIL, MAY, JUNE, JULY, AUGUST, SEPTEMBER, OCTOBER, NOVEMBER, DECEMBER;

    public int getValue() { return ordinal() + 1; }
    public static Month of(int n) { return values()[n - 1]; }
    public Month plus(long n) { return values()[(int) Math.floorMod(ordinal() + n, 12L)]; }
    public int length(boolean leap) { return this == FEBRUARY ? leap ? 29 : 28 : this == APRIL || this == JUNE || this == SEPTEMBER || this == NOVEMBER ? 30 : 31; }
    public String getDisplayName(TextStyle s, Locale l) { return java.time.format.DateTimeFormatter.ofPattern(s == TextStyle.FULL ? "MMMM" : "MMM", l).format(LocalDate.of(2024, ordinal() + 1, 1)); }
}
