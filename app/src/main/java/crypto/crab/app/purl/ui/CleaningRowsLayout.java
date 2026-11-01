package crypto.crab.app.purl.ui;

import android.content.Context;
import android.graphics.Rect;
import android.os.Parcel;
import android.os.Parcelable;
import android.util.AttributeSet;
import android.view.FocusFinder;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityEvent;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.TreeMap;

/**
 * Lazy rows in the editor's existing ScrollView and card. Only rows near the viewport (or reached by
 * keyboard/accessibility navigation) are constructed. Once constructed, a row stays attached until
 * its source changes: selection/action mode, focus and explanation controls keep their original View.
 * This bounds initial inflation, not memory after visiting the entire input. The complete session
 * remains authoritative; estimated heights describe only the unvisited part of the scroll range.
 */
public final class CleaningRowsLayout extends LinearLayout {
    interface Binder {
        View create(ViewGroup parent);
        void bind(View row, int index);
    }

    private Binder binder;
    private int[] heights = new int[0], starts = new int[1];
    private final TreeMap<Integer, View> rows = new TreeMap<>();
    private final Rect viewport = new Rect();
    private final ViewTreeObserver.OnScrollChangedListener scrollObserver = this::requestLayout;
    private int first = -1, end = -1, lastWidthSpec, noticeHeight;
    private long generation;
    private View notice;
    private SavedState pendingPosition;
    private boolean restorePosted;
    private ScrollAnchor pendingAnchor;

    public CleaningRowsLayout(Context context) { super(context); }
    public CleaningRowsLayout(Context context, AttributeSet attributes) { super(context, attributes); }
    public CleaningRowsLayout(Context context, AttributeSet attributes, int style) { super(context, attributes, style); }

    /** A different source retires all old rows. Same-source state changes bind the existing owners. */
    void submit(int count, boolean replace, Binder next) {
        binder = next;
        if (replace || count != heights.length) {
            generation++;
            pendingPosition = null;
            restorePosted = false;
            pendingAnchor = null;
            final var retired = new ArrayList<>(rows.values());
            rows.clear();
            heights = new int[count];
            starts = new int[count + 1];
            final int estimate = Math.max(1, Math.round(144 * getResources().getDisplayMetrics().density
                    * getResources().getConfiguration().fontScale));
            Arrays.fill(heights, estimate);
            index();
            // Removing a focused row may synchronously ask the root for a new focus target.
            // Expose the new logical generation before that callback, and iterate only retired Views.
            for (View row : retired) removeView(row);
        } else {
            for (var row : rows.entrySet()) binder.bind(row.getValue(), row.getKey());
        }
        requestLayout();
    }

    int itemCount() { return heights.length; }
    View rowAt(int index) { return rows.get(index); }
    boolean owns(View row, int index) { return rows.get(index) == row && row.getParent() == this; }

    void notice(View next) {
        if (notice == next) return;
        if (notice != null) removeView(notice);
        notice = next;
        if (notice != null) addView(notice, 0);
        requestLayout();
    }

    private void index() {
        starts[0] = noticeHeight;
        for (int i = 0; i < heights.length; i++) starts[i + 1] = starts[i] + heights[i];
    }

    private ScrollView scroll() {
        for (var parent = getParent(); parent instanceof View; parent = parent.getParent())
            if (parent instanceof ScrollView scroll) return scroll;
        return null;
    }

    private int origin(ScrollView scroll) {
        int y = getTop();
        for (var parent = getParent(); parent instanceof View && parent != scroll; parent = parent.getParent())
            y += ((View) parent).getTop();
        return y;
    }

    private void viewport() {
        final ScrollView scroll = scroll();
        int height = scroll == null ? 0 : scroll.getHeight();
        if (height <= 0) height = getResources().getDisplayMetrics().heightPixels;
        final int y = scroll == null ? 0 : scroll.getScrollY() - origin(scroll);
        viewport.set(0, y, 0, y + height);
    }

    private int at(int y) {
        int low = 0, high = heights.length;
        while (low < high) {
            final int middle = (low + high) >>> 1;
            if (starts[middle + 1] <= y) low = middle + 1;
            else high = middle;
        }
        return low;
    }

    private View ensure(int index) {
        View row = rows.get(index);
        if (row != null) return row;
        row = binder.create(this);
        binder.bind(row, index);
        row.setSaveFromParentEnabled(false);
        rows.put(index, row);
        int position = notice == null ? 0 : 1;
        for (int key : rows.keySet()) { if (key == index) break; position++; }
        addView(row, position);
        return row;
    }

    private int measureRow(View row, int widthSpec) {
        measureChildWithMargins(row, widthSpec, 0, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), 0);
        final var parameters = (MarginLayoutParams) row.getLayoutParams();
        return Math.max(1, row.getMeasuredHeight() + parameters.topMargin + parameters.bottomMargin);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        lastWidthSpec = widthSpec;
        viewport();
        final ScrollView scroll = scroll();
        final int scrollPosition = scroll == null ? 0 : scroll.getScrollY();
        final int anchor = at(Math.max(0, viewport.top)), before = starts[anchor];
        final int anchorOffset = viewport.top - before;
        final boolean insideRows = viewport.top > 0;
        noticeHeight = notice == null ? 0 : measureRow(notice, widthSpec);
        for (var row : rows.entrySet()) heights[row.getKey()] = measureRow(row.getValue(), widthSpec);
        index();
        final int overscan = Math.max(1, Math.round(96 * getResources().getDisplayMetrics().density));
        first = at(Math.max(0, viewport.top - overscan));
        end = first;
        if (viewport.bottom + overscan > 0) {
            int y = starts[first];
            while (end < heights.length && y < viewport.bottom + overscan) {
                heights[end] = measureRow(ensure(end), widthSpec);
                y += heights[end++];
            }
        }
        index();
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), resolveSize(starts[heights.length], heightSpec));
        if (insideRows) keepAnchor(scroll, scrollPosition, anchor, anchorOffset, starts[anchor] != before);
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        if (notice != null) layoutRow(notice, 0);
        for (var row : rows.entrySet()) layoutRow(row.getValue(), starts[row.getKey()]);
        if (pendingPosition != null && !restorePosted) {
            final SavedState saved = pendingPosition;
            final ScrollView scroll = scroll();
            final int position = scroll == null ? 0 : scroll.getScrollY();
            final long current = generation;
            restorePosted = true;
            post(() -> {
                if (pendingPosition != saved) return;
                pendingPosition = null;
                restorePosted = false;
                if (generation != current || !isAttachedToWindow() || scroll == null || saved.count != heights.length
                        || saved.anchor < 0 || saved.anchor >= heights.length) return;
                // ScrollView restores its own saved pixel position after laying out this child.
                // Allow that framework transition, but never overwrite a newer user/navigation scroll.
                final View content = scroll.getChildAt(0);
                final var margins = (MarginLayoutParams) content.getLayoutParams();
                final int range = Math.max(0, content.getHeight() + margins.topMargin + margins.bottomMargin
                        - scroll.getHeight() + scroll.getPaddingTop() + scroll.getPaddingBottom());
                final int frameworkPosition = Math.min(Math.max(0, saved.scrollY), range);
                if (scroll.getScrollY() != position && scroll.getScrollY() != frameworkPosition) return;
                prepare(saved.anchor);
                scroll.scrollTo(0, origin(scroll) + starts[saved.anchor]
                        + Math.min(Math.max(0, saved.offset), heights[saved.anchor] - 1));
                requestLayout();
            });
        }
        viewport();
        final int expected = at(Math.max(0, viewport.top - Math.round(96 * getResources().getDisplayMetrics().density)));
        // The parent/header's first layout can move this container after its measure. Fill the real viewport next.
        if (expected != first || (end < heights.length && starts[end] < viewport.bottom)) post(this::requestLayout);
    }

    /** Coalesce measurements under the first still-current logical anchor. A later scroll invalidates it. */
    private void keepAnchor(ScrollView scroll, int position, int index, int offset, boolean changed) {
        if (scroll == null || scroll.getScrollY() != position || pendingPosition != null) return;
        if (pendingAnchor != null && (pendingAnchor.generation != generation || pendingAnchor.position != position))
            pendingAnchor = null;
        if (!changed || pendingAnchor != null) return;
        final var anchor = new ScrollAnchor(generation, position, index, offset);
        pendingAnchor = anchor;
        post(() -> {
            if (pendingAnchor != anchor) return;
            pendingAnchor = null;
            if (!isAttachedToWindow() || generation != anchor.generation || scroll.getScrollY() != anchor.position) return;
            final int within = anchor.index < heights.length
                    ? Math.min(Math.max(0, anchor.offset), heights[anchor.index] - 1) : anchor.offset;
            scroll.scrollTo(0, origin(scroll) + starts[anchor.index] + within);
        });
    }

    private static final class ScrollAnchor {
        final long generation;
        final int position, index, offset;
        ScrollAnchor(long generation, int position, int index, int offset) {
            this.generation = generation; this.position = position; this.index = index; this.offset = offset;
        }
    }

    private void layoutRow(View row, int top) {
        final var parameters = (MarginLayoutParams) row.getLayoutParams();
        final int y = top + parameters.topMargin;
        row.layout(parameters.leftMargin, y, getMeasuredWidth() - parameters.rightMargin, y + row.getMeasuredHeight());
    }

    /** Prepare a logical neighbour before the platform asks the outer ScrollView to reveal its focus. */
    private View prepare(int index) {
        final View existing = rows.get(index);
        if (existing != null) return existing;
        viewport();
        final ScrollView scroll = scroll();
        final int position = scroll == null ? 0 : scroll.getScrollY();
        final int anchor = at(Math.max(0, viewport.top)), before = starts[anchor];
        final int offset = viewport.top - before;
        final boolean insideRows = viewport.top > 0;
        final View row = ensure(index);
        if (lastWidthSpec != 0) {
            heights[index] = measureRow(row, lastWidthSpec);
            index();
            layoutRow(row, starts[index]);
        }
        if (insideRows) keepAnchor(scroll, position, anchor, offset, starts[anchor] != before);
        requestLayout();
        return row;
    }

    @Override public void addFocusables(ArrayList<View> views, int direction, int mode) {
        // The header may fill the viewport: entering the list by Tab must still reach its first row.
        // Likewise Shift-Tab from a footer must reach the final logical row, not the last visited one.
        if (binder != null && heights.length > 0)
            prepare(direction == FOCUS_BACKWARD ? heights.length - 1 : 0);
        super.addFocusables(views, direction, mode);
    }

    @Override public View focusSearch(View focused, int direction) {
        final int step = direction == FOCUS_FORWARD || direction == FOCUS_DOWN ? 1
                : direction == FOCUS_BACKWARD || direction == FOCUS_UP ? -1 : 0;
        if (step != 0) for (var row : rows.entrySet()) if (contains(row.getValue(), focused)) {
            if (row.getValue() instanceof ViewGroup group) {
                if (direction == FOCUS_FORWARD || direction == FOCUS_BACKWARD) {
                    // FocusFinder wraps inside its supplied root; that would trap Tab in this one row.
                    final var ordered = new ArrayList<View>();
                    group.addFocusables(ordered, direction, View.FOCUSABLES_ALL);
                    final int position = ordered.indexOf(focused), candidate = position + step;
                    if (position >= 0 && candidate >= 0 && candidate < ordered.size()) return ordered.get(candidate);
                } else {
                    final View local = FocusFinder.getInstance().findNextFocus(group, focused, direction);
                    if (local != null) return local;
                }
            }
            final int next = row.getKey() + step;
            if (next >= 0 && next < heights.length) {
                final var focusable = new ArrayList<View>();
                prepare(next).addFocusables(focusable, direction, View.FOCUSABLES_ALL);
                if (!focusable.isEmpty()) return focusable.get(step > 0 ? 0 : focusable.size() - 1);
            }
            break;
        }
        return super.focusSearch(focused, direction);
    }

    @Override public boolean requestSendAccessibilityEvent(View child, AccessibilityEvent event) {
        if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) {
            for (var row : rows.entrySet()) if (contains(row.getValue(), child)) {
                final int index = row.getKey();
                if (index > 0) prepare(index - 1);
                if (index + 1 < heights.length) prepare(index + 1);
                break;
            }
        }
        return super.requestSendAccessibilityEvent(child, event);
    }

    private static boolean contains(View root, View child) {
        for (View view = child; view != null; view = view.getParent() instanceof View parent ? parent : null)
            if (view == root) return true;
        return false;
    }

    @Override protected Parcelable onSaveInstanceState() {
        final SavedState saved = new SavedState(super.onSaveInstanceState());
        viewport();
        saved.count = heights.length;
        final ScrollView scroll = scroll();
        saved.scrollY = scroll == null ? 0 : scroll.getScrollY();
        saved.anchor = viewport.top > noticeHeight ? at(viewport.top) : -1;
        saved.offset = saved.anchor >= 0 && saved.anchor < heights.length ? viewport.top - starts[saved.anchor] : 0;
        return saved;
    }

    @Override protected void onRestoreInstanceState(Parcelable state) {
        if (!(state instanceof SavedState saved)) { super.onRestoreInstanceState(state); return; }
        super.onRestoreInstanceState(saved.getSuperState());
        pendingPosition = saved;
        restorePosted = false;
        pendingAnchor = null;
        requestLayout();
    }

    /** Save only a logical scroll anchor; neither Views nor the full height table enter the draft. */
    public static final class SavedState extends BaseSavedState {
        int count, anchor, offset, scrollY;
        SavedState(Parcelable parent) { super(parent); }
        SavedState(Parcel source) { super(source); count = source.readInt(); anchor = source.readInt(); offset = source.readInt(); scrollY = source.readInt(); }
        @Override public void writeToParcel(Parcel destination, int flags) {
            super.writeToParcel(destination, flags);
            destination.writeInt(count); destination.writeInt(anchor); destination.writeInt(offset); destination.writeInt(scrollY);
        }
        public static final Parcelable.Creator<SavedState> CREATOR = new Parcelable.Creator<>() {
            @Override public SavedState createFromParcel(Parcel source) { return new SavedState(source); }
            @Override public SavedState[] newArray(int size) { return new SavedState[size]; }
        };
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnScrollChangedListener(scrollObserver);
    }

    @Override protected void onDetachedFromWindow() {
        pendingAnchor = null;
        pendingPosition = null;
        restorePosted = false;
        getViewTreeObserver().removeOnScrollChangedListener(scrollObserver);
        super.onDetachedFromWindow();
    }
}
