import java.io.*;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.*;
import java.util.function.IntPredicate;
import java.util.regex.*;

/**
 * Writes what the JDK knows about characters into the tables that src/rt/unicode.rs reads:
 * {@code java --add-opens java.base/java.lang=ALL-UNNAMED tools/Unicode.java assets/unicode.bin}.
 * Each part begins with its length in two bytes; numbers are in groups of seven bits, the low ones first.
 */
public class Unicode {
    static final int END = 0x110000;
    static ByteArrayOutputStream all = new ByteArrayOutputStream(), part = new ByteArrayOutputStream();

    static void num(int n) { while (n > 127) { part.write(n & 127 | 128); n >>= 7; } part.write(n); }

    static void done(String what) {
        System.out.println(what + ": " + part.size() + " bytes");
        all.write(part.size() >> 8); all.write(part.size()); all.writeBytes(part.toByteArray()); part.reset();
    }

    /** The characters of a property: how many are left out, how many are in, and so on. */
    static void ranges(String what, IntPredicate p) {
        int at = 0;
        for (int c = 0; c < END; c++) {
            if (!p.test(c)) continue;
            int from = c;
            while (c < END && p.test(c)) c++;
            num(from - at); num(c - from); at = c;
        }
        done(what);
    }

    /** All spellings of the names, without blanks, underscores and hyphens. */
    static Map<Object, Set<String>> names(Class<?> of, String field) throws Exception {
        Field f = of.getDeclaredField(field);
        f.setAccessible(true);
        Map<Object, Set<String>> names = new HashMap<>();
        for (Map.Entry<?, ?> e : ((Map<?, ?>) f.get(null)).entrySet()) names.computeIfAbsent(e.getValue(), k -> new TreeSet<>()).add(plain((String) e.getKey()));
        return names;
    }
    static String plain(String s) { return s.toUpperCase(Locale.ROOT).replaceAll("[ _-]", ""); }

    static final Pattern X = Pattern.compile("\\X");
    static int cluster(int... c) { Matcher m = X.matcher(new String(c, 0, c.length)); m.lookingAt(); return m.end(); }

    /** How a character joins with others in a grapheme cluster, found by trying: see `Join` in unicode.rs. */
    static int join(int c) {
        int w = Character.charCount(c);
        if (cluster(c, 0x301) == w) return 1;
        if (cluster('a', c) == 1 + w) {
            if (cluster(0x2764, c, 0x2764) == 2 + w) return 3;
            return cluster(0x2764, c, 0x200d, 0x2764) == 3 + w ? 2 : 5;
        }
        return cluster(c, 'a') == w + 1 ? 4 : 0;
    }
    /** What the category alone says about it. */
    static int guess(int c) {
        switch (Character.getType(c)) {
            case Character.UNASSIGNED: case Character.CONTROL: case Character.FORMAT: case Character.SURROGATE: case Character.LINE_SEPARATOR: case Character.PARAGRAPH_SEPARATOR: return 1;
            case Character.NON_SPACING_MARK: case Character.ENCLOSING_MARK: return 2;
            case Character.COMBINING_SPACING_MARK: return 5;
            default: return 0;
        }
    }

    public static void main(String[] args) throws Exception {
        for (int c = 0, n; c < END; c += n) {
            int t = Character.getType(c);
            for (n = 1; c + n < END && Character.getType(c + n) == t; ) n++;
            part.write(t | Math.min(n - 1, 7) << 5);
            if (n > 7) num(n - 8);
        }
        done("categories");

        Character.UnicodeScript[] scripts = Character.UnicodeScript.values();
        for (int c = 0, n; c < END; c += n) {
            Character.UnicodeScript s = Character.UnicodeScript.of(c);
            for (n = 1; c + n < END && Character.UnicodeScript.of(c + n) == s; ) n++;
            part.write(s.ordinal()); num(n - 1);
        }
        done("scripts");
        Map<Object, Set<String>> codes = names(Character.UnicodeScript.class, "aliases");
        StringBuilder text = new StringBuilder();
        for (Character.UnicodeScript s : scripts) {
            Set<String> n = codes.getOrDefault(s, new TreeSet<>());
            n.add(plain(s.name()));
            text.append(String.join(",", n)).append(';');
        }
        part.writeBytes(text.toString().getBytes("ASCII"));
        done("names of scripts");

        Map<Object, Set<String>> blocks = names(Character.UnicodeBlock.class, "map");
        text.setLength(0);
        for (int c = 0, n; c < END; c += n) {
            Character.UnicodeBlock b = Character.UnicodeBlock.of(c);
            for (n = 16; c + n < END && Character.UnicodeBlock.of(c + n) == b; ) n += 16;
            num(n / 16);
            text.append(b == null ? "" : String.join(",", blocks.get(b))).append(';');
        }
        done("blocks");
        part.writeBytes(text.toString().getBytes("ASCII"));
        done("names of blocks");

        ranges("alphabetic", c -> Character.isAlphabetic(c) && !Character.isLetter(c) && Character.getType(c) != Character.LETTER_NUMBER);
        ranges("lower case", c -> Character.isLowerCase(c) && Character.getType(c) != Character.LOWERCASE_LETTER);
        ranges("upper case", c -> Character.isUpperCase(c) && Character.getType(c) != Character.UPPERCASE_LETTER);
        ranges("ideographic", Character::isIdeographic);
        ranges("mirrored", Character::isMirrored);
        ranges("emoji", Character::isEmoji);
        ranges("emoji presentation", Character::isEmojiPresentation);
        ranges("emoji modifier", Character::isEmojiModifier);
        ranges("emoji modifier base", Character::isEmojiModifierBase);
        ranges("emoji component", Character::isEmojiComponent);
        ranges("extended pictographic", Character::isExtendedPictographic);
        ranges("identifier start", c -> Character.isUnicodeIdentifierStart(c) && !Character.isLetter(c) && Character.getType(c) != Character.LETTER_NUMBER);
        ranges("identifier part", c -> Character.isUnicodeIdentifierPart(c) && !Character.isUnicodeIdentifierStart(c) && !Character.isIdentifierIgnorable(c)
            && (1 << Character.getType(c) & (1 << Character.DECIMAL_DIGIT_NUMBER | 1 << Character.CONNECTOR_PUNCTUATION | 1 << Character.COMBINING_SPACING_MARK | 1 << Character.NON_SPACING_MARK)) == 0);

        // Clusters: what the category does not say, then the consonants and the signs between them that join in some scripts of India.
        int[] join = new int[END];
        for (int c = 0; c < END; c++) join[c] = join(c) == guess(c) ? -1 : join(c);
        for (int k = 0; k <= 5; k++) { int kind = k; ranges("joins as " + k, c -> join[c] == kind); }
        ranges("joining consonants", c -> cluster(c, 0x94d, 0x915) == Character.charCount(c) + 2);
        ranges("signs that join them", c -> cluster(0x915, c, 0x915) == Character.charCount(c) + 2);

        Files.write(Path.of(args[0]), all.toByteArray());
        System.out.println("all: " + all.size() + " bytes");
    }
}
