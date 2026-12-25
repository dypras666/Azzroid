package azz.more.java.util;

final class Vector {
    private Vector() { }
    static int capacity(java.util.Vector v) { return Math.max(10, v.size()); }
    static void copyInto(java.util.Vector v, Object[] a) { Object[] all = v.toArray(); System.arraycopy(all, 0, a, 0, all.length); }
    static void insertElementAt(java.util.Vector v, Object o, int i) { v.add(i, o); }
    static void setElementAt(java.util.Vector v, Object o, int i) { v.set(i, o); }
    static boolean removeElement(java.util.Vector v, Object o) { return v.remove(o); }
    static void setSize(java.util.Vector v, int n) { while (v.size() > n) v.remove(v.size() - 1); while (v.size() < n) v.add(null); }
}
