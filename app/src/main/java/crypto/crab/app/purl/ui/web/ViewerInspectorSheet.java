package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

import crypto.crab.app.purl.R;

/** The debugger's scrollable controls yield space to the live page; its heading and log bar stay pinned. */
public final class ViewerInspectorSheet extends LinearLayout {
    private int heightLimit, preparationLimit;

    public ViewerInspectorSheet(Context context, AttributeSet attrs) { super(context, attrs); }

    void setInspectorLimit(int limit, int maxDuringPreparation) {
        if (heightLimit == limit && preparationLimit == maxDuringPreparation) return;
        heightLimit = limit;
        preparationLimit = maxDuringPreparation;
        requestLayout();
    }

    @Override protected void onMeasure(int width, int height) {
        if (heightLimit == 0) {
            super.onMeasure(width, height);
            return;
        }
        final int parentLimit = MeasureSpec.getMode(height) == MeasureSpec.UNSPECIFIED
                ? Integer.MAX_VALUE : MeasureSpec.getSize(height);
        final int preferred = Math.min(heightLimit, parentLimit);
        super.onMeasure(width, MeasureSpec.makeMeasureSpec(preferred, MeasureSpec.AT_MOST));

        final int max = Math.min(preparationLimit, parentLimit);
        if (max <= preferred) return;
        final View pause = findViewById(R.id.enable_debug_switch);
        if (!(pause.getParent() instanceof View row) || row.getVisibility() != VISIBLE) return;
        final View scroll = findViewById(R.id.viewer_details_scroll);
        final int missing = pause.getMeasuredHeight() - scroll.getMeasuredHeight()
                + scroll.getPaddingTop() + scroll.getPaddingBottom();
        // Inspect can open before its pinned rows have ever been laid out. Reserve the full switch
        // against the current scroll viewport, leaving the workspace's independent preparation scroller.
        if (missing > 0) {
            final int expanded = Math.min(preferred + missing, max);
            super.onMeasure(width, MeasureSpec.makeMeasureSpec(expanded, MeasureSpec.AT_MOST));
        }
    }
}
