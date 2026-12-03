package crypto.crab.app.purl.ui.web;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import android.content.Context;
import android.graphics.text.LineBreaker;
import android.icu.text.BreakIterator;
import android.text.Layout;
import android.text.StaticLayout;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A horizontal strip of equal-height, two-line notice previews. */
final class ViewerWarningRow extends HorizontalScrollView {
    static final int LINE_COUNT = 2;
    private static final int TEXT_SIZE_SP = 13;
    private static final float LINE_SPACING = 1.1f;
    private final LinearLayout row;
    private final TextView heightSample;
    private final int inset, gap, peek;
    private boolean showFirst;

    ViewerWarningRow(Context context) {
        super(context);
        inset = dp(16);
        gap = dp(8);
        peek = dp(32);
        setHorizontalScrollBarEnabled(true);
        setScrollbarFadingEnabled(false);
        setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        row = new LinearLayout(context);
        row.setGravity(Gravity.TOP);
        row.setPaddingRelative(inset, dp(6), inset, dp(6));
        super.addView(row, new LayoutParams(WRAP_CONTENT, WRAP_CONTENT));
        heightSample = new TextView(context);
        fitPreview(heightSample);
        heightSample.setPadding(0, dp(8), 0, dp(8));
    }

    static void fitPreview(TextView preview) {
        preview.setTextSize(TEXT_SIZE_SP);
        preview.setLineSpacing(0, LINE_SPACING);
        preview.setLines(LINE_COUNT);
        preview.setGravity(Gravity.CENTER_VERTICAL);
    }

    static CharSequence twoLineText(TextView label, CharSequence text, int width) {
        final var fullLayout = previewLayout(label, text, width);
        if (fullLayout.getLineCount() <= LINE_COUNT) return text;
        final String plain = text.toString();
        final var words = BreakIterator.getLineInstance(label.getTextLocale());
        words.setText(plain);
        final int limit = Math.min(plain.length(), fullLayout.getLineEnd(LINE_COUNT - 1) + 1);
        for (int end = words.preceding(limit); end > 0; end = words.previous()) {
            final String preview = plain.substring(0, end).trim() + "…";
            if (previewLayout(label, preview, width).getLineCount() <= LINE_COUNT) return preview;
        }
        return "…";
    }

    private static StaticLayout previewLayout(TextView label, CharSequence text, int width) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), label.getPaint(), width)
                .setTextDirection(label.getTextDirectionHeuristic())
                .setIncludePad(label.getIncludeFontPadding())
                .setLineSpacing(label.getLineSpacingExtra(), label.getLineSpacingMultiplier())
                .setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
                .build();
    }

    void addNotice(View notice, View preview, int position) {
        final var card = new FrameLayout(getContext());
        card.addView(notice, notice == preview ? new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                : new FrameLayout.LayoutParams(0, 0));
        if (notice != preview) card.addView(preview, new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT));
        row.addView(card, position, new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT));
    }

    void removeNotice(View notice) {
        final var card = (FrameLayout) notice.getParent();
        card.removeAllViews();
        row.removeView(card);
    }

    void showFirst() {
        showFirst = true;
        requestLayout();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int visible = 0;
        for (int i = 0; i < row.getChildCount(); i++) {
            final var card = (FrameLayout) row.getChildAt(i);
            if (card.getChildAt(0).getVisibility() == VISIBLE) visible++;
        }
        final int width = MeasureSpec.getSize(widthSpec);
        final int reveal = visible > 1 ? gap + peek : inset;
        final int cardWidth = Math.max(1, width - inset - reveal);
        final int padding = row.getPaddingTop() + row.getPaddingBottom();
        final int sampleWidth = MeasureSpec.makeMeasureSpec(cardWidth, MeasureSpec.EXACTLY);
        heightSample.measure(sampleWidth, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        final int cardHeight = Math.max(dp(48), heightSample.getMeasuredHeight());
        final boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        boolean first = true;
        for (int i = 0; i < row.getChildCount(); i++) {
            final var card = (FrameLayout) row.getChildAt(i);
            final boolean shown = card.getChildAt(0).getVisibility() == VISIBLE;
            final var layout = (LinearLayout.LayoutParams) card.getLayoutParams();
            // Measure empty slots too, so a newly visible notice can request layout through its parent.
            layout.width = shown ? cardWidth : 0;
            layout.height = shown ? cardHeight : 0;
            card.setImportantForAccessibility(shown ? IMPORTANT_FOR_ACCESSIBILITY_AUTO
                    : IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            final int leadingGap = shown && !first ? gap : 0;
            layout.leftMargin = rtl ? 0 : leadingGap;
            layout.rightMargin = rtl ? leadingGap : 0;
            if (shown) first = false;
        }
        final int desired = cardHeight + padding;
        final int offered = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED
                ? desired : MeasureSpec.getSize(heightSpec);
        final int height = visible == 0 ? 0 : Math.min(desired, offered);
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (showFirst) {
            showFirst = false;
            scrollTo(getLayoutDirection() == LAYOUT_DIRECTION_RTL ? row.getWidth() : 0, 0);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
