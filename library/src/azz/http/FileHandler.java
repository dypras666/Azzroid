package azz.http;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.net.UnknownServiceException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** file: addresses, which lead to the same files that java.io.File finds. */
public final class FileHandler extends URLStreamHandler {
    @Override protected URLConnection openConnection(URL u, Proxy p) throws IOException { return openConnection(u); }
    @Override protected URLConnection openConnection(URL u) throws IOException {
        String host = u.getHost();
        if (host != null && !host.isEmpty() && !host.equals("~") && !host.equalsIgnoreCase("localhost")) throw new UnknownServiceException("Files of another computer: " + u);
        return new Connection(u, new File(Escapes.decode(u.getPath())));
    }

    private static final class Connection extends URLConnection {
        private final File file;
        private final Headers headers = new Headers();
        private InputStream stream;
        Connection(URL u, File f) { super(u); file = f; }

        @Override public void connect() throws IOException {
            if (connected) return;
            String[] names = file.isDirectory() ? file.list() : null;
            if (names == null) stream = new FileInputStream(file);
            else { Arrays.sort(names); stream = new ByteArrayInputStream((String.join("\n", names) + "\n").getBytes("UTF-8")); }
            String type = names != null ? "text/plain" : guessContentTypeFromName(file.getName());
            if (type != null) headers.add("content-type", type);
            if (names == null) headers.add("content-length", Long.toString(file.length()));
            headers.add("last-modified", Dates.format(file.lastModified()));
            connected = true;
        }
        @Override public InputStream getInputStream() throws IOException { connect(); return stream; }
        private Headers headers() { try { connect(); } catch (IOException e) { } return headers; }
        @Override public String getHeaderField(String name) { return name == null ? null : headers().get(name); }
        @Override public String getHeaderField(int n) { return headers().value(n); }
        @Override public String getHeaderFieldKey(int n) { return headers().name(n); }
        @Override public Map<String, List<String>> getHeaderFields() { return headers().map(null); }
    }
}
