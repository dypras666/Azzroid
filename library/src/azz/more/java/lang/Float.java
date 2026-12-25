package azz.more.java.lang;

final class Float {
    private Float() { }
    static boolean isInfinite(java.lang.Float f) { return java.lang.Float.isInfinite(f.floatValue()); }
    static java.lang.String toHexString(float f) {
        float a = f < 0 ? -f : f;
        return a > 0 && a < java.lang.Float.MIN_NORMAL ? java.lang.Double.toHexString(f * 0x1p-896).replace("p-1022", "p-126") : java.lang.Double.toHexString(f);
    }
}
