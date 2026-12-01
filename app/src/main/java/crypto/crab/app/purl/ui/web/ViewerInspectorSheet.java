package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.LinearLayout;

/** The debugger's scrollable controls yield space to the live page; its heading and log bar stay pinned. */
public final class ViewerInspectorSheet extends LinearLayout {
    private int heightLimit;
    public ViewerInspectorSheet(Context context,AttributeSet attrs) { super(context,attrs); }

    void setInspectorLimit(int limit) {
        if (heightLimit == limit) return;
        heightLimit = limit;
        requestLayout();
    }

    @Override protected void onMeasure(int width,int height) {
        if (heightLimit > 0) {
            int available = MeasureSpec.getMode(height) == MeasureSpec.UNSPECIFIED ? heightLimit
                    : Math.min(heightLimit,MeasureSpec.getSize(height));
            height = MeasureSpec.makeMeasureSpec(available,MeasureSpec.AT_MOST);
        }
        super.onMeasure(width,height);
    }
}
