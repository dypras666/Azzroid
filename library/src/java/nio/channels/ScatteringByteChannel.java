package java.nio.channels;

import java.io.IOException;
import java.nio.ByteBuffer;

public interface ScatteringByteChannel extends ReadableByteChannel {
    long read(ByteBuffer[] to, int from, int n) throws IOException;
    long read(ByteBuffer[] to) throws IOException;
}
