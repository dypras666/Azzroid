package azz;

/** What web pages and downloads need from the app around them; carried out by src/ui/html.rs. */
public final class App {
    /** The app's own Context. It is an Object because this is compiled without Android's classes. */
    public static native Object context();
    /** Say, once, what does not work here. */
    public static native void report(String what);
    /** A text of Azzroid's own, given in English, in the language of the person who uses it. */
    public static native String word(String s);
    /** An HTML page as what a WebView shows: title, base address, where it leads by itself, and then texts and pictures {address, width, words, link}. */
    public static native Object[] page(String html, boolean dark);
}
