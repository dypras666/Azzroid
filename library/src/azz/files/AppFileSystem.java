package azz.files;

import azz.Files;
import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.FileAttributeView;
import java.nio.file.attribute.FileOwnerAttributeView;
import java.nio.file.attribute.FileStoreAttributeView;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.UserPrincipal;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** The folders of the app, as java.nio.file sees them. */
public final class AppFileSystem extends FileSystem {
    static final Set<String> VIEWS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList("basic", "posix", "unix", "owner")));

    @Override public void close() { throw new UnsupportedOperationException(); }
    @Override public boolean isOpen() { return true; }
    @Override public boolean isReadOnly() { return false; }
    @Override public String getSeparator() { return "/"; }
    @Override public Iterable<Path> getRootDirectories() { return Collections.singletonList(AppPath.make("/")); }
    @Override public Iterable<FileStore> getFileStores() { return Collections.singletonList(new Store("/")); }
    @Override public Set<String> supportedFileAttributeViews() { return VIEWS; }
    @Override public Path getPath(String first, String... more) {
        if (more.length == 0) return AppPath.make(first);
        StringBuilder s = new StringBuilder(first);
        for (String m : more) if (!m.isEmpty()) s.append(s.length() > 0 ? "/" : "").append(m);
        return AppPath.make(s.toString());
    }
    @Override public PathMatcher getPathMatcher(String pattern) {
        int i = pattern.indexOf(':');
        if (i <= 0) throw new IllegalArgumentException();
        String kind = pattern.substring(0, i), rest = pattern.substring(i + 1);
        if (!kind.equalsIgnoreCase("glob") && !kind.equalsIgnoreCase("regex")) throw new UnsupportedOperationException("Syntax '" + kind + "' not recognized");
        Pattern p = Pattern.compile(kind.equalsIgnoreCase("glob") ? glob(rest) : rest);
        return path -> p.matcher(path.toString()).matches();
    }
    /** "*.{java,txt}" as a regular expression: "*" stays within a name, "**" does not. */
    static String glob(String g) {
        StringBuilder s = new StringBuilder();
        boolean group = false;
        for (int i = 0; i < g.length(); i++) {
            char c = g.charAt(i), next = i + 1 < g.length() ? g.charAt(i + 1) : 0;
            switch (c) {
                case '\\':
                    if (next == 0) throw new PatternSyntaxException("No character to escape", g, i);
                    s.append(Pattern.quote(String.valueOf(next)));
                    i++;
                    break;
                case '*': if (next == '*') { s.append(".*"); i++; } else s.append("[^/]*"); break;
                case '?': s.append("[^/]"); break;
                case '{':
                    if (group) throw new PatternSyntaxException("Cannot nest groups", g, i);
                    s.append("(?:(?:"); group = true;
                    break;
                case '}': s.append(group ? "))" : "\\}"); group = false; break;
                case ',': s.append(group ? ")|(?:" : ","); break;
                case '[': {
                    int end = g.indexOf(']', next == '!' || next == '^' ? i + 3 : i + 2);
                    if (end < 0) throw new PatternSyntaxException("Missing ']'", g, i);
                    String in = g.substring(i + 1, end);
                    if (in.indexOf('/') >= 0) throw new PatternSyntaxException("Explicit 'name separator' in class", g, i);
                    boolean not = in.startsWith("!");
                    s.append(not ? "[^/" : "[");
                    for (int k = not ? 1 : 0; k < in.length(); k++) { char x = in.charAt(k); if ("\\[]^&~".indexOf(x) >= 0) s.append('\\'); s.append(x); }
                    s.append(']');
                    i = end;
                    break;
                }
                default: if (".^$+|()]".indexOf(c) >= 0) s.append('\\'); s.append(c);
            }
        }
        if (group) throw new PatternSyntaxException("Missing '}", g, g.length() - 1);
        return s.toString();
    }
    /** Every app is a user of its own, and knows no other. */
    @Override public UserPrincipalLookupService getUserPrincipalLookupService() {
        return new UserPrincipalLookupService() {
            @Override public UserPrincipal lookupPrincipalByName(String name) { return new User(name); }
            @Override public GroupPrincipal lookupPrincipalByGroupName(String name) { return new User(name); }
        };
    }
    @Override public WatchService newWatchService() { Files.report("java.nio.file.WatchService"); throw new UnsupportedOperationException(); }

    static final class User implements GroupPrincipal {
        private final String name;
        User(String name) { if (name == null) throw new NullPointerException(); this.name = name; }
        @Override public String getName() { return name; }
        @Override public String toString() { return name; }
        @Override public boolean equals(Object o) { return o instanceof User && name.equals(((User) o).name); }
        @Override public int hashCode() { return name.hashCode(); }
    }

    public static final class Store extends FileStore {
        private final String path;
        public Store(String path) { this.path = path; }
        @Override public String name() { return "data"; }
        @Override public String type() { return "ext4"; }
        @Override public boolean isReadOnly() { return false; }
        private long space(int which) throws IOException { long[] s = Files.space(path); if (s == null) throw AppPath.failed(2, AppPath.make(path), null); return s[which]; }
        @Override public long getTotalSpace() throws IOException { return space(0); }
        @Override public long getUnallocatedSpace() throws IOException { return space(1); }
        @Override public long getUsableSpace() throws IOException { return space(2); }
        @Override public long getBlockSize() { return 4096; }
        @Override public boolean supportsFileAttributeView(Class<? extends FileAttributeView> type) { return type == BasicFileAttributeView.class || type == PosixFileAttributeView.class || type == FileOwnerAttributeView.class; }
        @Override public boolean supportsFileAttributeView(String name) { return VIEWS.contains(name); }
        @Override public <V extends FileStoreAttributeView> V getFileStoreAttributeView(Class<V> type) { if (type == null) throw new NullPointerException(); return null; }
        @Override public Object getAttribute(String a) throws IOException {
            switch (a) {
                case "totalSpace": return getTotalSpace();
                case "usableSpace": return getUsableSpace();
                case "unallocatedSpace": return getUnallocatedSpace();
                default: throw new UnsupportedOperationException("'" + a + "' not recognized");
            }
        }
        @Override public String toString() { return path + " (" + name() + ")"; }
    }
}
