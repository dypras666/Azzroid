package java.util.logging;

/** How important a message is. */
public class Level implements java.io.Serializable {
    public static final Level OFF = new Level("OFF", Integer.MAX_VALUE), SEVERE = new Level("SEVERE", 1000), WARNING = new Level("WARNING", 900), INFO = new Level("INFO", 800), CONFIG = new Level("CONFIG", 700);
    public static final Level FINE = new Level("FINE", 500), FINER = new Level("FINER", 400), FINEST = new Level("FINEST", 300), ALL = new Level("ALL", Integer.MIN_VALUE);
    private static final Level[] KNOWN = {OFF, SEVERE, WARNING, INFO, CONFIG, FINE, FINER, FINEST, ALL};
    private final String name, bundle;
    private final int value;

    protected Level(String name, int value) { this(name, value, null); }
    protected Level(String name, int value, String bundle) {
        if (name == null) throw new NullPointerException();
        this.name = name;
        this.value = value;
        this.bundle = bundle;
    }
    public static Level parse(String s) {
        for (Level l : KNOWN) if (l.name.equals(s)) return l;
        try {
            int n = Integer.parseInt(s);
            for (Level l : KNOWN) if (l.value == n) return l;
            return new Level(s, n);
        } catch (NumberFormatException e) { throw new IllegalArgumentException("Bad level \"" + s + "\""); }
    }
    public String getName() { return name; }
    public String getLocalizedName() { return name; }
    public String getResourceBundleName() { return bundle; }
    public final int intValue() { return value; }
    @Override public final String toString() { return name; }
    @Override public boolean equals(Object o) { return o instanceof Level && ((Level) o).value == value; }
    @Override public int hashCode() { return value; }
}
