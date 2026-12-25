package android.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What addresses and numbers look like in texts. */
public class Patterns {
    private Patterns() { }
    private static final String BYTE = "(?:25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9][0-9]|[0-9])";
    /** Letters of all scripts that names of hosts may have; no spaces, signs or special characters. */
    private static final String LETTER = "a-zA-Z0-9\u00a1-\u1fff\u2c00-\ud7ff\uf900-\ufdff\ufe00-\uffef&&[^\u00a0\u1680\u3000]";
    private static final String LABEL = "[" + LETTER + "](?:[" + LETTER + "_\\-]{0,61}[" + LETTER + "])?";
    private static final String TOP = "(?:xn--[a-zA-Z0-9\\-]{0,58}[a-zA-Z0-9]|[a-zA-Z\u00a1-\ud7ff\uf900-\ufdff\ufe00-\uffef]{2,63})";
    /** The endings that are common enough to make an address out of a word without anything before it. */
    private static final String KNOWN = "(?:com|org|net|edu|gov|mil|int|info|biz|name|pro|app|dev|web|site|online|store|shop|blog|cloud|tech|page|link|live|news|media|agency|company|email|design|digital|world|xyz|top|club|space|website|wiki|video|games?|studio|art|bank|asia|mobi|tel|jobs|travel|museum|aero|coop|cat|arpa|xn--[a-zA-Z0-9\\-]+|[a-zA-Z]{2})";
    private static final String AFTER = "(?:[/?#](?:(?:[" + LETTER + ";/?:@&=#~\\-.+!*'(),_$|]|%[a-fA-F0-9]{2}))*)?";
    private static final String USER = "(?:[a-zA-Z0-9$\\-_.+!*'(),;?&=]|%[a-fA-F0-9]{2}){1,64}(?::(?:[a-zA-Z0-9$\\-_.+!*'(),;?&=]|%[a-fA-F0-9]{2}){1,25})?@";
    private static final String SCHEME = "(?i:https?|rtsp|ftp)://";

    @Deprecated public static final String TOP_LEVEL_DOMAIN_STR = KNOWN;
    @Deprecated public static final Pattern TOP_LEVEL_DOMAIN = Pattern.compile(TOP_LEVEL_DOMAIN_STR);
    @Deprecated public static final String TOP_LEVEL_DOMAIN_STR_FOR_WEB_URL = KNOWN;
    @Deprecated public static final String GOOD_IRI_CHAR = "a-zA-Z0-9\u00a0-\ud7ff\uf900-\ufdcf\ufdf0-\uffef";

    public static final Pattern IP_ADDRESS = Pattern.compile("((?:" + BYTE + "\\.){3}" + BYTE + ")");
    private static final String HOST = "(?:" + LABEL + "\\.)+" + TOP, HOST_OR_NUMBER = "(?:" + HOST + "|" + IP_ADDRESS + ")";
    public static final Pattern DOMAIN_NAME = Pattern.compile("(" + HOST + "|" + IP_ADDRESS + ")");
    public static final Pattern WEB_URL = Pattern.compile("(((?:" + SCHEME + "(?:" + USER + ")?)?" + HOST_OR_NUMBER + "(?::\\d{1,5})?)(" + AFTER + ")(?:\\b|$|^))");
    /** For links in texts: without a scheme only with an ending that is known. */
    public static final Pattern AUTOLINK_WEB_URL = Pattern.compile("((?:\\b|$|^)(?<!:\\/\\/)((?:" + SCHEME + "(?:" + USER + ")?(?:" + LABEL + "(?:\\." + LABEL + ")*|" + IP_ADDRESS + ")|(?:" + LABEL + "\\.)+" + KNOWN + "\\b|" + IP_ADDRESS + ")(?::\\d{1,5})?)(" + AFTER + ")(?:\\b|$|^))");
    public static final Pattern EMAIL_ADDRESS = Pattern.compile("[a-zA-Z0-9+._%\\-]{1,256}@[a-zA-Z0-9][a-zA-Z0-9\\-]{0,64}(\\.[a-zA-Z0-9][a-zA-Z0-9\\-]{0,25})+");
    public static final Pattern AUTOLINK_EMAIL_ADDRESS = Pattern.compile("((?:\\b|$|^)(?:[" + LETTER + "+._%\\-]{1,64})@" + HOST + "(?:\\b|$|^))");
    /** A plus, digits, and between them spaces, dashes, dots and one pair of brackets. */
    public static final Pattern PHONE = Pattern.compile("(\\+[0-9]+[\\- .]*)?(\\([0-9]+\\)[\\- .]*)?([0-9][0-9\\- .]+[0-9])");

    public static final String concatGroups(Matcher matcher) {
        StringBuilder b = new StringBuilder();
        for (int i = 1; i <= matcher.groupCount(); i++) if (matcher.group(i) != null) b.append(matcher.group(i));
        return b.toString();
    }
    public static final String digitsAndPlusOnly(Matcher matcher) {
        StringBuilder b = new StringBuilder();
        for (char c : matcher.group().toCharArray()) if (c == '+' || Character.isDigit(c)) b.append(c);
        return b.toString();
    }
}
