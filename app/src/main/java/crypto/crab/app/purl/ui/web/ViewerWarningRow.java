package crypto.crab.app.purl.ui.web;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** Active notices share one horizontal row. Long notices can scroll within their own vertical bounds. */
final class ViewerWarningRow extends HorizontalScrollView {
    private final LinearLayout row;
    private final int inset, gap, peek;
    private boolean showFirst;
    private int visibleCount, cardStep, measuredCard;

    ViewerWarningRow(Context context) {
        super(context);
        inset = dp(16);
        gap = dp(8);
        peek = dp(32);
        setHorizontalScrollBarEnabled(true);
        setScrollbarFadingEnabled(false);
        setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        row = new LinearLayout(context);
        row.setGravity(Gravity.TOP);
        row.setPaddingRelative(inset, dp(6), inset, dp(6));
        super.addView(row, new LayoutParams(WRAP_CONTENT, WRAP_CONTENT));
    }

    void addNotice(View notice, int position) {
        final var card = new ScrollView(getContext());
        card.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        card.setScrollbarFadingEnabled(false);
        card.addView(notice, new ScrollView.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        row.addView(card, position, new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT));
    }

    void removeNotice(View notice) {
        final var card = (ScrollView) notice.getParent();
        card.removeView(notice);
        row.removeView(card);
    }

    void showFirst() {
        showFirst = true;
        requestLayout();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        visibleCount = 0;
        for (int i = 0; i < row.getChildCount(); i++) {
            final var card = (ScrollView) row.getChildAt(i);
            if (card.getChildAt(0).getVisibility() == VISIBLE) visibleCount++;
        }
        final int width = MeasureSpec.getSize(widthSpec);
        final int reveal = visibleCount > 1 ? Math.max(inset, gap + peek) : inset;
        final int cardWidth = Math.max(1, width - inset - reveal);
        cardStep = cardWidth + gap;
        measuredCard = showFirst ? 0 : nearestCard(getScrollX());
        final boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        View currentNotice = null;
        int index = 0;
        for (int i = 0; i < row.getChildCount(); i++) {
            final var card = (ScrollView) row.getChildAt(i);
            final boolean shown = card.getChildAt(0).getVisibility() == VISIBLE;
            final var layout = (LinearLayout.LayoutParams) card.getLayoutParams();
            // Measure empty slots too, so a newly visible notice can request layout through its parent.
            layout.width = shown ? cardWidth : 0;
            layout.height = shown ? WRAP_CONTENT : 0;
            final int leadingGap = shown && index > 0 ? gap : 0;
            layout.leftMargin = rtl ? 0 : leadingGap;
            layout.rightMargin = rtl ? leadingGap : 0;
            if (shown && index++ == measuredCard) currentNotice = card.getChildAt(0);
        }
        if (visibleCount == 0) {
            heightSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY);
        } else if (MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED) {
            final int cap = Math.round(MeasureSpec.getSize(heightSpec) * ViewerPresentation.PAGE_SHARE_LARGE);
            heightSpec = MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST);
        }
        super.onMeasure(widthSpec, heightSpec);
        if (currentNotice != null) {
            final int height = currentNotice.getMeasuredHeight() + row.getPaddingTop() + row.getPaddingBottom();
            // Size the viewport to the warning nearest its leading edge; a longer off-screen card
            // can scroll vertically when it comes into view and must not reserve space ahead of time.
            if (height < getMeasuredHeight()) {
                super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST));
            }
        }
    }

    @Override protected void onScrollChanged(int x, int y, int previousX, int previousY) {
        super.onScrollChanged(x, y, previousX, previousY);
        if (nearestCard(x) != measuredCard) requestLayout();
    }

    private int nearestCard(int scrollX) {
        if (visibleCount < 2) return 0;
        final int offset = getLayoutDirection() == LAYOUT_DIRECTION_RTL
                ? row.getWidth() - getWidth() - scrollX : scrollX;
        return Math.max(0, Math.min(visibleCount - 1, (offset + cardStep / 2) / cardStep));
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (showFirst) {
            showFirst = false;
            scrollTo(getLayoutDirection() == LAYOUT_DIRECTION_RTL ? row.getWidth() : 0, 0);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
