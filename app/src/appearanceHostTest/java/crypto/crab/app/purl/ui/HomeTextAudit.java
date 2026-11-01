package crypto.crab.app.purl.ui;

import android.text.Layout;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/**
 * P-054 Home cycle 7: the one strict text rule shared by the Home host matrices. An ordinary word of a label, title, caption or paragraph is shown whole:
 * no line ends between two letters or digits of it (automatic hyphenation counts as a break), no ordinary word is wider than its text box, no glyph line
 * leaves its box, nothing is ellipsized or clipped vertically. There is no word-count or "long paragraph" exemption: a failing text is a violation.
 * <p>
 * Only data tokens (a URL, an onion or I2P b32 host name) are distinct: they have no spaces to break at, so the rule records them in {@code tokens} as evidence
 * instead of a violation. Valid existing boundaries (spaces, hyphens, dashes and slashes inside an ordinary word) stay legitimate line ends. Home's own texts
 * contain no data token, and the tests assert that {@code tokens} stays empty for them, so nothing ordinary can hide behind this rule.
 */
final class HomeTextAudit {
    private HomeTextAudit() {}

    /** A URL, an onion host or an I2P host (including b32): the only words that may break inside themselves. */
    static boolean dataToken(final String word) {
        final String lower = word.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("://") || lower.contains(".onion") || lower.contains(".i2p");
    }

    private static boolean wordChar(final char c) { return Character.isLetterOrDigit(c); }

    /** The unbreakable pieces of a whitespace-free word: a hyphen, dash or slash inside it is a legitimate line end that stays on the first piece. */
    static String[] pieces(final String word) { return word.split("(?<=[-‐‑‒–—/])"); }

    static void wholeText(final TextView t, final String where, final List<String> bad, final List<String> tokens) {
        final Layout layout = t.getLayout();
        if (layout == null || t.getText().length() == 0) return;
        final CharSequence text = layout.getText();
        final String shown = "\"" + t.getText() + "\"";
        for (int line = 0; line < layout.getLineCount(); line++) {
            if (layout.getEllipsisCount(line) > 0) bad.add(where + " " + shown + " is ellipsized");
            if (layout.getLineLeft(line) < -0.5f || layout.getLineRight(line) > layout.getWidth() + 0.5f)
                bad.add(where + " " + shown + " line " + line + " glyphs leave the text box (" + layout.getLineLeft(line) + ".." + layout.getLineRight(line) + " of " + layout.getWidth() + ")");
            final int end = layout.getLineEnd(line);
            if (line + 1 < layout.getLineCount() && end > 0 && end < text.length() && wordChar(text.charAt(end - 1)) && wordChar(text.charAt(end))) {
                int s = end, e = end;
                while (s > 0 && !Character.isWhitespace(text.charAt(s - 1))) s--;
                while (e < text.length() && !Character.isWhitespace(text.charAt(e))) e++;
                final String word = text.subSequence(s, e).toString();
                if (dataToken(word)) tokens.add(where + " data token \"" + word + "\" breaks inside itself");
                else bad.add(where + " breaks the ordinary word \"" + word + "\" inside itself (line " + line + ", text box " + layout.getWidth() + "px, word " + t.getPaint().measureText(word) + "px): " + shown);
            }
        }
        for (final var word : text.toString().split("\\s+")) {
            if (word.isEmpty()) continue;
            if (dataToken(word)) continue;
            for (final var piece : pieces(word))
                if (t.getPaint().measureText(piece) > layout.getWidth() + 0.5f)
                    bad.add(where + " ordinary word \"" + piece + "\" is wider than its text box (" + t.getPaint().measureText(piece) + " > " + layout.getWidth() + "): " + shown);
        }
        final int need = layout.getHeight() + t.getCompoundPaddingTop() + t.getCompoundPaddingBottom();
        if (need > t.getHeight() + 1) bad.add(where + " " + shown + " glyphs clipped vertically (" + need + " > " + t.getHeight() + ")");
    }

    /** The pane's maximum scroll offset. */
    static int range(final ScrollView pane) {
        return Math.max(0, pane.getChildAt(0).getHeight() + pane.getPaddingTop() + pane.getPaddingBottom() - pane.getHeight());
    }

    /**
     * Complete content of a scrolling pane: scrolled to its end, the pane really sits at its maximum offset and the lowest shown view of its column ends
     * inside the viewport (above the given obstruction); scrolled back to the start, the first view begins at the top. The offset is restored afterwards.
     */
    static void reachesBothEnds(final ScrollView pane, final View content, final int obstruction, final String where, final List<String> bad) {
        final View column = pane.getChildAt(0);
        final int keep = pane.getScrollY();
        final int range = range(pane);
        pane.scrollTo(0, range);
        if (pane.getScrollY() < range - 1) bad.add(where + ": the pane cannot scroll to its end (" + pane.getScrollY() + " < " + range + ")");
        int lowest = 0;
        for (final View v : all(column)) if (v.getVisibility() == View.VISIBLE && shown(v, column)) lowest = Math.max(lowest, bottomIn(v, column));
        final int atEnd = lowest - pane.getScrollY();
        if (atEnd > pane.getHeight() - obstruction + 1)
            bad.add(where + ": at the end of its scroll the lowest control still ends at " + atEnd + " of a " + (pane.getHeight() - obstruction) + "px viewport");
        pane.scrollTo(0, 0);
        if (pane.getScrollY() != 0) bad.add(where + ": the pane cannot return to its start");
        pane.scrollTo(0, Math.min(keep, range));
    }

    static List<View> all(final View root) {
        final var found = new java.util.ArrayList<View>();
        found.add(root);
        if (root instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) found.addAll(all(group.getChildAt(i)));
        return found;
    }

    static boolean shown(final View view, final View stop) {
        for (View v = view; v != null; v = v.getParent() instanceof View p ? p : null) {
            if (v.getVisibility() != View.VISIBLE) return false;
            if (v == stop) return true;
        }
        return false;
    }

    static int bottomIn(final View v, final View root) {
        int y = v.getHeight();
        for (View p = v; p != root; p = (View) p.getParent()) y += p.getTop();
        return y;
    }
}
