package azz.more.java.util;

final class LinkedList {
    private LinkedList() { }
    static boolean removeFirstOccurrence(java.util.LinkedList d, Object o) { return d.remove(o); }
    static boolean removeLastOccurrence(java.util.LinkedList d, Object o) {
        java.util.Iterator it = d.descendingIterator();
        int i = d.size() - 1;
        for (; it.hasNext(); i--) if (java.util.Objects.equals(it.next(), o)) {
            java.util.Iterator again = d.iterator();
            for (int k = 0; k <= i; k++) again.next();
            again.remove();
            return true;
        }
        return false;
    }
}
