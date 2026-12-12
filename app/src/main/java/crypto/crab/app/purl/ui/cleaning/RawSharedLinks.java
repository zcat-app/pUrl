package crypto.crab.app.purl.ui.cleaning;

import java.util.ArrayList;
import java.util.List;

import crypto.crab.app.purl.utils.BookmarkUrlValidator;

/** Local ACTION_SEND choices. Every entry is an unchanged span of the shared message. */
public final class RawSharedLinks {
    private static final String OPEN = "([<{\"'“‘«「『（";
    private static final String CLOSE = ")]>}\"'”’»」』）";

    private RawSharedLinks() { }

    public static List<String> candidates(final String input) {
        if (input == null) return List.of();
        int first = 0;
        int last = input.length();
        while (first < last && space(input.charAt(first))) first++;
        while (last > first && space(input.charAt(last - 1))) last--;

        final var links = new ArrayList<String>();
        int i = first;
        while (i < last) {
            if (space(input.charAt(i))) {
                i++;
                continue;
            }
            int limit = i;
            while (limit < last && !space(input.charAt(limit))) limit++;
            while (i < limit) {
                if (!input.regionMatches(true, i, "http://", 0, 7)
                        && !input.regionMatches(true, i, "https://", 0, 8)) {
                    // Do not surface an embedded destination inside another scheme.
                    if (input.startsWith("://", i)) break;
                    i++;
                    continue;
                }
                final char previous = i == first ? ' ' : input.charAt(i - 1);
                final int wrapper = OPEN.indexOf(previous);
                if (wrapper < 0 && !space(previous) && ":,;，：".indexOf(previous) < 0) break;

                final int end = wrapper < 0 ? limit : closing(input, i, limit, wrapper);
                if (i == first && end == last) return List.of();
                final var raw = input.substring(i, end);
                if (BookmarkUrlValidator.isValid(raw)) {
                    links.add(raw);
                } else if (end == limit) {
                    // A comma after a bare hostname cannot belong to that host.
                    // Retry once, only when the complete span was invalid.
                    int cut = end;
                    while (cut > i && ",;!，；！".indexOf(input.charAt(cut - 1)) >= 0) cut--;
                    if (cut < end) {
                        final var shorter = input.substring(i, cut);
                        if (BookmarkUrlValidator.isValid(shorter)) links.add(shorter);
                    }
                }
                // Consume even an invalid token once. A query or fragment may itself
                // contain many literal schemes, none of which is a separate choice.
                i = end + 1;
            }
            i = limit;
        }
        return List.copyOf(links);
    }

    private static boolean space(final char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    // Only an explicit opening delimiter licenses removing its matching close.
    // In particular a trailing period, comma or ')' can be part of a URL.
    private static int closing(final String text, int i, final int limit, final int wrapper) {
        final char open = OPEN.charAt(wrapper);
        final char close = CLOSE.charAt(wrapper);
        int depth = 1;
        for (; i < limit; i++) {
            final char c = text.charAt(i);
            if (c == close) {
                // Apostrophes inside a quoted path are legal URL data.
                if (open == close && i + 1 < limit
                        && ",;.!?，。".indexOf(text.charAt(i + 1)) < 0) continue;
                if (--depth == 0) return i;
            } else if (c == open) {
                depth++;
            }
        }
        return limit;
    }
}
