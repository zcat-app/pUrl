package crypto.crab.app.purl.ui.addressbook;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.ImageViewCompat;

import crypto.crab.app.purl.R;

/**
 * Presentation helpers for {@link BookmarkTransferActivity} only: status tone, count tiles and the preview-row text.
 * They read coordinator snapshots through the Activity and never decide, start or cancel a transfer.
 */
final class BookmarkTransferPresentation {
    private BookmarkTransferPresentation() { }

    enum Tone { INFO, READY, WORKING, DONE, WARN, SLOW, ERROR }

    static final int[] TILE_IDS = {R.id.transfer_tile_0, R.id.transfer_tile_1, R.id.transfer_tile_2, R.id.transfer_tile_3,
            R.id.transfer_tile_4, R.id.transfer_tile_5, R.id.transfer_tile_6, R.id.transfer_tile_7};
    static final int[] COUNT_IDS = {R.id.transfer_count_0, R.id.transfer_count_1, R.id.transfer_count_2, R.id.transfer_count_3,
            R.id.transfer_count_4, R.id.transfer_count_5, R.id.transfer_count_6, R.id.transfer_count_7};
    static final int[] TILE_LABELS = {R.string.transfer_tile_new, R.string.transfer_tile_saved, R.string.transfer_tile_conflict,
            R.string.transfer_tile_duplicate, R.string.transfer_tile_ambiguous, R.string.transfer_tile_invalid,
            R.string.transfer_tile_ignored, R.string.transfer_tile_selected};
    private static final int[] TILE_ROWS = {R.id.transfer_tile_row_0, R.id.transfer_tile_row_1, R.id.transfer_tile_row_2, R.id.transfer_tile_row_3};

    /** Applies the tone to the status banner of the owning skin: icon, surface, text colour and (Zorro) the word label. */
    static void tone(BookmarkTransferActivity activity, Tone tone, boolean zorro) {
        final View status = activity.findViewById(R.id.transfer_status);
        final ImageView icon = activity.findViewById(R.id.transfer_status_icon);
        final TextView info = activity.findViewById(R.id.transfer_info);
        final TextView label = activity.findViewById(R.id.transfer_status_label);
        final int icons, ink, surface, word;
        if (zorro) {
            icons = tone == Tone.DONE || tone == Tone.READY ? R.drawable.e_ic_check : tone == Tone.WORKING ? R.drawable.e_ic_progress
                    : tone == Tone.WARN ? R.drawable.e_ic_warning : tone == Tone.SLOW ? R.drawable.e_ic_wait
                    : tone == Tone.ERROR ? R.drawable.e_ic_block : R.drawable.e_ic_info;
            // Positive tone of the original Imported bubble (kept green) for both a staged-ready export and a completed transfer.
            ink = tone == Tone.DONE || tone == Tone.READY ? R.color.e_kept_text : tone == Tone.ERROR ? R.color.e_label_stop : tone == Tone.WARN || tone == Tone.SLOW ? R.color.e_label_limit : R.color.e_label_tip;
            surface = tone == Tone.ERROR ? R.drawable.e_bg_bubble_banner_stop : tone == Tone.WARN || tone == Tone.SLOW
                    ? R.drawable.e_bg_bubble_banner_limit : R.drawable.e_bg_bubble_banner_tip;
            final int padStart = status.getPaddingStart(), padTop = status.getPaddingTop(), padEnd = status.getPaddingEnd(), padBottom = status.getPaddingBottom();
            status.setBackgroundResource(surface);
            status.setPaddingRelative(padStart, padTop, padEnd, padBottom);
            word = tone == Tone.DONE ? R.string.transfer_label_done : tone == Tone.READY ? R.string.transfer_label_ready : tone == Tone.WORKING ? R.string.transfer_label_working
                    : tone == Tone.WARN || tone == Tone.SLOW ? R.string.transfer_label_notice : tone == Tone.ERROR ? R.string.transfer_label_failed : 0;
            label.setTextColor(activity.getColor(ink));
            label.setText(word == 0 ? "" : activity.getString(word));
            label.setVisibility(word == 0 ? View.GONE : View.VISIBLE);
            icon.setVisibility(word == 0 ? View.GONE : View.VISIBLE);
        } else {
            icons = tone == Tone.DONE ? R.drawable.b_ic_check_circle : tone == Tone.WORKING || tone == Tone.SLOW ? R.drawable.b_ic_hourglass
                    : tone == Tone.WARN ? R.drawable.b_ic_warning : tone == Tone.ERROR ? R.drawable.b_ic_error : R.drawable.b_ic_info;
            ink = tone == Tone.ERROR ? R.color.b_on_error_container : tone == Tone.WARN || tone == Tone.SLOW ? R.color.b_on_warn_container
                    : tone == Tone.WORKING ? R.color.b_on_primary_container : R.color.b_on_bg;
            final int tint = tone == Tone.ERROR ? R.color.b_error_container : tone == Tone.WARN || tone == Tone.SLOW ? R.color.b_warn_container
                    : tone == Tone.WORKING ? R.color.b_primary_container : R.color.b_surface_container;
            status.setBackgroundTintList(ColorStateList.valueOf(activity.getColor(tint)));
        }
        icon.setImageResource(icons);
        ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(activity.getColor(ink)));
        info.setTextColor(activity.getColor(zorro ? R.color.e_on_bubble : ink));
    }

    /**
     * Two tiles per row; when the longest label word of any tile cannot fit half of the grid, every row stacks (one tile per
     * line) so a word is never cut mid-way at large text. Measured from the real paint, repeated when the grid width changes.
     */
    static void arrangeTiles(BookmarkTransferActivity activity) {
        final ViewGroup grid = activity.findViewById(R.id.transfer_tiles);
        if (grid == null) return;
        grid.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft) stackIfNeeded(activity, grid, right - left);
        });
    }

    private static void stackIfNeeded(BookmarkTransferActivity activity, ViewGroup grid, int width) {
        boolean fits = true;
        for (int i = 0; i < TILE_IDS.length; i++) {
            final View tile = grid.findViewById(TILE_IDS[i]);
            if (tile == null) continue;
            final var paint = ((TextView) ((ViewGroup) tile).getChildAt(1)).getPaint();
            final float available = width / 2f - tile.getPaddingStart() - tile.getPaddingEnd() - activity.getResources().getDisplayMetrics().density * 8f;
            for (final String word : activity.getString(TILE_LABELS[i]).split("\\s+")) if (paint.measureText(word) > available) fits = false;
        }
        final int orientation = fits ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL;
        for (final int id : TILE_ROWS) {
            final LinearLayout row = grid.findViewById(id);
            if (row == null || row.getOrientation() == orientation) continue;
            row.setOrientation(orientation);
            for (int c = 0; c < row.getChildCount(); c++) {
                final var params = (LinearLayout.LayoutParams) row.getChildAt(c).getLayoutParams();
                params.width = fits ? 0 : ViewGroup.LayoutParams.MATCH_PARENT;
                params.height = fits ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT;
                params.weight = fits ? 1 : 0;
                params.topMargin = fits || c == 0 ? 0 : (int) (6 * activity.getResources().getDisplayMetrics().density);
                row.getChildAt(c).setLayoutParams(params);
            }
        }
    }

    /** Row detail: the exact legacy text (name, url, topic, description, then the localized time line and the exact-ms line) with typographic emphasis only. */
    static CharSequence detail(String[] fields, int strong, int soft) {
        final var text = new SpannableStringBuilder();
        for (int i = 0; i < fields.length; i++) {
            final int start = text.length();
            text.append(fields[i]);
            final int end = text.length();
            if (i == 0) text.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (i == 0) text.setSpan(new ForegroundColorSpan(strong), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (i == 1) { text.setSpan(new TypefaceSpan("monospace"), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                text.setSpan(new RelativeSizeSpan(0.9f), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                text.setSpan(new ForegroundColorSpan(strong), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE); }
            if (i >= 2) { text.setSpan(new ForegroundColorSpan(soft), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                if (i == 4) {
                    text.setSpan(new RelativeSizeSpan(0.85f), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    // The exact signed milliseconds sit on their own line, a little smaller, so "<number> <unit>" always fits together.
                    final int exact = fields[i].lastIndexOf('\n');
                    if (exact >= 0) text.setSpan(new RelativeSizeSpan(0.85f), start + exact + 1, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                } }
            if (i < fields.length - 1) text.append('\n');
        }
        return text;
    }
}
