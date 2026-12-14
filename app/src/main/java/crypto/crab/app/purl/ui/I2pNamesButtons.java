package crypto.crab.app.purl.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.view.View;

import com.google.android.material.button.MaterialButton;

import crypto.crab.app.purl.R;

/**
 * Button looks for I2P trusted names and the matching Zorro Visit actions. Every look is expressed through MaterialButton's own tint, stroke, text and icon
 * properties and (Zorro's dashed disabled boundary) the view foreground; {@code setBackground*} is never called, so MaterialButton keeps
 * managing its background and an enabled button always paints its own style colours. The enabled flag, id and click listener stay with
 * the Activity (which calls these after every {@code setEnabled}); this is appearance only.
 */
final class I2pNamesButtons {
    private I2pNamesButtons() { }

    /** The look the layout's style gave the button, captured once before any state is painted. */
    private static final class Look {
        final ColorStateList background, stroke, text, iconTint; final int strokeWidth; final Drawable icon;
        Look(MaterialButton b) {
            // The fill is captured for the ENABLED state as a plain colour: MaterialButton's inner shape drawable is not handed the view's
            // enabled flag (its state stays empty), so a state list would resolve to its "disabled" branch even for an enabled button.
            final ColorStateList tint = b.getBackgroundTintList();
            background = tint == null ? null : ColorStateList.valueOf(tint.getColorForState(new int[] {android.R.attr.state_enabled}, tint.getDefaultColor())); stroke = b.getStrokeColor(); text = b.getTextColors(); iconTint = b.getIconTint();
            strokeWidth = b.getStrokeWidth(); icon = b.getIcon();
        }
    }

    static void remember(View view) {
        if (view instanceof MaterialButton button && button.getTag(R.id.i2p_names_button_look) == null) button.setTag(R.id.i2p_names_button_look, new Look(button));
    }
    private static Look look(MaterialButton button) { remember(button); return (Look) button.getTag(R.id.i2p_names_button_look); }

    private static void paint(MaterialButton b, ColorStateList background, ColorStateList stroke, int strokeWidth, ColorStateList text, Drawable icon, boolean dashed) {
        b.setBackgroundTintList(background); b.setStrokeColor(stroke); b.setStrokeWidth(strokeWidth);
        b.setTextColor(text); b.setIconTint(text); b.setIcon(icon);
        b.setForeground(dashed ? b.getContext().getDrawable(R.drawable.e_bg_names_disabled_stroke) : null);
    }

    /** The button's own style look when enabled; the skin's disabled look (own tokens plus a reason glyph) when not. */
    static void state(View view, boolean zorro, boolean enabled, DisabledActionStyle.Kind reason) {
        if (!(view instanceof MaterialButton button)) return;
        final Look original = look(button);
        if (enabled) { paint(button, original.background, original.stroke, original.strokeWidth, original.text, original.icon, false); return; }
        disabled(button, zorro, reason, original);
    }

    private static void disabled(MaterialButton button, boolean zorro, DisabledActionStyle.Kind reason, Look original) {
        final Context context = button.getContext();
        final int glyph = zorro
                ? (reason == DisabledActionStyle.Kind.LATER ? R.drawable.e_ic_wait : reason == DisabledActionStyle.Kind.DONE ? R.drawable.e_ic_check : R.drawable.e_ic_lock)
                : (reason == DisabledActionStyle.Kind.LATER ? R.drawable.b_ic_hourglass : reason == DisabledActionStyle.Kind.DONE ? R.drawable.b_ic_check : R.drawable.b_ic_lock);
        if (zorro) paint(button, ColorStateList.valueOf(context.getColor(R.color.e_paper)), null, 0,
                ColorStateList.valueOf(context.getColor(R.color.e_disabled_text)), context.getDrawable(glyph), true);
        else paint(button, ColorStateList.valueOf(context.getColor(R.color.b_disabled_container)), ColorStateList.valueOf(context.getColor(R.color.b_disabled_outline)),
                Math.round(2 * context.getResources().getDisplayMetrics().density), ColorStateList.valueOf(context.getColor(R.color.b_on_disabled)), context.getDrawable(glyph), false);
    }

    /**
     * The accept command: Clear filled primary (filled error for Delete), Zorro filled ink (outlined error for Delete). Disabled
     * (waiting to be read, or the owner is working) uses the same disabled look as every other command, never the commit look.
     */
    static void accept(MaterialButton button, boolean zorro, boolean enabled, boolean delete, DisabledActionStyle.Kind reason) {
        final Look original = look(button); final Context context = button.getContext();
        if (!enabled) { disabled(button, zorro, reason, original); return; }
        // Enabled confirmation/cancel actions share text-only presentation; disabled status glyphs retain their meaning.
        final Drawable icon = original.icon;
        if (!delete) { paint(button, original.background, original.stroke, original.strokeWidth, original.text, icon, false); return; }
        if (zorro) paint(button, ColorStateList.valueOf(context.getColor(R.color.e_surface)), context.getColorStateList(R.color.e_btn_stroke_danger), original.strokeWidth,
                ColorStateList.valueOf(context.getColor(R.color.e_danger_text)), icon, false);
        else paint(button, ColorStateList.valueOf(context.getColor(R.color.b_error)), original.stroke, original.strokeWidth,
                ColorStateList.valueOf(context.getColor(R.color.b_on_error)), icon, false);
    }
}
