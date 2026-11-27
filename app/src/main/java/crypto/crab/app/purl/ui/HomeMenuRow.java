package crypto.crab.app.purl.ui;

import android.content.Context;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** A menu action with centred artwork/lettering; narrow large-text rows reflow without losing words. */
public final class HomeMenuRow extends ViewGroup {
    private boolean stacked;
    private int headerHeight;

    public HomeMenuRow(Context context, AttributeSet attributes) { super(context, attributes); }
    @Override public LayoutParams generateLayoutParams(AttributeSet attributes) { return new MarginLayoutParams(getContext(), attributes); }
    @Override protected LayoutParams generateDefaultLayoutParams() { return new MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT); }
    @Override protected LayoutParams generateLayoutParams(LayoutParams params) { return new MarginLayoutParams(params); }
    @Override protected boolean checkLayoutParams(LayoutParams params) { return params instanceof MarginLayoutParams; }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        final int width = MeasureSpec.getSize(widthSpec);
        final int available = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        final View icon = getChildAt(0);
        final TextView label = (TextView) getChildAt(1);
        final View chevron = getChildCount() > 2 ? getChildAt(2) : null;
        measureChild(icon, widthSpec, heightSpec);
        if (chevron != null) measureChild(chevron, widthSpec, heightSpec);
        final MarginLayoutParams margins = (MarginLayoutParams) label.getLayoutParams();
        final int inline = Math.max(0, available - icon.getMeasuredWidth() - margins.getMarginStart()
                - margins.getMarginEnd() - (chevron == null ? 0 : chevron.getMeasuredWidth()));
        float longest = 0;
        for (String word : label.getText().toString().split("\\s+")) longest = Math.max(longest, label.getPaint().measureText(word));
        stacked = longest > inline;
        label.measure(MeasureSpec.makeMeasureSpec(stacked ? available : inline, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        headerHeight = Math.max(icon.getMeasuredHeight(), chevron == null ? 0 : chevron.getMeasuredHeight());
        final int body = stacked ? headerHeight + dp(8) + label.getMeasuredHeight() : Math.max(headerHeight, label.getMeasuredHeight());
        setMeasuredDimension(resolveSize(width, widthSpec), resolveSize(Math.max(getSuggestedMinimumHeight(), body + getPaddingTop() + getPaddingBottom()), heightSpec));
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        final View icon = getChildAt(0);
        final TextView label = (TextView) getChildAt(1);
        final View chevron = getChildCount() > 2 ? getChildAt(2) : null;
        final MarginLayoutParams margins = (MarginLayoutParams) label.getLayoutParams();
        final int inner = getHeight() - getPaddingTop() - getPaddingBottom();
        final int centre = stacked ? getPaddingTop() + headerHeight / 2 : getPaddingTop() + inner / 2;
        place(icon, getPaddingLeft(), centre - icon.getMeasuredHeight() / 2);
        if (chevron != null) place(chevron, getWidth() - getPaddingRight() - chevron.getMeasuredWidth(), centre - chevron.getMeasuredHeight() / 2);
        final int labelLeft = stacked ? getPaddingLeft() : getPaddingLeft() + icon.getMeasuredWidth() + margins.getMarginStart();
        final int labelTop = stacked ? getPaddingTop() + headerHeight + dp(8) : centre - label.getMeasuredHeight() / 2;
        place(label, labelLeft, labelTop);
        if (!stacked && label.getLayout() != null) {
            // Include actual accents/descenders instead of centring a line box with unused font padding.
            final var layout = label.getLayout();
            final String text = label.getText().toString();
            final Rect ink = new Rect();
            int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
            for (int line = 0; line < layout.getLineCount(); line++) {
                final int start = layout.getLineStart(line), end = layout.getLineEnd(line);
                if (start == end) continue;
                label.getPaint().getTextBounds(text, start, end, ink);
                min = Math.min(min, layout.getLineBaseline(line) + ink.top);
                max = Math.max(max, layout.getLineBaseline(line) + ink.bottom);
            }
            if (min != Integer.MAX_VALUE) label.offsetTopAndBottom(Math.round(centre - (label.getTop() + label.getCompoundPaddingTop() + (min + max) / 2f)));
        }
    }

    private void place(View view, int x, int y) {
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) x = getWidth() - x - view.getMeasuredWidth();
        view.layout(x, y, x + view.getMeasuredWidth(), y + view.getMeasuredHeight());
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
