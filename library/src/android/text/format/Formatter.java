package android.text.format;

import android.content.Context;
import java.util.Locale;

public final class Formatter {
    public Formatter() { }
    private static final String[] UNITS = {"B", "kB", "MB", "GB", "TB", "PB"};
    private static String size(long bytes, boolean brief) {
        double v = Math.abs((double) bytes);
        int k = 0;
        // From 900 on the next unit is easier to read.
        while (v > 900 && k < 5) { v /= 1000; k++; }
        String s = String.format(Locale.getDefault(), k == 0 || v >= 100 ? "%.0f" : v < 1 ? "%.2f" : v < 10 ? brief ? "%.1f" : "%.2f" : brief ? "%.0f" : "%.2f", v);
        return (bytes < 0 ? "-" : "") + s + " " + UNITS[k];
    }
    public static String formatFileSize(Context c, long bytes) { return c == null ? "" : size(bytes, false); }
    public static String formatShortFileSize(Context c, long bytes) { return c == null ? "" : size(bytes, true); }
    @Deprecated public static String formatIpAddress(int a) { return (a & 255) + "." + (a >> 8 & 255) + "." + (a >> 16 & 255) + "." + (a >> 24 & 255); }
}
