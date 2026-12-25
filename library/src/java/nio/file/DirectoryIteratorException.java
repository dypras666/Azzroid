package java.nio.file;

import java.io.IOException;
import java.util.ConcurrentModificationException;


public final class DirectoryIteratorException extends ConcurrentModificationException {
    public DirectoryIteratorException(IOException cause) { initCause(cause); }
    @Override public IOException getCause() { return (IOException) super.getCause(); }
}
