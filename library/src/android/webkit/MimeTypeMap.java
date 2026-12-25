package android.webkit;

import azz.http.Types;

public class MimeTypeMap {
    private static final MimeTypeMap ONE = new MimeTypeMap();
    private MimeTypeMap() { }
    public static MimeTypeMap getSingleton() { return ONE; }

    /** What stands behind the last dot, if the name before the query has only plain characters. */
    public static String getFileExtensionFromUrl(String url) {
        if (url == null) return "";
        int hash = url.lastIndexOf('#');
        if (hash > 0) url = url.substring(0, hash);
        int query = url.lastIndexOf('?');
        if (query > 0) url = url.substring(0, query);
        String name = url.substring(url.lastIndexOf('/') + 1);
        for (int i = 0; i < name.length(); i++) { char c = name.charAt(i); if (c > 127 || !Character.isLetterOrDigit(c) && "_.-()%".indexOf(c) < 0) return ""; }
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }
    public boolean hasMimeType(String type) { return Types.extension(type) != null; }
    public boolean hasExtension(String extension) { return Types.ofExtension(extension) != null; }
    public String getMimeTypeFromExtension(String extension) { return Types.ofExtension(extension); }
    public String getExtensionFromMimeType(String type) { return Types.extension(type); }
}
