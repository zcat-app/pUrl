package crypto.crab.app.purl.ui;

import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.view.View;

import com.google.android.material.button.MaterialButton;

import crypto.crab.app.purl.R;

/**
 * The skins' disabled-action look for a control that already shows its own reason (B {@code Btn.Disabled}: own tokens, a 2dp
 * boundary and a state icon; E: dashed outline and a state glyph). Appearance only: the enabled flag, id and click listener stay
 * with the owner, which calls {@link #apply} after every {@code setEnabled}. Enabled restores the exact original look, so a state
 * that turns on later (Raw page ready, Links index ready) never keeps a stale disabled paint.
 */
public final class DisabledActionStyle {
    /** The one glyph per meaning of the E design: hourglass turns on later, lock is not available here, check is already done. */
    public enum Kind { LATER, UNAVAILABLE, DONE }

    private DisabledActionStyle() { }

    /**
     * MaterialButton does not hand its inner shape drawable the view's enabled flag, so a state list restored through
     * {@code setBackgroundTintList} resolves its "disabled" branch even for an enabled button (a grey Start/Load after a wait).
     * The enabled fill is therefore captured and restored as the plain colour the style gives an enabled button.
     */
    private static ColorStateList enabledFill(ColorStateList tint) {
        return tint == null ? null : ColorStateList.valueOf(
                tint.getColorForState(new int[] {android.R.attr.state_enabled}, tint.getDefaultColor()));
    }

    public static void apply(View view, boolean zorro, Kind kind) {
        if (!(view instanceof MaterialButton button)) return;
        // Start (also Refresh/Add) and Load share the I2P names button styles. Replacing
        // their background permanently detaches MaterialButton's shape management.
        // Keep the fill on that shape and draw the disabled dashes in the foreground.
        if (zorro && (button.getId() == R.id.i2p_visit_start || button.getId() == R.id.i2p_visit_load)) {
            I2pNamesButtons.state(button, true, button.isEnabled(), kind);
            return;
        }
        if (button.getTag(R.id.disabled_action_original) == null) button.setTag(R.id.disabled_action_original, new Object[] {
                button.getBackground(), button.getStrokeWidth(), button.getIcon(), enabledFill(button.getBackgroundTintList()),
                button.getTextColors(), button.getStrokeColor(), button.getIconTint()});
        final Object[] original = (Object[]) button.getTag(R.id.disabled_action_original);
        final var context = button.getContext();
        if (button.isEnabled()) {
            button.setBackground((Drawable) original[0]);
            button.setBackgroundTintList((ColorStateList) original[3]);
            button.setStrokeWidth((int) original[1]);
            button.setStrokeColor((ColorStateList) original[5]);
            button.setIcon((Drawable) original[2]);
            button.setIconTint((ColorStateList) original[6]);
            button.setTextColor((ColorStateList) original[4]);
            return;
        }
        final int icon = zorro
                ? (kind == Kind.LATER ? R.drawable.e_ic_wait : kind == Kind.DONE ? R.drawable.e_ic_check : R.drawable.e_ic_lock)
                : (kind == Kind.LATER ? R.drawable.b_ic_hourglass : kind == Kind.DONE ? R.drawable.b_ic_check : R.drawable.b_ic_lock);
        if (zorro) {
            final int text = context.getColor(R.color.e_disabled_text);
            button.setBackgroundTintList(null);
            button.setBackgroundResource(R.drawable.e_bg_button_disabled);
            button.setStrokeWidth(0);
            button.setTextColor(text);
            button.setIconTint(ColorStateList.valueOf(text));
        } else {
            final int text = context.getColor(R.color.b_on_disabled);
            button.setBackgroundTintList(ColorStateList.valueOf(context.getColor(R.color.b_disabled_container)));
            button.setStrokeColor(ColorStateList.valueOf(context.getColor(R.color.b_disabled_outline)));
            button.setStrokeWidth(Math.round(2 * context.getResources().getDisplayMetrics().density));
            button.setTextColor(text);
            button.setIconTint(ColorStateList.valueOf(text));
        }
        button.setIcon(context.getDrawable(icon));
    }
}
