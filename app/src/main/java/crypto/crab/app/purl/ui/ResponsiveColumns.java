package crypto.crab.app.purl.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import java.util.IdentityHashMap;

/** Reading panes share a row only when each has a useful reading measure at the selected text size.
 * Uses this container's actual width (after navigation/insets), not the screen's tablet qualifier.
 * All children and their state survive reversibly; this class is for wrap-content reading panes, not fixed-height scrollers. */
public final class ResponsiveColumns extends LinearLayout {
    private final IdentityHashMap<View, LayoutParams> design = new IdentityHashMap<>();
    private final IdentityHashMap<View, int[]> padding = new IdentityHashMap<>();
    public ResponsiveColumns(Context context) { super(context); }
    public ResponsiveColumns(Context context, AttributeSet attrs) { super(context, attrs); }
    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        float weight = 0; int gutters = 0; int count = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            design.putIfAbsent(child, new LayoutParams((LayoutParams) child.getLayoutParams()));
            padding.putIfAbsent(child, new int[]{child.getPaddingStart(), child.getPaddingTop(), child.getPaddingEnd(), child.getPaddingBottom()});
            if (child.getVisibility() != GONE) { weight += Math.max(1, design.get(child).weight); gutters += design.get(child).getMarginStart() + design.get(child).getMarginEnd(); count++; }
        }
        final float width = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight() - gutters;
        // Sixteen em of the normal16sp body = about32 average characters; scale the reading measure with the text, not the text down to the pane.
        final float minimum = 16 * TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16, getResources().getDisplayMetrics());
        boolean side = count > 1;
        for (int i = 0; side && i < getChildCount(); i++) if (getChildAt(i).getVisibility() != GONE)
            side = width * Math.max(1, design.get(getChildAt(i)).weight) / weight >= minimum;
        setOrientation(side ? HORIZONTAL : VERTICAL);
        for (int i = 0; i < getChildCount(); i++) {
            final View child = getChildAt(i); final LayoutParams original = design.get(child);
            final LayoutParams p = (LayoutParams) child.getLayoutParams(); final int[] inset = padding.get(child);
            p.width = side ? original.width : LayoutParams.MATCH_PARENT;
            p.height = original.height; p.weight = side ? original.weight : 0;
            p.setMarginStart(side ? original.getMarginStart() : 0); p.setMarginEnd(side ? original.getMarginEnd() : 0);
            p.topMargin = original.topMargin + (!side && i > 0 ? Math.round(16 * getResources().getDisplayMetrics().density) : 0);
            child.setPaddingRelative(side ? inset[0] : 0, inset[1], side ? inset[2] : 0, inset[3]);
        }
        super.onMeasure(widthSpec, heightSpec);
    }
}
