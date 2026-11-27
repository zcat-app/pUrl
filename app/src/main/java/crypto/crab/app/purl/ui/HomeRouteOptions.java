package crypto.crab.app.purl.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.ViewGroup;
import android.widget.RadioButton;
import android.widget.RadioGroup;

import crypto.crab.app.purl.R;

/** Let the large-text chooser use three full targets if their labels fit the measured card. */
public final class HomeRouteOptions extends RadioGroup {
    private boolean configured;

    public HomeRouteOptions(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        final float density = getResources().getDisplayMetrics().density;
        final int available = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
        final float cellWidth = (available - (getChildCount() - 1) * density) / getChildCount();
        boolean beside = getResources().getConfiguration().fontScale >= 2f
                && MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED;
        for (int i = 0; i < getChildCount() && beside; i++) {
            final RadioButton radio = (RadioButton) getChildAt(i);
            beside = radio.getPaint().measureText(radio.getText().toString()) + 8 * density <= cellWidth;
        }
        final int orientation = beside ? HORIZONTAL : VERTICAL;
        if (!configured || orientation != getOrientation()) {
            configured = true;
            setOrientation(orientation);
            for (int i = 0; i < getChildCount(); i++) {
                final RadioButton row = (RadioButton) getChildAt(i);
                final LayoutParams params = (LayoutParams) row.getLayoutParams();
                params.width = beside ? 0 : ViewGroup.LayoutParams.MATCH_PARENT;
                params.weight = beside ? 1 : 0;
                row.setLayoutParams(params);
                row.setGravity(beside ? android.view.Gravity.CENTER
                        : android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
                row.setButtonDrawable(null);
                row.setMinHeight(Math.round(48 * density));
                final var tint = row.getCompoundDrawableTintList();
                row.setCompoundDrawablesRelativeWithIntrinsicBounds(beside ? 0 : R.drawable.home_route_radio,
                        beside ? R.drawable.home_route_radio : 0, 0, 0);
                row.setCompoundDrawableTintList(tint);
            }
        }
        super.onMeasure(widthSpec, heightSpec);
    }
}
