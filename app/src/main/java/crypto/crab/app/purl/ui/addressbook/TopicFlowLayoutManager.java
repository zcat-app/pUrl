package crypto.crab.app.purl.ui.addressbook;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Topic chips that wrap onto as many rows as they need (the selected designs wrap, they never clip a chip behind a horizontal
 * scroller). Height wraps its content up to {@code maxHeight}; beyond that, or in a fixed-height column, the rows scroll vertically
 * so every chip stays reachable. The chip set is small and user-authored, so every child is laid out (no recycling).
 */
final class TopicFlowLayoutManager extends RecyclerView.LayoutManager {
    private final int maxHeight;
    /** Pixels a sibling below needs at the given width (wide E's transfer card), or null; the offered height shrinks by that much. */
    private final java.util.function.IntUnaryOperator reservedBelow;
    private final int floorHeight;
    private int contentHeight;
    private int scrollOffset;

    /** @param maxHeight upper bound for a wrap_content height in pixels, or {@code Integer.MAX_VALUE} for none. */
    TopicFlowLayoutManager(final int maxHeight) {
        this(maxHeight, null, 0);
    }

    /**
     * Fills the column that is really left: the offered height minus what the sibling below needs, but never less than
     * {@code floorHeight} (a column too short for both keeps the chips usable and scrolls the rest).
     */
    TopicFlowLayoutManager(final int maxHeight, final java.util.function.IntUnaryOperator reservedBelow, final int floorHeight) {
        this.maxHeight = maxHeight;
        this.reservedBelow = reservedBelow;
        this.floorHeight = floorHeight;
    }

    @Override
    public RecyclerView.LayoutParams generateDefaultLayoutParams() {
        return new RecyclerView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    @Override
    public boolean isAutoMeasureEnabled() {
        return true;
    }

    @Override
    public boolean canScrollVertically() {
        return true;
    }

    @Override
    public void setMeasuredDimension(final Rect childrenBounds, final int wSpec, final int hSpec) {
        int capped = hSpec;
        if (View.MeasureSpec.getMode(hSpec) != View.MeasureSpec.EXACTLY) {
            int offered = View.MeasureSpec.getMode(hSpec) == View.MeasureSpec.AT_MOST ? View.MeasureSpec.getSize(hSpec) : Integer.MAX_VALUE;
            if (reservedBelow != null && offered != Integer.MAX_VALUE)
                offered = Math.min(offered, Math.max(floorHeight, offered - reservedBelow.applyAsInt(View.MeasureSpec.getSize(wSpec))));
            capped = View.MeasureSpec.makeMeasureSpec(Math.min(offered, maxHeight), View.MeasureSpec.AT_MOST);
        }
        super.setMeasuredDimension(childrenBounds, wSpec, capped);
    }

    @Override
    public void onLayoutChildren(final RecyclerView.Recycler recycler, final RecyclerView.State state) {
        // A transient zero-width pass (a parent still resolving constraints) must not measure any chip: a chip measured at 0px keeps
        // its collapsed text and stays invisible. Lay out again once the real width arrives.
        if (getWidth() - getPaddingLeft() - getPaddingRight() <= 0) {
            removeAndRecycleAllViews(recycler);
            contentHeight = 0;
            return;
        }
        detachAndScrapAttachedViews(recycler);
        final boolean rtl = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        final int available = Math.max(0, getWidth() - getPaddingLeft() - getPaddingRight());
        int x = 0, y = 0, rowHeight = 0;
        for (int i = 0; i < state.getItemCount(); i++) {
            final View child = recycler.getViewForPosition(i);
            addView(child);
            // Natural width first (a chip must never be measured against a squeezed AT_MOST width: it would keep a collapsed label);
            // only a chip wider than the whole row is measured again against that row.
            final RecyclerView.LayoutParams params = (RecyclerView.LayoutParams) child.getLayoutParams();
            final int heightSpec = getChildMeasureSpec(getHeight(), getHeightMode(), getPaddingTop() + getPaddingBottom() + params.topMargin + params.bottomMargin, params.height, true);
            child.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), heightSpec);
            if (child.getMeasuredWidth() + params.leftMargin + params.rightMargin > available)
                child.measure(View.MeasureSpec.makeMeasureSpec(Math.max(0, available - params.leftMargin - params.rightMargin), View.MeasureSpec.EXACTLY), heightSpec);
            final int w = getDecoratedMeasuredWidth(child), h = getDecoratedMeasuredHeight(child);
            if (x > 0 && x + w > available) { x = 0; y += rowHeight; rowHeight = 0; }
            final int left = rtl ? getPaddingLeft() + available - x - w : getPaddingLeft() + x;
            final int top = getPaddingTop() + y - scrollOffset;
            layoutDecorated(child, left, top, left + w, top + h);
            x += w;
            rowHeight = Math.max(rowHeight, h);
        }
        contentHeight = y + rowHeight;
        final int overflow = Math.max(0, contentHeight + getPaddingTop() + getPaddingBottom() - getHeight());
        if (scrollOffset > overflow) { // fewer rows than before: keep the viewport inside the content
            offsetChildrenVertical(scrollOffset - overflow);
            scrollOffset = overflow;
        }
    }

    @Override
    public int computeVerticalScrollOffset(@NonNull final RecyclerView.State state) {
        return scrollOffset;
    }

    @Override
    public int computeVerticalScrollExtent(@NonNull final RecyclerView.State state) {
        return getHeight();
    }

    @Override
    public int computeVerticalScrollRange(@NonNull final RecyclerView.State state) {
        return contentHeight + getPaddingTop() + getPaddingBottom();
    }

    @Override
    public int scrollVerticallyBy(final int dy, @NonNull final RecyclerView.Recycler recycler, @NonNull final RecyclerView.State state) {
        final int overflow = Math.max(0, contentHeight + getPaddingTop() + getPaddingBottom() - getHeight());
        final int next = Math.max(0, Math.min(overflow, scrollOffset + dy));
        final int delta = next - scrollOffset;
        offsetChildrenVertical(-delta);
        scrollOffset = next;
        return delta;
    }
}
