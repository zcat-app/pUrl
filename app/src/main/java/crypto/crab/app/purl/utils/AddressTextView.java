package crypto.crab.app.purl.utils;

import android.content.Context;
import android.graphics.Paint;
import android.text.Layout;
import android.text.Selection;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

import java.util.Arrays;

/**
 * A selectable text of server addresses whose display-only break pieces ({@link AddressWrap}) follow the width the view is given: a piece
 * that cannot fit is not offered, so a long legal host wraps by its own characters instead of running past the edge. The text itself is
 * always the canonical string; only spans change, and only when the set of pieces that fit changes (selection is kept otherwise).
 * Text given through {@link #setText} is shown as is.
 */
public final class AddressTextView extends AppCompatTextView {
    private CharSequence address;
    private int[] shown = new int[0];
    private int fitted = Integer.MAX_VALUE;
    private boolean ownText;

    public AddressTextView(@NonNull Context context) { this(context, null); }
    public AddressTextView(@NonNull Context context, @Nullable AttributeSet attributes) { this(context, attributes, android.R.attr.textViewStyle); }
    public AddressTextView(@NonNull Context context, @Nullable AttributeSet attributes, int style) {
        super(context, attributes, style);
        // A hyphen the platform adds at a line end is not part of the address.
        setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
    }

    /** Shows {@code text} (its own styling spans kept) with the break pieces that fit the current width. */
    public void setAddress(@NonNull CharSequence text) {
        address = new SpannableStringBuilder(text);
        shown = null;
        show(fitted);
    }

    @Override public void setText(CharSequence text, BufferType type) {
        if (!ownText) address = null;
        super.setText(text, type);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if (address != null && View.MeasureSpec.getMode(widthSpec) != View.MeasureSpec.UNSPECIFIED) {
            final int available = Math.max(0, View.MeasureSpec.getSize(widthSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight());
            if (available != fitted) show(available);
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private void show(int available) {
        fitted = available;
        final Paint paint = getPaint();
        final int[] pieces = AddressWrap.pieces(address.toString(), available, paint);
        if (shown != null && Arrays.equals(shown, pieces)) return;
        shown = pieces;
        // Same canonical text, different display pieces: the selection (a canonical offset range) is carried over, not reset by setText.
        final CharSequence current = getText();
        final boolean same = current != null && current.toString().contentEquals(address);
        final int from = same ? getSelectionStart() : -1, to = same ? getSelectionEnd() : -1;
        ownText = true;
        try { super.setText(AddressWrap.apply(new SpannableStringBuilder(address), available, paint), BufferType.SPANNABLE); }
        finally { ownText = false; }
        if (from >= 0 && to >= 0 && to <= length() && getText() instanceof Spannable spannable) Selection.setSelection(spannable, from, to);
    }
}
