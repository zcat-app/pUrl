package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.LinearLayout;

/** Measures the existing state actions in the orientation their complete labels need. */
public final class ViewerStateBar extends LinearLayout {
    public ViewerStateBar(Context context) { super(context); }
    public ViewerStateBar(Context context, AttributeSet attrs) { super(context, attrs); }
    public ViewerStateBar(Context context, AttributeSet attrs, int style) { super(context, attrs, style); }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        final int width = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED ? -1 : MeasureSpec.getSize(widthSpec);
        ViewerPresentation.arrangeStateBar(getRootView(), width);
        super.onMeasure(widthSpec, heightSpec);
        // MaterialButton resolves relative icon padding during its first measure. If that
        // changes the fit, measure the final orientation here, before the parent lays out.
        if (ViewerPresentation.arrangeStateBar(getRootView(), getMeasuredWidth())) super.onMeasure(widthSpec, heightSpec);
    }
}
