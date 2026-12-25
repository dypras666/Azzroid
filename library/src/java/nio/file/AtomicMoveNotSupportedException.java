package java.nio.file;


public class AtomicMoveNotSupportedException extends FileSystemException {
    public AtomicMoveNotSupportedException(String file, String other, String reason) { super(file, other, reason); }
}
