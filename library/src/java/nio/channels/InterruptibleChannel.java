package java.nio.channels;

import java.io.IOException;

/** A channel that another thread may close, which ends whatever waits for it. */
public interface InterruptibleChannel extends Channel {
    void close() throws IOException;
}
