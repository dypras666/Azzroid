package javax.net.ssl;

public class SSLEngineResult {
    public enum Status { BUFFER_UNDERFLOW, BUFFER_OVERFLOW, OK, CLOSED }
    public enum HandshakeStatus { NOT_HANDSHAKING, FINISHED, NEED_TASK, NEED_WRAP, NEED_UNWRAP, NEED_UNWRAP_AGAIN }
    private final Status status;
    private final HandshakeStatus handshake;
    private final int consumed, produced;
    private final long sequence;

    public SSLEngineResult(Status status, HandshakeStatus handshakeStatus, int bytesConsumed, int bytesProduced) { this(status, handshakeStatus, bytesConsumed, bytesProduced, -1); }
    public SSLEngineResult(Status status, HandshakeStatus handshakeStatus, int bytesConsumed, int bytesProduced, long sequenceNumber) {
        if (status == null || handshakeStatus == null || bytesConsumed < 0 || bytesProduced < 0) throw new IllegalArgumentException("Invalid Parameter(s)");
        this.status = status; handshake = handshakeStatus; consumed = bytesConsumed; produced = bytesProduced; sequence = sequenceNumber;
    }
    public final Status getStatus() { return status; }
    public final HandshakeStatus getHandshakeStatus() { return handshake; }
    public final int bytesConsumed() { return consumed; }
    public final int bytesProduced() { return produced; }
    public final long sequenceNumber() { return sequence; }
    @Override public String toString() { return "Status = " + status + " HandshakeStatus = " + handshake + "\nbytesConsumed = " + consumed + " bytesProduced = " + produced + (sequence == -1 ? "" : " sequenceNumber = " + Long.toUnsignedString(sequence)); }
}
