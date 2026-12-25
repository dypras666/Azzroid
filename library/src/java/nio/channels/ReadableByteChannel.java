package java.nio.channels;

import java.io.IOException;
import java.nio.ByteBuffer;

public interface ReadableByteChannel extends Channel {
    /** How many bytes came; -1 at the end. */
    int read(ByteBuffer to) throws IOException;
}
