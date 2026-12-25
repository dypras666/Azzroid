package android.webkit;

/** Why something could not be fetched. */
public abstract class WebResourceError {
    public abstract int getErrorCode();
    public abstract CharSequence getDescription();
}
