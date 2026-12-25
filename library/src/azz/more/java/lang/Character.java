package azz.more.java.lang;

import java.lang.CharSequence;
import java.lang.IndexOutOfBoundsException;

final class Character {
    private Character() { }
    private static boolean high(char c) { return c >= 0xd800 && c < 0xdc00; }
    private static boolean low(char c) { return c >= 0xdc00 && c < 0xe000; }
    static boolean isValidCodePoint(int c) { return c >= 0 && c <= 0x10ffff; }
    static boolean isBmpCodePoint(int c) { return c >>> 16 == 0; }
    static boolean isSupplementaryCodePoint(int c) { return c >= 0x10000 && c <= 0x10ffff; }
    static boolean isSurrogatePair(char a, char b) { return high(a) && low(b); }
    static char highSurrogate(int c) { return (char) ((c >>> 10) + 0xd7c0); }
    static char lowSurrogate(int c) { return (char) (c & 0x3ff | 0xdc00); }
    static char reverseBytes(char c) { return (char) (c << 8 | c >> 8); }
    static int codePointCount(CharSequence s, int from, int to) {
        if (from < 0 || to > s.length() || from > to) throw new IndexOutOfBoundsException();
        int n = to - from;
        for (int i = from; i + 1 < to; i++) if (high(s.charAt(i)) && low(s.charAt(i + 1))) { n--; i++; }
        return n;
    }
    static int codePointCount(char[] s, int from, int count) { if (count > s.length - from || from < 0 || count < 0) throw new IndexOutOfBoundsException(); return codePointCount(new java.lang.String(s, from, count), 0, count); }
    static int offsetByCodePoints(CharSequence s, int i, int n) {
        if (i < 0 || i > s.length()) throw new IndexOutOfBoundsException();
        for (; n > 0; n--) { if (i >= s.length()) throw new IndexOutOfBoundsException(); if (high(s.charAt(i++)) && i < s.length() && low(s.charAt(i))) i++; }
        for (; n < 0; n++) { if (i <= 0) throw new IndexOutOfBoundsException(); if (low(s.charAt(--i)) && i > 0 && high(s.charAt(i - 1))) i--; }
        return i;
    }
    static int offsetByCodePoints(char[] s, int from, int count, int i, int n) {
        if (count > s.length - from || from < 0 || count < 0 || i < from || i > from + count) throw new IndexOutOfBoundsException();
        return from + offsetByCodePoints(new java.lang.String(s, from, count), i - from, n);
    }
    static boolean isAlphabetic(int c) { return java.lang.Character.isLetter(c); }
    static boolean isIdeographic(int c) { return c >= 0x4e00 && c <= 0x9fff || c >= 0x3400 && c <= 0x4dbf || c >= 0xf900 && c <= 0xfaff || c >= 0x20000 && c <= 0x323af || c == 0x3006 || c == 0x3007 || c >= 0x3021 && c <= 0x3029; }
    static boolean isJavaLetter(char c) { return java.lang.Character.isJavaIdentifierStart(c); }
    static boolean isJavaLetterOrDigit(char c) { return java.lang.Character.isJavaIdentifierPart(c); }
    static boolean isSpace(char c) { return c == ' ' || c == '\t' || c == '\n' || c == '\f' || c == '\r'; }
    static boolean isUnicodeIdentifierStart(int c) { return java.lang.Character.isLetter(c); }
    static boolean isUnicodeIdentifierStart(char c) { return java.lang.Character.isLetter(c); }
    static boolean isUnicodeIdentifierPart(int c) { return java.lang.Character.isLetterOrDigit(c) || c == '_' || isIdentifierIgnorable(c); }
    static boolean isUnicodeIdentifierPart(char c) { return isUnicodeIdentifierPart((int) c); }
    static boolean isIdentifierIgnorable(int c) { return c >= 0 && c <= 8 || c >= 0xe && c <= 0x1b || c >= 0x7f && c <= 0x9f || c == 0xad || c >= 0x200b && c <= 0x200f || c == 0xfeff; }
    static boolean isMirrored(char c) { return isMirrored((int) c); }
    static boolean isMirrored(int c) { return "()<>[]{}\u00ab\u00bb\u2039\u203a\u2208\u2209\u2264\u2265\u2308\u2309\u230a\u230b\u27e8\u27e9\u3008\u3009\u300a\u300b\u300c\u300d\u300e\u300f\u3010\u3011".indexOf(c) >= 0; }
}
