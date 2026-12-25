package azz;

/** Finds the field for a field updater; carried out by src/rt/conc.rs. */
public final class Fields {
    /** Its class and place. `type` is what it holds; with `any` it may be every type that is an object. */
    public static native long find(Class<?> of, Class<?> type, String name, boolean object);
}
