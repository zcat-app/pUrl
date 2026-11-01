package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import com.google.android.material.button.MaterialButton;

/**
 * A button whose label keeps every ordinary word whole: when its longest word would be cut beside the icon but fits the button's width
 * without it, the icon moves above the label (the same arrangement the designs use for narrow commands) and returns beside it when the
 * width allows. Presentation only: the label, icon, size class, listeners and 48dp target are the layout's; nothing is read or changed
 * outside this button. A word wider than the whole button cannot be helped and keeps the platform's own break (listed by the host tests).
 */
public final class ViewerWordButton extends MaterialButton {
    private final int homeGravity;

    public ViewerWordButton(Context context, AttributeSet attributes) {
        super(context, attributes);
        homeGravity = getIconGravity();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        final boolean beside = homeGravity == ICON_GRAVITY_START || homeGravity == ICON_GRAVITY_TEXT_START;
        if (getIcon() != null && beside && MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED && getText().length() > 0) {
            final int available = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
            final int word = ViewerWordRow.longestWord(this);
            final boolean stack = word + getIconSize() + getIconPadding() > available && word <= available;
            final int want = stack ? ICON_GRAVITY_TEXT_TOP : homeGravity;
            if (getIconGravity() != want) setIconGravity(want);
        }
        // a label marked for whole words (the B debugger commands, ViewerPresentation.pillCommands) hyphenates only a word wider than its column, decided before it measures
        if (Boolean.TRUE.equals(getTag(crypto.crab.app.purl.R.id.whole_words)) && MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED && getText().length() > 0) {
            final int room = MeasureSpec.getSize(widthSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight();
            final int want = ViewerWordRow.longestWord(this) > room ? android.text.Layout.HYPHENATION_FREQUENCY_NORMAL : android.text.Layout.HYPHENATION_FREQUENCY_NONE;
            if (getHyphenationFrequency() != want) setHyphenationFrequency(want);
        }
        super.onMeasure(widthSpec, heightSpec);
    }
}
