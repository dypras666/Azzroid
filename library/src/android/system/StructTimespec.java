package android.system;

public final class StructTimespec implements Comparable<StructTimespec> {
    public final long tv_sec, tv_nsec;
    public StructTimespec(long tv_sec, long tv_nsec) {
        this.tv_sec = tv_sec; this.tv_nsec = tv_nsec;
        if (tv_nsec < 0 || tv_nsec > 999_999_999) throw new IllegalArgumentException("tv_nsec must be between 0 and 999999999");
    }
    @Override public int compareTo(StructTimespec o) { return tv_sec != o.tv_sec ? Long.compare(tv_sec, o.tv_sec) : Long.compare(tv_nsec, o.tv_nsec); }
    @Override public boolean equals(Object o) { return o instanceof StructTimespec && compareTo((StructTimespec) o) == 0; }
    @Override public int hashCode() { return 31 * Long.hashCode(tv_sec) + Long.hashCode(tv_nsec); }
    @Override public String toString() { return "StructTimespec[tv_sec=" + tv_sec + ",tv_nsec=" + tv_nsec + "]"; }
}
