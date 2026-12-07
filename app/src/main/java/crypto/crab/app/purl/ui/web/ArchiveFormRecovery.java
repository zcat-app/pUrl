package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.utils.AppearanceResources;

/** Native presentation for a blocked submission in an already committed offline snapshot. */
final class ArchiveFormRecovery {
    private final ScrollView message;
    private final LinearLayout normalDock, recoveryDock;
    private final MaterialButton showSnapshot;
    private final TextView explanation;

    ArchiveFormRecovery(View root, Runnable show, Runnable open) {
        final Context context = root.getContext();
        final boolean zorro = AppearanceActivity.isZorro(context);
        final FrameLayout pane = root.findViewById(R.id.viewer_page_pane);
        message = new ScrollView(context);
        message.setId(R.id.archive_form_recovery);
        message.setBackgroundColor(color(context, R.attr.purlBackground));
        message.setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8));
        final var card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        final var face = new GradientDrawable();
        face.setColor(color(context, R.attr.purlSurface));
        face.setCornerRadius(dp(context, zorro ? 5 : 16));
        face.setStroke(dp(context, 1), color(context, R.attr.purlOutline));
        card.setBackground(face);
        card.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10));
        final var heading = new TextView(context);
        heading.setTextAppearance(zorro ? R.style.E_Purl_Text_Section : R.style.B_Text_TitleSmall);
        heading.setTextColor(color(context, R.attr.purlText));
        heading.setText(R.string.archive_form_blocked);
        heading.setAccessibilityHeading(true);
        heading.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        card.addView(heading);
        explanation = new TextView(context);
        explanation.setId(R.id.archive_form_recovery_status);
        explanation.setTextAppearance(zorro ? R.style.E_Purl_Text_Small : R.style.B_Text_Secondary);
        explanation.setTextColor(color(context, R.attr.purlMuted));
        explanation.setPadding(0, dp(context, 4), 0, 0);
        setOutcome(0);
        card.addView(explanation);
        message.addView(card, new ScrollView.LayoutParams(-1, -2));
        pane.addView(message, new FrameLayout.LayoutParams(-1, -1));

        normalDock = root.findViewById(R.id.viewer_task_bar);
        recoveryDock = new LinearLayout(context);
        recoveryDock.setOrientation(LinearLayout.HORIZONTAL);
        recoveryDock.setGravity(Gravity.CENTER_VERTICAL);
        recoveryDock.setBaselineAligned(false);
        recoveryDock.setBackgroundColor(color(context, R.attr.purlBackground));
        recoveryDock.setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6));
        recoveryDock.setMinimumHeight(dp(context, zorro ? 84 : 70));
        showSnapshot = button(context, zorro, true, R.string.archive_show_snapshot_action);
        showSnapshot.setId(R.id.archive_show_snapshot);
        showSnapshot.setOnClickListener(v -> show.run());
        final MaterialButton openFile = button(context, zorro, false, R.string.onion_route_open);
        openFile.setContentDescription(context.getText(R.string.archive_choose_file));
        openFile.setOnClickListener(v -> open.run());
        final var first = new LinearLayout.LayoutParams(0, -1, 1);
        first.setMarginEnd(dp(context, 8));
        recoveryDock.addView(showSnapshot, first);
        recoveryDock.addView(openFile, new LinearLayout.LayoutParams(0, -1, 1));
        final LinearLayout wrap = root.findViewById(R.id.viewer_task_bar_wrap);
        wrap.addView(recoveryDock, new LinearLayout.LayoutParams(-1, -2));
    }

    void show(boolean visible, boolean allowRestore) {
        ViewerPresentation.setVisible(message, visible);
        ViewerPresentation.setVisible(recoveryDock, visible);
        ViewerPresentation.setVisible(normalDock, !visible);
        showSnapshot.setEnabled(allowRestore);
        showSnapshot.setAlpha(allowRestore ? 1f : .65f);
    }

    void setOutcome(int message) {
        explanation.setText(message == R.string.archive_display_failed || message == R.string.archive_child_cancelled
                ? message : R.string.archive_form_snapshot_available);
    }

    private static MaterialButton button(Context context, boolean zorro, boolean primary, int label) {
        final var button = new MaterialButton(context);
        button.setTextAppearance(zorro
                ? (primary ? R.style.E_Widget_Purl_Button : R.style.E_Widget_Purl_Button_Outlined)
                : (primary ? R.style.B_Btn_Filled : R.style.B_Btn_Outlined));
        button.setText(label);
        button.setLetterSpacing(0);
        button.setAllCaps(false);
        button.setMinHeight(dp(context, 48));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setPadding(dp(context, 6), dp(context, 4), dp(context, 6), dp(context, 4));
        button.setTextColor(color(context, primary ? R.attr.purlOnPrimary
                : zorro ? R.attr.purlText : R.attr.purlPrimary));
        final int accent = color(context, R.attr.purlPrimary);
        final int fill = primary ? accent : MaterialColors.layer(color(context, R.attr.purlSurface), accent, .16f);
        button.setBackgroundTintList(ColorStateList.valueOf(fill));
        button.setStrokeColor(ColorStateList.valueOf(color(context, R.attr.purlOutline)));
        button.setStrokeWidth(primary ? 0 : dp(context, 1));
        button.setCornerRadius(dp(context, zorro ? 4 : 28));
        return button;
    }

    private static int dp(Context context, int value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }

    private static int color(Context context, int attribute) {
        return AppearanceResources.color(context, attribute);
    }
}
