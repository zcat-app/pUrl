package crypto.crab.app.purl.ui.web;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.SpannableStringBuilder;
import android.text.StaticLayout;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.MetricAffectingSpan;
import android.text.style.ReplacementSpan;
import android.widget.TextView;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The viewer's one line-break rule for non-editable addresses, hosts, paths and file names (P-054 B/E DESIGN "line-break rule"). A line
 * may end only after a delimiter that is followed by a letter or digit, never before a delimiter, never inside {@code https:} and never
 * inside a letter/digit run. The characters are NEVER changed: the view's text is exactly the canonical value (so getText(), selection,
 * Copy/Share, process-text, drag, assist/TextClassifier and accessibility node text are all canonical), and the rule is carried by
 * display-only {@link Unit} spans.
 *
 * <p>Technique. A {@link ReplacementSpan} is an object for the line breaker, with a break opportunity on both sides and none inside, so a
 * span over a single delimiter cannot stop a break BEFORE it. Instead the value is cut at its permitted break points into units (a label
 * with its trailing delimiters, e.g. {@code utm_}, {@code source=}, {@code example.}), and each unit is one atomic span that draws exactly
 * its own characters: lines can then end only between units. A range never lives on this layout: the owner view switches to the platform's ordinary
 * wrapping while text is selected (see {@link ViewerUrlTextView}), so the handles, keyboard selection and the selected and copied characters are
 * character-exact; a unit's partial measure serves only the inactive state (carets, accessibility character rectangles). The owner changes the units
 * of its shown buffer in place ({@link SpanBuffer#unitsChanged}): the text itself is never set again for the same value.
 *
 * <p>Right-to-left text. The platform's bidi algorithm sees every unit as one neutral object, so the order of units inside a right-to-left run, and the
 * order inside a unit at its edges, cannot come from the layout. The units are therefore drawn, measured and hit-tested from the PARAGRAPH's own bidi
 * levels ({@link Plan#levels}), run by run in visual order, and on every line a right-to-left run that crosses a unit boundary is made one unit together
 * with the units it touches ({@link #crossings}), only within that line, so each break the platform chose stays a break.
 *
 * <p>Over-wide units. A unit wider than the text area cannot stay whole. It is first cut at its own internal {@code -} and {@code _}
 * boundaries (a letter or digit follows, on a grapheme boundary); a piece that still does not fit is NOT spanned when it holds no multi-unit grapheme
 * cluster, so the platform's emergency break cuts it (the only case the rule lets break inside a token, and then character-precise for selection). A piece
 * that does hold one (a combining sequence, ZWJ emoji, Indic conjunct) is cut by line fill instead, one unit per line-sized chunk ({@link #fillPiece}): at
 * a word boundary of the script (ICU's line breaker, which knows the Thai, Lao, Khmer and Myanmar dictionaries) where one fits, otherwise at a grapheme
 * boundary, so no emergency cut separates a cluster and the span count follows the lines, not the characters.
 *
 * <p>Cost. {@link #plan} is one linear pass over the value (a grapheme-boundary test only at candidate cut points). The owner view applies
 * the spans once, at the real width, and again only when the width leaves the interval in which the same units fit
 * ({@link Applied#lo}..{@link Applied#hi}). Each span carries its measured width, so layout makes no per-unit measurement call. No input is capped.
 */
final class ViewerUrlBreaks {
    private ViewerUrlBreaks() { }

    /** What the value is; the Clear skin's delimiter set depends on it (B DESIGN), Zorro uses one set for all. */
    enum Kind {
        /** An address, or prose around addresses: host labels break after dots, path/query/fragment after {@code / ? & # = -}. */
        URL,
        /** A host or a bare name: after dots and hyphens in Zorro, after dots in Clear. */
        HOST,
        /** A file name: after {@code - _} (Clear), {@code / ? & # = . - _} (Zorro). */
        FILE,
        /** A saved path: also after the directory separator. */
        PATH
    }

    /**
     * Draws and measures exactly the characters it covers; its only effect is that a line may end on either side of the unit. A unit made by
     * the owner carries its measured width (the owner re-measures whenever the paint changes); {@code new Unit()} measures live.
     */
    static final class Unit extends ReplacementSpan {
        private final int width, length;
        private final Metrics shared; // one measurement per Unicode block for every unit of one span set (null: the paint's own metrics, measured live)
        private final byte[] levels; // the paragraph's bidi levels when this unit holds right-to-left characters (null: left to right throughout)
        private int[] runs; // this unit's level runs in visual order (start, end pairs), from levels
        Unit() { this(-1, 0, null, null); }
        Unit(int width, int length, Metrics shared) { this(width, length, shared, null); }
        Unit(int width, int length, Metrics shared, byte[] levels) { this.width = width; this.length = length; this.shared = shared; this.levels = levels; }
        boolean bidi() { return levels != null; }
        /** The width the layout gives this unit (a unit drawn from the levels: as drawn, once measured). */
        int width() { return levels != null && cached != null ? (int) Math.ceil(cached[2 * length]) : width; }
        Metrics metrics() { return shared; }
        @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            // A line made only of replaced runs takes its height from what the spans report: give it the paint's own metrics, or the line
            // collapses to zero height and its baseline lands on the line's top edge (the text is then drawn above the view).
            if (fm != null) {
                if (shared == null) paint.getFontMetricsInt(fm);
                else shared.fill(fm, paint, text, start, end);
            }
            // The platform also asks for a PART of the run (a caret, a selection edge inside the unit; a run always starts at the unit's own start). Only the whole run uses the
            // cached width. A part is the platform's own run advance over the unit, which is also what ordinary text reports, INSIDE a cluster too (a conjunct's carets are
            // shared out as the font's ligature carets say, not as the width of a shorter text would); a unit with right-to-left characters answers the caret of that
            // offset in its visual arrangement (see extents).
            // a unit drawn from the paragraph's levels is as wide as it is drawn: its run advances in visual order (a sum of one-pass advances may differ by a few pixels)
            if (width >= 0 && end - start == length) return levels != null && start + length <= text.length() ? (int) Math.ceil(extentsOf(paint, text, start)[2 * length]) : width;
            if (width >= 0 && length > 0 && end > start && start + length <= text.length()) {
                if (levels != null) return (int) Math.ceil(caret(paint, text, start, end - start));
                return (int) Math.ceil(paint.getRunAdvance(text, start, start + length, start, start + length, false, end));
            }
            return (int) Math.ceil(paint.measureText(text, start, end));
        }

        /** The visual order of this unit's level runs (UAX #9 rule L2 over the paragraph's levels): the order ordinary text draws them in, for this unit's characters. */
        private int[] runs(int start) {
            if (runs == null) runs = visualRuns(levels, start, start + length);
            return runs;
        }

        /** The advances of the characters of one directional run, as ordinary text measures them for its character bounds (API 34) or as the shaper reports them. */
        private static float[] runAdvances(Paint paint, CharSequence text, int from, int to, boolean rtl) {
            final float[] out = new float[to - from];
            if (android.os.Build.VERSION.SDK_INT >= 34) paint.getRunCharacterAdvance(text, from, to, from, to, rtl, from, out, 0);
            else {
                final char[] chars = android.text.TextUtils.substring(text, from, to).toCharArray();
                paint.getTextRunAdvances(chars, 0, chars.length, 0, chars.length, rtl, out, 0);
            }
            return out;
        }

        /**
         * The primary caret of {@code offset} (a count of this unit's characters) in its visual arrangement, by the platform's own rule ({@code Layout.getPrimaryHorizontal}): the
         * leading edge of the character at the offset in its own direction, except where the character before it is at a LOWER level, where it is that character's trailing edge.
         */
        private float caret(Paint paint, CharSequence text, int start, int offset) {
            final float[] e = extentsOf(paint, text, start);
            if (offset >= length) return e[2 * length]; // total
            final int at = start + offset;
            if (offset > 0 && levels[at - 1] < levels[at]) return (levels[at - 1] & 1) == 1 ? e[2 * (offset - 1)] : e[2 * (offset - 1) + 1];
            return (levels[at] & 1) == 1 ? e[2 * offset + 1] : e[2 * offset];
        }

        private float[] cached; private float cachedSize = -1; private int cachedStart = -1; private android.graphics.Typeface cachedFace;

        /** Left, right of every character of this unit relative to its left edge, then the total width (2 * length + 1 values), in visual order of runs. */
        private float[] extentsOf(Paint paint, CharSequence text, int start) {
            if (cached != null && cachedStart == start && cachedSize == paint.getTextSize() && cachedFace == paint.getTypeface()) return cached;
            final float[] out = new float[2 * length + 1];
            final int[] order = runs(start);
            float x = 0;
            for (int r = 0; r < order.length; r += 2) {
                final int from = order[r], to = order[r + 1];
                final boolean rtl = (levels[from] & 1) == 1;
                final float[] advances = runAdvances(paint, text, from, to, rtl);
                float run = 0;
                for (final float a : advances) run += a;
                float cx = rtl ? x + run : x;
                for (int i = from; i < to; i++) {
                    final int k = 2 * (i - start);
                    if (rtl) { out[k + 1] = cx; cx -= advances[i - from]; out[k] = cx; }
                    else { out[k] = cx; cx += advances[i - from]; out[k + 1] = cx; }
                }
                x += run;
            }
            out[2 * length] = x;
            cached = out; cachedStart = start; cachedSize = paint.getTextSize(); cachedFace = paint.getTypeface();
            return out;
        }

        /**
         * The horizontal extent of every character of this unit as ordinary text reports character rectangles, relative to the unit's start ({@code 2 * length} values: left, right of
         * each character). Left-to-right text: cumulative per-character advances (a cluster's advance belongs to its first character). Text with right-to-left characters: the same
         * advances laid out run by run in the visual order the paragraph's levels give, each run in its own direction (as the platform's own character bounds are made).
         */
        float[] extents(TextPaint paint, CharSequence text, int start) {
            if (levels != null) return java.util.Arrays.copyOf(extentsOf(paint, text, start), 2 * length);
            final float[] out = new float[2 * length];
            final float[] advances = new float[length];
            paint.getTextWidths(text, start, start + length, advances);
            float x = 0;
            for (int i = 0; i < length; i++) { out[2 * i] = x; x += advances[i]; out[2 * i + 1] = x; }
            return out;
        }

        /** The character offset (0..length, relative to the unit) nearest to {@code x} measured from this unit's left edge, as ordinary text would answer it. */
        int offsetAt(TextPaint paint, CharSequence text, int start, float x) {
            if (levels == null) {
                int lo = 0, hi = length, best = 0;
                while (lo <= hi) { final int mid = (lo + hi) >>> 1; if (paint.getRunAdvance(text, start, start + length, start, start + length, false, start + mid) <= x) { best = mid; lo = mid + 1; } else hi = mid - 1; }
                if (best < length && x - paint.getRunAdvance(text, start, start + length, start, start + length, false, start + best) > paint.getRunAdvance(text, start, start + length, start, start + length, false, start + best + 1) - x) best++;
                return best;
            }
            final float[] e = extentsOf(paint, text, start);
            for (int i = 0; i < length; i++) {
                if (x < e[2 * i] || x >= e[2 * i + 1]) continue;
                // the half of the character nearer its leading edge (left for left-to-right, right for right-to-left) is the offset before it
                final boolean rtl = (levels[start + i] & 1) == 1, leftHalf = x < (e[2 * i] + e[2 * i + 1]) / 2;
                return rtl == leftHalf ? i + 1 : i;
            }
            return x <= 0 ? 0 : length;
        }

        @Override public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
            if (levels == null) { canvas.drawText(text, start, end, x, y, paint); return; }
            // each level run in the visual order of the paragraph's own levels, in its own direction: the order and the glyphs ordinary text draws for these characters
            final int[] order = runs(start);
            float at = x;
            for (int r = 0; r < order.length; r += 2) {
                final int from = order[r], to = order[r + 1];
                final boolean rtl = (levels[from] & 1) == 1;
                canvas.drawTextRun(text, from, to, from, to, at, y, rtl, paint);
                at += paint.getRunAdvance(text, from, to, from, to, rtl, to);
            }
        }
    }

    /** The level runs of {@code [start, end)} in visual order (UAX #9 rule L2 applied to the paragraph's levels): start, end pairs. */
    static int[] visualRuns(byte[] levels, int start, int end) {
        int n = 0;
        int[] from = new int[8], to = new int[8];
        for (int i = start; i < end; ) {
            int j = i + 1;
            while (j < end && levels[j] == levels[i]) j++;
            if (n == from.length) { from = java.util.Arrays.copyOf(from, n * 2); to = java.util.Arrays.copyOf(to, n * 2); }
            from[n] = i; to[n] = j; n++; i = j;
        }
        final int[] order = new int[n];
        int high = 0, lowOdd = Integer.MAX_VALUE;
        for (int k = 0; k < n; k++) { order[k] = k; high = Math.max(high, levels[from[k]]); if ((levels[from[k]] & 1) == 1) lowOdd = Math.min(lowOdd, levels[from[k]]); }
        if (lowOdd == Integer.MAX_VALUE) lowOdd = 1;
        for (int level = high; level >= lowOdd; level--) {
            for (int k = 0; k < n; ) {
                if (levels[from[order[k]]] < level) { k++; continue; }
                int m = k;
                while (m < n && levels[from[order[m]]] >= level) m++;
                for (int a = k, b = m - 1; a < b; a++, b--) { final int s = order[a]; order[a] = order[b]; order[b] = s; }
                k = m;
            }
        }
        final int[] out = new int[2 * n];
        for (int k = 0; k < n; k++) { out[2 * k] = from[order[k]]; out[2 * k + 1] = to[order[k]]; }
        return out;
    }

    /**
     * Line metrics of the units of one span set. A unit reports the height of the text it replaces: the paint's own metrics for text the primary font covers, but the metrics of the
     * fonts the platform falls back to for another script (measured: an Arabic line was 22 px high as ordinary text and 18 px as units, so ascenders and marks could clip and every
     * later line sat higher). One one-line layout per Unicode block gives them; units made only of ASCII use the primary metrics, which are measured once.
     */
    static final class Metrics {
        private final int[] primary = new int[6]; // top, ascent, descent, bottom, leading, ready
        private final java.util.HashMap<Character.UnicodeBlock, int[]> blocks = new java.util.HashMap<>();

        void fill(Paint.FontMetricsInt fm, Paint paint, CharSequence text, int start, int end) {
            Character.UnicodeBlock block = null;
            for (int i = start; i < end && i < text.length(); i++) {
                final char c = text.charAt(i);
                if (c >= 0x80) { block = Character.UnicodeBlock.of(Character.codePointAt(text, i)); break; }
            }
            int[] m = block == null ? primary : blocks.get(block);
            if (m == null || m[5] == 0) {
                if (block == null) { paint.getFontMetricsInt(fm); m = primary; }
                else {
                    m = new int[6];
                    final String own = android.text.TextUtils.substring(text, start, end);
                    // Laid out the way a TextView lays out its text (fallback fonts count towards a line), three lines of it: the first line's top, a middle line's ascent and descent and
                    // the last line's bottom are what a line of ordinary text made of these characters gets, so a line of units is exactly as tall as the same line of ordinary text.
                    final String three = own + "\n" + own + "\n" + own;
                    final StaticLayout rows = StaticLayout.Builder.obtain(three, 0, three.length(), new TextPaint(paint), 1 << 20).setIncludePad(true).setUseLineSpacingFromFallbacks(true)
                            .setTextDirection(android.text.TextDirectionHeuristics.LTR).setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE).build();
                    paint.getFontMetricsInt(fm); // the font's own leading
                    if (rows.getLineCount() >= 3) {
                        fm.top = -rows.getLineBaseline(0); fm.ascent = rows.getLineAscent(1); fm.descent = rows.getLineDescent(1);
                        fm.bottom = rows.getLineBottom(rows.getLineCount() - 1) - rows.getLineBaseline(rows.getLineCount() - 1);
                    }
                    blocks.put(block, m);
                }
                m[0] = fm.top; m[1] = fm.ascent; m[2] = fm.descent; m[3] = fm.bottom; m[4] = fm.leading; m[5] = 1;
            }
            fm.top = m[0]; fm.ascent = m[1]; fm.descent = m[2]; fm.bottom = m[3]; fm.leading = m[4];
        }
    }

    /** The units of one canonical value: parallel start/end offsets, in order. Independent of any width. */
    static final class Plan {
        final int[] starts, ends;
        final byte[] levels; // the paragraph's bidi level of every character (left-to-right paragraph), null when the value needs no bidi
        Plan(int[] starts, int[] ends) { this(starts, ends, null); }
        Plan(int[] starts, int[] ends, byte[] levels) { this.starts = starts; this.ends = ends; this.levels = levels; }
        int units() { return starts.length; }
        /** True when {@code [from, to)} holds a character at a right-to-left level (such a unit is drawn from the levels). */
        boolean bidi(int from, int to) { if (levels == null) return false; for (int i = from; i < to; i++) if (levels[i] > 0) return true; return false; }
        /** The levels a unit over {@code [from, to)} carries: the paragraph's, when it holds a right-to-left character. */
        byte[] levelsFor(int from, int to) { return bidi(from, to) ? levels : null; }
    }

    private static final Plan NONE = new Plan(new int[0], new int[0]);

    /**
     * The units of {@code value}: every whitespace-free token that contains {@code ://} or a path slash when {@code urlsOnly} (an address
     * or request label inside a message), otherwise every token (a host, path or file name shown on its own). A token with no permitted break point has no unit.
     */
    static Plan plan(CharSequence value, boolean zorro, Kind kind, boolean urlsOnly) {
        final String text = value.toString();
        final int n = text.length();
        int[] starts = new int[16], ends = new int[16];
        int count = 0;
        final BreakIterator graphemes = BreakIterator.getCharacterInstance(Locale.ROOT);
        graphemes.setText(text);
        int scheme = text.indexOf("://"), slash = text.indexOf('/'), i = 0;
        while (i < n) {
            while (i < n && Character.isWhitespace(text.codePointAt(i))) i += Character.charCount(text.codePointAt(i));
            final int start = i;
            while (i < n && !Character.isWhitespace(text.codePointAt(i))) i += Character.charCount(text.codePointAt(i));
            if (i == start) continue;
            while (scheme >= 0 && scheme < start) scheme = text.indexOf("://", scheme + 1);
            // inside prose an address is a token with a path slash: an absolute address ("://") or a request label such as "host/path"
            while (slash >= 0 && slash < start) slash = text.indexOf('/', slash + 1);
            if (urlsOnly && !(slash >= 0 && slash < i)) continue;
            // the permitted cut points of this token
            int authorityStart = -1, authorityEnd = -1;
            if (kind == Kind.URL) {
                authorityStart = scheme >= start && scheme < i ? scheme + 3 : start;
                authorityEnd = i;
                for (int p = authorityStart; p < i; p++) { final char c = text.charAt(p); if (c == '/' || c == '?' || c == '#') { authorityEnd = p; break; } }
            }
            int unitStart = start;
            for (int p = start; p < i; ) {
                final int cp = text.codePointAt(p), next = p + Character.charCount(cp);
                if (next < i && Character.isLetterOrDigit(text.codePointAt(next))
                        && permits(zorro, kind, cp, p, authorityStart, authorityEnd) && graphemes.isBoundary(next)) {
                    if (count == starts.length) { starts = java.util.Arrays.copyOf(starts, count * 2); ends = java.util.Arrays.copyOf(ends, count * 2); }
                    starts[count] = unitStart; ends[count] = next; count++;
                    unitStart = next;
                }
                p = next;
            }
            // the token's last unit; a token with no cut point is itself one unit when the whole value is the subject (a long unbroken
            // name must stay whole at grapheme boundaries too), and none inside prose
            if (unitStart > start || !urlsOnly) {
                if (count == starts.length) { starts = java.util.Arrays.copyOf(starts, count * 2); ends = java.util.Arrays.copyOf(ends, count * 2); }
                starts[count] = unitStart; ends[count] = i; count++;
            }
        }
        return count == 0 ? NONE : new Plan(java.util.Arrays.copyOf(starts, count), java.util.Arrays.copyOf(ends, count), levels(text));
    }

    /**
     * The bidi level of every character of {@code text} as ordinary text resolves it in the view's left-to-right paragraph(s), or null when no character needs the
     * bidi algorithm. Units are objects for the platform's bidi algorithm (one neutral U+FFFC each), so the levels of the characters they cover are taken from the text
     * itself, here; the units draw, measure and hit-test from them (see {@link Unit}) and the owner groups a right-to-left run that crosses units ({@link #crossings}).
     */
    static byte[] levels(String text) {
        final char[] chars = text.toCharArray();
        if (!java.text.Bidi.requiresBidi(chars, 0, chars.length)) return null;
        final java.text.Bidi bidi = new java.text.Bidi(text, java.text.Bidi.DIRECTION_LEFT_TO_RIGHT);
        final byte[] out = new byte[chars.length];
        for (int r = 0; r < bidi.getRunCount(); r++) java.util.Arrays.fill(out, bidi.getRunStart(r), bidi.getRunLimit(r), (byte) bidi.getRunLevel(r));
        return out;
    }

    /** True when a line may end after the delimiter {@code cp} at {@code at} (the caller checked a letter or digit follows). */
    private static boolean permits(boolean zorro, Kind kind, int cp, int at, int authorityStart, int authorityEnd) {
        if (zorro) return "/?&#=.-_".indexOf(cp) >= 0;
        return switch (kind) {
            case URL -> at < authorityStart ? cp == '/' && at == authorityStart - 1 // the second slash of "://"
                    : at < authorityEnd ? cp == '.' : "/?&#=-".indexOf(cp) >= 0;
            case HOST -> cp == '.';
            case FILE -> cp == '-' || cp == '_';
            case PATH -> cp == '/' || cp == '-' || cp == '_';
        };
    }

    /**
     * The advance of every character of {@code value} in {@code base}: one shaping pass (one native call) however many units there are.
     * Valid only where no caller span changes the font (then a unit's width is the sum of its characters' advances).
     */
    static float[] advances(CharSequence value, TextPaint base) {
        final String text = value.toString();
        final float[] advances = new float[text.length()];
        new TextPaint(base).getTextWidths(text, 0, text.length(), advances);
        return advances;
    }

    /**
     * Unit widths for one paint state: from {@code advances} when given, otherwise each unit is measured with the caller's metric-affecting
     * spans that cover it (a typeface or size span over part of a message), as the layout will.
     */
    static float[] widths(CharSequence value, Plan plan, TextPaint base, List<MetricAffectingSpan> callerSpans, Spanned callerText, float[] advances) {
        final String text = value.toString();
        final float[] out = new float[plan.units()];
        final TextPaint paint = new TextPaint(base);
        for (int u = 0; u < out.length; u++) {
            if (advances != null) { float sum = 0; for (int i = plan.starts[u]; i < plan.ends[u]; i++) sum += advances[i]; out[u] = (float) Math.ceil(sum); continue; }
            paint.set(base);
            for (final MetricAffectingSpan span : callerSpans) {
                if (callerText.getSpanStart(span) < plan.ends[u] && callerText.getSpanEnd(span) > plan.starts[u]) span.updateMeasureState(paint);
            }
            out[u] = (float) Math.ceil(paint.measureText(text, plan.starts[u], plan.ends[u]));
        }
        return out;
    }

    /**
     * The buffer that carries the unit spans, built because the stock containers are quadratic in their span count in THREE places that a long
     * address with many units hits (host measurements, 16,000 spans -> 64,000 spans, each x4 input: {@code SpannableStringBuilder.setSpan} 235 -> 3,704 ms,
     * {@code SpannableString.setSpan} 176 -> 2,834 ms, the copy constructor 63 -> 986 ms, and {@code nextSpanTransition}, which the platform's
     * {@code MeasuredParagraph}/{@code TextLine} call once per run, 64 -> 385 ms at 4,413 -> 12,201 spans = 86-92% of such a layout). The units are
     * disjoint, ordered and never edited, so this buffer keeps them in sorted arrays OUTSIDE the stock span tree (append O(1), query O(log N + k)) and
     * serves them through the same {@code Spanned} methods; every other span (selection, the TextView's own watcher, caller styles) stays in the stock
     * container. Answers are the stock ones (asserted against a stock buffer); an edit of the text drops the units (they are display-only).
     */
    static class SpanBuffer extends SpannableStringBuilder {
        private Unit[] units = new Unit[16];
        private int[] starts = new int[16], ends = new int[16];
        private int count;
        private java.util.IdentityHashMap<Object, Integer> positions;

        SpanBuffer(CharSequence text) { super(text); }

        private int positionOf(Object what) {
            if (positions == null) { positions = new java.util.IdentityHashMap<>(); for (int i = 0; i < count; i++) positions.put(units[i], i); }
            final Integer at = positions.get(what);
            return at == null ? -1 : at;
        }

        private void insert(int at, Unit unit, int start, int end) {
            if (count == units.length) { units = java.util.Arrays.copyOf(units, count * 2); starts = java.util.Arrays.copyOf(starts, count * 2); ends = java.util.Arrays.copyOf(ends, count * 2); }
            if (at < count) {
                System.arraycopy(units, at, units, at + 1, count - at); System.arraycopy(starts, at, starts, at + 1, count - at); System.arraycopy(ends, at, ends, at + 1, count - at);
                positions = null;
            }
            units[at] = unit; starts[at] = start; ends[at] = end; count++;
            if (positions != null) positions.put(unit, at);
        }

        private void remove(int at) {
            System.arraycopy(units, at + 1, units, at, count - at - 1); System.arraycopy(starts, at + 1, starts, at, count - at - 1); System.arraycopy(ends, at + 1, ends, at, count - at - 1);
            count--; units[count] = null; positions = null;
        }

        @Override public void setSpan(Object what, int start, int end, int flags) {
            if (!(what instanceof Unit unit)) { super.setSpan(what, start, end, flags); return; }
            if (start < 0 || end > length() || start > end) throw new IndexOutOfBoundsException("unit " + start + "-" + end + " in " + length());
            final int old = positionOf(unit);
            if (old >= 0) remove(old);
            int at = count;
            while (at > 0 && starts[at - 1] > start) at--; // append in the normal (ascending) case
            insert(at, unit, start, end);
        }

        @Override public void removeSpan(Object what) {
            if (what instanceof Unit) { final int at = positionOf(what); if (at >= 0) remove(at); }
            else super.removeSpan(what);
        }

        @Override public void clearSpans() { super.clearSpans(); java.util.Arrays.fill(units, 0, count, null); count = 0; positions = null; }

        @Override public SpannableStringBuilder replace(int start, int end, CharSequence tb, int tbstart, int tbend) {
            clearUnitsOnly();
            return super.replace(start, end, tb, tbstart, tbend);
        }

        private void clearUnitsOnly() { java.util.Arrays.fill(units, 0, count, null); count = 0; positions = null; }

        /** Drops every unit without telling anyone (the owner tells the layout once, {@link #unitsChanged}). */
        void clearUnits() { clearUnitsOnly(); }

        /** The units, in order: their count, and each unit's span. */
        int unitCount() { return count; }
        int unitStart(int i) { return starts[i]; }
        int unitEnd(int i) { return ends[i]; }
        Unit unit(int i) { return units[i]; }

        /** Replaces every unit inside {@code [from, to)} by {@code unit} over exactly that range (silently; see {@link #unitsChanged}). */
        void replaceUnits(int from, int to, Unit unit) {
            int first = firstEndingAtOrAfter(from + 1), last = first;
            while (last < count && starts[last] < to) last++;
            if (last > first) {
                System.arraycopy(units, last, units, first, count - last); System.arraycopy(starts, last, starts, first, count - last); System.arraycopy(ends, last, ends, first, count - last);
                java.util.Arrays.fill(units, count - (last - first), count, null);
                count -= last - first;
            }
            positions = null;
            insert(first, unit, from, to);
        }

        /**
         * The units of this buffer were replaced in place: ONE notification to the buffer's span watchers, as if one unit over {@code [start, end)} had been added, so the
         * platform's layout of this text reflows that range once and the view redraws; no text change is reported (the characters are the same), so no text listener, the
         * view's text-changed handling (which would reset the selection machinery) or a text accessibility event sees it. Public API only: {@link android.text.SpanWatcher}.
         */
        void unitsChanged(int start, int end) {
            if (start >= end) return;
            final Unit marker = count > 0 ? units[0] : new Unit();
            for (final android.text.SpanWatcher watcher : getSpans(start, end, android.text.SpanWatcher.class)) watcher.onSpanAdded(this, marker, start, end);
        }

        @Override public int getSpanStart(Object what) { if (what instanceof Unit) { final int at = positionOf(what); return at < 0 ? -1 : starts[at]; } return super.getSpanStart(what); }
        @Override public int getSpanEnd(Object what) { if (what instanceof Unit) { final int at = positionOf(what); return at < 0 ? -1 : ends[at]; } return super.getSpanEnd(what); }
        @Override public int getSpanFlags(Object what) { if (what instanceof Unit) return positionOf(what) < 0 ? 0 : Spanned.SPAN_EXCLUSIVE_EXCLUSIVE; return super.getSpanFlags(what); }

        /** First unit that could overlap a query starting at {@code from} (units are disjoint, so their ends ascend as their starts do). */
        int firstEndingAtOrAfter(int from) {
            int lo = 0, hi = count;
            while (lo < hi) { final int mid = (lo + hi) >>> 1; if (ends[mid] < from) lo = mid + 1; else hi = mid; }
            return lo;
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        @Override public <T> T[] getSpans(int queryStart, int queryEnd, Class<T> kind) {
            final T[] others = super.getSpans(queryStart, queryEnd, kind);
            if (kind == null || count == 0 || !kind.isAssignableFrom(Unit.class)) return others;
            int first = firstEndingAtOrAfter(queryStart), last = first;
            while (last < count && starts[last] <= queryEnd) last++;
            int inside = 0;
            for (int i = first; i < last; i++) if (touches(i, queryStart, queryEnd)) inside++;
            if (inside == 0) return others;
            final T[] result = (T[]) java.lang.reflect.Array.newInstance(kind, others.length + inside);
            System.arraycopy(others, 0, result, 0, others.length);
            int at = others.length;
            for (int i = first; i < last; i++) if (touches(i, queryStart, queryEnd)) result[at++] = (T) units[i];
            return result;
        }

        /** The stock overlap rule: a non-empty span that merely touches a non-empty query is not in it. */
        private boolean touches(int i, int queryStart, int queryEnd) {
            if (starts[i] > queryEnd || ends[i] < queryStart) return false;
            return starts[i] == ends[i] || queryStart == queryEnd || (starts[i] != queryEnd && ends[i] != queryStart);
        }

        @SuppressWarnings({"rawtypes", "unchecked"})
        @Override public int nextSpanTransition(int start, int limit, Class kind) {
            if (kind == null) kind = Object.class;
            int best = limit;
            if (count > 0 && kind.isAssignableFrom(Unit.class)) {
                // the smallest unit boundary above start: the first unit starting above it, or the end of the one that contains it
                int lo = 0, hi = count;
                while (lo < hi) { final int mid = (lo + hi) >>> 1; if (ends[mid] <= start) lo = mid + 1; else hi = mid; }
                if (lo < count) { final int boundary = starts[lo] > start ? starts[lo] : ends[lo]; if (boundary < best) best = boundary; }
            }
            // the stock scan over the few other spans only (this class never stores a unit in the stock container)
            final int others = super.nextSpanTransition(start, best, kind);
            return others < best ? others : best;
        }
    }

    /** The width of {@code [from, to)} as {@link #widths} measures it. */
    static float widthOf(CharSequence value, int from, int to, TextPaint base, List<MetricAffectingSpan> callerSpans, Spanned callerText, float[] advances) {
        if (advances != null) { float sum = 0; for (int i = from; i < to; i++) sum += advances[i]; return (float) Math.ceil(sum); }
        final TextPaint paint = new TextPaint(base);
        for (final MetricAffectingSpan span : callerSpans) if (callerText.getSpanStart(span) < to && callerText.getSpanEnd(span) > from) span.updateMeasureState(paint);
        return (float) Math.ceil(paint.measureText(value, from, to));
    }

    /** Width of a stretch of the value in the paint the layout will use. */
    interface Measurer { float width(int start, int end); }

    /** The shown text and the interval of widths for which it stays right: every spanned piece fits from {@code lo}, every unspanned piece stays too wide up to {@code hi}. */
    static final class Applied {
        final SpannableStringBuilder text;
        final int lo, hi;
        Applied(SpannableStringBuilder text, int lo, int hi) { this.text = text; this.lo = lo; this.hi = hi; }
        boolean valid(int avail) { return avail >= lo && avail <= hi; }
    }

    /**
     * {@code canonical} (with whatever other spans it carries) plus a {@link Unit} for every unit that fits {@code avail}. A unit that does
     * not fit is cut at its internal {@code -}/{@code _} boundaries; each piece that fits is a unit, and a piece that does not is left
     * unspanned for the platform's own emergency break (or filled line by line, {@link #fillPiece}). Characters unchanged. {@code uniformMetrics}
     * (no caller span changes the font) lets the units share one font-metrics measurement.
     */
    static Applied apply(CharSequence canonical, Plan plan, float[] widths, int avail, Measurer measurer, boolean uniformMetrics, float[] advances) {
        return apply(new SpanBuffer(canonical), canonical, plan, widths, avail, measurer, uniformMetrics, advances, Locale.getDefault());
    }

    /** As above, into the units of {@code into} (which holds {@code canonical}'s characters; its other spans are kept), silently: the caller reports the change once. */
    static Applied apply(SpanBuffer into, CharSequence canonical, Plan plan, float[] widths, int avail, Measurer measurer, boolean uniformMetrics, float[] advances, Locale locale) {
        final SpanBuffer out = into; // units go to its own sorted arrays: no quadratic container work (see the class)
        out.clearUnits();
        final Metrics shared = uniformMetrics ? new Metrics() : null;
        final String text = canonical.toString();
        final Fill fill = new Fill(text, locale);
        final int[] bounds = {0, Integer.MAX_VALUE};
        int lo = 0, hi = Integer.MAX_VALUE;
        for (int u = 0; u < plan.units(); u++) {
            if (widths[u] <= avail) { out.setSpan(new Unit((int) Math.ceil(widths[u]), plan.ends[u] - plan.starts[u], shared, plan.levelsFor(plan.starts[u], plan.ends[u])), plan.starts[u], plan.ends[u], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); lo = Math.max(lo, (int) Math.ceil(widths[u])); continue; }
            hi = Math.min(hi, (int) Math.ceil(widths[u]) - 1);
            int from = plan.starts[u];
            final int end = plan.ends[u];
            for (int p = from; p < end; ) {
                final int cp = text.codePointAt(p), next = p + Character.charCount(cp);
                final boolean cut = next < end && (cp == '-' || cp == '_') && Character.isLetterOrDigit(text.codePointAt(next)) && fill.graphemes().isBoundary(next);
                if (cut || next >= end) {
                    final int to = cut ? next : end;
                    if (to > from) {
                        final boolean whole = from == plan.starts[u] && to == end; // no internal boundary found: the unit is the only piece
                        final float w = whole ? widths[u] : measurer.width(from, to);
                        if (!whole && w <= avail) { out.setSpan(new Unit((int) Math.ceil(w), to - from, shared, plan.levelsFor(from, to)), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); lo = Math.max(lo, (int) Math.ceil(w)); }
                        else {
                            if (!whole) hi = Math.min(hi, (int) Math.ceil(w) - 1);
                            bounds[0] = lo; bounds[1] = hi;
                            fillPiece(out, text, fill, from, to, avail, measurer, advances, shared, bounds, plan);
                            lo = bounds[0]; hi = bounds[1];
                        }
                    }
                    from = to;
                }
                p = next;
            }
        }
        return new Applied(out, lo, hi);
    }

    /** The boundary iterators one application needs, created on first use: graphemes, and the script's line-break opportunities for {@link #fillPiece}. */
    private static final class Fill {
        private final String text;
        private final Locale locale;
        private BreakIterator graphemes;
        private android.icu.text.BreakIterator lines;
        Fill(String text, Locale locale) { this.text = text; this.locale = locale == null ? Locale.ROOT : locale; }
        BreakIterator graphemes() { if (graphemes == null) { graphemes = BreakIterator.getCharacterInstance(Locale.ROOT); graphemes.setText(text); } return graphemes; }
        android.icu.text.BreakIterator lines() { if (lines == null) { lines = android.icu.text.BreakIterator.getLineInstance(locale); lines.setText(text); } return lines; }
    }

    /** A letter, digit or mark: the characters of a word, between which a script's line breaker may report a word boundary (Thai, Lao, Khmer, Myanmar). */
    private static boolean wordChar(int cp) {
        if (Character.isLetterOrDigit(cp)) return true;
        final int type = Character.getType(cp);
        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK || type == Character.ENCLOSING_MARK;
    }

    /**
     * A piece that no legal boundary can shorten and that is wider than the line is cut by the platform wherever the line runs out (its emergency break); Minikin keeps surrogate
     * pairs and combining marks together but (measured, API 36) can still separate an Indic conjunct that the Unicode grapheme rule keeps whole. A piece with no multi-unit
     * grapheme cluster is therefore left to the platform exactly as before (a long ASCII, Cyrillic or CJK token costs no span at all). A piece WITH such a cluster is cut here, by
     * greedy line fill: each chunk is the longest run of whole clusters that fits {@code avail}, shortened to the last WORD boundary inside it where one exists (a line-break
     * opportunity of ICU's line breaker between two word characters: the dictionary word boundaries ordinary text wraps Thai, Lao, Khmer and Myanmar at; the design's own
     * delimiters were already cut by the caller), and is one atomic {@link Unit}. Only a word wider than the line is cut at a grapheme boundary, as ordinary text cuts it.
     * The span count follows the lines, so no plain complex-script text is left between many tiny objects (that, not the object count, is what made such a paragraph cost 10-16x
     * plain text), and the widths come from the per-character advances the owner already shaped in one pass (cluster sums; clusters measured one by one only where a caller span
     * changes the font). {@code bounds} (lo, hi) is narrowed by the widths for which this fill stays the same.
     */
    private static void fillPiece(SpanBuffer out, String text, Fill fill, int from, int to, int avail, Measurer measurer, float[] advances, Metrics shared, int[] bounds, Plan plan) {
        final BreakIterator graphemes = fill.graphemes();
        boolean multi = false;
        for (int start = from, stop = graphemes.following(start); !multi && start < to && stop != BreakIterator.DONE; start = stop, stop = graphemes.following(start)) {
            if (Math.min(stop, to) - start > 1) multi = true;
        }
        if (!multi) return;
        int lo = bounds[0], hi = bounds[1];
        for (int start = from; start < to; ) {
            int end = start, word = -1, opportunity = -2;
            float sum = 0, atWord = 0;
            while (end < to) {
                int next = graphemes.following(end);
                if (next == BreakIterator.DONE || next > to) next = to;
                float cluster = 0;
                if (advances != null) { for (int i = end; i < next; i++) cluster += advances[i]; } else cluster = measurer.width(end, next);
                if (end > start && (int) Math.ceil(sum + cluster) > avail) { hi = Math.min(hi, (int) Math.ceil(sum + cluster) - 1); break; }
                sum += cluster; end = next;
                if (end < to) {
                    // the line breaker's next opportunity at or after this cluster end (it moves forward only within a chunk)
                    if (opportunity < end) { opportunity = fill.lines().following(end - 1); if (opportunity == android.icu.text.BreakIterator.DONE) opportunity = Integer.MAX_VALUE; }
                    if (opportunity == end && wordChar(text.codePointBefore(end)) && wordChar(text.codePointAt(end))) { word = end; atWord = sum; }
                }
            }
            // the fill must still reach this far for the same chunk (a narrower line ends it earlier)
            lo = Math.max(lo, Math.min((int) Math.ceil(sum), avail));
            final int cut = end < to && word > start ? word : end;
            final int width = (int) Math.ceil(cut == end ? sum : atWord);
            out.setSpan(new Unit(width, cut - start, shared, plan.levelsFor(start, cut)), start, cut, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (width <= avail) lo = Math.max(lo, width); else hi = Math.min(hi, width - 1);
            start = cut;
        }
        bounds[0] = lo; bounds[1] = hi;
    }

    /**
     * Where the current layout of {@code shown} draws a right-to-left run across a unit boundary: on each line, every maximal run of characters at a non-zero paragraph level
     * (trailing whitespace excluded, as the bidi algorithm resets it) that touches a unit and is not inside a single unit, widened to the units it touches and repeated until
     * it is closed; returned as start, end pairs. Each becomes one unit (drawn from the paragraph's levels), so the run is drawn in ordinary text's order. A pair never spans
     * lines: every break the layout chose stays a break.
     */
    static int[] crossings(SpanBuffer shown, android.text.Layout layout, byte[] levels) {
        int[] out = new int[8];
        int n = 0;
        if (levels == null || layout == null || shown.unitCount() == 0) return new int[0];
        for (int line = 0; line < layout.getLineCount(); line++) {
            final int ls = layout.getLineStart(line), ve = Math.min(layout.getLineVisibleEnd(line), levels.length);
            for (int i = ls; i < ve; ) {
                if (levels[i] == 0) { i++; continue; }
                int gs = i, ge = i;
                while (ge < ve && levels[ge] > 0) ge++;
                boolean grew = true;
                while (grew) {
                    grew = false;
                    for (int k = shown.firstEndingAtOrAfter(gs + 1); k < shown.unitCount() && shown.unitStart(k) < ge; k++) {
                        if (shown.unitStart(k) < gs) { gs = Math.max(ls, shown.unitStart(k)); grew = true; }
                        if (shown.unitEnd(k) > ge) { ge = Math.min(ve, shown.unitEnd(k)); grew = true; }
                    }
                    while (gs > ls && levels[gs - 1] > 0 && levels[gs] > 0) { gs--; grew = true; }
                    while (ge < ve && levels[ge] > 0 && levels[ge - 1] > 0) { ge++; grew = true; }
                }
                // nothing to do when the run is plain text only or lies inside one unit
                int inside = 0, first = -1;
                for (int k = shown.firstEndingAtOrAfter(gs + 1); k < shown.unitCount() && shown.unitStart(k) < ge; k++) { inside++; if (first < 0) first = k; }
                final boolean single = inside == 1 && shown.unitStart(first) == gs && shown.unitEnd(first) == ge;
                if (inside > 0 && !single) {
                    if (n + 2 > out.length) out = java.util.Arrays.copyOf(out, out.length * 2);
                    out[n++] = gs; out[n++] = ge;
                }
                i = Math.max(ge, i + 1);
            }
        }
        return java.util.Arrays.copyOf(out, n);
    }

    /** Shows {@code canonical} in {@code view} under the rule. The view must be a {@link ViewerUrlTextView}; any other view shows plain text. */
    static void show(TextView view, CharSequence canonical, Kind kind, boolean urlsOnly) {
        if (view instanceof ViewerUrlTextView url) { url.setUrlsOnly(urlsOnly); url.setKind(kind); url.setText(canonical); }
        else view.setText(canonical);
    }

    /** The text of a view; every viewer URL surface holds its canonical characters. */
    static String canonicalOf(TextView view) { return view.getText().toString(); }

    static List<MetricAffectingSpan> metricSpans(CharSequence text) {
        final List<MetricAffectingSpan> out = new ArrayList<>();
        if (text instanceof Spanned spanned) for (final MetricAffectingSpan span : spanned.getSpans(0, text.length(), MetricAffectingSpan.class)) if (!(span instanceof ReplacementSpan)) out.add(span);
        return out;
    }
}
