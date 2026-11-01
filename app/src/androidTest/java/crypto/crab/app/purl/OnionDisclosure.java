package crypto.crab.app.purl;

import android.app.Activity;
import android.content.DialogInterface;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;

/**
 * The onion Open/Cancel disclosure as the viewer draws it (P-054 cycle 8, both skins): the exact destination alone in its well, the question naming the required Tor
 * route, the complete localized routing/DNS/Safe Browsing warning (E: the note; B: the pinned banner's first sentence plus the rest as secondary text), Open and Cancel.
 * Device tests use it instead of the earlier single message view.
 */
public final class OnionDisclosure {
    private OnionDisclosure() { }

    /** Null when the shown dialog discloses {@code destination} completely and both answers are shown and enabled; otherwise what is missing. */
    public static String problem(Activity activity, AlertDialog dialog, String destination, boolean requireWarning) {
        final TextView url = dialog.findViewById(R.id.onion_destination_url);
        if (url == null || !destination.equals(url.getText().toString())) return "exact destination";
        if (!visible(url)) return "destination not visible";
        if (!shown(dialog.findViewById(R.id.consent_body), activity.getString(R.string.onion_route_confirmation_body))) return "Tor route question";
        final TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (title == null || !title.getText().toString().equals(activity.getString(R.string.onion_route_confirmation_title))) return "title";
        if (requireWarning) {
            final String warning = activity.getString(R.string.tor_network_privacy_limits);
            final TextView note = dialog.findViewById(R.id.onion_note);
            final View banner = dialog.findViewById(R.id.consent_warning);
            final String shown = banner instanceof android.view.ViewGroup group && group.getChildCount() > 1 && group.getChildAt(1) instanceof TextView first
                    ? first.getText() + " " + (note == null ? "" : note.getText()) : note == null ? "" : note.getText().toString();
            if (!warning.equals(shown)) return "complete warning";
        }
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(activity);
        final var open = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        final var cancel = dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
        if (open == null || !open.getText().toString().equals(activity.getString(zorro ? R.string.onion_route_open : R.string.onion_route_open_tor))) return "Open";
        if (cancel == null || !cancel.getText().toString().equals(activity.getString(zorro ? android.R.string.cancel : R.string.onion_route_cancel_close))) return "Cancel";
        if (!open.isShown() || !open.isEnabled() || !cancel.isShown() || !cancel.isEnabled()) return "answers not shown";
        return null;
    }

    private static boolean visible(View view) {
        final var rectangle = new android.graphics.Rect();
        return view.getGlobalVisibleRect(rectangle) && rectangle.width() > 0 && rectangle.height() > 0;
    }

    private static boolean shown(View view, String exact) {
        if (view instanceof TextView text && text.getVisibility() == View.VISIBLE && text.getText().toString().equals(exact)) return true;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) if (shown(group.getChildAt(i), exact)) return true;
        return false;
    }
}
