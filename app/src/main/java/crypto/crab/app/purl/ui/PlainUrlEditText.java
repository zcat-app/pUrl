package crypto.crab.app.purl.ui;

import android.content.Context;
import android.text.Layout;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.VisibleForTesting;
import androidx.appcompat.widget.AppCompatEditText;

/**
 * Clear's editable URL fields: the ordinary field (plain string, normal Android wrapping, as the B design keeps editable fields) plus a guard that only avoids work for a view that
 * shows nothing; no behaviour of the field changes.
 * <p>
 * The platform's pre-draw hook builds a layout for a view that has none, and for a hidden, never-measured field (width 0) that layout is the text at a width of zero, one
 * character per line: a long link then costs seconds of line breaking for a view that shows nothing. Such a field is left alone until its first measure; a zero-width probe from a
 * parent is answered with one line (see {@link UrlBreaks#zeroWidthProbe}).
 * <p>
 * The field is no longer asked for its size at several widths per pass: the Cleaning columns are measured once at their final width (see {@link ColumnLayout}, and the
 * non-baseline-aligned rows around them), so no record of earlier answers is kept.
 */
public final class PlainUrlEditText extends AppCompatEditText {
    private Layout lastLayout;
    private int layoutBuilds;

    public PlainUrlEditText(Context context) { super(context); }
    public PlainUrlEditText(Context context, AttributeSet attrs) { super(context, attrs); }
    public PlainUrlEditText(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

    /** How many different layouts this field has had at its measure and layout points (a count for tests: a long link must be laid out once, at its real width). */
    @VisibleForTesting int layoutBuilds() { return layoutBuilds; }

    private void noteLayout() {
        final Layout layout = getLayout();
        if (layout != null && layout != lastLayout) { lastLayout = layout; layoutBuilds++; }
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (UrlBreaks.zeroWidthProbe(this, widthMeasureSpec)) { setMeasuredDimension(View.MeasureSpec.getSize(widthMeasureSpec), UrlBreaks.probeHeight(this, heightMeasureSpec)); return; }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        noteLayout();
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        noteLayout();
    }

    @Override public boolean onPreDraw() {
        if (getLayout() == null && getWidth() <= 0) return true;
        return super.onPreDraw();
    }
}
