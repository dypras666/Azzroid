package java.lang;

import java.util.Objects;

/** One call of a stack trace. Lines are not known: -1. */
public final class StackTraceElement implements java.io.Serializable {
    private final String cls, method, file;
    private final int line;

    public StackTraceElement(String cls, String method, String file, int line) { this.cls = Objects.requireNonNull(cls, "Declaring class is null"); this.method = Objects.requireNonNull(method, "Method name is null"); this.file = file; this.line = line; }
    public StackTraceElement(String loader, String module, String version, String cls, String method, String file, int line) { this(cls, method, file, line); }

    public String getClassName() { return cls; }
    public String getMethodName() { return method; }
    public String getFileName() { return file; }
    public int getLineNumber() { return line; }
    public String getClassLoaderName() { return null; }
    public String getModuleName() { return null; }
    public String getModuleVersion() { return null; }
    public boolean isNativeMethod() { return line == -2; }

    public String toString() { return cls + "." + method + (line == -2 ? "(Native Method)" : file == null ? "(Unknown Source)" : line >= 0 ? "(" + file + ":" + line + ")" : "(" + file + ")"); }
    public boolean equals(Object o) {
        if (!(o instanceof StackTraceElement)) return false;
        StackTraceElement e = (StackTraceElement) o;
        return line == e.line && cls.equals(e.cls) && method.equals(e.method) && Objects.equals(file, e.file);
    }
    public int hashCode() { return (31 * cls.hashCode() + method.hashCode()) * 961 + 31 * Objects.hashCode(file) + line; }
}
