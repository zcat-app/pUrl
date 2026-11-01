package crypto.crab.app.purl.ui;

import android.content.Context;
import android.text.Selection;
import android.text.Spannable;
import android.text.method.MetaKeyKeyListener;
import android.util.AttributeSet;
import android.view.ActionMode;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.MenuItem;
import android.widget.TextView;

import androidx.appcompat.widget.AppCompatTextView;

/**
 * A read-only URL text with the display-only break opportunities of {@link UrlBreaks}. The units depend on the line width, so they are chosen here from
 * the real measured width, before the layout is made; the text itself (and so Copy, selection offsets and accessibility text) is never altered.
 */
public final class UrlTextView extends AppCompatTextView {
    /** {@code MetaKeyKeyListener.META_SELECTING} ({@code KeyEvent.META_SELECTING}), the state "Select text" leaves on a text; the constant is hidden from the SDK. */
    private static final int SELECTING = 0x800;
    /** The selection action mode while it lives: the design wrapping returns only after it and the selection have both ended. */
    private ActionMode selectionMode;
    /** The pointer's DOWN position, the previous tap's, and what carries the events (touch) or the offset query (mouse) from the pointer to the re-aimed character for the rest of the gesture. */
    private float downX, downY, tapX, tapY;
    /** Where this view was on the screen at that DOWN, and a copy of the DOWN (a DOWN handed to the platform on the gesture's behalf has its source, device and tool). */
    private final int[] downOrigin = new int[2];
    private MotionEvent downEvent;
    /** The character at the last DOWN the platform was given: its selection controller keeps it, and a long click without a pointer selects there. -1: none. */
    private int lastDownOffset = -1;
    private UrlBreaks.Aim shift, query;
    /**
     * A mouse's quick second or third click: the platform gets its DOWN where the mouse is (it ignores a mouse DOWN that does not press the button, so it cannot be given a first click
     * of its own) and finds the clicked character through the re-aimed offset query; once the mouse leaves the click's slop its events are shifted instead (the word or paragraph drag
     * reads the events' own coordinates), so that the platform's "moved enough to drag" is decided as for an ordinary view.
     */
    private UrlBreaks.Aim clickAim;
    /** The shift the last gesture ended with: the next quick tap or click of the same sequence (a triple click, a tap on the word just selected) lands where that one was re-aimed. */
    private UrlBreaks.Aim carried;
    private boolean carriedByQuery;
    private long lastUp;
    private boolean dragging;
    /** A touch gesture is in progress (DOWN seen, no UP/CANCEL yet): only then are {@link #downX}/{@link #downY} the place a long press refers to. */
    private boolean touching;
    private boolean extended;
    private boolean host = true;

    public UrlTextView(Context context) { super(context); keepShapedText(); trackSelection(); }
    public UrlTextView(Context context, AttributeSet attrs) { super(context, attrs); keepShapedText(); trackSelection(); }
    public UrlTextView(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); keepShapedText(); trackSelection(); }

    /**
     * The shaped text is a fresh {@link UrlBreaks.Shaped} that {@link UrlBreaks#shaped} made for this view alone, so it is adopted as it is: copying it into a
     * {@code SpannableString} would search the span table once per unit. Any other text (a caller's own builder, which the caller may keep) is copied as usual, never shared.
     */
    private void keepShapedText() {
        setSpannableFactory(new Spannable.Factory() {
            @Override public Spannable newSpannable(CharSequence source) {
                return source instanceof UrlBreaks.Shaped shaped && UrlBreaks.isShaped(shaped) ? shaped : super.newSpannable(source);   // only the text UrlBreaks just made
            }
        });
    }

    /** Zorro's table also breaks after a dot or underscore inside a path; Clear keeps its own table. */
    public void setExtendedBreaks(boolean extended) {
        if (this.extended == extended) return;
        this.extended = extended;
        requestLayout();
    }

    /** A parameter's "name = value" is displayed through this view too; it is not a URL, so its start is not a host (see {@link UrlBreaks#shaped}). */
    public void setUrlText(boolean url) {
        if (this.host == url) return;
        this.host = url;
        requestLayout();
    }

    /** New text for a view that is already laid out is shaped before the platform sees it, so a fixed-width view never builds a layout of the plain string first (see {@link UrlEditText#setText}). */
    @Override public void setText(CharSequence text, TextView.BufferType type) {
        final int available = getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight();
        if (available > 0 && text != null && text.length() > 0 && !UrlBreaks.isShaped(text)) { super.setText(UrlBreaks.shaped(text, getPaint(), available, extended, host), TextView.BufferType.SPANNABLE); return; }
        super.setText(text, type);
    }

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
        final int mode = MeasureSpec.getMode(widthMeasureSpec);
        final int available = MeasureSpec.getSize(widthMeasureSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight();
        final CharSequence current = getText();
        if (mode != MeasureSpec.UNSPECIFIED && available > 0 && current.length() > 0 && !UrlBreaks.isPlainDisplay(this) && !UrlBreaks.isShaped(current, available, extended, host)) {
            final int selectionStart = getSelectionStart(), selectionEnd = getSelectionEnd();
            setText(UrlBreaks.shaped(current, getPaint(), available, extended, host), TextView.BufferType.SPANNABLE);
            if (selectionStart >= 0 && selectionEnd >= 0 && getText() instanceof Spannable text && selectionEnd <= text.length())
                Selection.setSelection(text, selectionStart, selectionEnd);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    /**
     * Selection contract (human-approved narrow clarification, P-054): while a selection exists, and while its action mode lives, this text is wrapped like any
     * Android text; nothing is reshaped under a moving handle, a keyboard extension or a resize; the design wrapping returns only after the selection and the action mode have ended.
     * The switch is made BEFORE the platform selects (long press, double tap or click, keyboard selection, accessibility selection, a long click without a pointer), so that the
     * selection, its handles and the drag that may follow are made on the ordinary lines; the switch keeps the platform's selection controller and what it remembers of the last
     * touch. It is the same text object and offsets throughout (see {@link UrlBreaks#setPlainDisplay}); no character, listener or owner state is touched.
     */
    private void trackSelection() {
        setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            @Override public boolean onCreateActionMode(ActionMode mode, Menu menu) { selectionMode = mode; return true; }
            @Override public boolean onPrepareActionMode(ActionMode mode, Menu menu) { return false; }
            @Override public boolean onActionItemClicked(ActionMode mode, MenuItem item) { return false; }
            @Override public void onDestroyActionMode(ActionMode mode) { if (selectionMode == mode) selectionMode = null; settle(); }
        });
    }

    private boolean designWrapping() { return isTextSelectable() && getLayout() != null && UrlBreaks.isShaped(getText()) && !UrlBreaks.isPlainDisplay(this); }
    private boolean noSelection() { return getSelectionStart() < 0 || getSelectionStart() == getSelectionEnd(); }

    /**
     * Ordinary wrapping before a selection starts, around character {@code intended}, which is at {@code (x, y)} on the lines shown now (view coordinates, the view at {@code origin}
     * on the screen). The character is kept where it was on the screen by scrolling, and the answer is where it is now and the shift of what follows ({@link UrlBreaks#reaim}),
     * or {@code null} when nothing changed. The platform's selection controller, with what it remembers of the last touch, is kept (see {@link UrlBreaks#setPlainDisplay}).
     */
    private UrlBreaks.Aim switchAround(int intended, float x, float y, float fraction, int[] origin) {
        if (!UrlBreaks.setPlainDisplay(this, true) || getLayout() == null) return null;
        return UrlBreaks.reaim(this, intended, x, y, fraction, origin);
    }

    /** The same for the pointer of this gesture: the character it touched at its DOWN. */
    private UrlBreaks.Aim switchAtPointer() {
        final int intended = getOffsetForPosition(downX, downY);
        return switchAround(intended, downX, downY, UrlBreaks.fractionOf(this, intended, downX, downY), downOrigin);
    }

    /** The same for a character no pointer is on (the caret for a key, a menu or accessibility; the remembered touch for a long click that is not a touch). */
    private UrlBreaks.Aim switchAtCharacter(int offset) {
        final int intended = Math.min(Math.max(0, offset), length());
        final float[] was = UrlBreaks.pointForOffset(this, intended);
        return switchAround(intended, was[0], was[1], 0.25f, UrlBreaks.onScreen(this));
    }

    /** Hands an event to the platform; for a DOWN this view notes the character the platform now remembers as its touch offset. */
    private boolean deliver(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) lastDownOffset = getOffsetForPosition(event.getX(), event.getY());
        return super.onTouchEvent(event);
    }

    private boolean secondTap(MotionEvent event) {
        return lastUp > 0 && event.getEventTime() - lastUp < ViewConfiguration.getDoubleTapTimeout()
                && Math.hypot(event.getX() - tapX, event.getY() - tapY) < ViewConfiguration.get(getContext()).getScaledDoubleTapSlop();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        final int action = event.getActionMasked();
        final boolean mouse = event.isFromSource(InputDevice.SOURCE_MOUSE);
        if (action != MotionEvent.ACTION_DOWN) { if (shift != null) shift.rebase(this); if (query != null) query.rebase(this); }
        if (clickAim != null && shift == null && action != MotionEvent.ACTION_DOWN && Math.hypot(event.getX() - downX, event.getY() - downY) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
            shift = clickAim;
            query = null;
        }
        float sx = shift == null ? 0 : shift.shiftX, sy = shift == null ? 0 : shift.shiftY;
        if (action == MotionEvent.ACTION_DOWN) {
            shift = query = clickAim = null; dragging = false; touching = true;
            downX = event.getX(); downY = event.getY();
            getLocationOnScreen(downOrigin);
            if (downEvent != null) downEvent.recycle();
            downEvent = MotionEvent.obtain(event);
            final boolean again = secondTap(event);
            final UrlBreaks.Aim previous = carried;
            carried = null;
            if (again && designWrapping() && noSelection()) {
                // a second quick tap selects a word at this DOWN: the platform needs a first tap at the re-aimed point, so it is given one (a DOWN its touch state counts as a first tap:
                // stamped after the double-tap timeout), then the real second DOWN at that point. A mouse's second click: see clickAim
                final var aim = switchAtPointer();
                if (aim != null && mouse) query = clickAim = aim;
                else if (aim != null) {
                    final var first = UrlBreaks.down(event, lastUp + ViewConfiguration.getDoubleTapTimeout() + 1, aim.x, aim.y);
                    try { deliver(first); } finally { first.recycle(); }
                    cancelLongPress();
                    sx = aim.x - downX; sy = aim.y - downY;      // this event: the point itself
                    shift = aim;                                  // the following ones: measured from where the view stands after the scroll
                }
            } else if (again && previous != null && UrlBreaks.isPlainDisplay(this)) {
                final var aim = previous.again(this);
                if (mouse && carriedByQuery) query = clickAim = aim;
                else { shift = aim; sx = shift.shiftX; sy = shift.shiftY; }
            }
        } else if (action == MotionEvent.ACTION_MOVE && mouse && !dragging && designWrapping() && noSelection()
                && Math.hypot(event.getX() - downX, event.getY() - downY) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
            // a mouse drag selects through the platform's offset query alone, so the re-aim is applied to the query (the events stay the mouse's own)
            dragging = true;
            query = switchAtPointer();
        }
        if (action == MotionEvent.ACTION_UP) { lastUp = event.getEventTime(); tapX = downX; tapY = downY; carried = shift != null ? shift : clickAim; carriedByQuery = shift == null; }
        if (action == MotionEvent.ACTION_CANCEL) { lastUp = 0; carried = null; }
        final int[] before = action == MotionEvent.ACTION_MOVE ? UrlBreaks.onScreen(this) : null;
        try {
            final boolean handled;
            if (sx == 0 && sy == 0) handled = deliver(event);
            else {
                final var moved = MotionEvent.obtain(event);
                moved.offsetLocation(sx, sy);
                try { handled = deliver(moved); } finally { moved.recycle(); }
            }
            if (before != null) { if (shift != null) shift.handled(this, before); if (query != null && query != shift) query.handled(this, before); }
            return handled;
        } finally {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) { shift = query = clickAim = null; dragging = false; touching = false; settle(); }     // a gesture that selected nothing leaves nothing behind
        }
    }

    @Override public boolean performLongClick() {
        if (designWrapping() && noSelection()) {
            if (touching && downEvent != null) {
                final var aim = switchAtPointer();
                if (aim != null) {
                    // the platform selects the word at its last touch position: that position is told to be the intended character in the new layout, and the rest of the gesture is shifted
                    // by the same amount, so that jitter or an extension is measured from that character and not from where the finger is on the old lines
                    final var down = UrlBreaks.down(downEvent, downEvent.getEventTime(), aim.x, aim.y);      // the gesture's own DOWN time: the touch state times a following tap as for that DOWN
                    try { deliver(down); } finally { down.recycle(); }
                    cancelLongPress();
                    shift = aim;
                }
            } else if (!touching && lastDownOffset >= 0 && lastDownOffset <= length()) {
                // a long click that is not a touch (accessibility, a held confirm key) selects at the character the platform remembers from the last DOWN: ordinary wrapping around it first,
                // no event is invented (the controller keeps that character through the switch)
                switchAtCharacter(lastDownOffset);
            }
        }
        try { return super.performLongClick(); } finally { if (!touching) settle(); }
    }

    /** Select all (the menu item or Ctrl+A) and "Select text" start a selection too. */
    @Override public boolean onTextContextMenuItem(int id) {
        if ((id == android.R.id.selectAll || id == android.R.id.selectTextMode) && designWrapping() && noSelection()) switchAtCharacter(getSelectionEnd());
        return super.onTextContextMenuItem(id);
    }

    @Override public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (designWrapping() && noSelection() && (action == AccessibilityNodeInfo.ACTION_SET_SELECTION
                || action == AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY || action == AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY)) switchAtCharacter(getSelectionEnd());
        return super.performAccessibilityAction(action, arguments);
    }

    @Override protected void onSelectionChanged(int selStart, int selEnd) {
        super.onSelectionChanged(selStart, selEnd);
        if (selStart == selEnd) settle();
    }

    /**
     * The design wrapping returns one message after the selection is gone and its action mode has ended (never inside the platform's own callbacks), and the character at the
     * caret stays where it is on the screen: the viewport does not jump when the lines change back.
     */
    private void settle() {
        post(() -> {
            if (!UrlBreaks.isPlainDisplay(this) || !noSelection() || selectionMode != null || touching) return;
            final int caret = Math.min(Math.max(0, getSelectionEnd()), length());
            final float[] was = getLayout() == null ? null : UrlBreaks.pointForOffset(this, caret);
            final int[] origin = UrlBreaks.onScreen(this);
            if (!UrlBreaks.setPlainDisplay(this, false)) return;
            if (was != null && getLayout() != null) UrlBreaks.reaim(this, caret, was[0], was[1], 0.25f, origin);
            requestLayout();
        });
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        selectionMode = null;
        shift = query = carried = clickAim = null;
        touching = false;
        if (downEvent != null) { downEvent.recycle(); downEvent = null; }
        UrlBreaks.setPlainDisplay(this, false);
    }

    /** The platform asks the view (long press, selection drag, tap); inside a unit the character is found from the unit's own advances. */
    @Override public int getOffsetForPosition(float x, float y) { return UrlBreaks.offsetForPosition(this, x + (query == null ? 0 : query.shiftX), y + (query == null ? 0 : query.shiftY)); }

    /**
     * Arrow keys move the selection by one character (while selecting: extend it) and one line at the same horizontal position, as in a plain text: the layout
     * would move from unit edge to unit edge. "Selecting" is the platform's own test (the Shift or selection state it keeps on the text). Anything else (words,
     * lines, pages, right-to-left text, a plain text) is the platform's.
     */
    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (designWrapping() && noSelection() && (keyCode >= KeyEvent.KEYCODE_DPAD_UP && keyCode <= KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_MOVE_HOME || keyCode == KeyEvent.KEYCODE_MOVE_END
                || keyCode == KeyEvent.KEYCODE_PAGE_UP || keyCode == KeyEvent.KEYCODE_PAGE_DOWN) && getText() instanceof Spannable t
                && (MetaKeyKeyListener.getMetaState(t, MetaKeyKeyListener.META_SHIFT_ON) == 1 || MetaKeyKeyListener.getMetaState(t, SELECTING) != 0)) switchAtCharacter(getSelectionEnd());
        // inside display units only: while ordinary wrapping shows (a selection) the platform's own movement applies, its vertical position memory included
        if (isTextSelectable() && UrlBreaks.isShaped(getText()) && !UrlBreaks.isPlainDisplay(this) && getText() instanceof Spannable text && getLayout() != null && moveInsideUnits(text, keyCode, event)) return true;
        try { return super.onKeyDown(keyCode, event); } finally { if (UrlBreaks.isPlainDisplay(this) && noSelection()) settle(); }       // a key that switched the wrapping but selected nothing leaves nothing behind
    }

    private boolean moveInsideUnits(Spannable text, int keyCode, KeyEvent event) {
        final boolean horizontal = keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT;
        final boolean vertical = keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN;
        if (!horizontal && !vertical || event.isCtrlPressed() || event.isAltPressed() || event.isMetaPressed()) return false;
        final int start = Selection.getSelectionStart(text), end = Selection.getSelectionEnd(text);
        final var layout = getLayout();
        if (start < 0 || end < 0 || layout.getParagraphDirection(layout.getLineForOffset(end)) != android.text.Layout.DIR_LEFT_TO_RIGHT) return false;
        final boolean forward = keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_DPAD_DOWN;
        final boolean selecting = MetaKeyKeyListener.getMetaState(text, MetaKeyKeyListener.META_SHIFT_ON) == 1 || MetaKeyKeyListener.getMetaState(text, SELECTING) != 0;
        if (!selecting && start != end) { Selection.setSelection(text, forward ? Math.max(start, end) : Math.min(start, end)); return true; }
        final int target;
        if (horizontal) target = UrlBreaks.step(text, end, forward ? 1 : -1);
        else {
            final int line = layout.getLineForOffset(end) + (forward ? 1 : -1);
            if (line < 0 || line >= layout.getLineCount()) return false;
            target = UrlBreaks.offsetForHorizontal(layout, getPaint(), text, line, layout.getPrimaryHorizontal(end));
        }
        if (target == end) return horizontal;
        if (selecting) Selection.extendSelection(text, target); else Selection.setSelection(text, target);
        return true;
    }
}
