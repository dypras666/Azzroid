package azz.more.java.util;

final class Enumeration {
    private Enumeration() { }
    static java.util.Iterator asIterator(java.util.Enumeration e) {
        return new java.util.Iterator() {
            @Override public boolean hasNext() { return e.hasMoreElements(); }
            @Override public Object next() { return e.nextElement(); }
        };
    }
}
