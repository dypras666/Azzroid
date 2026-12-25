package android.webkit;

/** Takes an answer that comes later. */
public interface ValueCallback<T> {
    void onReceiveValue(T value);
}
