package java.nio.channels;

import java.io.IOException;
import java.nio.ByteBuffer;

public interface GatheringByteChannel extends WritableByteChannel {
    long write(ByteBuffer[] from, int at, int n) throws IOException;
    long write(ByteBuffer[] from) throws IOException;
}
