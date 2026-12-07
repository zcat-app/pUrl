package crypto.crab.app.purl.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.util.ArrayList;
import crypto.crab.app.purl.R;

/** Keeps the guide's normal fixed chrome when it leaves enough room to read.
 * In a short window the header joins the reading flow. Compact Zorro paging stays below it.
 * The same views and listeners serve both compositions. */
public final class ResponsiveGuideColumn extends LinearLayout {
    private final ArrayList<View> order = new ArrayList<>();
    private final ArrayList<LayoutParams> parameters = new ArrayList<>();
    private ScrollView scroll;
    private View page;
    private LinearLayout flow;
    private boolean flowing;
    private boolean compactPaging, pinned;
    private View pagingDock;

    public ResponsiveGuideColumn(Context context, AttributeSet attrs) { super(context, attrs); }

    void setCompactPaging(boolean compact) {
        if (compactPaging == compact) return;
        compactPaging = compact;
        requestLayout();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if (scroll == null) {
            scroll = findViewById(R.id.scroll_view);
            if (scroll == null) { super.onMeasure(widthSpec, heightSpec); return; }
            page = scroll.getChildAt(0);
            pagingDock = (View) findViewById(R.id.buttons).getParent();
            for (int i = 0; i < getChildCount(); i++) {
                order.add(getChildAt(i));
                parameters.add(new LayoutParams((LayoutParams) getChildAt(i).getLayoutParams()));
            }
            flow = new LinearLayout(getContext());
            flow.setOrientation(VERTICAL);
        }
        final int width = Math.max(0, MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight());
        int chrome = 0;
        for (View part : order) if (part != scroll && part.getVisibility() != GONE) {
            part.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            chrome += part.getMeasuredHeight();
        }
        // A reading screen should not devote most of its viewport to fixed controls.
        final boolean next = compactPaging || (MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED
                && chrome * 2 > MeasureSpec.getSize(heightSpec) - getPaddingTop() - getPaddingBottom());
        if (next != flowing || pinned != compactPaging) {
            removeAllViews();
            scroll.removeAllViews();
            flow.removeAllViews();
            if (next) {
                for (View part : order) {
                    if (!compactPaging || part != pagingDock)
                        flow.addView(part == scroll ? page : part, new LayoutParams(-1, -2));
                }
                scroll.addView(flow, new ScrollView.LayoutParams(-1, -2));
                if (compactPaging) {
                    addView(scroll, new LayoutParams(-1, 0, 1));
                    addView(pagingDock, new LayoutParams(-1, -2));
                } else addView(scroll, new LayoutParams(-1, -1));
            } else {
                scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
                for (int i = 0; i < order.size(); i++) addView(order.get(i), new LayoutParams(parameters.get(i)));
            }
            flowing = next;
            pinned = compactPaging;
        }
        centerOpening(flowing);
        super.onMeasure(widthSpec, heightSpec);
    }

    private void centerOpening(boolean center) {
        align(findViewById(R.id.label), center);
        align(findViewById(R.id.guide_page_position), center);
        final LinearLayout dynamic = findViewById(R.id.dynamic_guide_layout);
        if (dynamic != null && dynamic.getChildCount() > 0 && dynamic.getChildAt(0) instanceof android.view.ViewGroup opening) {
            // Only the page heading and short introductory paragraph. Instructions/panels keep their reading alignment.
            for (int i = 0; i < Math.min(2, opening.getChildCount()); i++)
                if (opening.getChildAt(i) instanceof android.widget.TextView) align(opening.getChildAt(i), center);
        }
    }
    private void align(View view, boolean center) {
        if (view == null) return;
        if (!(view.getTag(R.id.guide_root) instanceof Integer)) view.setTag(R.id.guide_root, view.getTextAlignment());
        final int desired = center ? TEXT_ALIGNMENT_CENTER : (Integer) view.getTag(R.id.guide_root);
        if (view.getTextAlignment() != desired) view.setTextAlignment(desired);
    }
}
