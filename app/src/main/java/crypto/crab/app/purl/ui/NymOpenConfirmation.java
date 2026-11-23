package crypto.crab.app.purl.ui;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BulletSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.view.ViewCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;

import java.util.function.BooleanSupplier;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.nym.NymVisitActivity;
import crypto.crab.app.purl.ui.web.ViewerPresentation;
import crypto.crab.app.purl.utils.NymDestinationPolicy;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

/** An explicit Nym opening decision owned by the visible Visit or Cleaning screen. */
final class NymOpenConfirmation {
    private final Activity activity;
    private AlertDialog decision;

    NymOpenConfirmation(Activity activity) {
        this.activity = activity;
    }

    void open(String address, boolean zorro, BooleanSupplier stillSelected) {
        if (decision != null || !stillSelected.getAsBoolean()) return;
        if (NymDestinationPolicy.permitsUrl(address)) {
            activity.startActivity(RequestUtils.nymViewerIntent(activity, address));
            return;
        }
        final var link = NymDestinationPolicy.credentialLink(address);
        if (link == null) return;

        final int style = zorro ? R.style.E_Dialog_Pinned : R.style.B_Dialog_Pinned;
        final var dialog = new AlertDialog.Builder(activity, style)
                .setTitle(R.string.nym_sign_in_title)
                .setMessage(warning(link))
                .setPositiveButton(R.string.nym_sign_in_clean, (source, which) -> {
                    if (consume(source) && stillSelected.getAsBoolean())
                        activity.startActivity(RequestUtils.nymViewerIntent(activity, link.clean()));
                })
                .setNegativeButton(R.string.nym_sign_in_continue, (source, which) -> {
                    if (consume(source) && stillSelected.getAsBoolean())
                        NymVisitActivity.openConfirmedLink(activity, link);
                })
                .setNeutralButton(android.R.string.cancel, null)
                .create();
        decision = dialog;
        dialog.setOnDismissListener(this::consume);
        if (!zorro) ViewerPresentation.warnIcon(dialog, activity, false);
        ScreenCapturePolicy.showDialog(dialog, activity);
        ViewerPresentation.adaptDialog(dialog, activity);
        styleDecision(dialog, link, zorro);
    }

    private String warning(NymDestinationPolicy.CredentialLink link) {
        final int notice = link.hasPassword() ? R.string.nym_sign_in_password : R.string.nym_sign_in_message;
        return activity.getString(notice) + "\n" + activity.getString(R.string.nym_sign_in_actions,
                activity.getString(R.string.nym_sign_in_clean), activity.getString(R.string.nym_sign_in_continue));
    }

    private void styleDecision(AlertDialog dialog, NymDestinationPolicy.CredentialLink link, boolean zorro) {
        final TextView warning = dialog.findViewById(android.R.id.message);
        final var column = (LinearLayout) warning.getParent();
        final var host = new TextView(warning.getContext());
        host.setId(R.id.nym_sign_in_host);
        host.setText(link.host());
        host.setTextSize(TypedValue.COMPLEX_UNIT_PX, warning.getTextSize());
        host.setTextColor(warning.getCurrentTextColor());
        host.setTypeface(warning.getTypeface(), Typeface.BOLD);
        final var hostLayout = new LinearLayout.LayoutParams(-1, -2);
        hostLayout.topMargin = dp(8);
        hostLayout.bottomMargin = dp(zorro ? 4 : 0);
        column.addView(host, column.indexOfChild(warning), hostLayout);

        warning.setTextSize(14);
        warning.setLineSpacing(0, 1.1f);
        if (zorro) {
            final var mascot = new ImageView(warning.getContext());
            mascot.setId(R.id.nym_sign_in_mascot);
            mascot.setImageResource(R.drawable.e_mascot_alert);
            mascot.setBackgroundResource(R.drawable.e_deco_spot_script_warning);
            mascot.setImportantForAccessibility(ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO);
            final var portrait = new LinearLayout.LayoutParams(dp(52), dp(52));
            portrait.gravity = Gravity.CENTER_HORIZONTAL;
            column.addView(mascot, column.indexOfChild(warning), portrait);
            warning.setBackgroundResource(R.drawable.e_bg_bubble_limit_top);
            warning.setPaddingRelative(dp(12), dp(20), dp(14), dp(10));
            warning.setTextColor(activity.getColor(R.color.e_on_bubble));
            ViewerPresentation.actionsDivider(dialog);
            final var divider = dialog.findViewById(R.id.consent_actions_divider);
            final var dividerLayout = (LinearLayout.LayoutParams) divider.getLayoutParams();
            dividerLayout.bottomMargin = dp(6);
            divider.setLayoutParams(dividerLayout);
        } else {
            warning.setBackgroundResource(R.drawable.b_bg_round12);
            warning.setBackgroundTintList(ColorStateList.valueOf(activity.getColor(R.color.b_warn_container)));
            warning.setPaddingRelative(dp(12), dp(8), dp(12), dp(8));
            warning.setTextColor(activity.getColor(R.color.b_on_warn_container));
            if (dialog.getButton(AlertDialog.BUTTON_NEUTRAL) instanceof MaterialButton cancel) {
                ViewerPresentation.textAction(cancel, activity);
            }
        }
        addDetails(dialog, column, warning, zorro);
        final int buttonPadding = dp(6);
        for (int action : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL}) {
            final var button = dialog.getButton(action);
            button.setTypeface(button.getTypeface(), Typeface.BOLD);
            button.setPaddingRelative(button.getPaddingStart(), buttonPadding, button.getPaddingEnd(), buttonPadding);
            if (action != AlertDialog.BUTTON_POSITIVE) {
                final var layout = (LinearLayout.LayoutParams) button.getLayoutParams();
                layout.topMargin = dp(6);
                button.setLayoutParams(layout);
            }
        }
    }

    private void addDetails(AlertDialog dialog, LinearLayout column, TextView warning, boolean zorro) {
        final TextView disclosure = ViewerPresentation.detailsLink(dialog.getContext(), zorro);
        final var explanations = new SpannableStringBuilder();
        appendAction(explanations, R.string.nym_sign_in_clean, R.string.nym_sign_in_clean_detail);
        explanations.append('\n');
        appendAction(explanations, R.string.nym_sign_in_continue, R.string.nym_sign_in_continue_detail);
        explanations.append('\n');
        appendAction(explanations, android.R.string.cancel, R.string.nym_sign_in_cancel_detail);
        final var detail = new TextView(warning.getContext());
        detail.setId(R.id.nym_sign_in_details);
        detail.setText(explanations);
        detail.setTextColor(column.getContext().getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        detail.setTextSize(14);
        detail.setLineSpacing(0, 1.1f);
        detail.setPaddingRelative(0, 0, 0, dp(6));

        final int afterWarning = column.indexOfChild(warning) + 1;
        column.addView(disclosure, afterWarning, new LinearLayout.LayoutParams(-2, -2));
        column.addView(detail, afterWarning + 1, new LinearLayout.LayoutParams(-1, -2));
        final NestedScrollView body = dialog.findViewById(R.id.scrollView);
        renderDetails(disclosure, detail, zorro, false);
        disclosure.setOnClickListener(view -> {
            final boolean expand = detail.getVisibility() != View.VISIBLE;
            renderDetails(disclosure, detail, zorro, expand);
            OneShotPreDrawListener.add(body, () -> {
                if (expand != (detail.getVisibility() == View.VISIBLE)) return;
                if (!expand) {
                    body.scrollTo(0, 0);
                } else if (detail.getBottom() > body.getHeight()) {
                    // Reveal the explanations while keeping the disclosure in reach.
                    final int offset = Math.min(disclosure.getTop(), detail.getBottom() - body.getHeight());
                    body.scrollTo(0, offset);
                }
            });
        });
    }

    private void renderDetails(TextView disclosure, TextView detail, boolean zorro, boolean expanded) {
        detail.setVisibility(expanded ? View.VISIBLE : View.GONE);
        final int icon = expanded ? (zorro ? R.drawable.e_ic_expand_less : R.drawable.b_ic_expand_less_s)
                : (zorro ? R.drawable.e_ic_expand_more : R.drawable.b_ic_expand_more_s);
        final var chevron = activity.getDrawable(icon).mutate();
        chevron.setTint(disclosure.getCurrentTextColor());
        disclosure.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, chevron, null);
        ViewCompat.setStateDescription(disclosure, activity.getText(expanded
                ? R.string.design_disclosure_expanded : R.string.design_disclosure_collapsed));
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private void appendAction(SpannableStringBuilder body, int label, int description) {
        final int start = body.length();
        body.append(activity.getText(label));
        body.setSpan(new StyleSpan(Typeface.BOLD), start, body.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        body.append('\n');
        final int gap = dp(6);
        final var bullet = new BulletSpan(gap);
        body.setSpan(bullet, start, body.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        final int explanationStart = body.length();
        body.append(activity.getText(description));
        body.setSpan(new LeadingMarginSpan.Standard(bullet.getLeadingMargin(true)),
                explanationStart, body.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private boolean consume(android.content.DialogInterface source) {
        if (source != decision) return false;
        final boolean visible = decision.isShowing();
        decision = null;
        return visible;
    }

    void dismiss() {
        final var dialog = decision;
        decision = null;
        if (dialog != null) dialog.dismiss();
    }
}
