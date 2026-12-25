package azz.files;

import azz.Files;
import azz.Net;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemException;
import java.nio.file.FileSystems;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.ProviderMismatchException;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.ArrayList;

/** The only kind of java.nio.file.Path that there is: text with single slashes and none at the end. */
public final class AppPath implements Path {
    private final String path;

    private AppPath(String path) { this.path = path; }
    static AppPath make(String p) {
        int i = p.indexOf('\0');
        if (i >= 0) throw new InvalidPathException(p, "Nul character not allowed");
        while (p.contains("//")) p = p.replace("//", "/");
        return new AppPath(p.length() > 1 && p.endsWith("/") ? p.substring(0, p.length() - 1) : p);
    }
    public static AppPath of(Path p) {
        if (p == null) throw new NullPointerException();
        if (!(p instanceof AppPath)) throw new ProviderMismatchException();
        return (AppPath) p;
    }
    /** The path as the machine wants it. An app starts in the folder "/". */
    public String whole() { return isAbsolute() ? path : "/" + path; }

    /** What java.nio.file throws for an error of the system. */
    public static IOException failed(int error, Path p, Path other) {
        String a = p == null ? null : p.toString(), b = other == null ? null : other.toString();
        switch (error) {
            case 2: return new NoSuchFileException(a, b, null);
            case 13: return new AccessDeniedException(a, b, null);
            case 17: return new FileAlreadyExistsException(a, b, null);
            default: return new FileSystemException(a, b, Net.error(error, false));
        }
    }

    private String[] names() { String p = isAbsolute() ? path.substring(1) : path; return isAbsolute() && p.isEmpty() ? new String[0] : p.split("/"); }
    private static AppPath join(boolean absolute, String[] names, int from, int to) {
        StringBuilder s = new StringBuilder(absolute ? "/" : "");
        for (int i = from; i < to; i++) s.append(i > from ? "/" : "").append(names[i]);
        return new AppPath(s.toString());
    }

    @Override public FileSystem getFileSystem() { return FileSystems.getDefault(); }
    @Override public boolean isAbsolute() { return path.startsWith("/"); }
    @Override public Path getRoot() { return isAbsolute() ? new AppPath("/") : null; }
    @Override public Path getFileName() { return path.equals("/") ? null : new AppPath(path.substring(path.lastIndexOf('/') + 1)); }
    @Override public Path getParent() {
        int i = path.lastIndexOf('/');
        return i > 0 ? new AppPath(path.substring(0, i)) : i == 0 && path.length() > 1 ? new AppPath("/") : null;
    }
    @Override public int getNameCount() { return names().length; }
    @Override public Path getName(int i) {
        String[] n = names();
        if (i < 0 || i >= n.length) throw new IllegalArgumentException();
        return new AppPath(n[i]);
    }
    @Override public Path subpath(int from, int to) {
        String[] n = names();
        if (from < 0 || from >= n.length || to > n.length || from >= to) throw new IllegalArgumentException();
        return join(false, n, from, to);
    }
    @Override public boolean startsWith(Path p) {
        if (!(p instanceof AppPath)) { if (p == null) throw new NullPointerException(); return false; }
        AppPath o = (AppPath) p;
        if (o.path.isEmpty() || path.isEmpty()) return path.equals(o.path);
        return path.equals(o.path) || o.path.equals("/") && isAbsolute() || path.startsWith(o.path + "/");
    }
    @Override public boolean endsWith(Path p) {
        if (!(p instanceof AppPath)) { if (p == null) throw new NullPointerException(); return false; }
        AppPath o = (AppPath) p;
        return path.equals(o.path) || !o.path.isEmpty() && !o.isAbsolute() && path.endsWith("/" + o.path);
    }
    @Override public Path normalize() {
        ArrayList<String> v = new ArrayList<>();
        for (String n : names()) {
            if (n.isEmpty() || n.equals(".")) continue;
            boolean up = n.equals("..");
            if (up && !v.isEmpty() && !v.get(v.size() - 1).equals("..")) v.remove(v.size() - 1);
            else if (!up || !isAbsolute()) v.add(n);
        }
        return join(isAbsolute(), v.toArray(new String[0]), 0, v.size());
    }
    @Override public Path resolve(Path p) {
        if (p == null) throw new NullPointerException();
        AppPath o = of(p);
        return o.isAbsolute() || path.isEmpty() ? o : o.path.isEmpty() ? this : new AppPath((path.equals("/") ? "" : path) + "/" + o.path);
    }
    private boolean dotted() { for (String n : names()) if (n.equals(".") || n.equals("..")) return true; return false; }
    @Override public Path relativize(Path p) {
        AppPath from = this, to = of(p);
        if (to.path.equals(path)) return new AppPath("");
        if (isAbsolute() != to.isAbsolute()) throw new IllegalArgumentException("'other' is different type of Path");
        if (path.isEmpty()) return to;
        if (from.dotted() || to.dotted()) { from = (AppPath) from.normalize(); to = (AppPath) to.normalize(); }
        String[] a = from.path.isEmpty() ? new String[0] : from.names(), b = to.path.isEmpty() ? new String[0] : to.names();
        int same = 0;
        while (same < a.length && same < b.length && a[same].equals(b[same])) same++;
        ArrayList<String> v = new ArrayList<>();
        for (int i = same; i < a.length; i++) {
            if (a[i].equals("..")) throw new IllegalArgumentException("Unable to compute relative  path from " + this + " to " + p);
            v.add("..");
        }
        for (int i = same; i < b.length; i++) v.add(b[i]);
        return join(false, v.toArray(new String[0]), 0, v.size());
    }
    @Override public URI toUri() {
        String p = whole();
        if (!p.equals("/") && java.nio.file.Files.isDirectory(this)) p += "/";
        try { return new URI("file", "", p, null, null); } catch (URISyntaxException e) { throw new Error(e); }
    }
    @Override public Path toAbsolutePath() { return isAbsolute() ? this : new AppPath(whole()); }
    @Override public Path toRealPath(LinkOption... options) throws IOException {
        int e = Files.access(whole(), 0);
        if (e != 0 && e != 13) throw failed(e, this, null);
        return new AppPath(Files.canonical(whole()));
    }
    @Override public File toFile() { return new File(path); }
    @Override public WatchKey register(WatchService w, WatchEvent.Kind<?>[] events, WatchEvent.Modifier... modifiers) throws IOException {
        if (w == null) throw new NullPointerException();
        throw new ProviderMismatchException();
    }

    @Override public int compareTo(Path p) { return path.compareTo(((AppPath) p).path); }
    @Override public boolean equals(Object o) { return o instanceof AppPath && path.equals(((AppPath) o).path); }
    @Override public int hashCode() { return path.hashCode(); }
    @Override public String toString() { return path; }
}
