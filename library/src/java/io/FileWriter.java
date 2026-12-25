package java.io;

import java.nio.charset.Charset;

/** Writes text to a file. */
public class FileWriter extends OutputStreamWriter {
    public FileWriter(String file) throws IOException { super(new FileOutputStream(file)); }
    public FileWriter(String file, boolean append) throws IOException { super(new FileOutputStream(file, append)); }
    public FileWriter(File file) throws IOException { super(new FileOutputStream(file)); }
    public FileWriter(File file, boolean append) throws IOException { super(new FileOutputStream(file, append)); }
    public FileWriter(FileDescriptor fd) { super(new FileOutputStream(fd)); }
    public FileWriter(String file, Charset charset) throws IOException { super(new FileOutputStream(file), charset); }
    public FileWriter(String file, Charset charset, boolean append) throws IOException { super(new FileOutputStream(file, append), charset); }
    public FileWriter(File file, Charset charset) throws IOException { super(new FileOutputStream(file), charset); }
    public FileWriter(File file, Charset charset, boolean append) throws IOException { super(new FileOutputStream(file, append), charset); }
}
