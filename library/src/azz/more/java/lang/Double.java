package azz.more.java.lang;

final class Double {
    private Double() { }
    static java.lang.String toHexString(double d) {
        if (d != d || d - d != 0) return java.lang.Double.toString(d);
        long b = java.lang.Double.doubleToRawLongBits(d), m = b & 0xfffffffffffffL;
        int e = (int) (b >> 52) & 0x7ff;
        java.lang.StringBuilder s = new java.lang.StringBuilder(b < 0 ? "-" : "").append(e == 0 ? "0x0." : "0x1.");
        if (m == 0) s.append('0');
        else for (int i = 48; i >= 0 && m << 60 - i != 0; i -= 4) s.append(java.lang.Character.forDigit((int) (m >> i) & 15, 16));
        return s.append('p').append(e == 0 ? m == 0 ? 0 : -1022 : e - 1023).toString();
    }
}
