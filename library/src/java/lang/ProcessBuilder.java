package java.lang;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Would start another program. Nothing can be started here, and the message says so in Android's words. */
public final class ProcessBuilder {
    private List<String> command;
    private File directory;
    private boolean together;
    private final Map<String, String> environment = new HashMap<>(System.getenv());

    public ProcessBuilder(List<String> command) { this.command = Objects.requireNonNull(command); }
    public ProcessBuilder(String... command) { this.command = new ArrayList<>(Arrays.asList(command)); }
    public ProcessBuilder command(List<String> c) { command = Objects.requireNonNull(c); return this; }
    public ProcessBuilder command(String... c) { command = new ArrayList<>(Arrays.asList(c)); return this; }
    public List<String> command() { return command; }
    public Map<String, String> environment() { return environment; }
    public File directory() { return directory; }
    public ProcessBuilder directory(File f) { directory = f; return this; }
    public boolean redirectErrorStream() { return together; }
    public ProcessBuilder redirectErrorStream(boolean on) { together = on; return this; }
    public Process start() throws IOException {
        if (command.isEmpty()) throw new IndexOutOfBoundsException();
        for (String s : command) if (s == null) throw new NullPointerException();
        return Runtime.getRuntime().exec(command.toArray(new String[0]));
    }
}
