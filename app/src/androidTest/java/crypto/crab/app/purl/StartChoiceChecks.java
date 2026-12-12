package crypto.crab.app.purl;

import android.widget.CheckBox;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;

import static org.junit.Assert.*;

/** Shared assertions for the actual I2P and Nym Start confirmations. */
public final class StartChoiceChecks {
    private StartChoiceChecks() { }

    public static void primary(AlertDialog dialog, int label) {
        final var action = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        assertEquals(dialog.getContext().getString(label), action.getText().toString());
        assertTrue(action.isShown());
        final var neutral = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        assertTrue(neutral == null || !neutral.isShown());
    }

    public static void plain(AlertDialog dialog, int label) {
        assertNull(dialog.findViewById(R.id.viewer_connect_only));
        primary(dialog, label);
    }

    public static void advanced(AlertDialog dialog, boolean expanded) {
        final TextView toggle = dialog.findViewById(R.id.viewer_start_details);
        assertEquals(dialog.getContext().getString(R.string.viewer_start_more), toggle.getText().toString());
        assertEquals(dialog.getContext().getString(expanded ? R.string.design_disclosure_expanded
                : R.string.design_disclosure_collapsed), toggle.getStateDescription());
        assertTrue(toggle.isFocusable() && toggle.isClickable());
    }

    public static CheckBox eligible(AlertDialog dialog) {
        primary(dialog, R.string.viewer_connect_and_open);
        advanced(dialog, false);
        final CheckBox choice = dialog.findViewById(R.id.viewer_connect_only);
        assertNotNull(choice);
        assertFalse(choice.isShown());
        assertFalse(choice.isChecked());
        assertFalse(choice.isSaveEnabled());
        return choice;
    }

    public static void selectPlain(AlertDialog dialog, int fallback) {
        if (dialog.findViewById(R.id.viewer_connect_only) == null) {
            plain(dialog, fallback);
            return;
        }
        final var choice = eligible(dialog);
        assertTrue(dialog.findViewById(R.id.viewer_start_details).performClick());
        advanced(dialog, true);
        assertTrue(choice.isShown() && choice.isEnabled());
        choice.performClick();
        assertTrue(choice.isChecked());
        primary(dialog, R.string.viewer_connect_only);
    }
}
