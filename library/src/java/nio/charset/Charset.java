package java.nio.charset;

import azz.Coded;
import azz.Text;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/** A way to write text as bytes. */
public abstract class Charset implements Comparable<Charset> {
    /** The charsets of azz.Coded by number, made when they are first needed. */
    private static Charset[] known = new Charset[0];

    private final String name;
    private final String[] others;
    private Set<String> aliases;

    protected Charset(String name, String[] aliases) {
        check(name);
        this.name = name;
        others = aliases == null ? new String[0] : aliases.clone();
        for (String s : others) check(s);
    }

    private static void check(String name) {
        for (int i = 0, n = name.length(); i < n; i++) {
            char c = name.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || i > 0 && "-+.:_".indexOf(c) >= 0)) throw new IllegalCharsetNameException(name);
        }
        if (name.isEmpty()) throw new IllegalCharsetNameException(name);
    }
    private static synchronized Charset known(int code) {
        if (code >= known.length) known = Arrays.copyOf(known, code + 1);
        if (known[code] == null) {
            String[] s = Text.names(code).split(" ");
            known[code] = new Coded(code, s[0], Arrays.copyOfRange(s, 1, s.length));
        }
        return known[code];
    }
    private static Charset find(String name) {
        if (name == null) throw new IllegalArgumentException("Null charset name");
        int code = Text.charset(name);
        if (code >= 0) return known(code);
        check(name);
        return null;
    }

    public static boolean isSupported(String name) { return find(name) != null; }
    public static Charset forName(String name) {
        Charset c = find(name);
        if (c == null) throw new UnsupportedCharsetException(name);
        return c;
    }
    public static Charset forName(String name, Charset otherwise) {
        try {
            Charset c = find(name);
            return c == null ? otherwise : c;
        } catch (IllegalCharsetNameException e) { return otherwise; }
    }
    public static SortedMap<String, Charset> availableCharsets() {
        SortedMap<String, Charset> all = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (int i = 0; Text.names(i) != null; i++) all.put(known(i).name, known(i));
        return Collections.unmodifiableSortedMap(all);
    }
    /** Always UTF-8, as on Android. */
    public static Charset defaultCharset() { return StandardCharsets.UTF_8; }

    public final String name() { return name; }
    public final Set<String> aliases() {
        if (aliases == null) aliases = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(others)));
        return aliases;
    }
    public String displayName() { return name; }
    public String displayName(Locale l) { return name; }
    public final boolean isRegistered() { return !name.startsWith("x-") && !name.startsWith("X-"); }
    public abstract boolean contains(Charset c);
    public abstract CharsetDecoder newDecoder();
    public abstract CharsetEncoder newEncoder();
    public boolean canEncode() { return true; }

    public final CharBuffer decode(ByteBuffer b) {
        try {
            return newDecoder().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE).decode(b);
        } catch (CharacterCodingException e) { throw new Error(e); }
    }
    public final ByteBuffer encode(CharBuffer c) {
        try {
            return newEncoder().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE).encode(c);
        } catch (CharacterCodingException e) { throw new Error(e); }
    }
    public final ByteBuffer encode(String s) { return encode(CharBuffer.wrap(s)); }

    @Override public final int compareTo(Charset c) { return name.compareToIgnoreCase(c.name); }
    @Override public final int hashCode() { return name.hashCode(); }
    @Override public final boolean equals(Object o) { return this == o || o instanceof Charset && name.equals(((Charset) o).name); }
    @Override public final String toString() { return name; }
}
