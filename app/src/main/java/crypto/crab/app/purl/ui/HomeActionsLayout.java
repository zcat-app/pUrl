package crypto.crab.app.purl.ui;

import android.content.Context;
import crypto.crab.app.purl.R;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Equal Home task actions. Reflow complete labels; never reduce type or targets to fit. */
public final class HomeActionsLayout extends LinearLayout {
    public HomeActionsLayout(Context context, AttributeSet attributes) { super(context, attributes); }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        final int available = Math.max(0, MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight());
        final int gap = Math.round(8 * getResources().getDisplayMetrics().density);
        final int count = getChildCount();
        final int column = count == 0 ? available : (available - gap * (count - 1)) / count;
        boolean beside = MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED && column > 0
                && getResources().getConfiguration().fontScale < 2f;
        for (int i = 0; i < count && beside; i++) {
            final View view = getChildAt(i);
            final TextView label = view.getId() == R.id.home_visit_group ? view.findViewById(R.id.home_visit) : (TextView) view;
            final View toggle = view.findViewById(R.id.home_route_toggle);
            final int reserved = toggle != null && toggle.getVisibility() == VISIBLE
                    ? toggle.getLayoutParams().width + Math.round(getResources().getDisplayMetrics().density) : 0;
            final CharSequence text = label.getTransformationMethod() == null ? label.getText()
                    : label.getTransformationMethod().getTransformation(label.getText(), label);
            final String firstLine = text.toString().split("\n", 2)[0]; // the second line uses a smaller route caption
            beside = Math.max(label.getMinimumWidth(), label.getPaint().measureText(firstLine)
                    + label.getCompoundPaddingLeft() + label.getCompoundPaddingRight()) + reserved <= column;
        }
        final int orientation = beside ? HORIZONTAL : VERTICAL;
        if (getOrientation() != orientation) setOrientation(orientation);
        for (int i = 0; i < count; i++) {
            final View child = getChildAt(i);
            final LayoutParams params = (LayoutParams) child.getLayoutParams();
            final int width = beside ? 0 : ViewGroup.LayoutParams.MATCH_PARENT;
            final float weight = beside ? 1 : 0;
            final int start = beside && i > 0 ? gap : 0;
            final int top = !beside && i > 0 ? gap : 0;
            if (params.width != width || params.weight != weight || params.getMarginStart() != start || params.topMargin != top) {
                params.width = width;
                params.weight = weight;
                params.setMarginStart(start);
                params.topMargin = top;
                child.setLayoutParams(params);
            }
        }
        super.onMeasure(widthSpec, heightSpec);
    }
}
