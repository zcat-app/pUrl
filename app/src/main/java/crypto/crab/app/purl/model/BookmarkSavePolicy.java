package crypto.crab.app.purl.model;

import java.util.Objects;

import crypto.crab.app.purl.utils.BookmarkUrlValidator;

/** Manual Saved edits only. Import and export keep their independent D-3 limits. */
public final class BookmarkSavePolicy {
    public static final int MAX_NAME = 200, MAX_TOPIC = 60;
    public static final int MAX_URL = 2048, MAX_NOTE = 2048;

    public enum Status {
        FITS, AT_LIMIT, UNCHANGED_LONG_URL, BLOCKS_BACKUP, REQUIRED, TOO_LONG, MALFORMED;

        public boolean refused() {
            return this == REQUIRED || this == TOO_LONG || this == MALFORMED;
        }
    }

    public static Status url(String value, String original) {
        if (value == null || value.isEmpty()) return Status.REQUIRED;
        final long bytes = utf8(value);
        if (bytes < 0) return Status.MALFORMED;
        if (bytes < MAX_URL) return Status.FITS;
        if (bytes == MAX_URL) return Status.AT_LIMIT;
        if (!value.equals(original)) return Status.TOO_LONG;
        return bytes > BookmarkTransferCodec.MAX_URL ? Status.BLOCKS_BACKUP : Status.UNCHANGED_LONG_URL;
    }

    public static Status name(String value, UrlRecord original) {
        final boolean unchanged = original != null && Objects.equals(value, original.name);
        if (!unchanged && oversized(value, MAX_NAME)) return Status.TOO_LONG;
        if (!unchanged && (value == null || value.codePoints().allMatch(c ->
                c <= ' ' || Character.isWhitespace(c) || Character.isSpaceChar(c)))) return Status.REQUIRED;
        return field(value, unchanged, BookmarkTransferCodec.MAX_NAME);
    }

    public static Status topic(String value, UrlRecord original) {
        final boolean unchanged = original != null && Objects.equals(value, original.topic);
        if (!unchanged && oversized(value, MAX_TOPIC)) return Status.TOO_LONG;
        return field(value, unchanged, BookmarkTransferCodec.MAX_TOPIC);
    }

    public static boolean oversized(String value, int limit) {
        return value != null && (value.length() > limit * 2 || value.codePointCount(0, value.length()) > limit);
    }

    /** Validate the retained parts separately so a cut through a surrogate pair cannot
     * silently join it to an unrelated incoming character. Drafts are always bounded. */
    public static Status metadataEdit(int limit, CharSequence draft, int first, int last,
                                      CharSequence source, int start, int end) {
        if (end - start > 2 * limit) return Status.TOO_LONG;
        if (utf8(draft, 0, first) < 0 || utf8(draft, last, draft.length()) < 0
                || utf8(source, start, end) < 0) return Status.MALFORMED;
        int points = Character.codePointCount(draft, 0, first)
                + Character.codePointCount(draft, last, draft.length())
                + Character.codePointCount(source, start, end);
        return points <= limit ? Status.FITS : Status.TOO_LONG;
    }

    public static Status description(String value, UrlRecord original) {
        if (original != null && Objects.equals(value, original.description))
            return field(value, true, BookmarkTransferCodec.MAX_DESCRIPTION);
        return field(value, false, MAX_NOTE);
    }

    /** Count the retained ranges and incoming slice without building an over-limit draft.
     * A range that would split a surrogate pair is invalid. */
    public static Status noteEdit(CharSequence draft, int first, int last,
                                  CharSequence source, int start, int end) {
        final long before = utf8(draft, 0, first);
        final long after = utf8(draft, last, draft.length());
        if (before < 0 || after < 0) return Status.MALFORMED;
        final long retained = before + after;
        final long removed = utf8(draft, first, last);
        final long ceiling = Math.max(MAX_NOTE, retained + removed - 1);
        if (retained + end - start > ceiling) return Status.TOO_LONG;
        final long inserted = utf8(source, start, end);
        if (inserted < 0) return Status.MALFORMED;
        return retained + inserted <= ceiling ? Status.FITS : Status.TOO_LONG;
    }

    public static boolean noteAtLimit(CharSequence note) {
        return note.length() <= MAX_NOTE && utf8(note, 0, note.length()) == MAX_NOTE;
    }

    private static Status field(String value, boolean unchanged, int limit) {
        if (value == null) return Status.FITS;
        final long bytes = utf8(value);
        if (bytes >= 0 && bytes <= limit) return Status.FITS;
        if (unchanged) return Status.BLOCKS_BACKUP;
        return bytes < 0 ? Status.MALFORMED : Status.TOO_LONG;
    }

    static boolean accepts(UrlRecord draft, UrlRecord original) {
        return !url(draft.url, original == null ? null : original.url).refused()
                && ((original != null && draft.url.equals(original.url)) || BookmarkUrlValidator.isValid(draft.url))
                && !name(draft.name, original).refused()
                && !topic(draft.topic, original).refused()
                && !description(draft.description, original).refused();
    }

    // Count exact, unnormalized bytes without allocating an encoded copy or replacing lone surrogates.
    private static long utf8(String value) {
        return utf8(value, 0, value.length());
    }

    private static long utf8(CharSequence value, int start, int end) {
        long count = 0;
        for (int i = start; i < end; i++) {
            final char c = value.charAt(i);
            if (c < 0x80) count++;
            else if (c < 0x800) count += 2;
            else if (Character.isHighSurrogate(c)) {
                if (++i == end || !Character.isLowSurrogate(value.charAt(i))) return -1;
                count += 4;
            } else if (Character.isLowSurrogate(c)) return -1;
            else count += 3;
        }
        return count;
    }

    private BookmarkSavePolicy() { }
}
