package crypto.crab.app.purl.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

import androidx.appcompat.R;

/**
 * Root of the skins' pinned alert-dialog layouts. Title and the action panel keep their natural height; only the body panel (message or
 * custom view) is limited to the room that is left, so a long consent text scrolls inside the dialog while Cancel and Confirm stay in
 * the window. Appearance only: the AlertController views, ids and callbacks are untouched.
 */
public final class PinnedDialogLayout extends LinearLayout {
    public PinnedDialogLayout(Context context, AttributeSet attributes) {
        super(context, attributes);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if (MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED || getOrientation() != VERTICAL) { super.onMeasure(widthSpec, heightSpec); return; }
        final int limit = MeasureSpec.getSize(heightSpec);
        final int width = MeasureSpec.getSize(widthSpec);
        final int childWidth = MeasureSpec.makeMeasureSpec(Math.max(0, width - getPaddingLeft() - getPaddingRight()), MeasureSpec.EXACTLY);
        int fixed = getPaddingTop() + getPaddingBottom();
        View body = null;
        for (int i = 0; i < getChildCount(); i++) {
            final View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            if (child.getId() == R.id.contentPanel || child.getId() == R.id.customPanel) {
                if (body != null) { super.onMeasure(widthSpec, heightSpec); return; } // two bodies: the normal measure
                body = child;
            } else {
                child.measure(childWidth, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                fixed += child.getMeasuredHeight();
            }
        }
        if (body != null) body.measure(childWidth, MeasureSpec.makeMeasureSpec(Math.max(0, limit - fixed), MeasureSpec.AT_MOST));
        final int total = fixed + (body == null ? 0 : body.getMeasuredHeight());
        setMeasuredDimension(width, MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY ? limit : Math.min(limit, total));
    }
}
