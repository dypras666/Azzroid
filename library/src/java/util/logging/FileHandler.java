package java.util.logging;

import java.io.*;

/** Writes to a file, and to the next one of `count` when it has grown to `limit`. */
public class FileHandler extends StreamHandler {
    private final String pattern;
    private final int count;
    private final long limit;
    private long size;

    public FileHandler() throws IOException { this("%t/java%u.log"); }
    public FileHandler(String pattern) throws IOException { this(pattern, 0, 1, false); }
    public FileHandler(String pattern, boolean append) throws IOException { this(pattern, 0, 1, append); }
    public FileHandler(String pattern, int limit, int count) throws IOException { this(pattern, limit, count, false); }
    public FileHandler(String pattern, int limit, int count, boolean append) throws IOException {
        if (limit < 0 || count < 1 || pattern.isEmpty()) throw new IllegalArgumentException();
        this.pattern = pattern;
        this.limit = limit;
        this.count = count;
        setLevel(Level.ALL);
        open(append);
    }
    private File file(int g) {
        StringBuilder b = new StringBuilder();
        boolean numbered = false;
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c != '%' || i + 1 == pattern.length()) { b.append(c); continue; }
            switch (pattern.charAt(++i)) {
                case 't': b.append(System.getProperty("java.io.tmpdir", "/")); break;
                case 'h': b.append(System.getProperty("user.home", "/")); break;
                case 'g': b.append(g); numbered = true; break;
                case 'u': b.append(0); break;
                default: b.append(pattern.charAt(i));
            }
        }
        if (count > 1 && !numbered) b.append('.').append(g);
        return new File(b.toString());
    }
    private void open(boolean append) throws IOException {
        File f = file(0);
        size = append ? f.length() : 0;
        setOutputStream(new BufferedOutputStream(new FileOutputStream(f, append)) {
            @Override public synchronized void write(int b) throws IOException { size++; super.write(b); }
            @Override public synchronized void write(byte[] b, int off, int n) throws IOException { size += n; super.write(b, off, n); }
        });
    }
    @Override public synchronized void publish(LogRecord r) {
        if (!isLoggable(r)) return;
        super.publish(r);
        flush();
        if (limit == 0 || size < limit) return;
        super.close();
        for (int g = count - 2; g >= 0; g--) { file(g + 1).delete(); file(g).renameTo(file(g + 1)); }
        try { open(false); } catch (IOException e) { reportError(null, e, ErrorManager.OPEN_FAILURE); }
    }
}
