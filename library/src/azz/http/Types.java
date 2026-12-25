package azz.http;

import java.util.HashMap;
import java.util.Locale;

/** MIME types and the extensions of files that have them, with the names that Android gives them. */
public final class Types {
    private static final String[] TABLE = {
        "image/png png", "image/jpeg jpg jpeg jpe jfif", "image/gif gif", "image/webp webp", "image/svg+xml svg svgz", "image/x-ms-bmp bmp", "image/x-icon ico cur", "image/heic heic", "image/heif heif", "image/avif avif", "image/tiff tiff tif", "image/x-photoshop psd", "image/x-adobe-dng dng",
        "audio/mpeg mp3 mpga mp2 m4a", "audio/aac aac", "audio/ogg ogg oga opus", "audio/x-wav wav", "audio/flac flac", "audio/midi mid midi kar xmf", "audio/amr amr", "audio/x-ms-wma wma", "audio/x-aiff aif aiff aifc", "audio/x-mpegurl m3u", "audio/basic au snd", "application/x-mpegurl m3u8", "application/dash+xml mpd",
        "video/mp4 mp4 mpg4 mpeg4", "video/m4v m4v", "video/3gpp 3gpp 3gp", "video/3gpp2 3gpp2 3g2", "video/webm webm", "video/x-matroska mkv", "video/avi avi", "video/quicktime mov qt", "video/mpeg mpeg mpg mpe vob", "video/mp2ts ts m2ts", "video/x-ms-wmv wmv", "video/x-flv flv", "video/ogg ogv",
        "text/html html htm", "text/plain txt text log conf ini cfg asc diff", "text/css css", "text/javascript js mjs", "application/json json", "text/xml xml", "text/comma-separated-values csv", "text/calendar ics", "text/x-vcard vcf", "text/markdown md markdown", "text/rtf rtf", "text/x-java java", "text/x-csrc c", "text/x-chdr h", "text/x-c++src cpp cc cxx", "application/xhtml+xml xhtml xht", "application/rss+xml rss", "application/atom+xml atom", "text/tab-separated-values tsv",
        "application/pdf pdf", "application/epub+zip epub", "application/msword doc", "application/vnd.openxmlformats-officedocument.wordprocessingml.document docx", "application/vnd.ms-excel xls", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet xlsx", "application/vnd.ms-powerpoint ppt pps", "application/vnd.openxmlformats-officedocument.presentationml.presentation pptx", "application/vnd.oasis.opendocument.text odt", "application/vnd.oasis.opendocument.spreadsheet ods", "application/vnd.oasis.opendocument.presentation odp", "application/postscript ps ai eps",
        "application/vnd.android.package-archive apk", "application/java-archive jar", "application/zip zip", "application/gzip gz tgz", "application/x-tar tar", "application/x-7z-compressed 7z", "application/rar rar", "application/x-bzip2 bz2", "application/x-xz xz", "application/x-iso9660-image iso", "application/x-debian-package deb", "application/x-bittorrent torrent", "application/octet-stream bin", "application/wasm wasm", "application/x-shockwave-flash swf", "application/x-x509-ca-cert crt", "application/x-pkcs12 p12 pfx", "application/pkix-cert cer", "application/x-pem-file pem",
        "font/ttf ttf", "font/otf otf", "font/woff woff", "font/woff2 woff2", "font/collection ttc",
    };
    /** How files begin. */
    private static final String[] STARTS = {
        "GIF8", "image/gif", "\u0089PNG\r\n\u001a\n", "image/png", "\u00ff\u00d8\u00ff", "image/jpeg", "<!", "text/html", "<html", "text/html", "<head", "text/html", "<body", "text/html", "<?xml ", "application/xml", "II*\0", "image/tiff", "MM\0*", "image/tiff", "#def", "image/x-bitmap", "! xpm2", "image/x-pixmap",
        "\u00ca\u00fe\u00ba\u00be", "application/java-vm", "\u00ac\u00ed", "application/x-java-serialized-object", ".snd", "audio/basic", "dns.", "audio/basic", "RIFF", "audio/x-wav",
    };
    private static HashMap<String, String> types, extensions;

    private static synchronized void load() {
        if (types != null) return;
        HashMap<String, String> t = new HashMap<>();
        extensions = new HashMap<>();
        for (String line : TABLE) {
            String[] w = line.split(" ");
            extensions.put(w[0], w[1]);
            for (int i = 1; i < w.length; i++) t.put(w[i], w[0]);
        }
        types = t;
    }
    /** The type for an extension without its dot, or null. */
    public static String ofExtension(String e) { load(); return e == null ? null : types.get(e.toLowerCase(Locale.ROOT)); }
    public static String extension(String type) { load(); return type == null ? null : extensions.get(type.toLowerCase(Locale.ROOT)); }
    /** From the name of a file or the end of an address. */
    public static String ofFile(String name) {
        int hash = name.lastIndexOf('#'), end = hash < 0 ? name.length() : hash, dot = name.lastIndexOf('.', end - 1);
        return dot < name.lastIndexOf('/', end - 1) || dot < 0 ? null : ofExtension(name.substring(dot + 1, end));
    }
    public static String ofBytes(byte[] b, int n) {
        StringBuilder t = new StringBuilder();
        for (int i = 0; i < n; i++) t.append((char) (b[i] & 255));
        String s = t.toString(), low = s.startsWith("<") || s.startsWith("!") ? s.toLowerCase(Locale.ROOT) : s;
        if (s.startsWith("RIFF") && s.startsWith("WEBP", 8)) return "image/webp";
        for (int i = 0; i < STARTS.length; i += 2) if (low.startsWith(STARTS[i])) return STARTS[i + 1];
        return null;
    }
}
