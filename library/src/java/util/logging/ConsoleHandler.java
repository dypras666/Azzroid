package java.util.logging;

public class ConsoleHandler extends StreamHandler {
    public ConsoleHandler() { setOutputStream(System.err); }
    @Override public void publish(LogRecord r) { super.publish(r); flush(); }
    @Override public void close() { flush(); }
}
