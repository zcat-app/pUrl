package crypto.crab.app.purl.ui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.text.NoCopySpan;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ReplacementSpan;
import android.text.style.StrikethroughSpan;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.Arrays;

/**
 * Display-only line-break opportunities for a read-only URL. The rule (B/E design): a URL may break only AFTER {@code ://}, a host-label dot and
 * {@code / ? & # = -} (the dash only before a letter or digit), never BEFORE one of them, never inside {@code https:} and never inside a letter or
 * digit run unless a single label is wider than the whole line.
 * <p>
 * The text is never changed: no character is added and the view keeps the exact source string, so Copy, Share, process-text, drag, selection offsets
 * and accessibility text/selection all see the real characters. Android's line breaker treats a {@link ReplacementSpan} as an object that may break on BOTH
 * of its sides, so a span over a lone delimiter would also allow a break before it (the leading "-" of the previous design). The text is therefore
 * partitioned into units, each ending with its delimiter(s): the only boundaries between units are the permitted "after" opportunities, a delimiter can never
 * start a line, and a unit wider than the line is split at grapheme boundaries (never starting a piece with a delimiter) so a long label still wraps.
 * Used for non-editable views ({@link UrlTextView}) and for the Zorro editable fields only while they are not focused ({@link UrlEditText});
 * a focused editable field keeps its plain string for the caret, selection and IME composing.
 * <p>
 * There is no length cutoff and no merging: every admitted text (up to the session's 256 KiB) gets one unit per opportunity (a run of ASCII letters and digits
 * between ASCII spaces is left to the platform, which breaks around it exactly as a unit would). The work is linear in the text:
 * one pass over the characters, one width measurement per unit, and for a unit wider than the line one {@link Paint#breakText} per line-sized piece. The platform's
 * stock span container is what is not linear: every layout run asks it for the next span transition, and a {@link SpannableStringBuilder} answers by searching
 * all of its spans (131,065 units of a 262,144-character link took 121 s on the host). {@link Shaped} therefore keeps the units as an immutable sorted array and
 * answers by binary search, which lays the same text out in about half a second, with every offset, selection and highlight exact.
 */
final class UrlBreaks {
    private UrlBreaks() { }

    /** Delimiters that may end a unit and that must never begin a line. */
    static final String LINE_START_PROHIBITED = "-./?&#=_";

    /** Marks a text as shaped for one available width, so an unchanged text and width are not shaped again. */
    static final class Shape {
        final int width;
        final boolean extended, host;
        Shape(int width, boolean extended, boolean host) { this.width = width; this.extended = extended; this.host = host; }
    }

    /** Whether {@code text} already carries the break units for exactly this width and break table (a URL, with its host labels). */
    static boolean isShaped(CharSequence text, int available, boolean extended) { return isShaped(text, available, extended, true); }

    /** The same for a text that is or is not a URL ({@code host}: whether text before the first {@code / ? #} is a host with labels). */
    static boolean isShaped(CharSequence text, int available, boolean extended, boolean host) {
        if (!(text instanceof Shaped shaped) || shaped.shape == null) return false;
        final var shape = shaped.shape;
        return shape.width == available && shape.extended == extended && shape.host == host;
    }

    /** Whether the shaped text of {@code view} is currently shown with ordinary wrapping (a selection exists). */
    static boolean isPlainDisplay(TextView view) { return view.getText() instanceof Shaped shaped && shaped.plainDisplay; }

    /**
     * Switches the shaped text of {@code view} between the design wrapping and ordinary Android wrapping WITHOUT replacing the text object (so the selection, the
     * cursor and every listener are untouched): the units are withdrawn from, or offered again to, the layout, and the layout is made again at once.
     * <p>
     * It is made again through the platform's relayout of a view whose width is fixed (setting the hint the view already has): the new layout replaces the old one
     * directly. Setters that change the layout's parameters drop the layout first instead, and the editor then discards its selection controller (the touch offsets a
     * long click or a double tap is about to use, its drag state), stops the selection action mode, and a controller made again later rewrites a backward keyboard
     * selection forward. A view whose width follows its text still takes that path (the platform's choice). Returns whether anything changed.
     */
    static boolean setPlainDisplay(TextView view, boolean plain) {
        if (!(view.getText() instanceof Shaped shaped) || shaped.plainDisplay == plain) return false;
        shaped.plainDisplay = plain;
        view.setHint(view.getHint());
        rebuildNow(view);
        return true;
    }

    /**
     * Makes the layout of {@code view} at once, at the size it already has. A view must not be without a layout while a selection exists (the platform ends the
     * selection and its action mode when it finds the selection controller without one), and the parent re-measures on its next pass anyway.
     */
    static void rebuildNow(TextView view) {
        if (view.getWidth() <= 0 || view.getMeasuredWidth() <= 0) return;
        final int heightSpec = view.getLayoutParams() != null && view.getLayoutParams().height == android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                ? View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED) : View.MeasureSpec.makeMeasureSpec(view.getHeight(), View.MeasureSpec.EXACTLY);
        view.measure(View.MeasureSpec.makeMeasureSpec(view.getMeasuredWidth(), View.MeasureSpec.EXACTLY), heightSpec);
        view.layout(view.getLeft(), view.getTop(), view.getLeft() + view.getMeasuredWidth(), view.getTop() + view.getMeasuredHeight());
    }

    /** The view coordinates of a point inside the character at {@code offset} of the CURRENT layout (a quarter of the way into it). */
    static float[] pointForOffset(TextView view, int offset) { return pointForOffset(view, offset, 0.25f); }

    /** The same at {@code fraction} (0..1) of the character's width. */
    static float[] pointForOffset(TextView view, int offset, float fraction) {
        final Layout layout = view.getLayout();
        final int line = layout.getLineForOffset(offset);
        final int next = Math.min(view.length(), offset + 1);
        final float left = layout.getPrimaryHorizontal(offset);
        final float width = next > offset && layout.getLineForOffset(next) == line ? layout.getPrimaryHorizontal(next) - left : 8f;
        return new float[]{left + width * fraction + view.getTotalPaddingLeft() - view.getScrollX(), (layout.getLineTop(line) + layout.getLineBottom(line)) / 2f + view.getTotalPaddingTop() - view.getScrollY()};
    }

    /**
     * How far into its character a pointer at ({@code x}, {@code y}) is, on the CURRENT layout: the run of pixels on that line that the view's own offset query maps to
     * {@code offset} (a character inside a display unit has no caret positions of its own), clamped away from the edges. A quarter when the pointer is not on that character.
     */
    static float fractionOf(TextView view, int offset, float x, float y) {
        final int from = Math.max(0, (int) x - 80), to = Math.min(view.getWidth(), (int) x + 80), at = (int) x;
        int first = -1, last = -1;
        if (at >= from && at < to && leftToRightAround(view, offset) && view.getOffsetForPosition(at, y) == offset) {
            // a left-to-right line maps the pixels to offsets in order, so the pixels of this offset are one run around the pointer: found from there (a long press on a
            // character costs about its width in queries instead of the whole window's 160)
            first = last = at;
            while (first > from && view.getOffsetForPosition(first - 1, y) == offset) first--;
            while (last + 1 < to && view.getOffsetForPosition(last + 1, y) == offset) last++;
        } else
            for (int probe = from; probe < to; probe++)
                if (view.getOffsetForPosition(probe, y) == offset) { if (first < 0) first = probe; last = probe; }
        if (first < 0 || x < first || x > last + 1) return 0.25f;
        return Math.min(0.95f, Math.max(0.05f, (x - first) / (last + 1 - first)));
    }

    /** Whether the lines around {@code offset} (its own and its neighbours, which covers a line end) are left-to-right paragraphs with no right-to-left or other bidirectional character. */
    private static boolean leftToRightAround(TextView view, int offset) {
        final Layout layout = view.getLayout();
        if (layout == null) return false;
        final int line = layout.getLineForOffset(Math.min(Math.max(0, offset), view.length()));
        final int top = Math.max(0, line - 1), bottom = Math.min(layout.getLineCount() - 1, line + 1);
        for (int l = top; l <= bottom; l++) if (layout.getParagraphDirection(l) != Layout.DIR_LEFT_TO_RIGHT) return false;
        final int start = layout.getLineStart(top), end = layout.getLineEnd(bottom);
        final char[] characters = Unit.chars(view.getText(), start, end);
        return !java.text.Bidi.requiresBidi(characters, 0, characters.length);
    }

    /**
     * What a gesture keeps after its layout changed under the pointer: where the touched character now is ({@link #x}, {@link #y}, view coordinates) and the shift that is added to the
     * view coordinates of the pointer's events (or of the platform's offset query) so that the platform sees the pointer where the character is. The shift is measured from how far
     * the view really moved on the screen. The platform may move the view once more right after the re-aim: a scrolling parent reveals the view that took focus, and when a layout is
     * pending (the re-aim requested one) it does so only in its next layout pass, which an input event of the same frame precedes. That movement is followed until the end of the
     * first frame drawn after the re-aim ({@link #followReveal}), whatever the order of events and frames; movement made while this view handles a MOVE (the platform revealing a
     * growing selection) and anything after that frame (the user's scroll) are the platform's own business.
     */
    static final class Aim {
        final float x, y;
        float shiftX, shiftY;
        private final float baseX, baseY;
        private int originX, originY;
        private boolean settled;
        Aim(float x, float y, float shiftX, float shiftY, int originX, int originY) {
            this.x = x; this.y = y; this.shiftX = baseX = shiftX; this.shiftY = baseY = shiftY; this.originX = originX; this.originY = originY;
        }
        /** The same shift for the next gesture of a quick sequence (the lines have not changed since), measured from where {@code view} stands now. */
        Aim again(View view) {
            final int[] now = new int[2];
            view.getLocationOnScreen(now);
            return new Aim(x, y, shiftX, shiftY, now[0], now[1]).followReveal(view);
        }
        /** The shift with the view's movement since the re-aim, until the reveal has been followed (then it stays). */
        void rebase(View view) {
            if (settled) return;
            final int[] now = new int[2];
            view.getLocationOnScreen(now);
            shiftX = baseX + now[0] - originX;
            shiftY = baseY + now[1] - originY;
        }
        /** {@code view} moved from {@code before} while it handled a MOVE: not a reveal of the re-aim, so not followed. */
        void handled(View view, int[] before) {
            if (settled) return;
            final int[] now = new int[2];
            view.getLocationOnScreen(now);
            originX += now[0] - before[0];
            originY += now[1] - before[1];
        }
        /**
         * Follows the view's movement until the first frame after now has been drawn: the frame's layout pass runs the parent's deferred reveal and its pre-draw the view's own; the
         * shift is fixed by a message posted from that pre-draw, i.e. after the whole frame and before any later input.
         */
        Aim followReveal(View view) {
            view.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    view.getViewTreeObserver().removeOnPreDrawListener(this);
                    view.post(() -> { rebase(view); settled = true; });
                    return true;
                }
            });
            return this;
        }
    }

    /**
     * The layout of {@code view} has just changed under a pointer that touched, or a caret that stood at, {@code (targetX, targetY)} on the character {@code intended}, in view
     * coordinates while the view stood at {@code origin} on the screen. The nearest scrolling ancestor is scrolled so that the character comes back to where it was on the screen
     * (as far as the scroll range allows; the wrapping is the only thing that moved it). {@code fraction}: how far into the character the pointer was, kept.
     */
    static Aim reaim(TextView view, int intended, float targetX, float targetY, float fraction, int[] origin) {
        final float[] at = pointForOffset(view, Math.min(Math.max(0, intended), view.length()), fraction);
        final int[] before = new int[2], after = new int[2];
        view.getLocationOnScreen(before);
        scrollBy(view, Math.round(before[1] + at[1] - origin[1] - targetY));
        view.getLocationOnScreen(after);
        return new Aim(at[0], at[1], at[0] - targetX + (after[0] - origin[0]), at[1] - targetY + (after[1] - origin[1]), after[0], after[1]).followReveal(view);
    }

    /** Where {@code view} is on the screen now. */
    static int[] onScreen(View view) {
        final int[] at = new int[2];
        view.getLocationOnScreen(at);
        return at;
    }

    private static void scrollBy(View view, int dy) {
        if (dy == 0) return;
        for (var parent = view.getParent(); parent instanceof View ancestor; parent = ancestor.getParent())
            if (ancestor instanceof android.widget.ScrollView || ancestor instanceof androidx.core.widget.NestedScrollView) { ancestor.scrollTo(ancestor.getScrollX(), ancestor.getScrollY() + dy); return; }
    }

    /** A synthetic DOWN at ({@code x}, {@code y}) of the same kind of pointer as {@code like}, to be handed to the platform's own touch handling and then recycled by the caller. */
    static MotionEvent down(MotionEvent like, long eventTime, float x, float y) {
        final var properties = new MotionEvent.PointerProperties();
        properties.id = 0;
        properties.toolType = like.getToolType(0);
        final var coordinates = new MotionEvent.PointerCoords();
        coordinates.x = x;
        coordinates.y = y;
        coordinates.pressure = 1f;
        coordinates.size = 1f;
        return MotionEvent.obtain(like.getDownTime(), eventTime, MotionEvent.ACTION_DOWN, 1, new MotionEvent.PointerProperties[]{properties}, new MotionEvent.PointerCoords[]{coordinates},
                like.getMetaState(), like.getButtonState(), 1f, 1f, like.getDeviceId(), 0, like.getSource(), 0);
    }

    /** Whether {@code text} carries display units that an editable field must not keep while it is being edited. */
    static boolean isShaped(CharSequence text) { return text instanceof Shaped shaped && shaped.shape != null; }

    /** A copy of {@code source} with the break units for {@code available} pixels: one bulk object, so a view lays it out once. */
    static Spannable shaped(CharSequence source, Paint paint, int available, boolean extended) { return shaped(source, paint, available, extended, true); }

    /**
     * {@code host} is true for a URL. A parameter's "name = value" text is not one: without a {@code ://} its beginning is not a host, so its dashes,
     * dots and underscores break like those of a path instead of being kept whole as host-label characters.
     */
    static Spannable shaped(CharSequence source, Paint paint, int available, boolean extended, boolean host) {
        final String url = source.toString();
        final var cuts = new Cuts();
        if (!url.isEmpty() && available > 0) units(url, paint, available, extended, host, cuts);
        return new Shaped(url, source, url.isEmpty() ? null : new Shape(available, extended, host), cuts.units());
    }

    /**
     * A copy of {@code source} without any display unit; the characters and every other copyable span are unchanged. The units are never copied (rather
     * than copied and removed one by one, which searches the span table for each removal), so this stays linear for a text of any admitted length.
     */
    static Spannable plain(CharSequence source) {
        final var copy = new SpannableStringBuilder(source.toString());
        if (source instanceof Spanned spanned)
            for (final Object span : others(source)) copy.setSpan(span, spanned.getSpanStart(span), spanned.getSpanEnd(span), spanned.getSpanFlags(span));
        return copy;
    }

    /** The spans of {@code source} that a copy keeps: everything except the units, the marker and the platform's own no-copy spans (selection, composing). */
    private static Object[] others(CharSequence source) {
        if (source instanceof Shaped shaped) return shaped.realSpans();
        if (!(source instanceof Spanned spanned)) return new Object[0];
        final var kept = new ArrayList<Object>();
        for (final Object span : spanned.getSpans(0, source.length(), Object.class))
            if (!(span instanceof Unit || span instanceof Shape || span instanceof NoCopySpan)) kept.add(span);
        return kept.toArray();
    }

    /** The boundaries of the units while they are collected: start and end of each. */
    private static final class Cuts {
        private int[] cuts = new int[192];
        private int count;
        void add(int from, int to) {
            if (2 * count == cuts.length) cuts = Arrays.copyOf(cuts, cuts.length * 2);
            cuts[2 * count] = from; cuts[2 * count + 1] = to;
            count++;
        }
        Unit[] units() {
            final var units = new Unit[count];
            for (int i = 0; i < count; i++) units[i] = new Unit(cuts[2 * i], cuts[2 * i + 1]);
            return units;
        }
    }

    /**
     * The text a shaped view shows: a real {@link SpannableStringBuilder} for the characters, the selection and every other span, plus the display units, which are
     * not spans of that builder but an immutable sorted array answered by binary search ({@link #getSpans}, {@link #nextSpanTransition}). Any in-place edit drops the
     * units and the marker at once (a unit cannot follow an edit), so a stale unit can never be laid out; the owner shapes again at its next measure. A view adopts
     * an instance as it is (its factory), so the units are neither copied nor searched one at a time.
     */
    static final class Shaped extends SpannableStringBuilder {
        private Unit[] units;
        Shape shape;
        /** While a selection exists the same text is laid out with ordinary Android wrapping: the units are not offered to the layout (they stay, so the design wrapping returns). */
        boolean plainDisplay;

        Shaped(String text, CharSequence source, Shape shape, Unit[] units) {
            super(text);
            this.units = units;
            this.shape = shape;
            for (final Object span : others(source)) {
                final var spanned = (Spanned) source;
                setSpan(span, spanned.getSpanStart(span), spanned.getSpanEnd(span), spanned.getSpanFlags(span));
            }
        }

        /** The copyable spans that are real spans of this text (a platform watcher added later is not one of the units). */
        Object[] realSpans() {
            final var found = new ArrayList<Object>();
            for (final Object span : super.getSpans(0, length(), Object.class)) if (!(span instanceof NoCopySpan)) found.add(span);
            return found.toArray();
        }

        private void drop() { units = new Unit[0]; shape = null; }

        @Override public SpannableStringBuilder replace(int start, int end, CharSequence tb, int tbstart, int tbend) { drop(); return super.replace(start, end, tb, tbstart, tbend); }
        @Override public void clearSpans() { drop(); super.clearSpans(); }

        /** The first unit that ends at or after {@code position}. */
        private int firstEndingAtOrAfter(int position) {
            int low = 0, high = units.length;
            while (low < high) { final int mid = (low + high) >>> 1; if (units[mid].end < position) low = mid + 1; else high = mid; }
            return low;
        }

        private int indexOf(Object what) {
            if (!(what instanceof Unit unit)) return -1;
            int low = 0, high = units.length;       // the units are sorted and do not overlap: search by start
            while (low < high) { final int mid = (low + high) >>> 1; if (units[mid].start < unit.start) low = mid + 1; else high = mid; }
            return low < units.length && units[low] == unit ? low : -1;
        }

        /** The platform's overlap rule: touching ends count only when the span or the query is empty. */
        private static boolean overlaps(int spanStart, int spanEnd, int queryStart, int queryEnd) {
            if (spanStart > queryEnd || spanEnd < queryStart) return false;
            return spanStart == spanEnd || queryStart == queryEnd || spanStart != queryEnd && spanEnd != queryStart;
        }

        @SuppressWarnings("unchecked")
        @Override public <T> T[] getSpans(int queryStart, int queryEnd, Class<T> kind) {
            final T[] real = super.getSpans(queryStart, queryEnd, kind);
            final boolean wantUnits = units.length > 0 && !plainDisplay && kind.isAssignableFrom(Unit.class);
            final boolean wantShape = shape != null && kind.isAssignableFrom(Shape.class) && overlaps(0, length(), queryStart, queryEnd);
            if (!wantUnits && !wantShape) return real;
            final var found = new ArrayList<Object>(Arrays.asList((Object[]) real));
            if (wantShape) found.add(shape);
            if (wantUnits)
                for (int i = firstEndingAtOrAfter(queryStart); i < units.length && units[i].start <= queryEnd; i++)
                    if (overlaps(units[i].start, units[i].end, queryStart, queryEnd)) found.add(units[i]);
            return found.toArray((T[]) java.lang.reflect.Array.newInstance(kind, found.size()));
        }

        @Override public int getSpanStart(Object what) { final int i = indexOf(what); return i >= 0 ? units[i].start : what == shape && shape != null ? 0 : super.getSpanStart(what); }
        @Override public int getSpanEnd(Object what) { final int i = indexOf(what); return i >= 0 ? units[i].end : what == shape && shape != null ? length() : super.getSpanEnd(what); }
        @Override public int getSpanFlags(Object what) {
            if (indexOf(what) >= 0) return Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
            return what == shape && shape != null ? Spanned.SPAN_INCLUSIVE_INCLUSIVE : super.getSpanFlags(what);
        }

        @SuppressWarnings("rawtypes")
        @Override public int nextSpanTransition(int start, int limit, Class kind) {
            int next = super.nextSpanTransition(start, limit, kind);
            if (units.length > 0 && !plainDisplay && (kind == null || kind.isAssignableFrom(Unit.class)))
                for (int i = firstEndingAtOrAfter(start); i < units.length && units[i].start < next; i++) {
                    if (units[i].start > start) { next = units[i].start; break; }
                    if (units[i].end > start) { next = Math.min(next, units[i].end); break; }
                }
            return next;
        }
    }

    /**
     * Whether {@code widthSpec} is a zero-width probe: a parent (a constraint layout sizing a column it does not know the width of yet) asks for the view's height at an
     * exact width of 0. A text laid out at that width has one character per line, which for a long link is as many lines as characters (seconds of work, a
     * height of millions of pixels) for an answer the parent replaces at once, so such a probe is answered with one line instead.
     */
    static boolean zeroWidthProbe(TextView view, int widthSpec) {
        return View.MeasureSpec.getMode(widthSpec) == View.MeasureSpec.EXACTLY && view.getText().length() > 0
                && View.MeasureSpec.getSize(widthSpec) - view.getCompoundPaddingLeft() - view.getCompoundPaddingRight() <= 0;
    }

    /** The height of a zero-width probe: one line plus the padding (or the view's minimum), as the heightSpec allows. */
    static int probeHeight(TextView view, int heightSpec) {
        final int one = view.getCompoundPaddingTop() + view.getCompoundPaddingBottom() + view.getLineHeight();
        return View.resolveSize(Math.max(one, view.getMinimumHeight()), heightSpec);
    }

    /**
     * The character offset under a point of {@code view}, in the view's own coordinates (what {@link TextView#getOffsetForPosition} answers). The layout
     * resolves a point inside a unit only to the unit's edges, so a shaped text finds the character from the unit's own advances; the platform's selection,
     * long press, drag and tap code all ask the view through this method.
     */
    static int offsetForPosition(TextView view, float x, float y) {
        final Layout layout = view.getLayout();
        if (layout == null) return -1;
        final float top = Math.min(Math.max(0f, y - view.getTotalPaddingTop()), view.getHeight() - view.getTotalPaddingBottom() - 1) + view.getScrollY();
        final float left = Math.min(Math.max(0f, x - view.getTotalPaddingLeft()), view.getWidth() - view.getTotalPaddingRight() - 1) + view.getScrollX();
        return offsetForHorizontal(layout, view.getPaint(), view.getText(), layout.getLineForVertical((int) top), left);
    }

    /**
     * The offset on {@code line} at {@code horizontal} (layout coordinates). Inside a unit it is the grapheme boundary whose position the layout itself reports
     * ({@link Layout#getPrimaryHorizontal}, the position the caret, the handles and the highlight are drawn at) that is nearest to the point. Anything unusual
     * (right-to-left text, an unshaped text, a point outside every unit) is the layout's own answer, except that a point past a unit is never answered inside it: the layout
     * cannot place an offset inside a unit and answers its START for a point beyond the line's last unit, where an ordinary line answers its end.
     */
    static int offsetForHorizontal(Layout layout, Paint paint, CharSequence text, int line, float horizontal) {
        if (!isShaped(text) || layout.getParagraphDirection(line) != Layout.DIR_LEFT_TO_RIGHT || !(text instanceof Spanned spanned)) return layout.getOffsetForHorizontal(line, horizontal);
        final int lineStart = layout.getLineStart(line), lineEnd = layout.getLineEnd(line);
        int passedFrom = -1, passedTo = -1;
        float passedRight = Float.NEGATIVE_INFINITY;
        for (final Unit unit : spanned.getSpans(lineStart, lineEnd, Unit.class)) {
            final int from = Math.max(lineStart, spanned.getSpanStart(unit)), to = Math.min(lineEnd, spanned.getSpanEnd(unit));
            final float left = layout.getPrimaryHorizontal(from);
            final char[] characters = Unit.chars(text, from, to);
            final float right = left + (float) Math.ceil(paint.measureText(characters, 0, characters.length));    // the unit's own width, as the layout takes it
            if (horizontal >= right && right > passedRight) { passedFrom = from; passedTo = to; passedRight = right; }
            if (horizontal < left || horizontal >= right) continue;
            final boolean wrapped = to == lineEnd && line < layout.getLineCount() - 1;       // the offset after a wrapped line's last character belongs to the next line
            final var graphemes = BreakIterator.getCharacterInstance();
            graphemes.setText(new String(characters));
            int best = from;
            float distance = horizontal - left;
            for (int b = graphemes.next(); b != BreakIterator.DONE; b = graphemes.next()) {
                final int offset = from + b;
                if (offset == to && wrapped) break;
                final float here = Math.abs((offset == to ? right : layout.getPrimaryHorizontal(offset)) - horizontal);
                if (here >= distance) break;       // the positions only grow: the previous boundary was the nearest
                best = offset;
                distance = here;
            }
            return best;
        }
        final int answer = layout.getOffsetForHorizontal(line, horizontal);       // asked only when no unit holds the point (a query of the whole line's runs)
        if (passedFrom < 0 || answer < passedFrom || answer >= passedTo) return answer;
        // the point is past the unit the layout answered inside: its end, or on a wrapped line whose last unit it is, the boundary before that end (as for an ordinary line)
        return passedTo == lineEnd && line < layout.getLineCount() - 1 ? Math.max(passedFrom, step(text, passedTo, -1)) : passedTo;
    }

    /** The offset one grapheme before or after {@code offset} ({@code -1}/{@code 1}), asked of a small window so a huge text costs nothing; {@code offset} itself at the ends. */
    static int step(CharSequence text, int offset, int direction) {
        final int from = Math.max(0, offset - 64), to = Math.min(text.length(), offset + 64);
        final var graphemes = BreakIterator.getCharacterInstance();
        graphemes.setText(TextUtils.substring(text, from, to));
        final int moved = direction > 0 ? graphemes.following(offset - from) : graphemes.preceding(offset - from);
        return moved == BreakIterator.DONE ? offset : from + moved;
    }

    /**
     * Draws and measures exactly the characters it covers, including the strike-through the platform does not apply to replaced runs. The characters are copied
     * into a small array of their own first: a {@link SpannableStringBuilder} measures a range by handing its WHOLE backing array to the native paint on every call
     * (one call per unit, so a text of n characters cost n for each of its units), which a copy of just the unit's characters avoids.
     */
    static final class Unit extends ReplacementSpan {
        final int start, end;
        Unit(int start, int end) { this.start = start; this.end = end; }
        static char[] chars(CharSequence text, int start, int end) {
            final char[] buffer = new char[end - start];
            TextUtils.getChars(text, start, end, buffer, 0);
            return buffer;
        }
        @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            final char[] buffer = chars(text, start, end);
            return (int) Math.ceil(paint.measureText(buffer, 0, buffer.length));
        }
        @Override public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
            final boolean base = paint.isStrikeThruText();
            final Spanned spanned = text instanceof Spanned s ? s : null;
            for (int from = start; from < end; ) {
                final int next = spanned == null ? end : Math.min(end, spanned.nextSpanTransition(from, end, StrikethroughSpan.class));
                paint.setStrikeThruText(base || spanned != null && spanned.getSpans(from, next, StrikethroughSpan.class).length > 0);
                final char[] buffer = chars(text, from, next);
                canvas.drawText(buffer, 0, buffer.length, x, y, paint);
                x += paint.measureText(buffer, 0, buffer.length);
                from = next;
            }
            paint.setStrikeThruText(base);
        }
    }

    /**
     * Adds the units of {@code url} for a line {@code available} pixels wide, measured with {@code paint} (the view's own paint).
     * {@code extended} is the Zorro (E) table: besides the shared opportunities a line may also break after a dot or underscore inside a path,
     * query or fragment (E design: {@code / ? & # = . - _}). Clear (B) keeps its own table.
     */
    private static void units(String url, Paint paint, int available, boolean extended, boolean host, Cuts out) {
        final int length = url.length();
        final int scheme = url.indexOf("://");
        final int hostStart = scheme < 0 ? 0 : scheme + 3;
        int hostEnd = hostStart;
        if (host || scheme >= 0) while (hostEnd < length && "/?#".indexOf(url.charAt(hostEnd)) < 0) hostEnd++;
        int start = 0;
        for (int i = 0; i < length; i++) {
            final char c = url.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                int next = i;
                while (next < length && (Character.isWhitespace(url.charAt(next)) || Character.isSpaceChar(url.charAt(next)))) next++;
                if (i > start && next < length && LINE_START_PROHIBITED.indexOf(url.charAt(next)) >= 0) { i = next - 1; continue; }   // "key =": the delimiter never starts a line
                if (i > start) unit(out, paint, available, url, start, i);
                start = i + 1;
            } else if (breaksAfter(url, i, scheme, hostStart, hostEnd, extended)) {
                int end = i + 1;
                while (end < length && (LINE_START_PROHIBITED.indexOf(url.charAt(end)) >= 0 || isMark(url.charAt(end)))) end++;   // delimiters and combining marks that follow stay with this unit
                unit(out, paint, available, url, start, end);
                start = end;
                i = end - 1;
            }
        }
        if (start < length) unit(out, paint, available, url, start, length);
    }

    /** A combining mark belongs to the character before it: a break in front of it would cut one grapheme. */
    private static boolean isMark(char c) {
        final int type = Character.getType(c);
        return type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK || type == Character.COMBINING_SPACING_MARK;
    }

    /** Whether a line may break after the character at {@code i}. */
    private static boolean breaksAfter(String url, int i, int scheme, int hostStart, int hostEnd, boolean extended) {
        final char c = url.charAt(i);
        if (i < hostStart) return scheme > 0 && i == hostStart - 1 && hostStart < url.length();        // after "://"
        if (i < hostEnd) return c == '.' && i > hostStart && i + 1 < hostEnd
                && Character.isLetterOrDigit(url.charAt(i - 1)) && Character.isLetterOrDigit(url.charAt(i + 1));   // between host labels
        return i + 1 < url.length() && ("/?&#=".indexOf(c) >= 0
                || (c == '-' || extended && (c == '.' || c == '_')) && Character.isLetterOrDigit(url.charAt(i + 1)));
    }

    /**
     * The width of {@code url[from, to)}. Measured on that range alone: {@code Paint.measureText(String, start, end)} hands the WHOLE string to native code on
     * every call, which makes a text of n characters cost n for each of its n/2 units (quadratic).
     */
    private static int width(Paint paint, String url, int from, int to) { return (int) Math.ceil(paint.measureText(url.substring(from, to))); }

    /** How many characters from {@code piece} fit {@code available} pixels, asked of a window that doubles until it holds the answer (never the whole rest of a huge unit). */
    private static int fitting(Paint paint, String url, int piece, int to, int available) {
        int window = Math.min(to - piece, 64);
        while (true) {
            final int fit = Math.max(0, paint.breakText(url.substring(piece, piece + window), true, available, null));
            if (fit < window || piece + window >= to) return fit;
            window = Math.min(to - piece, window * 2);
        }
    }

    /**
     * Whether [from, to) is a run of ASCII letters and digits between ASCII spaces (or the ends of the text). The platform never breaks inside such a run and always
     * may break at the spaces around it, which is exactly what a unit would say, so it needs no unit: ordinary prose then costs what a plain view costs and keeps the
     * platform's own character offsets. (Other scripts, no-break spaces and anything with punctuation keep their units.)
     */
    private static boolean plainWord(String url, int from, int to) {
        if (from > 0 && " \n\t".indexOf(url.charAt(from - 1)) < 0 || to < url.length() && " \n\t".indexOf(url.charAt(to)) < 0) return false;
        for (int i = from; i < to; i++) {
            final char c = url.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9')) return false;
        }
        return true;
    }

    /**
     * One unit [from, to); when it is wider than the line it is cut at grapheme boundaries into pieces that fit and never start with a delimiter.
     * Each piece costs one {@link Paint#breakText} (not one measurement per character) plus a verifying measurement, so a text of any length stays linear.
     */
    private static void unit(Cuts target, Paint paint, int available, String url, int from, int to) {
        final int whole = width(paint, url, from, to);
        if (whole <= available) { if (!plainWord(url, from, to)) target.add(from, to); return; }
        final var graphemes = BreakIterator.getCharacterInstance();
        graphemes.setText(url.substring(from, to));
        int[] cuts = new int[64];
        int count = 0;
        for (int b = graphemes.next(); b != BreakIterator.DONE; b = graphemes.next()) {   // the last cut is 'to'
            if (count == cuts.length) cuts = java.util.Arrays.copyOf(cuts, count * 2);
            cuts[count++] = from + b;
        }
        int piece = from, index = 0;
        while (piece < to) {
            // the furthest cut whose piece still fits; at least one grapheme. breakText proposes it, the measurement below is what decides.
            final int limit = piece + fitting(paint, url, piece, to, available);
            int low = index, high = count - 1, cut = index;
            while (low <= high) {
                final int mid = (low + high) >>> 1;
                if (cuts[mid] <= limit) { cut = mid; low = mid + 1; } else high = mid - 1;
            }
            while (cut > index && width(paint, url, piece, cuts[cut]) > available) cut--;
            while (cut + 1 < count && width(paint, url, piece, cuts[cut + 1]) <= available) cut++;
            // never begin the next piece with a delimiter: give the delimiter's predecessor to the next piece instead
            while (cut > index && cuts[cut] < to && LINE_START_PROHIBITED.indexOf(url.charAt(cuts[cut])) >= 0) cut--;
            target.add(piece, cuts[cut]);      // fits the line
            piece = cuts[cut];
            index = cut + 1;
        }
    }
}
