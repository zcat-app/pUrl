package crypto.crab.app.purl.i2p;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import java.util.function.Consumer;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.web.ViewerPresentation;
import crypto.crab.app.purl.ui.web.ViewerStartChoice;

/**
 * The two confirmation dialogs of the I2P visit screen, composed from the skin's real AlertDialog layout. The message widgets keep
 * their canonical text: Start's {@code android.R.id.message} is exactly the destination, a blank line and the resource notice (as
 * before), Stop's is exactly {@code i2p_visit_stop_shared}. Everything else the design adds (Zorro's kicker with its info icon, the
 * destination label) is its own view beside them, never text inside them. Start, Cancel, the first-identity checkbox and Stop
 * dispatch to the caller's original commands. Presentation only: building a dialog starts, loads and stops nothing.
 */
final class I2pVisitDialogs {
    private I2pVisitDialogs() { }

    /** The Start confirmation and its separate, unchecked first-identity choice. */
    record Start(AlertDialog dialog, CheckBox identity) { }

    static Start start(Activity host, String exactUrl, Consumer<Boolean> confirmed) {
        return start(host, exactUrl, false, (dialog, checked) -> confirmed.accept(checked));
    }

    static Start start(Activity host, String exactUrl, boolean offer,
                       java.util.function.BiConsumer<android.content.DialogInterface, Boolean> confirmed) {
        final boolean zorro = AppearanceActivity.isZorro(host);
        final float density = host.getResources().getDisplayMetrics().density;
        final CheckBox identity = new CheckBox(host);
        identity.setId(R.id.i2p_first_identity_consent);
        identity.setText(offer ? host.getText(R.string.i2p_confirm_identity_label) : identityText(host, zorro));
        identity.setChecked(false);
        identity.setTextSize(15);
        identity.setLineSpacing(0, 1.25f);
        syllables(identity);
        // The box stays aligned with the first line of its sentence, however many lines the sentence takes.
        identity.setGravity(Gravity.TOP | Gravity.START);
        final int gap = Math.round(8 * density);
        identity.setPadding(identity.getPaddingLeft(), gap, identity.getPaddingRight(), gap);
        identity.setMinHeight(Math.round(48 * density));
        identity.setTextColor(host.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        final var content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        final var destination = new TextView(host);
        destination.setId(R.id.i2p_visit_dialog_destination);
        destination.setText(exactUrl);
        destination.setTypeface(Typeface.MONOSPACE);
        destination.setTextSize(14);
        destination.setTextIsSelectable(true);
        destination.setTextColor(host.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        destination.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        if (offer) {
            ViewerStartChoice.destination(content, zorro, destination, R.string.design_route_i2p);
            ViewerStartChoice.opening(content, zorro, R.string.i2p_visit_start_confirm, R.string.load_page);
            final var conditions = ViewerStartChoice.section(content, zorro, R.string.viewer_start_conditions);
            ViewerStartChoice.text(conditions, zorro, R.string.i2p_confirm_resources).setId(R.id.i2p_visit_dialog_notice);
            ViewerStartChoice.text(conditions, zorro, R.string.i2p_confirm_session_end);
            ViewerStartChoice.text(conditions, zorro, host.getString(R.string.i2p_confirm_return,
                    host.getString(R.string.i2p_visit_start_confirm), host.getString(R.string.load_page)));
            final var consent = ViewerStartChoice.section(content, zorro, R.string.i2p_confirm_identity);
            consent.addView(identity, new LinearLayout.LayoutParams(-1, -2));
            ViewerStartChoice.text(consent, zorro, R.string.i2p_confirm_identity_use);
            ViewerStartChoice.text(consent, zorro, R.string.i2p_confirm_identity_limits);
        } else {
            addPlainStart(host, zorro, content, destination, identity, gap, density);
        }
        final var builder = new AlertDialog.Builder(host)
                .setTitle(offer ? R.string.i2p_confirm_title : R.string.i2p_visit_start_title)
                .setView(content)
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> { })
                .setPositiveButton(R.string.i2p_visit_start_confirm, (dialog, which) -> confirmed.accept(dialog, identity.isChecked()));
        if (!zorro) builder.setIcon(tinted(host, R.drawable.b_ic_i2p, R.color.b_primary));
        return new Start(builder.create(), identity);
    }

    private static void addPlainStart(Activity host, boolean zorro, LinearLayout content,
                                      TextView destination, CheckBox identity, int gap, float density) {
        if (zorro) {
            final var label = new TextView(host);
            label.setId(R.id.i2p_visit_dialog_destination_label);
            label.setText(host.getString(R.string.i2p_visit_destination_label, host.getString(R.string.destination_eepsite)));
            label.setTextAppearance(R.style.E_Purl_Text_Small);
            label.setTypeface(label.getTypeface(), Typeface.BOLD);
            label.setTextColor(host.getColor(R.color.e_ink));
            content.addView(label, new LinearLayout.LayoutParams(-1, -2));
        }
        destination.setBackgroundResource(zorro ? R.drawable.e_bg_well : R.drawable.b_bg_round12);
        if (!zorro) destination.setBackgroundTintList(ColorStateList.valueOf(host.getColor(R.color.b_surface_high)));
        final int inset = gap + gap / 2;
        destination.setPadding(inset, inset, inset, inset);
        final var chip = new LinearLayout.LayoutParams(-1, -2);
        chip.topMargin = Math.round((zorro ? 4 : 12) * density);
        content.addView(destination, chip);
        final var notice = new TextView(host);
        notice.setId(R.id.i2p_visit_dialog_notice);
        notice.setText(R.string.i2p_visit_resource_notice);
        notice.setTextSize(15);
        notice.setLineSpacing(0, 1.25f);
        syllables(notice);
        notice.setTextColor(host.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        notice.setPadding(0, Math.round(12 * density), 0, gap);
        // Keep the accepted skin-specific order for ordinary Start.
        content.addView(zorro ? identity : notice, new LinearLayout.LayoutParams(-1, -2));
        content.addView(zorro ? notice : identity, new LinearLayout.LayoutParams(-1, -2));
    }

    static AlertDialog stop(Activity host, Runnable confirmed) {
        final boolean zorro = AppearanceActivity.isZorro(host);
        final var builder = new AlertDialog.Builder(host)
                .setTitle(R.string.i2p_visit_stop_title)
                .setMessage(stopMessage(host, zorro))
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> { })
                .setPositiveButton(R.string.i2p_visit_stop_confirm, (dialog, which) -> confirmed.run());
        if (!zorro) builder.setIcon(tinted(host, R.drawable.b_ic_stop, R.color.b_error));
        return builder.create();
    }

    static void decorateStart(Start start, Activity host, Runnable open) {
        final var dialog = start.dialog();
        decorate(dialog, host, false, open == null);
        if (open != null) ViewerStartChoice.add(dialog, AppearanceActivity.isZorro(host), true, open);
    }

    /** After {@code ScreenCapturePolicy.showDialog}: the shared heading arrangement plus the skin's decision-sheet composition. */
    static void decorate(AlertDialog dialog, Activity host, boolean stop) {
        decorate(dialog, host, stop, true);
    }

    private static void decorate(AlertDialog dialog, Activity host, boolean stop, boolean showKicker) {
        final boolean zorro = AppearanceActivity.isZorro(host);
        final float density = host.getResources().getDisplayMetrics().density;
        ViewerPresentation.adaptDialog(dialog, host);
        if (dialog.findViewById(android.R.id.message) instanceof TextView message) {
            message.setTextSize(15);
            message.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        }
        if (zorro && dialog.findViewById(R.id.topPanel) instanceof LinearLayout top && top.findViewById(R.id.i2p_visit_dialog_kicker) == null) {
            // Zorro's decision title is a left-aligned italic heading under a "Your choice" kicker with its info icon.
            if (dialog.findViewById(R.id.alertTitle) instanceof TextView title) title.setGravity(Gravity.START);
            if (dialog.findViewById(R.id.title_template) instanceof LinearLayout head) head.setGravity(Gravity.START);
            if (showKicker) top.addView(kicker(host, stop ? R.string.i2p_visit_stop_kicker : R.string.i2p_visit_start_kicker), 0);
        }
        final var positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE) instanceof MaterialButton b ? b : null;
        final var negative = dialog.getButton(AlertDialog.BUTTON_NEGATIVE) instanceof MaterialButton b ? b : null;
        if (positive != null) {
            final Drawable icon = host.getDrawable(zorro ? (stop ? R.drawable.e_ic_stop : R.drawable.e_ic_i2p) : (stop ? R.drawable.b_ic_stop : R.drawable.b_ic_play));
            if (icon != null) {
                positive.setIcon(icon.mutate());
                positive.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            }
            if (stop) {
                if (zorro) {
                    // The template's danger action: outlined, danger-coloured; the skin's primary fill is replaced.
                    positive.setBackgroundTintList(ColorStateList.valueOf(host.getColor(R.color.e_surface)));
                    positive.setTextColor(host.getColor(R.color.e_danger_text));
                    positive.setIconTint(ColorStateList.valueOf(host.getColor(R.color.e_danger_text)));
                    positive.setStrokeColor(ColorStateList.valueOf(host.getColor(R.color.e_danger_stroke)));
                    positive.setStrokeWidth(Math.round(2 * density));
                } else {
                    positive.setBackgroundTintList(ColorStateList.valueOf(host.getColor(R.color.b_error)));
                    positive.setTextColor(host.getColor(R.color.b_on_primary));
                    positive.setIconTint(ColorStateList.valueOf(host.getColor(R.color.b_on_primary)));
                }
            }
        }
        if (!zorro && negative != null) {
            // Clear's template Cancel is a plain text action under the filled command, not a second outlined button.
            negative.setStrokeWidth(0);
            negative.setBackgroundTintList(ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
            negative.setTextColor(host.getColor(R.color.b_primary));
        }
        if (zorro && positive != null && negative != null && dialog.findViewById(R.id.buttonPanel) instanceof LinearLayout panel)
            sideBySide(panel, positive, negative, density);
        pinActions(dialog);
        if (dialog.getWindow() != null) {
            final int width = Math.round(Math.min(560, host.getResources().getConfiguration().screenWidthDp - 16) * density);
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    /** The original controls remain fixed below the scrolling title/disclosures/identity choice. */
    private static void pinActions(AlertDialog dialog) {
        if (!(dialog.findViewById(R.id.parentPanel) instanceof LinearLayout panel)
                || !(panel.getParent() instanceof android.widget.ScrollView body)
                || !(body.getParent() instanceof ViewGroup host)
                || !(dialog.findViewById(R.id.buttonPanel) instanceof LinearLayout actions)
                || actions.getParent() != panel) return;
        final var column = new LinearLayout(panel.getContext());
        column.setOrientation(LinearLayout.VERTICAL);
        final int index = host.indexOfChild(body);
        final var params = body.getLayoutParams();
        host.removeView(body); host.addView(column, index, params);
        panel.removeView(actions);
        actions.setPaddingRelative(panel.getPaddingStart(), actions.getPaddingTop(), panel.getPaddingEnd(), panel.getPaddingBottom());
        panel.setPaddingRelative(panel.getPaddingStart(), panel.getPaddingTop(), panel.getPaddingEnd(), 0);
        column.addView(body, new LinearLayout.LayoutParams(-1, -2, 1));
        column.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        body.setVerticalFadingEdgeEnabled(true);
    }

    /**
     * A long localized word (Russian "маршрутизатор" at 200% on 320dp) breaks at a syllable with a hyphen, as the shared dialogs do at
     * large text, never mid-word without one. Normal text keeps the platform's whole words: hyphenation only acts where a word cannot fit.
     */
    private static void syllables(TextView text) {
        text.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
        text.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_FULL);
    }

    private static View kicker(Activity host, int text) {
        final float density = host.getResources().getDisplayMetrics().density;
        final var row = new LinearLayout(host);
        row.setId(R.id.i2p_visit_dialog_kicker);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        final var icon = new ImageView(host);
        icon.setImageResource(R.drawable.e_ic_info);
        icon.setImageTintList(ColorStateList.valueOf(host.getColor(R.color.e_ink)));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon, new LinearLayout.LayoutParams(Math.round(24 * density), Math.round(24 * density)));
        final var label = new TextView(host);
        label.setText(text);
        label.setTextAppearance(R.style.E_Purl_Text_Small);
        label.setTypeface(label.getTypeface(), Typeface.BOLD);
        label.setTextColor(host.getColor(R.color.e_ink_soft));
        label.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        final var params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        params.setMarginStart(Math.round(8 * density));
        row.addView(label, params);
        row.setPadding(0, 0, 0, Math.round(8 * density));
        return row;
    }

    /**
     * Zorro's actions share one row (command first, Cancel after it). They stack full-width only when a label would not fit its half:
     * decided from the real laid-out line counts, once, and never reversed, so ordinary widths keep the template's pair.
     */
    private static void sideBySide(LinearLayout panel, MaterialButton positive, MaterialButton negative, float density) {
        // Decided up front from the text, not from a later layout: each label (with its padding and icon) must fit one line in
        // half of a conservative dialog row (screen width capped at 560dp, less the dialog's margins and padding).
        final var metrics = panel.getResources().getDisplayMetrics();
        final float row = Math.min(metrics.widthPixels, 560 * density) - 96 * density;
        final float half = (row - 8 * density) / 2;
        boolean fits = true;
        for (final MaterialButton button : new MaterialButton[] {positive, negative}) {
            final var paint = new android.graphics.Paint(button.getPaint());
            paint.setTextSize(button.getTextSize());
            final float icon = button.getIcon() == null && button != positive ? 0 : 24 * density + 8 * density;
            fits &= paint.measureText(button.getText().toString()) + icon + button.getPaddingLeft() + button.getPaddingRight() + 16 * density <= half;
        }
        panel.setOrientation(fits ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        for (final MaterialButton button : new MaterialButton[] {positive, negative}) {
            final var params = (LinearLayout.LayoutParams) button.getLayoutParams();
            params.width = fits ? 0 : ViewGroup.LayoutParams.MATCH_PARENT; params.weight = fits ? 1 : 0;
            params.topMargin = !fits && button == negative ? Math.round(8 * density) : 0;
            params.setMarginStart(fits && button == negative ? Math.round(8 * density) : 0);
            button.setLayoutParams(params);
        }
    }

    /**
     * Exactly {@code i2p_visit_stop_shared}. Clear sets its last sentence apart (smaller, secondary colour) with display-only spans
     * over the same characters; Zorro's message is the plain string. Never a prefix, suffix or hidden character.
     */
    static CharSequence stopMessage(Activity host, boolean zorro) {
        final String text = host.getString(R.string.i2p_visit_stop_shared);
        if (zorro) return text;
        final var out = new SpannableStringBuilder(text);
        final int last = text.lastIndexOf(". ") + 2;
        if (last > 2 && last < text.length()) {
            out.setSpan(new RelativeSizeSpan(0.93f), last, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            out.setSpan(new ForegroundColorSpan(host.getColor(R.color.b_on_surface_variant)), last, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return out;
    }

    /** The complete localized consent sentence; Clear sets its first sentence apart in bold (text unchanged). */
    private static CharSequence identityText(Activity host, boolean zorro) {
        final String full = host.getString(R.string.i2p_first_identity_consent);
        final var out = new SpannableStringBuilder(full);
        final int end = full.indexOf(". ");
        if (!zorro && end > 0) out.setSpan(new StyleSpan(Typeface.BOLD), 0, end + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return out;
    }

    private static Drawable tinted(Activity host, int drawable, int color) {
        final Drawable icon = host.getDrawable(drawable);
        if (icon == null) return null;
        final Drawable copy = icon.mutate();
        copy.setTint(host.getColor(color));
        return copy;
    }
}
