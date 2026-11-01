package crypto.crab.app.purl.ui;

import android.content.Context;
import android.graphics.Rect;
import android.text.Editable;
import android.text.Selection;
import android.text.Spannable;
import android.util.AttributeSet;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import androidx.appcompat.widget.AppCompatEditText;

import java.util.function.Consumer;

/**
 * Zorro's editable URL field. While it is NOT focused it shows the same display-only break units as {@link UrlTextView} (E design: a URL breaks only
 * after {@code / ? & # = . - _}), so an unfocused link never starts a line with a delimiter. The moment it takes focus (touch, the pencil, keyboard
 * or accessibility focus) the units are replaced by the plain string, so the caret, selection and IME composing always address real characters and
 * normal Android wrapping applies while the user edits (the approved narrow clarification of the E break rule).
 * <p>
 * Neither state changes a character: {@code getText().toString()} is always the canonical string. Swapping the display spans is done as one bulk
 * {@code setText}, which reports a text change to listeners; the owner supplies {@link #setQuietEdit} so that its own text watchers ignore it.
 * The selection is carried over.
 * <p>
 * The platform maps a tap to a character only after it has given the field focus, so a first tap on an unfocused (shaped) field would be mapped on the
 * plain layout that the focus swap has just made, not on the lines the user actually touched. {@link #onTouchEvent} therefore maps the tap on the shaped
 * lines first (inside a unit by the unit's own character advances) and puts the caret there once the platform has finished its own placement.
 */
public final class UrlEditText extends AppCompatEditText {
    private Consumer<Runnable> quiet = Runnable::run;
    private boolean swapping;
    /** The text changed in place while it was not being swapped (drag and drop, an edit through the Editable): its units no longer match it. */
    private boolean stale;
    /** The pointer's DOWN position, and what carries the events (touch) or the offset query (mouse) from the pointer to the re-aimed character for the rest of a gesture whose layout changed. */
    private float downX, downY;
    /** Where this field was on the screen at that DOWN, and a copy of the DOWN (a DOWN handed to the platform on the gesture's behalf has its source, device and tool). */
    private final int[] downOrigin = new int[2];
    private MotionEvent downEvent;
    /** The character at the last DOWN the platform was given: its selection controller keeps it, and a long click without a pointer selects there. -1: none. */
    private int lastDownOffset = -1;
    /** An accessibility long click is in progress: the platform answers it with the insertion toolbar of an editable field, not with a selection. */
    private boolean accessibilityLongClick;
    /**
     * The shift the last gesture ended with, for the next quick tap or click of the same sequence: a tap that focused the field moved the lines under the pointer (the swap), and a
     * double tap or click was re-aimed. {@link #carriedRaw}: the platform saw that gesture's DOWN where the pointer was (the focusing tap), not re-aimed.
     */
    private UrlBreaks.Aim carried;
    private boolean carriedRaw;
    /** A mouse's quick second or third click, as in {@link UrlTextView}: its DOWN where the mouse is, the offset query re-aimed, its events shifted once it leaves the click's slop. */
    private UrlBreaks.Aim clickAim;
    private boolean carriedByQuery;
    private long lastUp;
    private float tapX, tapY;
    private UrlBreaks.Aim shift, query;
    private boolean dragging;
    /** A touch gesture is in progress: only then are {@link #downX}/{@link #downY} the place a long press refers to. */
    private boolean touching;
    /** A gesture that selects needs the plain string while the field is still not focused (the platform focuses it only when the selection starts): no shaping until the gesture ends. */
    private boolean ordinary;
    /** A text that was shaped on its way into {@link #setText}: it is not stale. */
    private boolean presetShape;

    public UrlEditText(Context context) { super(context); keepShapedText(); }
    public UrlEditText(Context context, AttributeSet attrs) { super(context, attrs); keepShapedText(); }
    public UrlEditText(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); keepShapedText(); }

    /**
     * A swapped-in shaped text is a fresh {@link UrlBreaks.Shaped} that {@link UrlBreaks#shaped} made for this field alone: the platform would copy it span by span, which a unit
     * per few characters makes slow. Any other text (a caller's own builder, which the caller may keep) is copied as usual, so the field never shares its Editable.
     */
    private void keepShapedText() {
        setEditableFactory(new Editable.Factory() {
            @Override public Editable newEditable(CharSequence source) {
                return source instanceof UrlBreaks.Shaped shaped && UrlBreaks.isShaped(shaped) ? shaped : super.newEditable(source);   // only the text UrlBreaks just made
            }
        });
    }

    /** Runs a display-only text swap on behalf of the owner (which marks it as not a user edit). */
    public void setQuietEdit(Consumer<Runnable> quiet) { this.quiet = quiet == null ? Runnable::run : quiet; }

    /**
     * The platform's pre-draw hook builds a layout for a view that has none, and for a view that was never measured (hidden, so width 0) that layout is the text at
     * a width of zero: one character per line, which for a long link means as many lines as characters and seconds of work for nothing. Such a view has nothing to
     * show; its first real layout is made by its first measure.
     */
    @Override public boolean onPreDraw() {
        if (getLayout() == null && getWidth() <= 0) return true;
        return super.onPreDraw();
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (UrlBreaks.zeroWidthProbe(this, widthMeasureSpec)) { setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), UrlBreaks.probeHeight(this, heightMeasureSpec)); return; }
        if (!isFocused() && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED)
            shapeFor(MeasureSpec.getSize(widthMeasureSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight());
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        final int action = event.getActionMasked();
        if (clickAim != null && shift == null && action != MotionEvent.ACTION_DOWN && Math.hypot(event.getX() - downX, event.getY() - downY) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
            clickAim.rebase(this);
            shift = clickAim;
            query = null;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            downX = event.getX(); downY = event.getY(); shift = query = clickAim = null; dragging = false; touching = true;
            getLocationOnScreen(downOrigin);
            if (downEvent != null) downEvent.recycle();
            downEvent = MotionEvent.obtain(event);
            final UrlBreaks.Aim previous = carried;
            carried = null;
            if (previous != null && secondTap(event) && !UrlBreaks.isShaped(getText()) && event.isFromSource(InputDevice.SOURCE_MOUSE) && (carriedRaw || carriedByQuery)) {
                // a mouse click after a click the platform saw where the mouse was: this DOWN where the mouse is too, the offset query re-aimed (see clickAim)
                query = clickAim = previous.again(this);
            } else if (previous != null && secondTap(event) && !UrlBreaks.isShaped(getText())) {
                // the next quick tap or click lands where the previous one was re-aimed. After a focusing tap the platform remembers that tap where the pointer was, so it is given a
                // first tap at the re-aimed point (a DOWN its touch state counts as a first tap: stamped after the double-tap timeout); then the real DOWN at that point
                shift = previous.again(this);
                if (carriedRaw) {
                    final var first = UrlBreaks.down(event, lastUp + ViewConfiguration.getDoubleTapTimeout() + 1, event.getX() + shift.shiftX, event.getY() + shift.shiftY);
                    try { deliver(first); } finally { first.recycle(); }
                    cancelLongPress();
                }
            }
        }
        else {
            if (shift != null) shift.rebase(this);
            if (query != null) query.rebase(this);
            if (action == MotionEvent.ACTION_MOVE && event.isFromSource(InputDevice.SOURCE_MOUSE) && !dragging && !isFocused() && getLayout() != null && UrlBreaks.isShaped(getText())
                    && Math.hypot(event.getX() - downX, event.getY() - downY) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                // a mouse drag selects through the platform's offset query alone: ordinary wrapping first, the re-aim applied to the query (the events stay the mouse's own)
                dragging = true;
                query = ordinaryWrapping();
            }
        }
        final boolean shifted = shift != null;
        final boolean shapedTap = action == MotionEvent.ACTION_UP && !shifted && !isFocused() && getLayout() != null && UrlBreaks.isShaped(getText());
        final int tapped = shapedTap ? getOffsetForPosition(event.getX(), event.getY()) : -1;
        // a tap that is going to focus the field: the swap the focus makes is made here first, with the tapped character kept where it is on the screen, so the platform focuses
        // (and reveals) the field as it would an ordinary one and a quick second tap or click finds the same character
        final UrlBreaks.Aim tapAim = tapped >= 0 && Math.hypot(event.getX() - downX, event.getY() - downY) <= ViewConfiguration.get(getContext()).getScaledTouchSlop()
                ? ordinaryWrapping(tapped, event.getX(), event.getY(), UrlBreaks.fractionOf(this, tapped, event.getX(), event.getY()), UrlBreaks.onScreen(this)) : null;
        final int[] before = action == MotionEvent.ACTION_MOVE ? UrlBreaks.onScreen(this) : null;
        try {
            final boolean handled;
            if (shifted) {
                final var moved = MotionEvent.obtain(event);
                moved.offsetLocation(shift.shiftX, shift.shiftY);
                try { handled = deliver(moved); } finally { moved.recycle(); }
            } else handled = deliver(event);
            if (before != null) { if (shift != null) shift.handled(this, before); if (query != null && query != shift) query.handled(this, before); }
            if (tapped >= 0 && isFocused() && tapped <= getText().length() && !UrlBreaks.isShaped(getText())) Selection.setSelection(getText(), tapped);
            return handled;
        } finally {
            if (action == MotionEvent.ACTION_UP) {
                lastUp = event.getEventTime(); tapX = downX; tapY = downY;
                carriedRaw = tapAim != null;
                carriedByQuery = tapAim == null && shift == null && clickAim != null;
                carried = tapAim != null ? (isFocused() ? tapAim : null) : shift != null ? shift : clickAim;
            }
            if (action == MotionEvent.ACTION_CANCEL) { lastUp = 0; carried = null; }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) { shift = query = clickAim = null; dragging = false; touching = false; ordinary = false; post(this::reshapeWhenIdle); }
        }
    }

    private boolean secondTap(MotionEvent event) {
        return lastUp > 0 && event.getEventTime() - lastUp < ViewConfiguration.getDoubleTapTimeout()
                && Math.hypot(event.getX() - tapX, event.getY() - tapY) < ViewConfiguration.get(getContext()).getScaledDoubleTapSlop();
    }

    /** Hands an event to the platform; for a DOWN this field notes the character the platform now remembers as its touch offset. */
    private boolean deliver(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) lastDownOffset = getOffsetForPosition(event.getX(), event.getY());
        return super.onTouchEvent(event);
    }

    /** While the field shows its units, a point inside a unit resolves to the touched character (tap, long press, drag); see {@link UrlBreaks#offsetForPosition}. */
    @Override public int getOffsetForPosition(float x, float y) { return UrlBreaks.offsetForPosition(this, x + (query == null ? 0 : query.shiftX), y + (query == null ? 0 : query.shiftY)); }

    @Override protected void onFocusChanged(boolean gainFocus, int direction, Rect previouslyFocusedRect) {
        // Before the caret exists: the focused field is always the plain string.
        if (gainFocus && UrlBreaks.isShaped(getText())) swap(UrlBreaks.plain(getText()));
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
        if (!gainFocus) shapeAnchored();
    }

    /** The design wrapping again, with the character at the caret kept where it is on the screen: the lines change back, the viewport does not jump. */
    private void shapeAnchored() {
        final boolean wasPlain = getLayout() != null && getText().length() > 0 && !UrlBreaks.isShaped(getText());
        final int caret = Math.min(Math.max(0, getSelectionEnd()), getText().length());
        final float[] was = wasPlain ? UrlBreaks.pointForOffset(this, caret) : null;
        final int[] origin = UrlBreaks.onScreen(this);
        shapeFor(getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight());
        if (was == null || !UrlBreaks.isShaped(getText()) || getLayout() == null) return;
        UrlBreaks.rebuildNow(this);
        UrlBreaks.reaim(this, caret, was[0], was[1], 0.25f, origin);
    }

    /**
     * A selection made while the field is not focused (long press) uses ordinary wrapping from its start (P-054 selection contract): the display text is replaced by the plain
     * string BEFORE the platform selects (exactly the swap the focus gives, selection and caret carried, the owner's listeners never see it), and the platform is told where the
     * intended character now is, so the word it selects is the one that was touched. The design wrapping returns when the selection has collapsed and the field is not focused.
     */
    /** The plain string at once, selection carried, and the character that was touched kept where it was on the screen; the answer is {@link UrlBreaks#reaim}'s, or null when nothing changed. */
    private UrlBreaks.Aim ordinaryWrapping() {
        final int intended = Math.max(0, getOffsetForPosition(downX, downY));
        return ordinaryWrapping(intended, downX, downY, UrlBreaks.fractionOf(this, intended, downX, downY), downOrigin);
    }

    /** The same around character {@code intended} at {@code (x, y)} of the lines shown now, the field at {@code origin} on the screen. */
    private UrlBreaks.Aim ordinaryWrapping(int intended, float x, float y, float fraction, int[] origin) {
        ordinary = true;
        swap(UrlBreaks.plain(getText()));
        UrlBreaks.rebuildNow(this);
        return getLayout() == null ? null : UrlBreaks.reaim(this, intended, x, y, fraction, origin);
    }

    private boolean unfocusedDesignWrapping() { return !isFocused() && getLayout() != null && UrlBreaks.isShaped(getText()) && getSelectionStart() == getSelectionEnd(); }

    @Override public boolean performLongClick() {
        if (touching && downEvent != null && unfocusedDesignWrapping()) {
            final var aim = ordinaryWrapping();
            if (aim != null) {
                // the platform selects at its last touch position: that is told to be the intended character on the new lines, and the rest of the gesture is shifted by the same amount
                final var down = UrlBreaks.down(downEvent, downEvent.getEventTime(), aim.x, aim.y);      // the gesture's own DOWN time: the touch state times a following tap as for that DOWN
                try { deliver(down); } finally { down.recycle(); }
                cancelLongPress();
                shift = aim;
            }
        } else if (!touching && !accessibilityLongClick && lastDownOffset >= 0 && lastDownOffset <= length() && unfocusedDesignWrapping()) {
            // a long click that is not a touch selects at the character the platform remembers from the last DOWN: ordinary wrapping around it first (the swap the focus would make),
            // the character kept where it is on the screen, no event invented; the design wrapping returns if nothing came of it
            final float[] was = UrlBreaks.pointForOffset(this, lastDownOffset);
            ordinaryWrapping(lastDownOffset, was[0], was[1], 0.25f, UrlBreaks.onScreen(this));
            try { return super.performLongClick(); } finally { ordinary = false; post(this::reshapeWhenIdle); }
        }
        return super.performLongClick();
    }

    @Override public boolean performAccessibilityAction(int action, android.os.Bundle arguments) {
        if (action != android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK) return super.performAccessibilityAction(action, arguments);
        accessibilityLongClick = true;
        try { return super.performAccessibilityAction(action, arguments); } finally { accessibilityLongClick = false; }
    }

    /** The design wrapping returns for a field that is idle: not focused, nothing selected, and no swap in progress. */
    private void reshapeWhenIdle() {
        if (ordinary || isFocused() || swapping || getSelectionStart() != getSelectionEnd()) return;
        if (!UrlBreaks.isShaped(getText()) && getLayout() != null && getText().length() > 0) shapeAnchored();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        ordinary = false;       // a gesture that never ended (the window went away) must not keep the field from showing its design wrapping later
        shift = query = carried = clickAim = null;
        dragging = false;
        touching = false;
        if (downEvent != null) { downEvent.recycle(); downEvent = null; }
    }

    @Override protected void onSelectionChanged(int selStart, int selEnd) {
        super.onSelectionChanged(selStart, selEnd);
        if (selStart != selEnd) return;
        post(this::reshapeWhenIdle);
    }

    @Override protected void onTextChanged(CharSequence text, int start, int lengthBefore, int lengthAfter) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter);
        // New unfocused text is reshaped by the next measure, which a same-height text change would not otherwise request.
        if (!swapping && !presetShape) stale = true;
        if (!swapping && !presetShape && !isFocused() && isAttachedToWindow()) requestLayout();
    }

    /**
     * New text for a field that is already laid out is shaped before the platform sees it. Otherwise {@code setText} would build a layout of the PLAIN string at once
     * (the field has a fixed width), which for a long link costs seconds, and the next measure would then shape and lay out again.
     */
    @Override public void setText(CharSequence text, BufferType type) {
        final int available = getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight();
        if (!swapping && !ordinary && !isFocused() && available > 0 && text != null && text.length() > 0 && !UrlBreaks.isShaped(text)) {
            presetShape = true;
            try { super.setText(UrlBreaks.shaped(text, getPaint(), available, true), BufferType.EDITABLE); }
            finally { presetShape = false; }
            return;
        }
        super.setText(text, type);
    }

    private void shapeFor(int available) {
        final CharSequence current = getText();
        if (ordinary || available <= 0 || current.length() == 0 || !stale && UrlBreaks.isShaped(current, available, true)) return;
        swap(UrlBreaks.shaped(current, getPaint(), available, true));
        stale = false;
    }

    private void swap(Spannable next) {
        final int start = getSelectionStart(), end = getSelectionEnd();
        swapping = true;
        try { quiet.accept(() -> setText(next, BufferType.EDITABLE)); }
        finally { swapping = false; }
        if (start >= 0 && end >= 0 && end <= getText().length()) Selection.setSelection(getText(), start, end);
    }
}
