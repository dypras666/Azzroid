package azz.stream;

/** Adds up many doubles without losing what is too small for the sum so far (Kahan's way). */
public final class Sum {
    private double sum, lost, plain;
    public void add(double v) { near(v); plain += v; }
    public void add(Sum o) { near(o.sum); near(-o.lost); plain += o.plain; }
    private void near(double v) { double x = v - lost, s = sum + x; lost = s - sum - x; sum = s; }
    /** The exact way turns infinities into NaN; the plain sum knows better. */
    public double get() { double s = sum - lost; return Double.isNaN(s) && Double.isInfinite(plain) ? plain : s; }
}
