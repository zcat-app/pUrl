package crypto.crab.app.purl.ui;

import android.util.TypedValue;
import android.view.View;
import crypto.crab.app.purl.R;

/** Chooses the existing one-column composition before feature owners bind their views.
 * Android recreates these Activities on window-size/font configuration changes; their
 * saved state remains with the original Activity/coordinator owners. */
public final class ResponsiveActivityLayout {
    private ResponsiveActivityLayout() {}
    public static void readingPanes(AppearanceActivity owner, int normal, int single, int... paneIds) {
        owner.setContentView(normal);
        if (owner.getResources().getConfiguration().screenWidthDp < 600) return;
        View root=owner.findViewById(R.id.main);
        var config=owner.getResources().getConfiguration();
        var metrics=owner.getResources().getDisplayMetrics();
        int w=Math.round(config.screenWidthDp*metrics.density),h=Math.round(config.screenHeightDp*metrics.density);
        for(int pass=0;pass<2;pass++) {
            root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            root.layout(0,0,w,h);
        }
        // Same 16em reading measure as ResponsiveColumns, measured after the localized rail and gutters.
        float minimum=16*TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,16,metrics);
        for(int id:paneIds) {
            View pane=root.findViewById(id);
            if(pane!=null && pane.getMeasuredWidth()-pane.getPaddingLeft()-pane.getPaddingRight()<minimum) {
                owner.setContentView(single);return;
            }
        }
    }
}
