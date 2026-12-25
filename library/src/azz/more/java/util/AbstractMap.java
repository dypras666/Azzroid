package azz.more.java.util;

import java.util.Iterator;
import java.util.Map;
import java.util.Objects;

final class AbstractMap {
    private AbstractMap() { }
    static Object remove(java.util.AbstractMap m, Object k) {
        for (Iterator i = m.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry e = (Map.Entry) i.next();
            if (Objects.equals(k, e.getKey())) { Object v = e.getValue(); i.remove(); return v; }
        }
        return null;
    }
}
