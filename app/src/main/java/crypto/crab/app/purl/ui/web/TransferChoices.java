package crypto.crab.app.purl.ui.web;

import android.view.ContextThemeWrapper;
import android.widget.LinearLayout;

import com.google.android.material.button.MaterialButton;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.DisabledActionStyle;

/** Home owns the sheet and both callbacks. Reuse the Library’s native direction rows and artwork. */
public final class TransferChoices {
    private TransferChoices() { }

    public static void bind(LinearLayout rows) {
        final var context = rows.getContext();
        final boolean zorro = LibraryViews.zorro(context);
        rows.removeAllViews();
        rows.addView(LibraryViews.line(context, context.getText(R.string.live_transfer_intro), 16, false, false));
        add(rows, R.id.library_send_kept, R.string.live_entry_send, R.string.library_send_hint,
                zorro ? R.drawable.e_ic_send : R.drawable.b_ic_send);
        add(rows, R.id.live_receive, R.string.live_entry_receive, R.string.library_receive_hint,
                zorro ? R.drawable.e_ic_download : R.drawable.b_ic_download);
        final var later = new MaterialButton(new ContextThemeWrapper(context,
                zorro ? R.style.E_ThemeOverlay_Btn_Outlined : R.style.B_ThemeOverlay_BtnOutlined));
        later.setId(R.id.live_later);
        later.setText(R.string.live_later);
        later.setAllCaps(false);
        later.setEnabled(false);
        DisabledActionStyle.apply(later, zorro, DisabledActionStyle.Kind.LATER);
        final var params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = Math.round(16 * context.getResources().getDisplayMetrics().density);
        rows.addView(later, params);
        rows.addView(LibraryViews.line(context, context.getText(R.string.live_later_notice), 15, false, false));
    }

    private static void add(LinearLayout rows, int id, int label, int hint, int icon) {
        final var context = rows.getContext();
        final var row = LibraryViews.itemRow(context, icon, false, context.getString(label),
                context.getString(hint), true, () -> {});
        row.setId(id);
        rows.addView(row);
    }
}
