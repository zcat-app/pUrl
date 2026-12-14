package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.graphics.text.LineBreaker;
import android.text.Layout;
import android.view.View;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;

import com.google.android.material.button.MaterialButton;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;

/** Structured disclosures and the optional action for the first eligible private Start. */
public final class ViewerStartChoice {
    private final Context context;
    private final Context palette;
    private final boolean zorro;
    private final LinearLayout body;
    private final int ink, accent, line;
    private CheckBox identity, only;
    private LinearLayout options;

    public ViewerStartChoice(Context host, boolean zorro, int title, int destinationId, String url) {
        this.context = host;
        this.zorro = zorro;
        // The viewer's resource configuration can change during WebView startup. Resolve
        // all paints from the owning window's appearance, including later consent changes.
        if (host instanceof AppearanceActivity owner) {
            final var appearance = owner.presentation();
            final var config = new Configuration(host.getResources().getConfiguration());
            config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | (appearance.dark() ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
            palette = new android.view.ContextThemeWrapper(
                    host.getApplicationContext().createConfigurationContext(config), AppearanceActivity.theme(appearance));
        } else {
            palette = host;
        }
        ink = palette.getColor(zorro ? R.color.e_ink : R.color.b_on_bg);
        accent = palette.getColor(zorro ? R.color.e_primary : R.color.b_primary);
        line = palette.getColor(zorro ? R.color.e_outline_soft : R.color.b_outline_variant);
        body = column();
        final boolean large = context.getResources().getConfiguration().fontScale >= 1.5f;
        final int horizontal = d(large ? 14 : 18);
        body.setPadding(horizontal, d(16), horizontal, d(14));
        final var head = new LinearLayout(context);
        head.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(head, -1, -2);
        final var mark = icon(zorro ? R.drawable.e_ic_i2p : R.drawable.b_ic_i2p,
                zorro ? palette.getColor(R.color.e_on_primary) : accent);
        mark.setBackground(shape(zorro ? accent : palette.getColor(R.color.b_primary_container), 0, 0));
        mark.setPadding(d(8), d(8), d(8), d(8));
        if (!large) head.addView(mark, d(44), d(44));
        final var heading = label(head, context.getText(title), 25, true);
        heading.setTextAppearance(zorro ? R.style.E_Purl_Text_Title : R.style.B_Text_Title);
        heading.setTextSize(large ? 21 : 25);
        if (!zorro) heading.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        heading.setTextColor(ink);
        heading.setPaddingRelative(large ? 0 : d(12), 0, 0, 0);
        heading.setAccessibilityHeading(true);
        heading.setId(R.id.alertTitle);
        if (zorro) {
            head.setPadding(0, 0, 0, d(10));
            body.addView(rule(accent), -1, d(2));
        }
        final var address = label(body, url, 14, false);
        address.setId(destinationId);
        address.setTextDirection(View.TEXT_DIRECTION_LTR);
        address.setTypeface(android.graphics.Typeface.MONOSPACE);
        address.setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE);
        address.setTextIsSelectable(true);
        address.setMinHeight(d(48));
        address.setGravity(Gravity.CENTER_VERTICAL);
        outlineAddress(address, palette, zorro);
        final var position = (LinearLayout.LayoutParams) address.getLayoutParams();
        position.topMargin = d(6);
        position.bottomMargin = d(13);
    }

    static void outlineAddress(TextView address, Context palette, boolean zorro) {
        final var config = palette.getResources().getConfiguration();
        final boolean large = config.fontScale >= 1.5f || config.screenWidthDp < 350;
        final var outline = new GradientDrawable();
        outline.setColor(android.graphics.Color.TRANSPARENT);
        outline.setCornerRadius(dp(palette, zorro ? 4 : 12));
        outline.setStroke(dp(palette, 1), palette.getColor(zorro ? R.color.vp_zorro_address_edge : R.color.vp_address_edge));
        address.setBackground(outline);
        final int horizontal = dp(palette, large ? 7 : 10);
        final int vertical = dp(palette, 6);
        address.setPadding(horizontal, vertical, horizontal, vertical);
    }

    private int d(int value) { return dp(context, value); }

    private LinearLayout column() {
        final var layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private View rule(int color) {
        final var view = new View(context);
        view.setBackgroundColor(color);
        return view;
    }

    private ImageView icon(int resource, int color) {
        final var image = new ImageView(context);
        image.setImageResource(resource);
        image.setColorFilter(color);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    private GradientDrawable shape(int color, int stroke, int width) {
        final var surface = new GradientDrawable();
        surface.setColor(color);
        surface.setCornerRadius(d(zorro ? 2 : 16));
        surface.setStroke(d(width), stroke);
        return surface;
    }

    private TextView label(LinearLayout parent, CharSequence value, int size, boolean bold) {
        final var view = new TextView(context);
        view.setText(value);
        view.setTextColor(ink);
        view.setTextSize(size);
        if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        view.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NORMAL);
        view.setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
        view.setLineSpacing(0, 1.09f);
        parent.addView(view, -1, -2);
        return view;
    }

    public LinearLayout card() {
        final var card = column();
        card.setBackground(shape(palette.getColor(zorro ? R.color.e_surface : R.color.b_surface),
                zorro ? palette.getColor(R.color.e_outline) : line, zorro ? 2 : 1));
        card.setPadding(d(14), d(3), d(14), d(3));
        final var params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = d(10);
        body.addView(card, params);
        return card;
    }

    private LinearLayout row(LinearLayout card) {
        if (card.getChildCount() > 0) card.addView(rule(line), -1, d(1));
        final var row = new LinearLayout(context);
        row.setPadding(0, d(14), 0, d(14));
        card.addView(row, -1, -2);
        return row;
    }

    public TextView info(LinearLayout card, int symbol, int title, CharSequence message) {
        final var row = row(card);
        if (context.getResources().getConfiguration().fontScale < 1.5f) {
            row.addView(icon(symbol, ink), d(22), d(22));
        }
        final var copy = column();
        if (row.getChildCount() > 0) copy.setPaddingRelative(d(12), 0, 0, 0);
        row.addView(copy, -1, -2);
        label(copy, context.getText(title), 16, true).setAccessibilityHeading(true);
        final var detail = label(copy, message, 15, false);
        detail.setPadding(0, d(4), 0, 0);
        return detail;
    }

    public View node(LinearLayout card, String summary, int summaryId, int actionId, int description) {
        final var row = row(card);
        row.setId(actionId);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(d(50));
        row.setFocusable(true);
        row.setContentDescription(context.getString(description) + ". " + summary);
        focusRing(row, zorro, false);
        final var text = label(row, summary, 16, true);
        text.setId(summaryId);
        text.setTextColor(accent);
        text.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(icon(zorro ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right, ink), d(22), d(22));
        return row;
    }

    public void identity(boolean required, boolean observed) {
        if (required) {
            identity = option(body, R.id.i2p_first_identity_consent, R.string.i2p_confirm_identity_label,
                    context.getString(R.string.start_store_identity));
        } else if (observed) {
            final var saved = label(body, context.getText(R.string.start_saved_identity), 15, false);
            saved.setCompoundDrawablesRelativeWithIntrinsicBounds(zorro ? R.drawable.e_ic_check : R.drawable.b_ic_check, 0, 0, 0);
            saved.setCompoundDrawableTintList(ColorStateList.valueOf(ink));
            saved.setCompoundDrawablePadding(d(8));
            saved.setPadding(0, 0, 0, d(14));
        }
    }

    private CheckBox option(LinearLayout parent, int id, int title, String detail) {
        final var box = new CheckBox(context);
        box.setId(id);
        box.setSaveEnabled(false);
        box.setGravity(Gravity.TOP | Gravity.START);
        box.setMinHeight(d(48));
        box.setTextSize(id == R.id.viewer_connect_only && context.getResources().getConfiguration().fontScale >= 1.5f
                ? 16 : 18);
        box.setTextColor(ink);
        box.setButtonTintList(ColorStateList.valueOf(accent));
        box.setPaddingRelative(d(8), 0, d(12), 0);
        box.setLineSpacing(0, 1.12f);
        box.setText(title);
        final boolean dark = (palette.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        box.setTextColor(!zorro && id == R.id.i2p_first_identity_consent
                ? palette.getColor(dark ? R.color.b_on_bg : R.color.b_on_surface_variant) : accent);
        box.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 750, false));
        box.setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
        box.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_FULL);
        focusRing(box, zorro, false);
        final var holder = column();
        holder.setPadding(d(10), d(14), d(3), d(3));
        holder.addView(box, -1, -2);
        final var explanation = label(holder, detail, 15, false);
        explanation.setPaddingRelative(box.getCompoundPaddingStart(), 0, d(12), d(14));
        holder.setOnClickListener(v -> box.performClick());
        holder.setFocusable(false);
        holder.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final var params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = d(14);
        parent.addView(holder, params);
        final int fill = zorro ? androidx.core.graphics.ColorUtils.blendARGB(
                palette.getColor(R.color.e_paper), accent, .10f) : palette.getColor(R.color.b_primary_container);
        holder.setBackground(shape(fill, accent, zorro ? 2 : 0));
        return box;
    }

    private void focusRing(View view, boolean zorro, boolean filled) {
        final var context = view.getContext();
        final var ring = new GradientDrawable();
        ring.setColor(android.graphics.Color.TRANSPARENT);
        ring.setCornerRadius(dp(context, 6));
        ring.setStroke(dp(context, 3), palette.getColor(filled
                ? (zorro ? R.color.e_on_primary : R.color.b_on_primary)
                : (zorro ? R.color.e_focus_ring : R.color.b_primary)));
        final var states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, ring);
        view.setForeground(states);
    }

    /** Resolve each fill explicitly. A Material shape may not inherit its button's enabled state. */
    private void action(Button button, boolean zorro, boolean enabled) {
        final var context = button.getContext();
        button.setEnabled(enabled);
        final int text = enabled ? (zorro ? R.color.e_on_primary : R.color.b_on_primary)
                : (zorro ? R.color.e_ink : R.color.b_on_bg);
        final int fill = enabled ? (zorro ? R.color.e_primary : R.color.b_primary)
                : (zorro ? R.color.e_paper : R.color.b_disabled_container);
        final var ink = ColorStateList.valueOf(palette.getColor(text));
        button.setTextColor(ink);
        button.setBackgroundTintList(ColorStateList.valueOf(palette.getColor(fill)));
        if (button instanceof MaterialButton material) {
            material.setStrokeWidth(dp(context, !enabled ? (zorro ? 0 : 2) : zorro ? 2 : 0));
            material.setStrokeColor(ColorStateList.valueOf(palette.getColor(!enabled ? R.color.b_disabled_outline
                    : zorro ? R.color.e_outline : R.color.b_primary)));
            material.setIconTint(ink);
            material.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            material.setIconResource(enabled ? 0 : (zorro ? R.drawable.e_ic_lock : R.drawable.b_ic_lock));
            if (enabled) focusRing(material, zorro, true);
            else material.setForeground(zorro ? AppCompatResources.getDrawable(palette, R.drawable.e_bg_names_disabled_stroke) : null);
        }
    }


    public void i2pDetails(boolean offer) {
        final var panel = details(offer, R.string.load_page);
        group(panel, R.string.i2p_start_limits, R.string.i2p_start_technical, R.string.i2p_start_session);
        if (identity != null) group(panel, R.string.i2p_start_identity, R.string.i2p_confirm_identity_limits);
    }

    public void nymDetails(boolean offer) {
        final var panel = details(offer, R.string.nym_viewer_load);
        group(panel, R.string.nym_start_connection, R.string.nym_start_technical, R.string.nym_start_exit);
    }

    private void group(LinearLayout panel, @StringRes int title, @StringRes int... paragraphs) {
        if (panel.getChildCount() != 0) {
            final var divider = new LinearLayout.LayoutParams(-1, d(1));
            divider.topMargin = d(16);
            divider.bottomMargin = d(13);
            panel.addView(rule(line), divider);
        }
        final var heading = label(panel, context.getText(title), zorro ? 19 : 16, true);
        heading.setAccessibilityHeading(true);
        if (zorro) heading.setTypeface(android.graphics.Typeface.SERIF,
                context.getResources().getConfiguration().fontScale >= 1.5f
                        ? android.graphics.Typeface.BOLD_ITALIC : android.graphics.Typeface.BOLD);
        for (int paragraph : paragraphs) {
            final var text = label(panel, context.getText(paragraph), 15, false);
            text.setPadding(0, d(7), 0, 0);
        }
    }

    private LinearLayout details(boolean offer, @StringRes int load) {
        final var toggle = new MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        toggle.setId(R.id.viewer_start_details);
        toggle.setText(R.string.viewer_start_more);
        toggle.setTextColor(accent);
        toggle.setIconTint(ColorStateList.valueOf(accent));
        toggle.setIconGravity(MaterialButton.ICON_GRAVITY_END);
        toggle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        toggle.setTextSize(16);
        toggle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        toggle.setPaddingRelative(d(5), 0, d(5), 0);
        toggle.setMinHeight(d(48));
        toggle.setSingleLine(false);
        toggle.setAllCaps(false);
        toggle.setBackgroundTintList(ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
        toggle.setStrokeWidth(0);
        focusRing(toggle, zorro, false);
        final var advanced = new LinearLayout(context);
        advanced.setGravity(Gravity.CENTER_VERTICAL);
        advanced.addView(icon(R.drawable.b_ic_filter, accent), d(20), d(20));
        advanced.addView(toggle, new LinearLayout.LayoutParams(0, -2, 1));
        body.addView(advanced, -1, -2);
        options = column();
        options.setVisibility(View.GONE);
        body.addView(options, -1, -2);
        if (offer) only = option(options, R.id.viewer_connect_only, R.string.viewer_connect_without_opening,
                context.getString(R.string.viewer_connect_only_benefit, context.getString(load)));
        final var panel = column();
        final int shadow = zorro ? d(3) : 0;
        final var surface = shape(palette.getColor(zorro ? R.color.e_surface : R.color.b_surface),
                palette.getColor(zorro ? R.color.e_outline : R.color.vp_edge), 1);
        surface.setCornerRadius(d(zorro ? 5 : 18));
        if (zorro) {
            final var offset = shape(line, 0, 0);
            offset.setCornerRadius(d(5));
            final var layers = new LayerDrawable(new android.graphics.drawable.Drawable[]{offset, surface});
            layers.setLayerInset(0, shadow, shadow, 0, 0);
            layers.setLayerInset(1, 0, 0, shadow, shadow);
            panel.setBackground(layers);
        } else panel.setBackground(surface);
        final var config = context.getResources().getConfiguration();
        final int inset = d(config.screenWidthDp < 350 || config.fontScale >= 1.5f ? 12 : 16);
        panel.setPadding(inset, d(15), inset + shadow, d(17) + shadow);
        final var position = new LinearLayout.LayoutParams(-1, -2);
        position.topMargin = d(offer ? 2 : 8); // The checkbox already has a 14 dp bottom margin.
        options.addView(panel, position);
        disclosure(toggle, zorro, false);
        toggle.setOnClickListener(view -> {
            boolean show = options.getVisibility() != View.VISIBLE;
            options.setVisibility(show ? View.VISIBLE : View.GONE);
            disclosure(toggle, zorro, show);
            if (show) body.post(() -> {
                if (!options.isShown()) return;
                // Reveal the beginning of the disclosure without moving keyboard focus.
                int end = Math.min(options.getBottom(), advanced.getBottom() + dp(context, 112));
                body.requestRectangleOnScreen(new Rect(0, advanced.getTop(), body.getWidth(), end));
            });
        });
        return panel;
    }

    private static void disclosure(MaterialButton toggle, boolean zorro, boolean expanded) {
        toggle.setStateDescription(toggle.getContext().getText(expanded
                ? R.string.design_disclosure_expanded : R.string.design_disclosure_collapsed));
        toggle.setIconResource(zorro
                ? (expanded ? R.drawable.e_ic_chevron_up : R.drawable.e_ic_chevron_down)
                : (expanded ? R.drawable.b_ic_chevron_up : R.drawable.b_ic_chevron_down));
    }


    public AlertDialog dialog(int plainAction) {
        return new AlertDialog.Builder(context, zorro ? R.style.E_Dialog_Pinned : R.style.B_Dialog_Pinned)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(only == null ? plainAction : R.string.viewer_connect_and_open, null)
                .create();
    }

    /** Reuse the controller buttons and their IDs in a full-window layout after secure show. */
    public void bind(AlertDialog dialog, boolean enabled, java.util.function.Consumer<Boolean> confirm) {
        final var window = dialog.getWindow();
        final int paper = palette.getColor(zorro ? R.color.e_paper : R.color.b_bg);
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(paper));
        window.setLayout(-1, -1);
        final var pane = new LinearLayout(context) {
            @Override protected void onMeasure(int width, int height) {
                super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(d(600), MeasureSpec.getSize(width)),
                        MeasureSpec.EXACTLY), height);
            }
        };
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setAccessibilityPaneTitle(((TextView) body.findViewById(R.id.alertTitle)).getText());
        final var scroll = new android.widget.ScrollView(context);
        scroll.addView(body);
        pane.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        final var more = new MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        more.setTextColor(accent);
        more.setAllCaps(false);
        more.setFocusable(true);
        more.setSingleLine(false);
        more.setMaxLines(Integer.MAX_VALUE);
        more.setEllipsize(null);
        more.setMinHeight(d(48));
        more.setInsetTop(0);
        more.setInsetBottom(0);
        more.setTextSize(15);
        more.setPadding(d(4), d(3), d(4), d(3));
        more.setIconTint(ColorStateList.valueOf(accent));
        more.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_END);
        more.setCornerRadius(0);
        more.setStrokeWidth(0);
        more.setBackgroundTintList(ColorStateList.valueOf(palette.getColor(zorro ? R.color.e_surface : R.color.b_surface)));
        focusRing(more, zorro, false);
        more.setVisibility(View.GONE);
        pane.addView(more, -1, -2);
        final java.util.function.BooleanSupplier bottom = () ->
                scroll.getScrollY() + scroll.getHeight() >= body.getHeight() - d(4);
        final Runnable update = () -> {
            // Reserve enough room for both the shortcut and a useful reading viewport.
            final int room = scroll.getHeight() + (more.getVisibility() == View.VISIBLE ? more.getHeight() : 0);
            final boolean show = context.getResources().getConfiguration().fontScale >= 1.5f
                    && options.getVisibility() == View.GONE && body.getHeight() > room + d(4)
                    && room >= d(144) && pane.getWidth() >= d(240);
            more.setVisibility(show ? View.VISIBLE : View.GONE);
            if (!show) return;
            final boolean last = bottom.getAsBoolean();
            final int label = last ? R.string.start_back_to_top : R.string.start_more_below;
            if (!android.text.TextUtils.equals(context.getText(label), more.getText())) {
                more.setText(label);
                more.setIconResource(zorro
                        ? (last ? R.drawable.e_ic_chevron_up : R.drawable.e_ic_chevron_down)
                        : (last ? R.drawable.b_ic_chevron_up : R.drawable.b_ic_chevron_down));
            }
        };
        more.setOnClickListener(v -> scroll.scrollTo(0, bottom.getAsBoolean()
                ? 0 : scroll.getScrollY() + Math.round(.8f * scroll.getHeight())));
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> update.run());
        body.addOnLayoutChangeListener((v, l, t, r, b, ll, tt, rr, bb) -> scroll.post(update));
        scroll.addOnLayoutChangeListener((v, l, t, r, b, ll, tt, rr, bb) -> scroll.post(update));
        pane.addView(rule(line), -1, d(1));
        // Even a landscape split window must leave a reachable scrolling disclosure.
        final var dock = new android.widget.ScrollView(context) {
            @Override protected void onMeasure(int width, int height) {
                super.onMeasure(width, MeasureSpec.makeMeasureSpec(
                        MeasureSpec.getSize(height) * 3 / 5, MeasureSpec.AT_MOST));
            }
        };
        pane.addView(dock, -1, -2);
        final var footer = column();
        dock.addView(footer);
        footer.setPadding(d(18), d(8), d(18), d(10));
        final var hint = label(footer, "", 14, false);
        hint.setGravity(Gravity.CENTER);
        hint.setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED);
        hint.setPadding(0, 0, 0, d(6));
        hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        final var primary = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        final var cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        for (var button : new Button[]{ primary, cancel }) {
            ((android.view.ViewGroup) button.getParent()).removeView(button);
            button.setAllCaps(false);
            button.setTextSize(16);
            button.setMinHeight(d(48));
            button.setPaddingRelative(d(8), d(6), d(8), d(6));
            button.setSingleLine(false);
            button.setMaxLines(Integer.MAX_VALUE);
            button.setEllipsize(null);
            button.setGravity(Gravity.CENTER);
            if (button instanceof MaterialButton material) {
                material.setCornerRadius(d(zorro ? 2 : 26));
                material.setInsetTop(0);
                material.setInsetBottom(0);
                material.setIconSize(d(18));
                material.setIconPadding(d(6));
            }
        }
        focusRing(cancel, zorro, false);
        cancel.setTextColor(accent);
        cancel.setBackgroundTintList(ColorStateList.valueOf(paper));
        if (cancel instanceof MaterialButton material) {
            material.setStrokeWidth(d(1));
            material.setStrokeColor(ColorStateList.valueOf(accent));
        }
        final var actions = new LinearLayout(context) {
            private int previousSpace = -1;
            @Override protected void onMeasure(int width, int height) {
                final int space = MeasureSpec.getSize(width) - d(10);
                final int negative = Math.max(space / 3, Math.round(cancel.getPaint().measureText(
                        cancel.getText().toString())) + d(28));
                final int positive = Math.round(primary.getPaint().measureText(primary.getText().toString())) + d(52);
                final boolean stack = negative + positive > space || getResources().getConfiguration().fontScale >= 1.5f;
                if (space != previousSpace || (getOrientation() == VERTICAL) != stack) {
                    previousSpace = space;
                    removeAllViews();
                    setOrientation(stack ? VERTICAL : HORIZONTAL);
                    final var second = new LinearLayout.LayoutParams(stack ? -1 : 0, -2, stack ? 0 : 1);
                    if (stack) second.topMargin = d(8);
                    else second.setMarginStart(d(10));
                    addView(stack ? primary : cancel, stack ? -1 : negative, -2);
                    addView(stack ? cancel : primary, second);
                }
                super.onMeasure(width, height);
            }
        };
        footer.addView(actions, -1, -2);
        final Runnable refresh = () -> {
            final boolean locked = identity != null && !identity.isChecked();
            final boolean separate = only == null || only.isChecked();
            if (only != null) primary.setText(separate ? R.string.viewer_connect_only : R.string.viewer_connect_and_open);
            action(primary, zorro, enabled && !locked);
            hint.setText(locked ? context.getString(R.string.start_check_identity, context.getString(R.string.i2p_confirm_identity_label))
                    : !enabled ? context.getString(R.string.nym_start_unavailable)
                    : context.getString(separate ? R.string.start_open_later : R.string.start_auto_open));
        };
        if (identity != null) identity.setOnCheckedChangeListener((v, checked) -> refresh.run());
        if (only != null) only.setOnCheckedChangeListener((v, checked) -> refresh.run());
        refresh.run();
        primary.setOnClickListener(v -> {
            if (!dialog.isShowing() || !v.isEnabled() || (identity != null && !identity.isChecked())) return;
            confirm.accept(only != null && !only.isChecked());
            dialog.dismiss();
        });
        final var frame = new android.widget.FrameLayout(context);
        frame.setOnApplyWindowInsetsListener((v, insets) -> {
            final var bars = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false);
        frame.addView(pane, new android.widget.FrameLayout.LayoutParams(
                -1, -1, Gravity.CENTER_HORIZONTAL));
        dialog.setContentView(frame);
    }

    public boolean consent() { return identity != null && identity.isChecked(); }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
