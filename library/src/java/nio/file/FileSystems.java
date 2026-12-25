package java.nio.file;

import azz.files.AppFileSystem;
import java.io.IOException;
import java.net.URI;
import java.util.Map;


public final class FileSystems {
    private FileSystems() { }
    private static final FileSystem ours = new AppFileSystem();
    public static FileSystem getDefault() { return ours; }
    public static FileSystem getFileSystem(URI uri) { if ("file".equalsIgnoreCase(uri.getScheme())) return ours; throw new ProviderNotFoundException("Provider \"" + uri.getScheme() + "\" not found"); }
    public static FileSystem newFileSystem(URI uri, Map<String, ?> env) throws IOException { if ("file".equalsIgnoreCase(uri.getScheme())) throw new FileSystemAlreadyExistsException(); throw new ProviderNotFoundException("Provider \"" + uri.getScheme() + "\" not found"); }
    public static FileSystem newFileSystem(URI uri, Map<String, ?> env, ClassLoader loader) throws IOException { return newFileSystem(uri, env); }
    public static FileSystem newFileSystem(Path path, ClassLoader loader) throws IOException { throw new ProviderNotFoundException("Provider not found"); }
}
