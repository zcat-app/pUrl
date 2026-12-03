package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.graphics.text.LineBreaker;
import android.icu.text.BreakIterator;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextUtils;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatTextView;

import crypto.crab.app.purl.R;

/** The visible Tor warning lead. Details and the accessibility description own the full warning. */
public final class TorWarningLead extends AppCompatTextView {
    private static final int COMPACT_LINES = 2;
    private static final String ELLIPSIS = "…";

    private final int normalEndPadding;
    private final int normalDrawableGap;
    private CharSequence lead;
    private int loadedStageHeight;
    private boolean compact;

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

    boolean isCompact() { return compact; }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        final int width = MeasureSpec.getSize(widthSpec);
        if (width > 0) {
            final int normalWidth = textWidth(width, normalEndPadding, normalDrawableGap);
            final boolean useCompact = loadedStageHeight > 0 && normalWidth > 0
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
            final CharSequence visible = compact
                    ? compactText(getResources().getString(R.string.tor_network_privacy_compact),
                            Math.max(1, textWidth(width, getPaddingEnd(), getCompoundDrawablePadding())))
                    : lead;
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

    private String compactText(String text, int width) {
        final var fullLayout = layout(text, width, LineBreaker.BREAK_STRATEGY_SIMPLE);
        if (fullLayout.getLineCount() <= COMPACT_LINES) return text;

        final var words = BreakIterator.getLineInstance(getTextLocale());
        words.setText(text);
        // Start at the last break visible in two lines and leave room for the ellipsis.
        final int limit = Math.min(text.length(), fullLayout.getLineEnd(COMPACT_LINES - 1) + 1);
        for (int end = words.preceding(limit); end > 0; end = words.previous()) {
            final String preview = text.substring(0, end).trim() + ELLIPSIS;
            if (layout(preview, width, LineBreaker.BREAK_STRATEGY_SIMPLE).getLineCount() <= COMPACT_LINES) return preview;
        }
        return ELLIPSIS;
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
