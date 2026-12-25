package java.nio.charset;

/** What to do with input that is wrong or that a charset does not have. */
public class CodingErrorAction {
    public static final CodingErrorAction IGNORE = new CodingErrorAction("IGNORE");
    public static final CodingErrorAction REPLACE = new CodingErrorAction("REPLACE");
    public static final CodingErrorAction REPORT = new CodingErrorAction("REPORT");

    private final String name;
    private CodingErrorAction(String name) { this.name = name; }
    @Override public String toString() { return name; }
}
