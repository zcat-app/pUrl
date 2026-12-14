package crypto.crab.app.purl.ui.cleaning;

import java.util.regex.Pattern;

import crypto.crab.app.purl.utils.BookmarkUrlValidator;

/** Single-address admission after ACTION_SEND extraction. Never changes the draft or grants a visit. */
public final class CleaningAddress {
    public enum Problem { NONE, TEXT, MULTIPLE, SCHEME, MISSING_HOST, MISSING_SCHEME, MALFORMED }
    private static final Pattern SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*:");

    private CleaningAddress() { }

    public static boolean space(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\u0085';
    }

    private static int start(String source) {
        int i = 0;
        while (i < source.length() && space(source.charAt(i))) i++;
        return i;
    }

    private static int end(String source, int first) {
        int i = source.length();
        while (i > first && space(source.charAt(i - 1))) i--;
        return i;
    }

    public static String core(String source) {
        final int first = start(source);
        return source.substring(first, end(source, first));
    }

    static String padded(String source, String result) {
        final int first = start(source);
        final int last = end(source, first);
        if (first == 0 && last == source.length()) return result;
        return source.substring(0, first) + result + source.substring(last);
    }

    public static Problem problem(String source) {
        final var value = core(source);
        if (BookmarkUrlValidator.isValid(value)) return Problem.NONE;
        if (RawSharedLinks.candidates(value).size() > 1) return Problem.MULTIPLE;
        final int host = value.regionMatches(true, 0, "https://", 0, 8) ? 8
                : value.regionMatches(true, 0, "http://", 0, 7) ? 7 : 0;
        if (host > 0 && (value.length() == host || "/?#:".indexOf(value.charAt(host)) >= 0))
            return Problem.MISSING_HOST;
        if (value.regionMatches(true, 0, "http:", 0, 5)
                || value.regionMatches(true, 0, "https:", 0, 6)) return Problem.MALFORMED;
        int limit = 0;
        while (limit < value.length() && "/?#:".indexOf(value.charAt(limit)) < 0) limit++;
        if (value.substring(0, limit).contains(".") && BookmarkUrlValidator.isValid("https://" + value))
            return Problem.MISSING_SCHEME;
        return SCHEME.matcher(value).find() ? Problem.SCHEME : Problem.TEXT;
    }
}
