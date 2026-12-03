package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/**
 * Presentation only. A scroller that wraps its content but never takes more than a share of the height its parent
 * offers. The parent stage is the body between the viewer header and the task bar, so the share is relative to the
 * real available space and can never reach under the bar. With {@link #setSnap} it can end at a whole notice or row boundary within
 * the share. If no boundary leaves a usable minimum, it retains the capped window and fading edge; the rest is reached by scrolling.
 * It has no authority over any viewer state.
 */
public final class ShareScrollView extends ScrollView {
    private float share = 0.4f;
    private int minimumPx;
    private boolean snap;
    private boolean collapseWhenEmpty;
    private int nextNoticePeekPx;

    public ShareScrollView(Context context) { super(context); }
    public ShareScrollView(Context context, AttributeSet attributes) { super(context, attributes); }

    /** Share of the offered height, 0..1; the minimum keeps a usable strip on very short stages. */
    public void setShare(float value, int minimumHeightPx) {
        if (value == share && minimumHeightPx == minimumPx) return;
        share = value; minimumPx = minimumHeightPx; requestLayout();
    }
    public float share() { return share; }

    /** Prefer a whole notice or row boundary without shrinking the window below its usable minimum. */
    public void setSnap(boolean value) {
        if (value == snap) return;
        snap = value; requestLayout();
    }

    /** Keep measuring the viewport so a notice can reappear when a child becomes visible. */
    void setCollapseWhenEmpty(boolean value) {
        if (value == collapseWhenEmpty) return;
        collapseWhenEmpty = value;
        requestLayout();
    }

    /** Limit the first view of a stack to one notice and a visible start of the next. */
    void setNextNoticePeek(int pixels) {
        if (nextNoticePeekPx == pixels) return;
        nextNoticePeekPx = pixels;
        requestLayout();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if (collapseWhenEmpty && !hasVisibleContent(this)) {
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY));
            return;
        }
        final int mode = MeasureSpec.getMode(heightSpec);
        final int offered = MeasureSpec.getSize(heightSpec);
        if (mode != MeasureSpec.UNSPECIFIED && offered > 0) {
            final int cap = Math.min(offered, Math.max(minimumPx, Math.round(offered * share)));
            heightSpec = MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST);
        }
        super.onMeasure(widthSpec, heightSpec);
        if (nextNoticePeekPx > 0) {
            final int peekEnd = nextNoticePeekEnd();
            if (peekEnd > 0 && peekEnd < getMeasuredHeight())
                super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(peekEnd, MeasureSpec.EXACTLY));
            if (isVerticalFadingEdgeEnabled()) setVerticalFadingEdgeEnabled(false);
            return;
        }
        boolean clean = false;
        if (snap && getChildCount() == 1 && getChildAt(0).getMeasuredHeight() > getMeasuredHeight()) {
            final int boundary = boundary(getChildAt(0), getMeasuredHeight());
            // A very short first notice must not turn the remaining scroll window into a slit.
            // If no useful whole boundary fits, retain the cap and its fading edge instead.
            final int usableMinimum = Math.min(minimumPx, getMeasuredHeight());
            if (boundary >= usableMinimum && boundary > 0 && boundary < getMeasuredHeight())
                super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(boundary, MeasureSpec.EXACTLY));
            clean = boundary > 0 && boundary >= usableMinimum;
        }
        // A window that ends on a notice boundary needs no fade over its last line (the always-drawn scrollbar says more follows).
        if (isVerticalFadingEdgeEnabled() == clean) setVerticalFadingEdgeEnabled(!clean);
    }

    private int nextNoticePeekEnd() {
        if (getChildCount() != 1 || !(getChildAt(0) instanceof LinearLayout stack)) return 0;
        int y = stack.getPaddingTop() + getPaddingTop();
        boolean first = true;
        for (int i = 0; i < stack.getChildCount(); i++) {
            final View child = stack.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE || child.getMeasuredHeight() == 0) continue;
            final var margins = (LinearLayout.LayoutParams) child.getLayoutParams();
            y += margins.topMargin;
            if (!first) {
                final int peekEnd = child.getPaddingTop() + nextNoticePeekPx;
                return child.getMeasuredHeight() > peekEnd ? y + peekEnd : 0;
            }
            y += child.getMeasuredHeight() + margins.bottomMargin;
            first = false;
        }
        return 0;
    }

    private static boolean hasVisibleContent(View view) {
        if (view.getVisibility() != View.VISIBLE) return false;
        if (!(view instanceof ViewGroup group)) return true;
        for (int i = 0; i < group.getChildCount(); i++)
            if (hasVisibleContent(group.getChildAt(i))) return true;
        return false;
    }

    /**
     * The lowest notice or contained-row bottom edge at or above the cap. Returns 0 when nothing fits.
     */
    private static int boundary(View content, int cap) {
        if (!(content instanceof ViewGroup group)) return 0;
        final int[] best = {0};
        // A following card can be taller than the available window even when an earlier
        // notice fits. Consider its complete rows as well so the window uses its space.
        edges(group, group.getPaddingTop(), cap, best, true);
        return best[0];
    }

    /**
     * Walks the visible notices in order; an unnamed vertical wrapper is transparent (its children are the notices). With {@code inside},
     * a notice that starts under the cap but does not end under it (a card of rows) is entered, so the window can end between its rows.
     * Only vertical stacks are entered (their children's offsets are their measured heights).
     */
    private static int edges(ViewGroup group, int top, int cap, int[] best, boolean inside) {
        int y = top;
        for (int i = 0; i < group.getChildCount(); i++) {
            final View child = group.getChildAt(i);
            if (child.getVisibility() == View.GONE) continue;
            final var margins = child.getLayoutParams() instanceof ViewGroup.MarginLayoutParams m ? m : null;
            y += margins == null ? 0 : margins.topMargin;
            final int bottom = y + child.getMeasuredHeight();
            if (child.getId() == View.NO_ID && child instanceof LinearLayout wrapper && wrapper.getOrientation() == LinearLayout.VERTICAL) {
                edges(wrapper, y + wrapper.getPaddingTop(), cap, best, inside); // an unnamed wrapper is transparent: its children are the notices
            } else if (bottom <= cap) best[0] = Math.max(best[0], bottom);
            else if (inside && y < cap && enterable(child)) edges((ViewGroup) child, y + child.getPaddingTop(), cap, best, true);
            y = bottom + (margins == null ? 0 : margins.bottomMargin);
        }
        return y;
    }

    private static boolean enterable(View view) {
        return view instanceof LinearLayout linear && linear.getOrientation() == LinearLayout.VERTICAL
                || view instanceof android.widget.FrameLayout frame && frame.getChildCount() == 1;
    }
}
