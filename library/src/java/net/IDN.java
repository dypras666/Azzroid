package java.net;

/** Names of hosts with letters outside ASCII, as RFC 3490 writes them: xn--... */
public final class IDN {
    public static final int ALLOW_UNASSIGNED = 1, USE_STD3_ASCII_RULES = 2;
    private static final int LONGEST = 63;
    private IDN() { }

    private static boolean dot(char c) { return c == '.' || c == '\u3002' || c == '\uff0e' || c == '\uff61'; }
    private static boolean ascii(String s) { for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 127) return false; return true; }
    private static boolean marked(String s) { return s.regionMatches(true, 0, "xn--", 0, 4); }

    public static String toASCII(String s) { return toASCII(s, 0); }
    public static String toASCII(String s, int flags) { return each(s, flags, true); }
    /** Never fails: a label that is not right stays as it is. */
    public static String toUnicode(String s) { return toUnicode(s, 0); }
    public static String toUnicode(String s, int flags) { return each(s, flags, false); }
    private static String each(String s, int flags, boolean out) {
        if (s.length() == 1 && dot(s.charAt(0))) return ".";
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0, n = s.length(), end; i < n; i = end + 1) {
            for (end = i; end < n && !dot(s.charAt(end)); end++) { }
            String label = s.substring(i, end);
            b.append(out ? out(label, flags) : in(label, flags));
            if (end < n) b.append('.');
        }
        return b.toString();
    }

    private static String out(String label, int flags) {
        String s = ascii(label) ? label : prepare(label);
        if (s.isEmpty()) throw new IllegalArgumentException("Empty label is not a legal name");
        if ((flags & USE_STD3_ASCII_RULES) != 0) {
            for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c < 128 && c != '-' && !Character.isLetterOrDigit(c)) throw new IllegalArgumentException("Contains non-LDH ASCII characters"); }
            if (s.startsWith("-") || s.endsWith("-")) throw new IllegalArgumentException("Has leading or trailing hyphen");
        }
        if (!ascii(s)) {
            if (marked(s)) throw new IllegalArgumentException("The input starts with the ACE Prefix");
            s = s.length() > LONGEST * 2 ? s : "xn--" + encode(s.codePoints().toArray());
        }
        if (s.length() > LONGEST) throw new IllegalArgumentException("The label in the input is too long");
        return s;
    }
    private static String in(String label, int flags) {
        try {
            String s = ascii(label) ? label : prepare(label);
            if (!marked(s) || s.length() > LONGEST) return label;
            String u = decode(s.substring(4));
            return u != null && out(u, flags).equalsIgnoreCase(s) ? u : label;
        } catch (IllegalArgumentException e) { return label; }
    }
    /** Small letters, and nothing that cannot be seen. A simple form of RFC 3491: letters are not joined with accents that follow them. */
    private static String prepare(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == 0xad || c == 0x34f || c == 0x1806 || c >= 0x180b && c <= 0x180d || c >= 0x200b && c <= 0x200d || c == 0x2060 || c >= 0xfe00 && c <= 0xfe0f || c == 0xfeff) continue;
            if (c >= 0xff01 && c <= 0xff5e) c -= 0xfee0;
            if (c > 127 && (Character.isSpaceChar(c) || Character.isISOControl(c) || c >= 0xe000 && c < 0xf900 || c >= 0xfff0)) throw new IllegalArgumentException("A prohibited code point was found in the input");
            if (c == 0xdf) b.append("ss"); else b.append(c == 0x3c2 ? '\u03c3' : Character.toLowerCase(c));
        }
        return b.toString();
    }

    // Punycode, RFC 3492. Labels are short, or the loops in loops would take long.

    private static int threshold(int k, int bias) { return k <= bias ? 1 : Math.min(k - bias, 26); }
    private static int adapt(int delta, int points, boolean first) {
        delta /= first ? 700 : 2;
        delta += delta / points;
        int k = 0;
        for (; delta > 455; k += 36) delta /= 35;
        return k + 36 * delta / (delta + 38);
    }
    private static String encode(int[] all) {
        StringBuilder b = new StringBuilder();
        for (int c : all) if (c < 128) b.append((char) c);
        int plain = b.length(), done = plain, n = 128, delta = 0, bias = 72;
        if (plain > 0) b.append('-');
        for (; done < all.length; n++, delta++) {
            int next = Integer.MAX_VALUE;
            for (int c : all) if (c >= n) next = Math.min(next, c);
            delta += (next - n) * (done + 1);
            n = next;
            for (int c : all) {
                if (c < n) delta++;
                if (c != n) continue;
                int q = delta;
                for (int k = 36, t; q >= (t = threshold(k, bias)); k += 36) { b.append(digit(t + (q - t) % (36 - t))); q = (q - t) / (36 - t); }
                b.append(digit(q));
                bias = adapt(delta, ++done, done == plain + 1);
                delta = 0;
            }
        }
        return b.toString();
    }
    private static char digit(int d) { return (char) (d < 26 ? 'a' + d : '0' + d - 26); }
    /** Null if it is not Punycode. */
    private static String decode(String s) {
        int[] all = new int[s.length()];
        int n = 128, i = 0, bias = 72, count = Math.max(s.lastIndexOf('-'), 0);
        for (int k = 0; k < count; k++) if ((all[k] = s.charAt(k)) > 127) return null;
        for (int at = count > 0 ? count + 1 : 0; at < s.length(); ) {
            long to = i, weight = 1;
            for (int k = 36; ; k += 36) {
                if (at == s.length()) return null;
                char c = s.charAt(at++);
                int d = c >= '0' && c <= '9' ? c - '0' + 26 : c >= 'a' && c <= 'z' ? c - 'a' : c >= 'A' && c <= 'Z' ? c - 'A' : 36, t = threshold(k, bias);
                if (d == 36 || (to += d * weight) > Integer.MAX_VALUE) return null;
                if (d < t) break;
                if ((weight *= 36 - t) > Integer.MAX_VALUE) return null;
            }
            bias = adapt((int) to - i, ++count, i == 0);
            n += to / count;
            i = (int) (to % count);
            if (n < 128 || n > Character.MAX_CODE_POINT) return null;
            System.arraycopy(all, i, all, i + 1, count - 1 - i);
            all[i++] = n;
        }
        StringBuilder b = new StringBuilder();
        for (int k = 0; k < count; k++) b.appendCodePoint(all[k]);
        return b.toString();
    }
}
