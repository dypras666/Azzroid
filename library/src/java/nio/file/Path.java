package java.nio.file;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.util.Iterator;
import java.util.NoSuchElementException;


public interface Path extends Comparable<Path>, Iterable<Path>, Watchable {
    static Path of(String first, String... more) { return FileSystems.getDefault().getPath(first, more); }
    static Path of(URI uri) { return Paths.get(uri); }

    FileSystem getFileSystem();
    boolean isAbsolute();
    Path getRoot();
    Path getFileName();
    Path getParent();
    int getNameCount();
    Path getName(int i);
    Path subpath(int from, int to);
    boolean startsWith(Path p);
    default boolean startsWith(String p) { return startsWith(getFileSystem().getPath(p)); }
    boolean endsWith(Path p);
    default boolean endsWith(String p) { return endsWith(getFileSystem().getPath(p)); }
    Path normalize();
    Path resolve(Path p);
    default Path resolve(String p) { return resolve(getFileSystem().getPath(p)); }
    default Path resolveSibling(Path p) { if (p == null) throw new NullPointerException(); Path up = getParent(); return up == null ? p : up.resolve(p); }
    default Path resolveSibling(String p) { return resolveSibling(getFileSystem().getPath(p)); }
    Path relativize(Path p);
    URI toUri();
    Path toAbsolutePath();
    Path toRealPath(LinkOption... options) throws IOException;
    default File toFile() { return new File(toString()); }
    @Override WatchKey register(WatchService w, WatchEvent.Kind<?>[] events, WatchEvent.Modifier... modifiers) throws IOException;
    @Override default WatchKey register(WatchService w, WatchEvent.Kind<?>... events) throws IOException { return register(w, events, new WatchEvent.Modifier[0]); }
    @Override default Iterator<Path> iterator() {
        return new Iterator<Path>() {
            private int i;
            @Override public boolean hasNext() { return i < getNameCount(); }
            @Override public Path next() { if (!hasNext()) throw new NoSuchElementException(); return getName(i++); }
        };
    }
    @Override int compareTo(Path p);
    @Override boolean equals(Object o);
    @Override int hashCode();
    @Override String toString();
}
