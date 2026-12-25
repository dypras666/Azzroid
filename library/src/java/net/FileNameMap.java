package java.net;

/** From the name of a file to its MIME type. */
public interface FileNameMap {
    String getContentTypeFor(String name);
}
