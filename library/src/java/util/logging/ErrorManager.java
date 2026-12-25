package java.util.logging;

/** Told when a handler itself has trouble. */
public class ErrorManager {
    public static final int GENERIC_FAILURE = 0, WRITE_FAILURE = 1, FLUSH_FAILURE = 2, CLOSE_FAILURE = 3, OPEN_FAILURE = 4, FORMAT_FAILURE = 5;
    private boolean said;
    public synchronized void error(String message, Exception e, int code) {
        if (said) return;
        said = true;
        System.err.println("java.util.logging.ErrorManager: " + code + (message == null ? "" : ": " + message));
        if (e != null) e.printStackTrace();
    }
}
