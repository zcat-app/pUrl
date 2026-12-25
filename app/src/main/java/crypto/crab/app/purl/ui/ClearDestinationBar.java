package crypto.crab.app.purl.ui;

import android.content.Context;
import android.graphics.drawable.LayerDrawable;
import android.util.AttributeSet;
import android.widget.TextView;

import androidx.constraintlayout.widget.ConstraintLayout;

/** Clear's four phone destinations. The compact named-icon fallback and wide rail stay with AppearanceActivity. */
public final class ClearDestinationBar extends ConstraintLayout {
    public ClearDestinationBar(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    /** Preserve scaled labels. Only the decorative 56:32 icon wells stop growing at 70:40 dp. */
    void compactLargeIcons() {
        final float density = getResources().getDisplayMetrics().density;
        final int width = Math.round(70 * density), height = Math.round(40 * density);
        final int glyph = Math.round(30 * density);
        for (int i = 0; i < 4; i++) {
            final TextView label = (TextView) getChildAt(i);
            final var icon = label.getCompoundDrawables()[1];
            if (icon == null || icon.getIntrinsicHeight() <= height) continue;
            // The checked artwork has explicitly sized layers, so changing only the outer bounds clips it.
            if (icon.mutate() instanceof LayerDrawable layers && layers.getNumberOfLayers() == 2) {
                layers.setLayerSize(0, width, height);
                layers.setLayerSize(1, glyph, glyph);
            }
            icon.setBounds(0, 0, width, height);
            label.setCompoundDrawables(null, icon, null, null);
            label.setCompoundDrawablePadding(Math.round(2 * density));
            label.setPaddingRelative(label.getPaddingStart(), Math.round(4 * density),
                    label.getPaddingEnd(), Math.round(6 * density));
            // Discard the minimum calculated from the original oversized drawable.
            label.setMinimumHeight(Math.round(72 * density));
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        final int available = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
        final int cell = MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY && available > 0
                ? cellWidth(available) : LayoutParams.WRAP_CONTENT;
        for (int i = 0; i < 4; i++) {
            final var item = getChildAt(i);
            final var params = item.getLayoutParams();
            if (params.width != cell) {
                params.width = cell;
                item.setLayoutParams(params);
            }
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private int cellWidth(int available) {
        // A 56sp icon can exceed both the label and the 72dp minimum. Measure the complete button.
        final int natural = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        int widest = 0, total = 0, firstThree = 0;
        for (int i = 0; i < 4; i++) {
            final TextView item = (TextView) getChildAt(i);
            if (item.getVisibility() == GONE || item.length() == 0) return LayoutParams.WRAP_CONTENT;
            item.measure(natural, natural);
            widest = Math.max(widest, item.getMeasuredWidth());
            total += item.getMeasuredWidth();
            if (i == 2) firstThree = total;
        }
        if (widest <= available / 4) return available / 4;
        // Keep a fitting row of unequal labels. Only override Flow's three-plus-one break.
        if (firstThree <= available && total > available && widest <= available / 2) return available / 2;
        return LayoutParams.WRAP_CONTENT;
    }
}
