package crypto.crab.app.purl.ui.web;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.widget.TextViewCompat;
import com.google.android.material.button.MaterialButton;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.OperationFailure;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

/** A bounded lead for a live notice. Its existing views keep ownership of the message and actions. */
final class ViewerNoticePreview extends AppCompatTextView implements TextWatcher {
    private final View source;
    private final TextView message;
    private final boolean zorro;
    private final int title;
    private final boolean failed;
    private final int[] actions;
    private final int originalImportance;
    private AlertDialog details;
    private TextView detailCopy;
    private TrailingAction trailingAction;

    private record TrailingAction(View view, ViewGroup parent, int index, ViewGroup.LayoutParams params) {
        void restore() {
            ((ViewGroup) view.getParent()).removeView(view);
            parent.addView(view, index, params);
        }
    }

    private record DetailAction(View target, CharSequence label, boolean enabled) {}

    ViewerNoticePreview(View source, TextView message, boolean zorro, int title, boolean warning, int[] actions) {
        super(source.getContext());
        this.source = source;
        this.message = message;
        this.zorro = zorro;
        this.title = title;
        failed = source.getId() == R.id.request_body_failure_notice || message.getId() == R.id.web_dns_failure_message;
        this.actions = actions;
        originalImportance = source.getImportantForAccessibility();
        source.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setAccessibilityLiveRegion(message.getAccessibilityLiveRegion());
        setBackgroundResource(zorro ? warning ? R.drawable.e_bg_bubble_banner_limit : R.drawable.e_bg_panel_alt
                : warning ? R.drawable.b_bg_round12 : R.drawable.b_bg_round16_outline);
        if (warning && !zorro) setBackgroundTintList(getContext().getColorStateList(R.color.b_warn_container));
        final int ink = getContext().getColor(warning ? zorro ? R.color.e_on_bubble : R.color.b_on_warn_container
                : zorro ? R.color.e_ink : R.color.b_on_bg);
        setTextColor(ink);
        TextViewCompat.setCompoundDrawableTintList(this, android.content.res.ColorStateList.valueOf(ink));
        final int glyph = warning ? zorro ? R.drawable.e_ic_warning : R.drawable.b_ic_warning : 0;
        setCompoundDrawablesRelativeWithIntrinsicBounds(glyph, 0,
                zorro ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right_s, 0);
        if (failed) {
            final var palette = ViewerPresentation.scriptPalette(getContext());
            OperationFailure.surface(palette, zorro, this, this);
            final var stop = AppCompatResources.getDrawable(palette, zorro ? R.drawable.e_ic_block : R.drawable.b_ic_error).mutate();
            final int size = getResources().getDimensionPixelSize(R.dimen.notice_glyph);
            stop.setBounds(0, 0, size, size);
            TextViewCompat.setCompoundDrawableTintList(this, android.content.res.ColorStateList.valueOf(OperationFailure.accent(palette, zorro)));
            setCompoundDrawablesRelative(stop, null, getCompoundDrawablesRelative()[2], null);
            setTypeface(zorro ? android.graphics.Typeface.SERIF : android.graphics.Typeface.DEFAULT,
                    zorro ? android.graphics.Typeface.BOLD_ITALIC : android.graphics.Typeface.BOLD);
        }
        setCompoundDrawablePadding(dp(10));
        setPaddingRelative(dp(12), dp(8), dp(12), dp(8));
        ViewerWarningRow.fitPreview(this);
        setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        setFocusable(true);
        setOnClickListener(v -> showDetails());
        message.addTextChangedListener(this);
        syncMessage();
    }

    View withDismissButton(View dismiss) {
        if (dismiss == null) return this;
        final var parent = (ViewGroup) dismiss.getParent();
        trailingAction = new TrailingAction(dismiss, parent, parent.indexOfChild(dismiss), dismiss.getLayoutParams());
        parent.removeView(dismiss);

        final var row = new LinearLayout(getContext());
        row.setBaselineAligned(false);
        row.setBackground(getBackground());
        setBackground(null);
        setPaddingRelative(dp(12), dp(8), dp(12), dp(8));
        row.addView(this, new LinearLayout.LayoutParams(0, MATCH_PARENT, 1));
        final var target = new LinearLayout.LayoutParams(dp(48), dp(48));
        target.gravity = Gravity.CENTER_VERTICAL;
        row.addView(dismiss, target);
        return row;
    }

    void dispose() {
        if (trailingAction != null) trailingAction.restore();
        closeDetails();
        message.removeTextChangedListener(this);
        source.setImportantForAccessibility(originalImportance);
    }

    private void showDetails() {
        if (details != null || !source.isShown() || !isShown()) return;
        final var body = new LinearLayout(getContext());
        body.setOrientation(LinearLayout.VERTICAL);
        final var copy = new TextView(getContext());
        copy.setTextAppearance(zorro ? R.style.E_Purl_Text_Body : R.style.B_Text_Body);
        copy.setId(R.id.viewer_notice_details_text);
        if (failed) {
            OperationFailure.surface(ViewerPresentation.scriptPalette(getContext()), zorro, copy, copy);
            copy.setPadding(dp(12), dp(12), dp(12), dp(12));
        }
        copy.setText(message.getText());
        copy.setAccessibilityLiveRegion(message.getAccessibilityLiveRegion());
        body.addView(copy, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        final var openedActions = visibleActions();
        for (DetailAction action : openedActions) {
            final View original = action.target();
            final CharSequence label = action.label();
            final var button = new MaterialButton(new ContextThemeWrapper(getContext(),
                    zorro ? R.style.E_DialogSecondary : R.style.B_DialogSecondary));
            button.setText(label);
            button.setMinHeight(dp(48));
            button.setEnabled(action.enabled());
            button.setOnClickListener(v -> {
                closeDetails();
                if (source.isShown() && original.isShown() && original.isEnabled()
                        && TextUtils.equals(label, actionLabel(original))) original.performClick();
            });
            final var spacing = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
            spacing.topMargin = dp(8);
            body.addView(button, spacing);
        }
        final var dialog = new AlertDialog.Builder(getContext(), zorro ? R.style.E_Dialog_Pinned : R.style.B_Dialog_Pinned)
                .setTitle(title).setView(body).setPositiveButton(R.string.visit_close, null).create();
        details = dialog;
        detailCopy = copy;
        final ViewTreeObserver observer = getViewTreeObserver();
        final ViewTreeObserver.OnPreDrawListener current = () -> {
            if (!source.isShown() || !openedActions.equals(visibleActions())) closeDetails();
            return true;
        };
        observer.addOnPreDrawListener(current);
        dialog.setOnDismissListener(ignored -> {
            if (observer.isAlive()) observer.removeOnPreDrawListener(current);
            if (details == dialog) {
                details = null;
                detailCopy = null;
            }
        });
        ScreenCapturePolicy.showDialog(dialog, getContext());
        ViewerPresentation.adaptDialog(dialog, getContext());
        if (zorro) ViewerPresentation.actionsDivider(dialog);
        ViewerPresentation.pinActions(dialog, null);
    }

    private java.util.List<DetailAction> visibleActions() {
        final var visible = new java.util.ArrayList<DetailAction>();
        for (int id : actions) {
            final View action = source.findViewById(id);
            if (action != null && action.isShown()) {
                visible.add(new DetailAction(action, actionLabel(action), action.isEnabled()));
            }
        }
        return visible;
    }

    private static CharSequence actionLabel(View action) {
        if (!TextUtils.isEmpty(action.getContentDescription())) return action.getContentDescription().toString();
        return action instanceof TextView text ? text.getText().toString() : "";
    }

    private void closeDetails() {
        if (details != null) details.dismiss();
    }

    @Override protected void onDetachedFromWindow() {
        closeDetails();
        super.onDetachedFromWindow();
    }

    @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
    @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
    @Override public void afterTextChanged(Editable text) { syncMessage(); }

    private void syncMessage() {
        final CharSequence current = message.getText();
        setContentDescription(current);
        if (detailCopy != null && !TextUtils.equals(detailCopy.getText(), current)) detailCopy.setText(current);
        requestLayout();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        final int textWidth = MeasureSpec.getSize(widthSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight();
        if (textWidth > 0) {
            final CharSequence visible = ViewerWarningRow.twoLineText(this, previewMessage(), textWidth);
            if (!TextUtils.equals(getText(), visible)) setText(visible);
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private CharSequence previewMessage() {
        final CharSequence full = message.getText();
        if (failed) {
            final String plain = full.toString();
            final int end = plain.indexOf('\n');
            return end < 0 ? plain : plain.substring(0, end);
        }
        if (message.getId() != R.id.i2p_visit_notice) return full;
        final var context = getContext();
        // Both deadline thresholds must remain distinguishable through the two-line limit.
        if (TextUtils.equals(full, context.getText(R.string.i2p_visit_one_minute))) {
            return context.getString(R.string.i2p_visit_time_preview, 1);
        }
        if (TextUtils.equals(full, context.getText(R.string.i2p_visit_five_minutes))) {
            return context.getString(R.string.i2p_visit_time_preview, 5);
        }
        return full;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
