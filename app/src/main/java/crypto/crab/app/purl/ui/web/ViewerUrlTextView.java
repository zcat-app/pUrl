package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.os.Bundle;
import android.text.Selection;
import android.text.Spannable;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import androidx.appcompat.widget.AppCompatTextView;
import crypto.crab.app.purl.ui.AppearanceActivity;

/**
 * A text view for a displayed address, destination, host, file name or saved path. Its text is ALWAYS the canonical value: the viewer's
 * line-break rule ({@link ViewerUrlBreaks}) is carried by display-only unit spans, so {@link #getText()}, the selection, Copy/Share, the
 * process-text menu (including pURL's own edit entry), drag, assist/TextClassifier and accessibility node text all see the real
 * characters and offsets. While no selection exists the units wrap the text; the moment a range appears (long press, extending keys, select-all, an
 * accessibility selection) the view switches to the platform's ordinary wrapping, so a selection and its handles are character-exact, and the design
 * wrapping returns when no range and no action mode remain (see the selection state below).
 *
 * <p>Ownership. {@link #setText} stores the canonical value and shows it plain; it does no layout work, so a hidden view costs nothing.
 * The spans are applied in {@link #onMeasure}, once, at the real width, and again only when the width leaves the interval in which the
 * same units fit. Every such change of units is made IN PLACE in the view's own buffer ({@link ViewerUrlBreaks.SpanBuffer#unitsChanged}): the text is
 * not set again, so no text listener, no text-changed accessibility event and none of the platform's text-changed handling (which resets the selection
 * machinery, its drag and its action mode) sees it. Only a change of buffer kind (a middle-ellipsized one-line value needs the platform's ordinary buffer)
 * sets the same text again, with outside text listeners detached and the selection carried over. A tall value is bounded to a fraction of the screen
 * and scrolls inside the view (a visible scrollbar where the layout declares {@code android:scrollbars}), so the whole address stays reachable.
 */
public final class ViewerUrlTextView extends AppCompatTextView {
    private final boolean ready;
    private boolean urlsOnly, zorro, rebuilding;
    private ViewerUrlBreaks.Kind kind = ViewerUrlBreaks.Kind.URL;
    private ViewerUrlBreaks.Plan plan;
    private CharSequence source = "";
    private float[] widths, advances;
    private int paintKey;
    private ViewerUrlBreaks.Applied applied;
    private boolean appliedSpans;
    private int capPx, wrapLines, wrapAvail = -2, installs;
    private boolean wrapFits, dragging, takesTouch;
    private float touchY;
    private Object wrapSource;
    private float wrapSize;
    private CharSequence handOver;
    // The automatic selection state (human-approved narrow clarification): while an address is being selected it is wrapped by the platform, not by the units.
    private boolean selecting;
    private int downOffset = -1, downChar = -1, liveActionModes, lastAvail = Integer.MAX_VALUE;
    // the current touch: its DOWN point and latest point (view coordinates); while the platform handles that DOWN, or its long press, its press point answers downOffset
    private float downX, downY, lastX, lastY;
    private int lastSource;
    private boolean pinned, inDown;
    private float pinX, pinY;
    // a temporary top inset that keeps the pressed line under the finger while selecting (see holdLine); px the line could not be held (a test observation)
    private int gap, holdResidual;
    // a temporary scroll of the field past the end of its text that keeps a pressed line that moved DOWN under the finger where nothing else can scroll (see holdLine)
    private int over;
    private final int[] lastHold = new int[6]; // the last hold, for the tests: the move of the line, own scroll, inset, ancestor scroll, residual, scroll past the end
    private android.graphics.drawable.Drawable gapDrawable;
    private final java.util.ArrayList<android.text.TextWatcher> watchers = new java.util.ArrayList<>();

    public ViewerUrlTextView(Context context) { this(context, null); }

    public ViewerUrlTextView(Context context, AttributeSet attributes) {
        super(context, attributes);
        // A header field is bounded; a layout whose container scrolls (an Inspector pane, a dialog) declares its own android:maxHeight instead.
        // (TextView measures android:maxHeight only through its line count, so the bound is applied to the measured height here.)
        final int declared = getMaxHeight();
        capPx = declared > 0 ? declared : Math.round(context.getResources().getConfiguration().screenHeightDp * context.getResources().getDisplayMetrics().density * 0.25f);
        zorro = AppearanceActivity.isZorro(context);
        setTextDirection(TEXT_DIRECTION_LTR);
        setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        // The applied text is built once and handed over as the view's own buffer (the default factory would copy every span again).
        setSpannableFactory(new android.text.Spannable.Factory() {
            @Override public android.text.Spannable newSpannable(CharSequence text) {
                return text == handOver && text instanceof ViewerUrlBreaks.SpanBuffer own ? own : super.newSpannable(text);
            }
        });
        ready = true;
        // A value set by the layout's android:text arrives before this constructor body runs; take it as the canonical source now.
        if (getText().length() > 0) { source = new android.text.SpannableStringBuilder(getText()); plan = null; }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) { measureInto(widthSpec, heightSpec); }

    /** The measure pass, also run directly when a selection starts (the platform layout must exist before its handles); lint flags the direct super call. */
    @android.annotation.SuppressLint("WrongCall")
    private void measureInto(int widthSpec, int heightSpec) {
        final int mode = MeasureSpec.getMode(widthSpec);
        final int avail = mode == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE
                : Math.max(0, MeasureSpec.getSize(widthSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight());
        lastAvail = avail;
        boolean spans = true;
        if (wrapLines > 1) {
            // A host that fits its lines wraps (the units keep each line to whole labels); a longer one is one line, ellipsized in the middle
            // so its start and its registrable end both stay visible, with the whole value in the expander and Details.
            if (wrapSource != source || wrapAvail != avail || wrapSize != getTextSize()) {
                settle(avail, true);
                wrapFits = avail == Integer.MAX_VALUE || new StaticLayoutProbe(this, avail).lines() <= wrapLines;
                wrapSource = source; wrapAvail = avail; wrapSize = getTextSize();
            }
            final boolean fits = wrapFits;
            spans = fits;
            if (fits) { if (getMaxLines() != wrapLines) setMaxLines(wrapLines); if (getEllipsize() != null) setEllipsize(null); }
            else { if (getMaxLines() != 1) setMaxLines(1); if (getEllipsize() != TextUtils.TruncateAt.MIDDLE) setEllipsize(TextUtils.TruncateAt.MIDDLE); }
        } else if (getMaxLines() == 1 && getEllipsize() != null) spans = false; // one ellipsized line has no line to break
        settle(avail, spans);
        super.onMeasure(widthSpec, heightSpec);
        if (regroup(avail)) super.onMeasure(widthSpec, heightSpec);
        if (getMeasuredHeight() > capPx) setMeasuredDimension(getMeasuredWidth(), capPx);
    }

    /**
     * Right-to-left runs on this layout that cross a unit boundary become one unit each, within their line ({@link ViewerUrlBreaks#crossings}), so they are drawn in the order
     * ordinary text draws them; the layout reflows in place and is checked again (every pass only joins units inside lines, so the breaks it chose stay; bounded). The grouped
     * units hold for this width only. Left-to-right text never comes here.
     */
    private boolean regroup(int avail) {
        if (!appliedSpans || selecting || plan == null || plan.levels == null || !(getText() instanceof ViewerUrlBreaks.SpanBuffer shown) || getLayout() == null) return false;
        boolean changed = false;
        final TextPaint paint = new TextPaint(getPaint());
        final java.util.List<android.text.style.MetricAffectingSpan> callers = ViewerUrlBreaks.metricSpans(source);
        final android.text.Spanned owner = spanned();
        for (int pass = 0; pass < 4; pass++) {
            final int[] pairs = ViewerUrlBreaks.crossings(shown, getLayout(), plan.levels);
            if (pairs.length == 0) break;
            int from = Integer.MAX_VALUE, to = 0;
            for (int k = 0; k < pairs.length; k += 2) {
                final int a = pairs[k], b = pairs[k + 1];
                final int first = shown.firstEndingAtOrAfter(a + 1);
                final ViewerUrlBreaks.Metrics metrics = first < shown.unitCount() ? shown.unit(first).metrics() : null;
                final float w = ViewerUrlBreaks.widthOf(source, a, b, paint, callers, owner, advances);
                shown.replaceUnits(a, b, new ViewerUrlBreaks.Unit((int) Math.ceil(w), b - a, metrics, plan.levels));
                from = Math.min(from, a); to = Math.max(to, b);
            }
            installs++;
            shown.unitsChanged(from, to);
            applied = new ViewerUrlBreaks.Applied(shown, avail, avail);
            changed = true;
        }
        return changed;
    }

    /**
     * A value taller than its bounded field scrolls by a vertical drag inside the field (the scrollbar shows where), so the whole address
     * is reachable by touch. The drag owns its gesture: when it starts, the platform's pending long-press, tap and pressed state are
     * cancelled (a CANCEL reaches {@code super}), so no later timer starts text selection or leaves the view pressed. A press held past the
     * long-press time in a selectable field is left to text selection (its handles); a field that fits is untouched.
     */
    @Override public boolean onTouchEvent(android.view.MotionEvent event) {
        if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) { downX = event.getX(); downY = event.getY(); lastSource = event.getSource(); }
        lastX = event.getX(); lastY = event.getY();
        final boolean handled = onTouch(event);
        // A field that scrolls takes the whole touch even where it is not clickable or selectable (the Save sheet's address): a parent only hands MOVE events to the child that took DOWN.
        if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) takesTouch = capPx != Integer.MAX_VALUE && getLayout() != null && getLayout().getHeight() + getTotalPaddingTop() + getTotalPaddingBottom() > getHeight();
        else if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP || event.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) { final boolean was = takesTouch; takesTouch = false; downOffset = -1; downChar = -1; return handled || was; }
        return handled || takesTouch;
    }

    private boolean onTouch(android.view.MotionEvent event) {
        if (ready && event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN && isTextSelectable()) {
            downOffset = selecting ? -1 : preciseOffset(event.getX(), event.getY());
            // the character under the finger (an offset at the end of its line belongs to the next line; the finger is on this one)
            downChar = downOffset < 0 || getLayout() == null ? -1 : charUnder(event.getX(), event.getY(), downOffset);
        }
        if (capPx != Integer.MAX_VALUE && getLayout() != null) {
            final int overflow = getLayout().getHeight() + getTotalPaddingTop() + getTotalPaddingBottom() - getHeight();
            if (overflow > 0) {
                switch (event.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN -> {
                        touchY = event.getY(); dragging = false;
                        // The field that can scroll takes the touch from the start: a scrolling parent (the Save sheet) would otherwise claim the first drag before the field's own
                        // slop test ran. It hands the touch back at an end of the address (below).
                        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    case android.view.MotionEvent.ACTION_MOVE -> {
                        final float dy = touchY - event.getY();
                        final boolean held = isTextSelectable() && event.getEventTime() - event.getDownTime() >= android.view.ViewConfiguration.getLongPressTimeout();
                        if (!dragging && !held && Math.abs(dy) > android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                            dragging = true;
                            cancelPlatformGesture(event);
                        }
                        if (dragging) {
                            final int target = getScrollY() + Math.round(dy);
                            // at an end and still pulled that way: the parent may scroll (it is asked again as soon as the finger turns back)
                            final boolean pastEnd = target <= 0 && getScrollY() <= 0 && dy < 0 || target >= overflow && getScrollY() >= overflow && dy > 0;
                            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(!pastEnd);
                            if (!pastEnd) scrollTo(0, Math.max(0, Math.min(overflow, target)));
                            touchY = event.getY();
                            return true;
                        }
                    }
                    case android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        if (dragging) { dragging = false; return true; }
                    }
                    default -> { }
                }
            }
        }
        // The platform handles this DOWN (a double tap selects a word in it and starts its drag): its press point answers the glyph-precise design offset.
        final boolean down = event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN;
        if (down) { inDown = true; pinned = downOffset >= 0; pinX = event.getX(); pinY = event.getY(); }
        try { return super.onTouchEvent(event); } finally { if (down) { inDown = false; pinned = false; } }
    }

    /** Ends the platform's gesture for this touch: its long-press timer, tap and pressed state and the selection controller's pending touch. */
    private void cancelPlatformGesture(android.view.MotionEvent event) {
        cancelLongPress();
        final android.view.MotionEvent cancel = android.view.MotionEvent.obtain(event);
        cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);
        try { super.onTouchEvent(cancel); } finally { cancel.recycle(); }
        setPressed(false);
    }

    /** Measures once, off the layout, how many lines the current text needs at {@code avail}. */
    private static final class StaticLayoutProbe {
        private final int lines;
        StaticLayoutProbe(ViewerUrlTextView v, int avail) {
            final CharSequence text = v.getText();
            lines = text.length() == 0 ? 0 : StaticLayout.Builder.obtain(text, 0, text.length(), v.getPaint(), Math.max(1, avail))
                    .setIncludePad(v.getIncludeFontPadding()).setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE).build().getLineCount();
        }
        int lines() { return lines; }
    }

    @Override public void setText(CharSequence text, BufferType type) {
        if (!ready || rebuilding) { super.setText(text, type); return; }
        final android.text.SpannableStringBuilder own = new android.text.SpannableStringBuilder(text == null ? "" : text);
        // a value copied from another URL view carries that view's unit spans; they belong to its layout, not to this value
        final ViewerUrlBreaks.Unit[] foreign = own.getSpans(0, own.length(), ViewerUrlBreaks.Unit.class);
        for (final ViewerUrlBreaks.Unit unit : foreign) own.removeSpan(unit);
        selecting = false;
        dropGap();
        releaseHold();
        source = own;
        plan = null;
        widths = null;
        applied = null;
        appliedSpans = false;
        // the canonical value, shown plain: the units are applied by the first measure at the real width (a hidden view never pays for them), in place in this
        // buffer; a value that may be shown as one middle-ellipsized line keeps the platform's ordinary buffer (it draws no middle ellipsis for a Spannable one)
        if (ownsBuffer(false)) {
            final ViewerUrlBreaks.SpanBuffer shown = new ViewerUrlBreaks.SpanBuffer(own);
            handOver = shown;
            try { super.setText(shown, BufferType.SPANNABLE); } finally { handOver = null; }
        } else super.setText(own, type == null ? BufferType.NORMAL : type);
    }

    /** True when the shown text is (or must become) the owner's own buffer: always while selectable or carrying units; not for a middle-ellipsized line. */
    private boolean ownsBuffer(boolean units) {
        return units || isTextSelectable() || getEllipsize() == null;
    }

    @Override public void addTextChangedListener(android.text.TextWatcher watcher) {
        if (watcher != null) watchers.add(watcher);
        super.addTextChangedListener(watcher);
    }

    @Override public void removeTextChangedListener(android.text.TextWatcher watcher) {
        watchers.remove(watcher);
        super.removeTextChangedListener(watcher);
    }

    /** Make the applied spans match {@code avail} (or none when {@code spans} is false), rebuilding the text only when they differ. */
    private void settle(int avail, boolean spans) {
        if (!ready || source.length() == 0) return;
        if (selecting) spans = false; // an address being selected is wrapped by the platform
        if (plan == null) plan = ViewerUrlBreaks.plan(source, zorro, kind, urlsOnly);
        if (plan.units() == 0) return;
        if (!spans) { if (appliedSpans || hasUnits()) install(avail, false); return; }
        if (widths == null || key() != paintKey) { widths = measureUnits(); paintKey = key(); applied = null; }
        if (!appliedSpans || applied == null || !applied.valid(avail)) install(avail, true);
    }

    /** Everything that changes how wide a unit is drawn; a change re-measures the units (the spans carry their widths). */
    private int key() {
        final TextPaint paint = getPaint();
        return java.util.Objects.hash(paint.getTextSize(), paint.getTypeface() == null ? 0 : paint.getTypeface().hashCode(), paint.getLetterSpacing(), paint.getTextScaleX(),
                paint.getFontFeatureSettings(), paint.getFontVariationSettings(), paint.getTextSkewX(), paint.isFakeBoldText());
    }

    private float[] measureUnits() {
        final java.util.List<android.text.style.MetricAffectingSpan> callers = ViewerUrlBreaks.metricSpans(source);
        advances = callers.isEmpty() ? ViewerUrlBreaks.advances(source, getPaint()) : null;
        return ViewerUrlBreaks.widths(source, plan, getPaint(), callers, spanned(), advances);
    }

    private android.text.Spanned spanned() { return source instanceof android.text.Spanned s ? s : new android.text.SpannableString(source); }

    private void install(int avail, boolean spans) {
        if (plan == null) plan = ViewerUrlBreaks.plan(source, zorro, kind, urlsOnly);
        final boolean units = spans && plan.units() > 0;
        if (units && (widths == null || key() != paintKey)) { widths = measureUnits(); paintKey = key(); }
        installs++;
        // In place: the units of the shown buffer change and the layout is told once; the text, the selection and every platform state stay.
        if (getText() instanceof ViewerUrlBreaks.SpanBuffer shown && ownsBuffer(units)) {
            if (units) applied = applyInto(shown, avail); else { shown.clearUnits(); applied = null; }
            appliedSpans = units;
            shown.unitsChanged(0, shown.length());
            return;
        }
        // A change of buffer kind (or a value that a layout set before this view was ready): the same text again as the new buffer.
        final CharSequence shown;
        final boolean own = ownsBuffer(units);
        if (own) { final ViewerUrlBreaks.SpanBuffer next = new ViewerUrlBreaks.SpanBuffer(source); applied = units ? applyInto(next, avail) : null; shown = next; }
        else { applied = null; shown = source; }
        final boolean selectable = isTextSelectable() && getText() instanceof Spannable;
        final int a = selectable ? Selection.getSelectionStart(getText()) : -1, b = selectable ? Selection.getSelectionEnd(getText()) : -1;
        // The platform keeps state that must survive a rebuild in NoCopySpan markers of the buffer (its key "selecting" mode, modifier presses): carry them over.
        final Object[] carried = selectable ? ((Spannable) getText()).getSpans(0, getText().length(), android.text.NoCopySpan.class) : new Object[0];
        final int[][] carriedAt = new int[carried.length][];
        for (int i = 0; i < carried.length; i++) carriedAt[i] = new int[] {((Spannable) getText()).getSpanStart(carried[i]), ((Spannable) getText()).getSpanEnd(carried[i]), ((Spannable) getText()).getSpanFlags(carried[i])};
        // The same text again: listeners of the OUTSIDE (the header's mirror into Details, for one) must not see a change, so they are detached
        // around this call and put back in order.
        final java.util.List<android.text.TextWatcher> outside = new java.util.ArrayList<>(watchers);
        for (final android.text.TextWatcher watcher : outside) super.removeTextChangedListener(watcher);
        rebuilding = true;
        handOver = own ? shown : null;
        // Selection needs a Spannable buffer; a middle-ellipsized line uses the ordinary one, because TextView draws no middle ellipsis for a SPANNABLE buffer.
        try { super.setText(shown, own ? BufferType.SPANNABLE : BufferType.NORMAL); }
        finally { rebuilding = false; handOver = null; for (final android.text.TextWatcher watcher : outside) super.addTextChangedListener(watcher); }
        if (selectable && a >= 0 && b >= 0 && getText() instanceof Spannable now && Math.max(a, b) <= now.length()) Selection.setSelection(now, a, b);
        if (getText() instanceof Spannable now) for (int i = 0; i < carried.length; i++) if (carriedAt[i][1] <= now.length() && now.getSpanStart(carried[i]) < 0) now.setSpan(carried[i], carriedAt[i][0], carriedAt[i][1], carriedAt[i][2]);
        appliedSpans = units;
    }

    /** The units for {@code avail}, into {@code target} (which holds the canonical characters). */
    private ViewerUrlBreaks.Applied applyInto(ViewerUrlBreaks.SpanBuffer target, int avail) {
        final TextPaint paint = new TextPaint(getPaint());
        final java.util.List<android.text.style.MetricAffectingSpan> callers = ViewerUrlBreaks.metricSpans(source);
        final android.text.Spanned owner = spanned();
        return ViewerUrlBreaks.apply(target, source, plan, widths, avail, (from, to) -> ViewerUrlBreaks.widthOf(source, from, to, paint, callers, owner, advances),
                callers.isEmpty(), callers.isEmpty() ? advances : null, getTextLocale());
    }


    // ---- selection state --------------------------------------------------------------------------------------------------------------

    /** True while the address is shown with the platform's own wrapping because it is being selected. */
    boolean selecting() { return selecting; }

    /** Selection action modes alive right now (a test observation). */
    int actionModes() { return liveActionModes; }

    /** Units in the shown buffer right now (they may outlive a change of kind until the next measure replaces them). */
    private boolean hasUnits() { return getText() instanceof ViewerUrlBreaks.SpanBuffer shown && shown.unitCount() > 0; }

    /** Where a unit starts on its line: the platform places it as one object, at the edge its run direction gives it. */
    private static float unitLeft(android.text.Layout layout, ViewerUrlBreaks.Unit unit, int start) {
        final float edge = layout.getPrimaryHorizontal(start);
        return layout.isRtlCharAt(start) ? edge - unit.width() : edge;
    }

    /** The canonical offset under a point of the CURRENT layout, glyph-precise (inside a unit: the unit's own carets, visual for right-to-left text), or -1. */
    private int preciseOffset(float x, float y) {
        final android.text.Layout layout = getLayout();
        if (layout == null || source.length() == 0) return -1;
        final int line = layout.getLineForVertical(Math.max(0, Math.round(y - getTotalPaddingTop() + getScrollY())));
        final float px = x - getTotalPaddingLeft() + getScrollX();
        if (getText() instanceof android.text.Spanned spanned) {
            final int ls = layout.getLineStart(line), le = layout.getLineEnd(line);
            for (final ViewerUrlBreaks.Unit unit : spanned.getSpans(ls, le, ViewerUrlBreaks.Unit.class)) {
                final int us = spanned.getSpanStart(unit), ue = spanned.getSpanEnd(unit);
                if (us < ls || ue > le || ue <= us) continue;
                final float left = unitLeft(layout, unit, us);
                if (px >= left && px < left + unit.width()) return Math.min(us + unit.offsetAt(getPaint(), getText(), us, px - left), source.length());
            }
        }
        return Math.max(0, Math.min(layout.getOffsetForHorizontal(line, px), source.length()));
    }

    /** Selection begins: switch ONCE to platform wrapping now, in place (before the platform moves a selection or shows a handle); the layout is reflowed by then. */
    private void enterSelecting() {
        if (!ready) return;
        selecting = true;
        if ((appliedSpans || hasUnits()) && source.length() > 0) install(lastAvail, false);
        ensureLayout();
        requestLayout();
    }

    /** The platform's layout exists now (its selection machinery reads it in the same call). */
    private void ensureLayout() {
        if (getLayout() == null && getWidth() > 0) measureInto(MeasureSpec.makeMeasureSpec(getWidth(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
    }

    /** Selection has FULLY ended (no range and no action mode): the inset that held the pressed line goes, and the design wrapping returns at the next measure. */
    private void maybeEndSelecting() {
        if (!selecting || liveActionModes > 0 || hasSelection()) return;
        selecting = false;
        dropGap();
        releaseHold();
        requestLayout();
    }

    /** The scroll past the end of the text that held a pressed line (holdLine (4)) goes with the selection that owns it: when it ends, the text is replaced or the view leaves its window. */
    private void releaseHold() {
        if (over > 0) scrollTo(getScrollX(), Math.max(0, getScrollY() - over));
        over = 0;
    }

    /**
     * Adds {@code px} to the temporary top inset of {@link #holdLine}: an empty top compound drawable of that height, which moves the text down without touching the layout
     * (a padding change would discard the layout and with it the platform's selection controller and its touch state). Not possible when the view draws a top drawable of its
     * own (no viewer field does); false then.
     */
    private boolean addGap(int px) {
        final android.graphics.drawable.Drawable[] drawables = getCompoundDrawablesRelative();
        if (px <= 0 || drawables[1] != null && drawables[1] != gapDrawable) return false;
        if (gapDrawable == null) gapDrawable = new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT);
        gap += px;
        gapDrawable.setBounds(0, 0, 0, Math.max(0, gap - getCompoundDrawablePadding()));
        setCompoundDrawablesRelative(drawables[0], gapDrawable, drawables[2], drawables[3]);
        return true;
    }

    /** Removes the temporary top inset of {@link #holdLine}. */
    private void dropGap() {
        if (gap == 0) return;
        gap = 0;
        final android.graphics.drawable.Drawable[] drawables = getCompoundDrawablesRelative();
        if (drawables[1] == gapDrawable) setCompoundDrawablesRelative(drawables[0], null, drawables[2], drawables[3]);
    }

    private void keepSelectionVisible() {
        post(() -> {
            final android.text.Layout layout = getLayout();
            if (layout == null || !hasSelection()) return;
            final int line = layout.getLineForOffset(Math.min(getSelectionStart(), getSelectionEnd()));
            requestRectangleOnScreen(new android.graphics.Rect(0, layout.getLineTop(line) + getTotalPaddingTop(), getWidth(), layout.getLineBottom(line) + getTotalPaddingTop()), false);
        });
    }

    /**
     * A long press selects the word the finger is on. The view switches to the platform's wrapping FIRST, in place, so the framework's whole gesture (its word selection, the
     * drag that extends it, the handles and the action mode at UP) runs on the layout that stays on screen; nothing resets its touch state, because the text is never set
     * again. The pressed line is held where the finger is ({@link #holdLine}). For the duration of the framework's call its press point answers the glyph-precise offset measured
     * at DOWN on the design layout, so its word (from its own DOWN touch offsets) and the anchor of its drag are the word an ordinary view selects at that character, and its
     * line is the line now under the finger.
     */
    @Override public boolean performLongClick() {
        final boolean eligible = ready && isTextSelectable() && !hasSelection() && !selecting && downOffset >= 0 && source.length() > 0 && getLayout() != null;
        if (!eligible) return super.performLongClick();
        final int topBefore = lineTopInView(downChar);
        enterSelecting();
        final int shift = holdLine(downChar, topBefore, true);
        float x = downX, y = downY;
        if (shift != 0) { x = lastX; y = lastY + shift; reanchor(x, y); }
        pinned = true; pinX = x; pinY = y;
        final boolean handled;
        try { handled = super.performLongClick(); } finally { pinned = false; }
        if (!hasSelection()) post(this::maybeEndSelecting); else keepSelectionVisible();
        return handled;
    }

    /**
     * An ancestor scrolled this view to hold the pressed line, so the finger is now at another point of the view: the platform's touch state starts again there with one DOWN
     * at the finger (its pending long-press and tap callbacks are cancelled; the long press under way completes), so its press point, word and line agree with the screen.
     */
    private void reanchor(float x, float y) {
        pinned = true; pinX = x; pinY = y;
        final long now = android.os.SystemClock.uptimeMillis();
        final android.view.MotionEvent down = android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
        down.setSource(lastSource);
        try { super.onTouchEvent(down); } finally { down.recycle(); }
        cancelLongPress();
    }

    /**
     * The offset under a point. While units wrap the text a replaced run reports only its own edges, so the platform's answer would snap a press inside a unit to the unit's start or
     * end; the glyph-precise offset (the carets inside a unit are the platform's own) is what the framework's selection machinery must see at touch-down, so that its word selection
     * is the word an ordinary view selects at that point. While the framework handles a press, that press point keeps the offset measured when it went down (see performLongClick).
     */
    @Override public int getOffsetForPosition(float x, float y) {
        if (pinned && x == pinX && y == pinY && downOffset >= 0) return downOffset;
        if (ready && appliedSpans && !selecting) { final int precise = preciseOffset(x, y); if (precise >= 0) return precise; }
        return super.getOffsetForPosition(x, y);
    }

    /**
     * The character under the point, from the nearest caret {@code offset} of that point: the one before the caret when the point is left of it (in a left-to-right line),
     * kept inside the line under the point (an offset at a line's end belongs to the next line; the finger is on this one).
     */
    private int charUnder(float x, float y, int offset) {
        final android.text.Layout layout = getLayout();
        final int line = layout.getLineForVertical(Math.max(0, Math.round(y - getTotalPaddingTop() + getScrollY())));
        final int ls = layout.getLineStart(line), last = Math.max(ls, layout.getLineEnd(line) - 1);
        int c = Math.max(ls, Math.min(offset, last));
        if (c > ls && !layout.isRtlCharAt(c - 1) && layout.getPrimaryHorizontal(c) > x - getTotalPaddingLeft() + getScrollX()) c--;
        return c;
    }

    /** Where, in this view, the top of the line holding {@code offset} is right now; {@link Integer#MIN_VALUE} when there is no layout. */
    private int lineTopInView(int offset) {
        final android.text.Layout layout = getLayout();
        return layout == null ? Integer.MIN_VALUE : layout.getLineTop(layout.getLineForOffset(Math.min(offset, layout.getText().length()))) + getTotalPaddingTop() - getScrollY();
    }

    /**
     * After the switch of wrapping the line of {@code offset} is moved back to {@code topBefore} in this view, so it stays under the finger and the framework's own coordinates
     * (its press point, the line it reads from it) stay true: (1) the field's own scroll, within the range it has after the switch; (2) a line that moved up further than that
     * gets a temporary top inset of the rest, removed when the selection ends; (3) a line that moved down further than the field can scroll is held by the nearest scrolling
     * ancestors when {@code ancestors} (the caller re-anchors the framework's touch at the finger); returns that ancestor scroll; (4) what is still left of a downward move (a
     * field that fits its frame, the header's address) is held by the field's own scroll past the end of its text, released when the selection ends; the framework reads
     * lines at its press point plus that scroll, so its coordinates stay true (see {@link #bringPointIntoView}). What cannot be held is kept for the tests.
     */
    private int holdLine(int offset, int topBefore, boolean ancestors) {
        holdResidual = 0;
        java.util.Arrays.fill(lastHold, 0);
        if (getLayout() == null || topBefore == Integer.MIN_VALUE) return 0;
        int delta = lineTopInView(offset) - topBefore;
        lastHold[0] = delta;
        if (delta == 0) return 0;
        final android.text.Layout layout = getLayout();
        final int content = layout.getHeight() + getTotalPaddingTop() + getTotalPaddingBottom();
        final int range = Math.max(0, content - Math.min(capPx, content));
        final int target = Math.max(0, Math.min(range, getScrollY() + delta));
        delta -= target - getScrollY();
        lastHold[1] = target - getScrollY();
        if (target != getScrollY()) scrollTo(getScrollX(), target);
        if (delta < 0 && addGap(-delta)) { lastHold[2] = -delta; delta = lineTopInView(offset) - topBefore; }
        int shift = 0;
        if (delta > 0 && ancestors) {
            for (android.view.ViewParent parent = getParent(); delta > 0 && parent instanceof android.view.View view; parent = view.getParent()) {
                if (!view.canScrollVertically(1)) continue;
                final int before = view.getScrollY();
                view.scrollBy(0, delta);
                final int moved = view.getScrollY() - before;
                delta -= moved; shift += moved;
            }
        }
        if (delta > 0) {
            scrollTo(getScrollX(), getScrollY() + delta);
            over += delta; lastHold[5] = delta;
            delta = lineTopInView(offset) - topBefore;
        }
        holdResidual = delta;
        lastHold[3] = shift; lastHold[4] = delta;
        return shift;
    }

    /**
     * The platform keeps its selection end in view after every selection change and also pulls the scroll back inside the text's range. While a pressed line is held by a
     * scroll past the end (holdLine (4)) that pull alone is undone, as long as the point the platform brings into view is still visible at the held scroll; a point outside it
     * (a handle dragged to a hidden line) wins and releases that much of the hold. Everything else is the platform's.
     */
    @Override public boolean bringPointIntoView(int offset) {
        final int held = getScrollY();
        final boolean moved = super.bringPointIntoView(offset);
        final android.text.Layout layout = getLayout();
        if (over <= 0 || !selecting || layout == null || getScrollY() >= held) return moved;
        final int pulled = held - getScrollY();
        final int line = layout.getLineForOffset(Math.max(0, Math.min(offset, layout.getText().length())));
        final int room = getHeight() - getExtendedPaddingTop() - getExtendedPaddingBottom();
        if (pulled <= over && layout.getLineTop(line) >= held && layout.getLineBottom(line) <= held + room) { scrollTo(getScrollX(), held); return false; } // net: nothing moved
        over = Math.max(0, over - pulled);
        return moved;
    }

    @Override public boolean onKeyDown(int keyCode, android.view.KeyEvent event) {
        boolean entered = false;
        if (ready && isTextSelectable() && !selecting) {
            final boolean movement = keyCode >= android.view.KeyEvent.KEYCODE_DPAD_UP && keyCode <= android.view.KeyEvent.KEYCODE_DPAD_RIGHT
                    || keyCode == android.view.KeyEvent.KEYCODE_MOVE_HOME || keyCode == android.view.KeyEvent.KEYCODE_MOVE_END || keyCode == android.view.KeyEvent.KEYCODE_PAGE_UP || keyCode == android.view.KeyEvent.KEYCODE_PAGE_DOWN;
            // a movement key EXTENDS a selection exactly when the platform's movement method will extend: a Shift press recorded in the buffer or its selecting mode (the
            // TV/remote "select" state); a Shift on the event alone moves the caret of a read-only text, so it must not switch anything. Ctrl+A selects all.
            final boolean extending = getText() instanceof Spannable text
                    && (android.text.method.MetaKeyKeyListener.getMetaState(text, android.text.method.MetaKeyKeyListener.META_SHIFT_ON) == 1 || platformSelectingMode(text));
            if (movement && extending || event.isCtrlPressed() && keyCode == android.view.KeyEvent.KEYCODE_A) { enterSelecting(); entered = true; }
            // A caret move that extends nothing stays on the design layout, where a unit is one cursor stop for the platform: the caret moves as ordinary text moves it.
            else if (!extending && (appliedSpans || hasUnits()) && (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT || keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT)
                    && (event.getMetaState() & (android.view.KeyEvent.META_CTRL_MASK | android.view.KeyEvent.META_ALT_MASK | android.view.KeyEvent.META_META_MASK)) == 0
                    && getText() instanceof Spannable text && Selection.getSelectionStart(text) == Selection.getSelectionEnd(text) && Selection.getSelectionEnd(text) >= 0) {
                final int target = ordinaryCaretMove(Selection.getSelectionEnd(text), keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT);
                if (target >= 0) { Selection.setSelection(text, target); return true; }
            }
        }
        final boolean handled = super.onKeyDown(keyCode, event);
        if (entered && !hasSelection()) post(this::maybeEndSelecting);
        return handled;
    }

    private android.text.Layout ordinaryLayout;
    private Object ordinaryKey;

    /**
     * Where a caret at {@code caret} goes for one step right (or left) in ordinary text: the next (previous) grapheme boundary in left-to-right text, the platform's own visual
     * step on an ordinary layout of the same text and width where right-to-left characters are present; -1 at the end (the platform moves the focus on).
     */
    private int ordinaryCaretMove(int caret, boolean right) {
        final String text = source.toString();
        if (right ? caret >= text.length() : caret <= 0) return -1;
        if (plan == null || plan.levels == null) {
            final java.text.BreakIterator graphemes = java.text.BreakIterator.getCharacterInstance(java.util.Locale.ROOT);
            graphemes.setText(text);
            final int to = right ? graphemes.following(caret) : graphemes.preceding(caret);
            return to == java.text.BreakIterator.DONE ? -1 : to;
        }
        final int width = Math.max(1, getLayout() == null ? lastAvail : getLayout().getWidth());
        final Object key = java.util.Arrays.asList(source, width, key());
        if (ordinaryLayout == null || !key.equals(ordinaryKey)) {
            ordinaryLayout = StaticLayout.Builder.obtain(text, 0, text.length(), new TextPaint(getPaint()), width).setIncludePad(getIncludeFontPadding())
                    .setTextDirection(android.text.TextDirectionHeuristics.LTR).setBreakStrategy(getBreakStrategy()).setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE).build();
            ordinaryKey = key;
        }
        final int to = right ? ordinaryLayout.getOffsetToRightOf(caret) : ordinaryLayout.getOffsetToLeftOf(caret);
        return to == caret ? -1 : to;
    }

    /**
     * The platform's "selecting" key mode (what a remote's select key starts) is recorded in the buffer's meta state in a bit above the public ones; its
     * constant is hidden and has moved between releases, so it is recognised as any active bit that is not a public modifier or lock.
     */
    private static boolean platformSelectingMode(Spannable text) {
        final int publicBits = android.view.KeyEvent.META_SHIFT_ON | android.view.KeyEvent.META_ALT_ON | android.view.KeyEvent.META_SYM_ON
                | android.text.method.MetaKeyKeyListener.META_CAP_LOCKED | android.text.method.MetaKeyKeyListener.META_ALT_LOCKED | android.text.method.MetaKeyKeyListener.META_SYM_LOCKED;
        return (android.text.method.MetaKeyKeyListener.getMetaState(text) & ~publicBits) != 0;
    }

    @Override public boolean onTextContextMenuItem(int id) {
        final boolean entered = ready && id == android.R.id.selectAll && isTextSelectable() && !selecting;
        if (entered) enterSelecting();
        final boolean handled = super.onTextContextMenuItem(id);
        if (entered && !hasSelection()) post(this::maybeEndSelecting);
        return handled;
    }

    @Override public boolean performAccessibilityAction(int action, android.os.Bundle arguments) {
        boolean entered = false;
        if (ready && isTextSelectable() && !selecting) {
            final boolean set = action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_SELECTION && arguments != null
                    && arguments.getInt(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, -1) != arguments.getInt(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, -1);
            final boolean extend = (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY || action == android.view.accessibility.AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY)
                    && arguments != null && arguments.getBoolean(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_EXTEND_SELECTION_BOOLEAN, false);
            if (set || extend) { enterSelecting(); entered = true; }
        }
        final boolean handled = super.performAccessibilityAction(action, arguments);
        if (entered && !hasSelection()) post(this::maybeEndSelecting);
        return handled;
    }

    /**
     * Any other way a range appears switches at once, in place. A double tap: the framework selects the word in its handling of the DOWN and starts its drag right after this
     * call, so the pressed line is held here (no ancestor scroll: the framework reads that DOWN's point next). A restored state or a program: offsets are canonical already.
     */
    @Override protected void onSelectionChanged(int selStart, int selEnd) {
        super.onSelectionChanged(selStart, selEnd);
        if (!ready || rebuilding || !isTextSelectable()) return;
        if (selStart >= 0 && selEnd >= 0 && selStart != selEnd) {
            if (!selecting) {
                final boolean tap = inDown && downChar >= 0;
                final int topBefore = tap ? lineTopInView(downChar) : Integer.MIN_VALUE;
                enterSelecting();
                if (tap) holdLine(downChar, topBefore, false);
                keepSelectionVisible();
            }
        } else if (selecting) post(this::maybeEndSelecting);
    }

    /**
     * Character rectangles for accessibility services. From API 34 the platform derives them from per-character advances, which a replaced run does not provide (every
     * character inside a unit would report the unit's start); while units wrap the text the horizontal extent of each character a unit covers is therefore re-derived the way
     * ordinary text reports it ({@link ViewerUrlBreaks.Unit#extents}). Earlier releases already derive the rectangles from the carets, which a unit answers as ordinary text does.
     */
    @Override public void addExtraDataToAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info, String extraDataKey, Bundle arguments) {
        super.addExtraDataToAccessibilityNodeInfo(info, extraDataKey, arguments);
        if (!ready || !appliedSpans || arguments == null || extraDataKey == null || !extraDataKey.contains("TEXT_CHARACTER_LOCATION") || android.os.Build.VERSION.SDK_INT < 34) return;
        final android.text.Layout layout = getLayout();
        @SuppressWarnings("deprecation") final android.os.Parcelable[] raw = info.getExtras().getParcelableArray(extraDataKey);
        final int from = arguments.getInt(android.view.accessibility.AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, -1);
        if (layout == null || raw == null || from < 0 || from >= length() || !(getText() instanceof android.text.Spanned spanned)) return;
        final int to = Math.min(from + raw.length, length());
        final float[] coarse = new float[4 * (to - from)];
        layout.fillCharacterBounds(from, to, coarse, 0);
        final TextPaint paint = new TextPaint(getPaint());
        for (final ViewerUrlBreaks.Unit unit : spanned.getSpans(from, to, ViewerUrlBreaks.Unit.class)) {
            final int us = spanned.getSpanStart(unit), ue = spanned.getSpanEnd(unit);
            if (ue - us < 2 || layout.getParagraphDirection(layout.getLineForOffset(us)) != android.text.Layout.DIR_LEFT_TO_RIGHT) continue;
            final float[] extents = unit.extents(paint, getText(), us);
            final float left = unitLeft(layout, unit, us);
            for (int i = Math.max(us, from); i < Math.min(ue, to); i++) {
                if (!(raw[i - from] instanceof android.graphics.RectF rect)) continue;
                rect.left += left + extents[2 * (i - us)] - coarse[4 * (i - from)];
                rect.right += left + extents[2 * (i - us) + 1] - coarse[4 * (i - from) + 2];
            }
        }
    }

    @Override public android.view.ActionMode startActionMode(android.view.ActionMode.Callback callback, int type) {
        return super.startActionMode(callback == null ? null : new TrackedCallback(callback), type);
    }

    /** Tells the owner while a selection action mode is alive (it owns the selection until it is destroyed). */
    private final class TrackedCallback extends android.view.ActionMode.Callback2 {
        private final android.view.ActionMode.Callback inner;
        TrackedCallback(android.view.ActionMode.Callback inner) { this.inner = inner; }
        @Override public boolean onCreateActionMode(android.view.ActionMode mode, android.view.Menu menu) { final boolean ok = inner.onCreateActionMode(mode, menu); if (ok) liveActionModes++; return ok; }
        @Override public boolean onPrepareActionMode(android.view.ActionMode mode, android.view.Menu menu) { return inner.onPrepareActionMode(mode, menu); }
        @Override public boolean onActionItemClicked(android.view.ActionMode mode, android.view.MenuItem item) { return inner.onActionItemClicked(mode, item); }
        @Override public void onDestroyActionMode(android.view.ActionMode mode) { inner.onDestroyActionMode(mode); liveActionModes = Math.max(0, liveActionModes - 1); post(ViewerUrlTextView.this::maybeEndSelecting); }
        @Override public void onGetContentRect(android.view.ActionMode mode, android.view.View view, android.graphics.Rect outRect) {
            if (inner instanceof android.view.ActionMode.Callback2 two) two.onGetContentRect(mode, view, outRect); else super.onGetContentRect(mode, view, outRect);
        }
    }

    @Override protected void onFocusChanged(boolean focused, int direction, android.graphics.Rect previouslyFocusedRect) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect);
        if (!focused && selecting) post(this::maybeEndSelecting);
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        selecting = false; liveActionModes = 0; dragging = false; pinned = false;
        dropGap();
        releaseHold();
    }

    /** The canonical value: the text itself. */
    String canonicalText() { return getText().toString(); }

    /** For a row inside a scrolling list: the whole value is drawn, the list scrolls. */
    void unbounded() { capPx = Integer.MAX_VALUE; requestLayout(); }

    /** What the next text is (the Clear skin's delimiter set depends on it). */
    void setKind(ViewerUrlBreaks.Kind value) {
        if (kind != value) { kind = value; plan = null; widths = null; advances = null; applied = null; appliedSpans = false; }
    }

    /** For a message that merely contains addresses: only tokens with {@code ://} follow the break rule. Applies to the next text. */
    void setUrlsOnly(boolean value) { if (urlsOnly != value) { urlsOnly = value; plan = null; widths = null; advances = null; applied = null; appliedSpans = false; } }

    /** A value that fits {@code lines} lines wraps by labels; a longer one is a single middle-ellipsized line (see {@link #onMeasure}). */
    void wrapUpTo(int lines) { wrapLines = lines; requestLayout(); }

    /** What the current text is, and whether only addresses inside prose follow the rule (the host tests' oracle reads both). */
    ViewerUrlBreaks.Kind kind() { return kind; }

    boolean urlsOnly() { return urlsOnly; }

    /** The number of unit spans right now (units, pieces of an over-wide unit, and line-sized chunks of an over-wide piece that holds a multi-unit cluster): a bounded-cost observation, not a cap. */
    int unitSpans() { return getText() instanceof android.text.Spanned s ? s.getSpans(0, s.length(), ViewerUrlBreaks.Unit.class).length : 0; }

    int capForTest() { return capPx; }

    /** True when the skin's rule is Zorro's. */
    boolean zorroRule() { return zorro; }

    /** Host tests only: a context with no Activity has no skin, so a test picks the rule; the next text is planned for it. */
    void setSkinForTest(boolean zorroSkin) { zorro = zorroSkin; plan = null; widths = null; advances = null; applied = null; appliedSpans = false; }

    /** How many times the span set was (re)installed: a bounded-work observation for tests. */
    int installs() { return installs; }

    /** Host tests: px of the last selection entry's pressed-line move that could not be held, and the temporary top inset holding it. */
    int holdResidualForTest() { return holdResidual; }

    int gapForTest() { return gap; }
    int overForTest() { return over; }

    /** The last hold: how far the pressed line moved with the switch, then the own scroll, the inset and the ancestor scroll that held it, and what was left. */
    int[] lastHoldForTest() { return lastHold.clone(); }
}
