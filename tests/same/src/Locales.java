package same;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Locale;

/** Numbers and money in the languages of SigerOS and in some others. */
public class Locales {
    public static void run(Out o) throws Exception {
        String[] all = {"en-US", "en-GB", "id-ID", "ms-MY", "es-ES", "es-MX", "fr-FR", "fr-CA", "de-DE", "de-CH", "pt-BR", "pt-PT", "it-IT", "nl-NL", "ru-RU", "uk-UA", "pl-PL", "cs-CZ", "ro-RO", "hu-HU", "tr-TR", "sv-SE", "da-DK", "nb-NO", "fi-FI", "el-GR", "vi-VN", "ja-JP", "ko-KR", "zh-CN"};
        for (String s : all) {
            Locale l = Locale.forLanguageTag(s);
            o.p(s + " format", String.format(l, "%,.2f %,d %.1f %d %,d", 1234567.891, 9876543210L, -0.5, 1234, -1234));
            DecimalFormatSymbols y = DecimalFormatSymbols.getInstance(l);
            o.p(s + " marks", (int) y.getDecimalSeparator() + " " + (int) y.getGroupingSeparator());
            o.p(s + " number", NumberFormat.getInstance(l).format(1234567.8912) + " " + NumberFormat.getIntegerInstance(l).format(12345));
            o.p(s + " pattern", new DecimalFormat("#,##0.00", y).format(1234567.891) + " " + new DecimalFormat("0.###", y).format(0.25));
            o.p(s + " percent", NumberFormat.getPercentInstance(l).format(0.25));
            // Versions of Java do not agree about the money of these.
            if (!"id-ID ms-MY de-CH ro-RO".contains(s)) o.p(s + " money", NumberFormat.getCurrencyInstance(l).format(1234.5));
            o.p(s + " read", NumberFormat.getInstance(l).parse(String.format(l, "%.2f", 1234.25)));
        }
    }
}
