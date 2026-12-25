package azz.nio;

import java.io.FileDescriptor;

/** A channel that a Poller can wait for. */
interface Polled {
    FileDescriptor file();
    /** What to ask `poll` for when these operations are wanted: Flow.IN, Flow.OUT or 0. */
    int events(int ops);
    /** Which operations `poll` means when it says this. */
    int ready(int events);
}
