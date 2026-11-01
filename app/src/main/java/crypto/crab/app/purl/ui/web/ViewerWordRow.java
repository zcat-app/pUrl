package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * A horizontal row whose text keeps every ordinary word whole: when its longest word would be cut beside the row's other children but
 * fits on a line of its own, the row stacks (the others move above or below, the icon/count hierarchy and every target are kept) and
 * returns to a row when the width allows. Presentation only: it measures with the views' own paints and never reads or changes state.
 * A word wider than the whole row (a very long unbreakable token) cannot be helped by stacking; it keeps the row and the platform's
 * own break, and the host tests list such cases instead of hiding them.
 */
public final class ViewerWordRow extends LinearLayout {
    private final int rowOrientation;
    private boolean stacked;

    public ViewerWordRow(Context context) { this(context, null); }

    public ViewerWordRow(Context context, AttributeSet attributes) {
        super(context, attributes);
        rowOrientation = getOrientation();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if (rowOrientation == HORIZONTAL && MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED) {
            final boolean wantStack = needsStack(MeasureSpec.getSize(widthSpec));
            if (wantStack != stacked) {
                stacked = wantStack;
                setOrientation(stacked ? VERTICAL : HORIZONTAL);
                for (int i = 0; i < getChildCount(); i++) {
                    final View child = getChildAt(i);
                    final var params = (LayoutParams) child.getLayoutParams();
                    if (params.weight > 0 && params.width == (stacked ? 0 : ViewGroup.LayoutParams.MATCH_PARENT)) {
                        params.width = stacked ? ViewGroup.LayoutParams.MATCH_PARENT : 0;
                        child.setLayoutParams(params);
                    }
                }
            }
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    /** True when some word of a child's text is wider than the room beside the other visible children but fits the whole row. */
    private boolean needsStack(int rowWidth) {
        final int inner = rowWidth - getPaddingLeft() - getPaddingRight();
        int visible = 0;
        for (int i = 0; i < getChildCount(); i++) if (getChildAt(i).getVisibility() != GONE) visible++;
        if (visible < 2) return false;
        for (int i = 0; i < getChildCount(); i++) {
            final View child = getChildAt(i);
            if (child.getVisibility() == GONE || !(child instanceof TextView text) || text.getText().length() == 0) continue;
            final int word = longestWord(text);
            if (word <= 0) continue;
            int others = 0;
            for (int j = 0; j < getChildCount(); j++) {
                final View other = getChildAt(j);
                if (j == i || other.getVisibility() == GONE) continue;
                final var params = (LayoutParams) other.getLayoutParams();
                other.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                others += other.getMeasuredWidth() + params.getMarginStart() + params.getMarginEnd();
            }
            final var own = (LayoutParams) child.getLayoutParams();
            final int chrome = text.getCompoundPaddingLeft() + text.getCompoundPaddingRight() + own.getMarginStart() + own.getMarginEnd();
            if (word + chrome > inner - others && word + chrome <= inner) return true;
        }
        return false;
    }

    /** Width of the widest whitespace-separated word of the view's text, in its own paint (no hyphen is assumed). */
    static int longestWord(TextView text) {
        final TextPaint paint = text.getPaint();
        final String value = text.getText().toString();
        float widest = 0;
        int start = 0;
        for (int i = 0; i <= value.length(); i++) {
            if (i == value.length() || Character.isWhitespace(value.charAt(i))) {
                if (i > start) widest = Math.max(widest, paint.measureText(value, start, i));
                start = i + 1;
            }
        }
        return (int) Math.ceil(widest);
    }
}
