package java.util.concurrent;

/** What a publisher and those who read from it agree on. */
public final class Flow {
    private Flow() { }
    public interface Publisher<T> { void subscribe(Subscriber<? super T> subscriber); }
    public interface Subscriber<T> { void onSubscribe(Subscription subscription); void onNext(T item); void onError(Throwable throwable); void onComplete(); }
    public interface Subscription { void request(long n); void cancel(); }
    public interface Processor<T, R> extends Subscriber<T>, Publisher<R> { }
    public static int defaultBufferSize() { return 256; }
}
