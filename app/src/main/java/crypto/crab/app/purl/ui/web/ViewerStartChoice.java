package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.graphics.text.LineBreaker;
import android.text.Layout;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;

import com.google.android.material.button.MaterialButton;

import crypto.crab.app.purl.R;

/** Structured disclosures and the optional action for the first eligible private Start. */
public final class ViewerStartChoice {
    private ViewerStartChoice() { }

    /** Bind only this dialog. Expanding or choosing an option never confirms it. */
    public static void bind(AlertDialog dialog, boolean zorro, boolean enabled, CheckBox only,
                            java.util.function.Consumer<Boolean> confirm) {
        final View title = dialog.findViewById(R.id.alertTitle);
        if (title != null) title.setAccessibilityHeading(true);
        final var primary = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        final var cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        for (Button button : new Button[] { primary, cancel }) {
            button.setMinHeight(dp(button.getContext(), 48));
            button.setSingleLine(false);
            button.setMaxLines(Integer.MAX_VALUE);
        }
        focusRing(cancel, zorro, false);
        if (only != null) {
            only.setOnCheckedChangeListener((box, checked) ->
                    primary.setText(checked ? R.string.viewer_connect_only : R.string.viewer_connect_and_open));
            primary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        }
        action(primary, zorro, enabled);
        primary.setOnClickListener(view -> {
            if (!dialog.isShowing() || !view.isEnabled()) return;
            confirm.accept(only != null && !only.isChecked());
            dialog.dismiss();
        });
    }

    public static void focusRing(View view, boolean zorro, boolean filled) {
        final var context = view.getContext();
        final var ring = new GradientDrawable();
        ring.setColor(android.graphics.Color.TRANSPARENT);
        ring.setCornerRadius(dp(context, 6));
        ring.setStroke(dp(context, 3), context.getColor(filled
                ? (zorro ? R.color.e_on_primary : R.color.b_on_primary)
                : (zorro ? R.color.e_focus_ring : R.color.b_primary)));
        final var states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, ring);
        view.setForeground(states);
    }

    /** Resolve each fill explicitly. A Material shape may not inherit its button's enabled state. */
    public static void action(Button button, boolean zorro, boolean enabled) {
        final var context = button.getContext();
        button.setEnabled(enabled);
        final int text = enabled ? (zorro ? R.color.e_on_primary : R.color.b_on_primary)
                : (zorro ? R.color.e_ink : R.color.b_on_bg);
        final int fill = enabled ? (zorro ? R.color.e_primary : R.color.b_primary)
                : (zorro ? R.color.e_paper : R.color.b_disabled_container);
        final var ink = ColorStateList.valueOf(context.getColor(text));
        button.setTextColor(ink);
        button.setBackgroundTintList(ColorStateList.valueOf(context.getColor(fill)));
        if (button instanceof MaterialButton material) {
            material.setStrokeWidth(dp(context, !enabled ? (zorro ? 0 : 2) : zorro ? 2 : 0));
            material.setStrokeColor(ColorStateList.valueOf(context.getColor(!enabled ? R.color.b_disabled_outline
                    : zorro ? R.color.e_outline : R.color.b_primary)));
            material.setIconTint(ink);
            material.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            material.setIconResource(enabled ? 0 : (zorro ? R.drawable.e_ic_lock : R.drawable.b_ic_lock));
            if (enabled) focusRing(material, zorro, true);
            else material.setForeground(zorro ? AppCompatResources.getDrawable(context, R.drawable.e_bg_names_disabled_stroke) : null);
        }
    }

    public static LinearLayout destination(LinearLayout parent, boolean zorro, TextView address, @StringRes int route) {
        final var group = section(parent, zorro, R.string.viewer_start_destination_route);
        address.setTextIsSelectable(true);
        address.setMinHeight(dp(parent.getContext(), 48));
        address.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
        focusRing(address, zorro, false);
        address.setTextAppearance(zorro ? R.style.E_Purl_Text_Mono : R.style.B_Text_Mono);
        address.setBackground(null);
        address.setPadding(0, 0, 0, 0);
        address.setTextColor(address.getContext().getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        group.addView(address, new LinearLayout.LayoutParams(-1, -2));
        final var context = parent.getContext();
        text(group, zorro, context.getString(R.string.viewer_start_route_label, context.getString(route)));
        return group;
    }

    public static CheckBox details(LinearLayout group, boolean zorro, CharSequence message,
                                   boolean offer, @StringRes int load) {
        final var context = group.getContext();
        final var toggle = new MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        toggle.setId(R.id.viewer_start_details);
        toggle.setText(R.string.viewer_start_more);
        final int ink = context.getColor(zorro ? R.color.e_ink : R.color.b_on_bg);
        toggle.setTextColor(ink);
        toggle.setIconTint(ColorStateList.valueOf(ink));
        toggle.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_END);
        toggle.setMinHeight(dp(context, 48));
        toggle.setSingleLine(false);
        toggle.setAllCaps(false);
        toggle.setBackgroundTintList(ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
        toggle.setStrokeWidth(0);
        focusRing(toggle, zorro, false);
        group.addView(toggle, new LinearLayout.LayoutParams(-1, -2));
        final var options = new LinearLayout(context);
        options.setOrientation(LinearLayout.VERTICAL);
        options.setVisibility(View.GONE);
        group.addView(options, new LinearLayout.LayoutParams(-1, -2));
        final CheckBox only;
        if (offer) {
            only = new CheckBox(context);
            only.setId(R.id.viewer_connect_only);
            only.setText(R.string.viewer_connect_without_opening);
            only.setTextColor(ink);
            only.setSaveEnabled(false);
            only.setChecked(false);
            only.setMinHeight(dp(context, 48));
            only.setTextSize(16);
            focusRing(only, zorro, false);
            only.setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
            only.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NORMAL);
            options.addView(only, new LinearLayout.LayoutParams(-1, -2));
            text(options, zorro, context.getString(R.string.viewer_connect_only_benefit, context.getString(load)));
        } else only = null;
        text(options, zorro, message);
        disclosure(toggle, zorro, false);
        toggle.setOnClickListener(view -> {
            boolean show = options.getVisibility() != View.VISIBLE;
            options.setVisibility(show ? View.VISIBLE : View.GONE);
            disclosure(toggle, zorro, show);
            if (show) group.post(() -> {
                if (!options.isShown()) return;
                // Reveal the beginning of the disclosure without moving keyboard focus.
                int end = Math.min(options.getBottom(), toggle.getBottom() + dp(context, 112));
                group.requestRectangleOnScreen(new Rect(0, toggle.getTop(), group.getWidth(), end));
            });
        });
        return only;
    }

    private static void disclosure(MaterialButton toggle, boolean zorro, boolean expanded) {
        toggle.setStateDescription(toggle.getContext().getText(expanded
                ? R.string.design_disclosure_expanded : R.string.design_disclosure_collapsed));
        toggle.setIconResource(zorro
                ? (expanded ? R.drawable.e_ic_chevron_up : R.drawable.e_ic_chevron_down)
                : (expanded ? R.drawable.b_ic_chevron_up : R.drawable.b_ic_chevron_down));
    }

    public static LinearLayout section(LinearLayout parent, boolean zorro, @StringRes int label) {
        final var context = parent.getContext();
        final var body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        final var params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(context, 14);
        parent.addView(body, params);
        final var heading = new TextView(context);
        heading.setTextAppearance(zorro ? R.style.E_Purl_Text_Label : R.style.B_Text_Section);
        heading.setText(label);
        heading.setTextColor(context.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        heading.setAccessibilityHeading(true);
        heading.setPadding(0, 0, 0, dp(context, 5));
        body.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        return body;
    }

    public static TextView text(LinearLayout group, boolean zorro, @StringRes int message) {
        return text(group, zorro, group.getContext().getText(message));
    }

    public static TextView text(LinearLayout group, boolean zorro, CharSequence message) {
        final var context = group.getContext();
        final var text = new TextView(context);
        text.setTextAppearance(zorro ? R.style.E_Purl_Text_Small : R.style.B_Text_Secondary);
        text.setText(message);
        text.setTextColor(context.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        text.setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
        text.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NORMAL);
        text.setPadding(0, dp(context, 1), 0, dp(context, 3));
        group.addView(text, new LinearLayout.LayoutParams(-1, -2));
        return text;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
