package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Rect;
import android.graphics.text.LineBreaker;
import android.text.Layout;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import crypto.crab.app.purl.R;

/** Structured disclosures and the optional action for the first eligible private Start. */
public final class ViewerStartChoice {
    private ViewerStartChoice() { }

    public static void add(AlertDialog dialog, boolean zorro, boolean enabled, Runnable confirm) {
        final var existing = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        final var footer = dialog.findViewById(R.id.buttonPanel);
        if (existing == null || footer == null || !(footer.getParent() instanceof ViewGroup parent)
                || !(existing.getParent() instanceof ViewGroup buttonParent)) return;
        final var context = dialog.getContext();
        final float density = context.getResources().getDisplayMetrics().density;
        final View title = dialog.findViewById(R.id.alertTitle);
        if (title != null) title.setAccessibilityHeading(true);

        buttonParent.removeView(existing);
        existing.setId(R.id.viewer_connect_and_open);
        existing.setText(R.string.viewer_connect_and_open);
        existing.setEnabled(enabled);
        existing.setVisibility(View.VISIBLE);
        existing.setMinHeight(Math.round(48 * density));
        existing.setSingleLine(false);
        existing.setMaxLines(Integer.MAX_VALUE);
        existing.setGravity(Gravity.CENTER);
        existing.setTextColor(context.getColor(zorro ? R.color.e_ink : R.color.b_primary));
        if (existing instanceof MaterialButton material) {
            material.setBackgroundTintList(ColorStateList.valueOf(context.getColor(zorro ? R.color.e_surface : R.color.b_surface)));
            material.setStrokeColor(ColorStateList.valueOf(context.getColor(zorro ? R.color.e_outline : R.color.b_primary)));
            material.setStrokeWidth(Math.round((zorro ? 2 : 1) * density));
        }
        existing.setOnClickListener(v -> {
            if (!dialog.isShowing()) return;
            confirm.run();
            dialog.dismiss();
        });

        final var choice = new LinearLayout(context);
        choice.setOrientation(LinearLayout.VERTICAL);
        choice.setPaddingRelative(0, dp(context, 2), 0, dp(context, 4));
        choice.addView(existing, new LinearLayout.LayoutParams(-1, -2));
        parent.addView(choice, parent.indexOfChild(footer), new ViewGroup.LayoutParams(-1, -2));
        if (dialog.getWindow() != null && dialog.getWindow().getDecorView() instanceof ViewGroup decor)
            alignActions(decor, choice, dialog.getButton(AlertDialog.BUTTON_POSITIVE), dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    private static void alignActions(ViewGroup decor, LinearLayout choice, Button start, Button cancel) {
        final var latest = new Rect();
        final var secondary = new Rect();
        final var row = new Rect();
        final ViewTreeObserver.OnGlobalLayoutListener align = () -> {
            start.getDrawingRect(latest);
            cancel.getDrawingRect(secondary);
            choice.getDrawingRect(row);
            decor.offsetDescendantRectToMyCoords(start, latest);
            decor.offsetDescendantRectToMyCoords(cancel, secondary);
            decor.offsetDescendantRectToMyCoords(choice, row);
            latest.union(secondary);
            if (latest.isEmpty() || row.isEmpty()) return;
            final int left = Math.max(0, latest.left - row.left);
            final int right = Math.max(0, row.right - latest.right);
            if (choice.getPaddingLeft() != left || choice.getPaddingRight() != right)
                choice.setPadding(left, choice.getPaddingTop(), right, choice.getPaddingBottom());
        };
        final var observer = decor.getViewTreeObserver();
        observer.addOnGlobalLayoutListener(align);
        choice.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) { }
            @Override public void onViewDetachedFromWindow(View view) {
                if (observer.isAlive()) observer.removeOnGlobalLayoutListener(align);
                view.removeOnAttachStateChangeListener(this);
            }
        });
    }

    public static void destination(LinearLayout parent, boolean zorro, TextView address, @StringRes int route) {
        final var group = section(parent, zorro, R.string.viewer_start_destination_route);
        address.setTextIsSelectable(true);
        address.setTextAppearance(zorro ? R.style.E_Purl_Text_Mono : R.style.B_Text_Mono);
        address.setBackground(null);
        address.setPadding(0, 0, 0, 0);
        address.setTextColor(address.getContext().getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        group.addView(address, new LinearLayout.LayoutParams(-1, -2));
        final var context = parent.getContext();
        text(group, zorro, context.getString(R.string.viewer_start_route_label, context.getString(route)));
    }

    public static void opening(LinearLayout parent, boolean zorro, @StringRes int start, @StringRes int load) {
        final var group = section(parent, zorro, R.string.viewer_start_opening);
        final var context = parent.getContext();
        text(group, zorro, context.getString(R.string.viewer_start_open_separate, context.getString(start), context.getString(load)));
        text(group, zorro, context.getString(R.string.viewer_start_open_together, context.getString(R.string.viewer_connect_and_open)));
    }

    public static LinearLayout section(LinearLayout parent, boolean zorro, @StringRes int label) {
        final var context = parent.getContext();
        final var body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        final var params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(context, 10);
        if (zorro) {
            body.setBackgroundResource(R.drawable.e_bg_panel);
            body.setPaddingRelative(dp(context, 16), dp(context, 11),
                    context.getResources().getDimensionPixelSize(R.dimen.e_panel_pad_end), dp(context, 10));
            parent.addView(body, params);
        } else {
            final var surface = new MaterialCardView(context);
            surface.setCardBackgroundColor(context.getColor(R.color.b_surface));
            surface.setStrokeColor(context.getColor(R.color.b_outline_variant));
            surface.setStrokeWidth(dp(context, 1));
            surface.setRadius(context.getResources().getDimensionPixelSize(R.dimen.b_radius_card));
            surface.setCardElevation(0f);
            body.setPaddingRelative(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 10));
            surface.addView(body, new FrameLayout.LayoutParams(-1, -2));
            parent.addView(surface, params);
        }
        final var heading = new TextView(context);
        heading.setTextAppearance(zorro ? R.style.E_Purl_Text_Label : R.style.B_Text_Section);
        heading.setText(label);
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
        text.setPadding(0, dp(context, 2), 0, dp(context, 6));
        group.addView(text, new LinearLayout.LayoutParams(-1, -2));
        return text;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
