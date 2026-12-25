package crypto.crab.app.purl.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.content.res.AppCompatResources;

import crypto.crab.app.purl.R;

/** Failed operations retain one announcement owner, with a localized lead above the explanation. */
public final class OperationFailure {
    private OperationFailure() {}

    public static void surface(Context palette, boolean zorro, View card, TextView message) {
        card.setBackground(AppCompatResources.getDrawable(palette, zorro ? R.drawable.e_bg_bubble_banner_stop : R.drawable.b_bg_round12));
        if (!zorro) card.setBackgroundTintList(palette.getColorStateList(R.color.b_error_container));
        message.setTextColor(palette.getColor(zorro ? R.color.e_on_bubble : R.color.b_on_error_container));
    }

    public static int accent(Context palette, boolean zorro) {
        return palette.getColor(zorro ? R.color.e_danger_text : R.color.b_on_error_container);
    }

    public static SpannableString copy(Context palette, boolean zorro, String text) {
        final var copy = new SpannableString(text);
        final int end = text.indexOf('\n');
        if (end > 0) {
            if (zorro) copy.setSpan(new TypefaceSpan("serif"), 0, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            copy.setSpan(new StyleSpan(zorro ? Typeface.BOLD_ITALIC : Typeface.BOLD), 0, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            copy.setSpan(new ForegroundColorSpan(accent(palette, zorro)), 0, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return copy;
    }
}
