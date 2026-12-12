package crypto.crab.app.purl.ui;

/** Whole-draft admission only. Do not trim or normalize a character of a nonblank draft. */
final class CleaningInput {
    private CleaningInput() { }

    static boolean blank(CharSequence value) {
        if (value == null) return true;
        for (int i = 0; i < value.length(); i++) {
            final char c = value.charAt(i);
            if (!Character.isWhitespace(c) && !Character.isSpaceChar(c) && c != '\u0085') return false;
        }
        return true;
    }
}
