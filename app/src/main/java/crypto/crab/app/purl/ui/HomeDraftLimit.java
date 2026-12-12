package crypto.crab.app.purl.ui;

import android.content.Context;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.Toast;

import java.util.Locale;

import crypto.crab.app.purl.R;

/** Share whole-edit URL admission across Home, Visit and Saved. */
public final class HomeDraftLimit {
    static final int MAX_UNITS = 65_536;
    private static final int WRAP_UNITS = 4096;

    private HomeDraftLimit() { }

    /** Replace the platform single-line filter before any draft is populated. */
    public static void install(EditText field) {
        final InputFilter filter = (source, start, end, dest, dstart, dend) -> {
            // Deletion must remain possible even in a legacy record above the typing limit.
            if (start == end || end - start <= MAX_UNITS - (dest.length() - (dend - dstart))) return null;
            // setText (including accessibility replacement) filters against an empty destination.
            if (dest != field.getText() && start == 0 && end == source.length()
                    && field.getText().toString().contentEquals(source)) return null;
            showRefusal(field.getContext());
            return dest == field.getText() ? dest.subSequence(dstart, dend) : field.getText().toString();
        };
        field.setFilters(new InputFilter[]{filter});
        // A wrapped editor breaks the entire paragraph even when only a few lines are visible.
        // Observe the filtered replacement, including initial setText and restored bookmarks.
        field.setHorizontallyScrolling(field.length() > WRAP_UNITS);
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {
                field.setHorizontallyScrolling(text.length() - count + after > WRAP_UNITS);
            }

            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable text) { }
        });
    }

    /** Existing identities and restored drafts are data, even above the interactive limit. */
    public static void loadBookmark(EditText field, String exact) {
        final var filters = field.getFilters();
        field.setFilters(new InputFilter[0]);
        try {
            field.setText(exact);
        } finally {
            field.setFilters(filters);
        }
    }

    static void showRefusal(Context context) {
        final var limit = String.format(Locale.getDefault(), "%,d", MAX_UNITS);
        Toast.makeText(context, context.getString(R.string.home_too_long, limit), Toast.LENGTH_LONG).show();
    }
}
