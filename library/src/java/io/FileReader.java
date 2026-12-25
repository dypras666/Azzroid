package java.io;

import java.nio.charset.Charset;

/** Reads the text of a file. */
public class FileReader extends InputStreamReader {
    public FileReader(String file) throws FileNotFoundException { super(new FileInputStream(file)); }
    public FileReader(File file) throws FileNotFoundException { super(new FileInputStream(file)); }
    public FileReader(FileDescriptor fd) { super(new FileInputStream(fd)); }
    public FileReader(String file, Charset charset) throws IOException { super(new FileInputStream(file), charset); }
    public FileReader(File file, Charset charset) throws IOException { super(new FileInputStream(file), charset); }
}
