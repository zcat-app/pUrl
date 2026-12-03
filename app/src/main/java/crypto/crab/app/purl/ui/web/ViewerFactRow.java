package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.text.Layout;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Keep a fact together and put its value below its label when the pair will not fit. */
final class ViewerFactRow extends LinearLayout {
    ViewerFactRow(Context context) { super(context); }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        final var name = (TextView) getChildAt(0);
        final var value = (TextView) getChildAt(1);
        final int width = MeasureSpec.getSize(widthSpec) - getPaddingStart() - getPaddingEnd();
        final int gap = Math.round(8 * getResources().getDisplayMetrics().density);
        final float nameWidth = android.text.Layout.getDesiredWidth(name.getText(), name.getPaint());
        final float valueWidth = android.text.Layout.getDesiredWidth(value.getText(), value.getPaint());
        final boolean stacked = nameWidth + valueWidth + gap > width;
        if (getOrientation() != (stacked ? VERTICAL : HORIZONTAL)) setOrientation(stacked ? VERTICAL : HORIZONTAL);
        final var labelParams = (LayoutParams) name.getLayoutParams();
        labelParams.width = stacked ? MATCH_PARENT : 0;
        labelParams.weight = stacked ? 0 : 1;
        final int endPadding = stacked ? 0 : gap;
        if (name.getPaddingEnd() != endPadding) name.setPaddingRelative(0, 0, endPadding, 0);
        ((LayoutParams) value.getLayoutParams()).width = stacked ? MATCH_PARENT : WRAP_CONTENT;
        super.onMeasure(widthSpec, heightSpec);
    }
}
