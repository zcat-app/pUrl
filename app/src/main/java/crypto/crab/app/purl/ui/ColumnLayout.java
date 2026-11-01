package crypto.crab.app.purl.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import crypto.crab.app.purl.R;

/**
 * A centred content column with a maximum width: a match-parent child with {@code layout_columnMaxWidth} is measured ONCE per pass, exactly at
 * {@code min(available, maximum)}, and centred by its {@code layout_gravity}. This is what a constraint layout with a 0dp child and
 * {@code layout_constraintWidth_max} draws, without that layout's measurement protocol, which asks the child for its size at several different widths (unspecified,
 * the parent's, the maximum, a probe) before the final one. For a text field holding a very long link every distinct width is a complete line-breaking pass
 * (measured: four widths, 38 s for a 262,144-character link, of which 10 s is the one width the user sees), so the owner of the width answers it once instead.
 */
public final class ColumnLayout extends FrameLayout {
    public ColumnLayout(Context context) { super(context); }
    public ColumnLayout(Context context, AttributeSet attrs) { super(context, attrs); }
    public ColumnLayout(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

    @Override protected void measureChildWithMargins(View child, int parentWidthMeasureSpec, int widthUsed, int parentHeightMeasureSpec, int heightUsed) {
        final var params = (LayoutParams) child.getLayoutParams();
        if (View.MeasureSpec.getMode(parentWidthMeasureSpec) == View.MeasureSpec.UNSPECIFIED || params.width != ViewGroup.LayoutParams.MATCH_PARENT || params.columnMaxWidth < 0) {
            super.measureChildWithMargins(child, parentWidthMeasureSpec, widthUsed, parentHeightMeasureSpec, heightUsed);
            return;
        }
        final int available = View.MeasureSpec.getSize(parentWidthMeasureSpec) - getPaddingLeft() - getPaddingRight() - params.leftMargin - params.rightMargin - widthUsed;
        child.measure(View.MeasureSpec.makeMeasureSpec(Math.max(0, Math.min(available, params.columnMaxWidth)), View.MeasureSpec.EXACTLY),
                getChildMeasureSpec(parentHeightMeasureSpec, getPaddingTop() + getPaddingBottom() + params.topMargin + params.bottomMargin + heightUsed, params.height));
    }

    @Override public FrameLayout.LayoutParams generateLayoutParams(AttributeSet attrs) { return new LayoutParams(getContext(), attrs); }
    @Override protected FrameLayout.LayoutParams generateDefaultLayoutParams() { return new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT); }
    @Override protected FrameLayout.LayoutParams generateLayoutParams(ViewGroup.LayoutParams params) { return new LayoutParams(params); }
    @Override protected boolean checkLayoutParams(ViewGroup.LayoutParams params) { return params instanceof LayoutParams; }

    public static final class LayoutParams extends FrameLayout.LayoutParams {
        /** The maximum width in pixels, or -1 for none. */
        int columnMaxWidth = -1;

        public LayoutParams(Context context, AttributeSet attrs) {
            super(context, attrs);
            try (TypedArray array = context.obtainStyledAttributes(attrs, R.styleable.ColumnLayout_Layout)) {
                columnMaxWidth = array.getDimensionPixelSize(R.styleable.ColumnLayout_Layout_layout_columnMaxWidth, -1);
            }
        }
        public LayoutParams(int width, int height) { super(width, height); }
        public LayoutParams(ViewGroup.LayoutParams source) { super(source); }
    }
}
