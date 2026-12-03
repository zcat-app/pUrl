package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.graphics.text.LineBreaker;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextUtils;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatTextView;

import crypto.crab.app.purl.R;

/** The visible Tor warning lead. Details and the accessibility description own the full warning. */
public final class TorWarningLead extends AppCompatTextView {
    private static final int COMPACT_LINES = ViewerWarningRow.LINE_COUNT;

    private final int normalEndPadding;
    private final int normalDrawableGap;
    private CharSequence lead;
    private int loadedStageHeight;
    private boolean compact, fixedPreview;

    public TorWarningLead(Context context, AttributeSet attrs) {
        super(context, attrs);
        normalEndPadding = getPaddingEnd();
        normalDrawableGap = getCompoundDrawablePadding();
        lead = getText();
    }

    void setLead(CharSequence text) {
        if (TextUtils.equals(lead, text)) return;
        lead = text;
        if (compact) requestLayout();
        else setText(text);
    }

    void setLoadedStageHeight(int height) {
        if (loadedStageHeight == height) return;
        loadedStageHeight = height;
        requestLayout();
    }

    void setFixedPreview(boolean value) {
        if (fixedPreview == value) return;
        fixedPreview = value;
        setMinLines(value ? COMPACT_LINES : 0);
        requestLayout();
    }

    boolean isCompact() { return compact; }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        final int width = MeasureSpec.getSize(widthSpec);
        if (width > 0) {
            final int normalWidth = textWidth(width, normalEndPadding, normalDrawableGap);
            final boolean useCompact = fixedPreview || loadedStageHeight > 0 && normalWidth > 0
                    && layout(lead, normalWidth, LineBreaker.BREAK_STRATEGY_HIGH_QUALITY).getHeight()
                    + getPaddingTop() + getPaddingBottom() > loadedStageHeight / 2;
            if (compact != useCompact) {
                compact = useCompact;
                setMaxLines(compact ? COMPACT_LINES : Integer.MAX_VALUE);
                setPaddingRelative(getPaddingStart(), getPaddingTop(), compact ? dp(4) : normalEndPadding,
                        getPaddingBottom());
                setCompoundDrawablePadding(compact ? dp(6) : normalDrawableGap);
                setBreakStrategy(compact ? LineBreaker.BREAK_STRATEGY_SIMPLE : LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
                setHyphenationFrequency(compact ? Layout.HYPHENATION_FREQUENCY_NONE : Layout.HYPHENATION_FREQUENCY_NORMAL);
            }
            final int compactWidth = Math.max(1, textWidth(width, getPaddingEnd(), getCompoundDrawablePadding()));
            CharSequence visible = lead;
            if (compact && layout(lead, compactWidth, LineBreaker.BREAK_STRATEGY_SIMPLE).getLineCount() > COMPACT_LINES) {
                visible = ViewerWarningRow.twoLineText(this, getResources().getText(R.string.tor_network_privacy_compact), compactWidth);
            }
            if (!TextUtils.equals(getText(), visible)) setText(visible);
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private int textWidth(int width, int endPadding, int drawableGap) {
        final var drawables = getCompoundDrawablesRelative();
        int remaining = width - getPaddingStart() - endPadding;
        if (drawables[0] != null) remaining -= drawables[0].getBounds().width() + drawableGap;
        if (drawables[2] != null) remaining -= drawables[2].getBounds().width() + drawableGap;
        return remaining;
    }

    private StaticLayout layout(CharSequence text, int width, int breakStrategy) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), getPaint(), width)
                .setTextDirection(getTextDirectionHeuristic())
                .setIncludePad(getIncludeFontPadding())
                .setLineSpacing(getLineSpacingExtra(), getLineSpacingMultiplier())
                .setBreakStrategy(breakStrategy)
                .setHyphenationFrequency(breakStrategy == LineBreaker.BREAK_STRATEGY_SIMPLE
                        ? Layout.HYPHENATION_FREQUENCY_NONE : Layout.HYPHENATION_FREQUENCY_NORMAL)
                .build();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
