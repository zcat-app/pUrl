package crypto.crab.app.purl.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

final class I2pNamesViews {
    enum Action { PRIMARY, TONAL, OUTLINE, DANGER, TEXT }

    private I2pNamesViews() { }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context context, boolean zorro, int label, boolean title) {
        final int style = zorro ? (title ? R.style.E_Purl_Text_Section : R.style.E_Purl_Text_Body)
                : (title ? R.style.B_Text_Section : R.style.B_Text_Body);
        var text = new TextView(context, null, 0, style);
        if (label != 0) text.setText(label);
        return text;
    }

    static MaterialButton button(Context context, boolean zorro, int label, Action kind) {
        final int style = switch (kind) {
            case PRIMARY -> zorro ? R.style.I2p_Names_Overlay_ZorroPrimary : R.style.I2p_Names_Overlay_ClearPrimary;
            case TONAL -> zorro ? R.style.I2p_Names_Overlay_ZorroOutline : R.style.I2p_Names_Overlay_ClearTonal;
            case OUTLINE -> zorro ? R.style.I2p_Names_Overlay_ZorroOutline : R.style.I2p_Names_Overlay_ClearOutline;
            case DANGER -> zorro ? R.style.I2p_Names_Overlay_ZorroDanger : R.style.I2p_Names_Overlay_ClearDanger;
            case TEXT -> zorro ? R.style.I2p_Names_Overlay_ZorroText : R.style.I2p_Names_Overlay_ClearText;
        };
        var button = new MaterialButton(new ContextThemeWrapper(context, style));
        button.setText(label);
        return button;
    }

    static GradientDrawable rounded(Context context, int color, int radius) {
        var shape = new GradientDrawable();
        shape.setColor(context.getColor(color));
        shape.setCornerRadius(dp(context, radius));
        return shape;
    }

    static android.widget.ImageButton addressHelp(AppearanceActivity context, boolean zorro, int label) {
        if (!zorro) {
            return new SettingsSurfaces(context).icon(R.drawable.settings_help_glyph, View.NO_ID, label, true);
        }
        var button = new androidx.appcompat.widget.AppCompatImageButton(context);
        var face = rounded(context, R.color.e_surface_alt, 5);
        face.setStroke(dp(context, 1), context.getColor(R.color.e_outline));
        button.setBackground(new android.graphics.drawable.InsetDrawable(face, dp(context, 10)));
        int inset = dp(context, 15);
        button.setPadding(inset, inset, inset, inset);
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        button.setImageResource(R.drawable.settings_help_glyph);
        button.setImageTintList(android.content.res.ColorStateList.valueOf(context.getColor(R.color.e_ink)));
        button.setContentDescription(context.getString(label));
        return button;
    }

    static void focusAccessibility(View view) {
        var manager = view.getContext().getSystemService(AccessibilityManager.class);
        if (manager != null && manager.isEnabled() && manager.isTouchExplorationEnabled())
            view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
    }

    enum ZorroRole {
        TIP(R.string.i2p_names_tip, R.drawable.e_ic_tip),
        INFO(R.string.i2p_names_info, R.drawable.e_ic_info),
        DONE(R.string.i2p_names_done, R.drawable.e_ic_check),
        LIMIT(R.string.i2p_names_limit, R.drawable.e_ic_warning),
        ERROR(R.string.i2p_names_editor_error, R.drawable.e_ic_block);

        final int caption, glyph;

        ZorroRole(int caption, int glyph) {
            this.caption = caption;
            this.glyph = glyph;
        }
    }

    static final class ZorroMessage {
        final LinearLayout row, bubble;
        final TextView body;
        private final TextView caption;
        private final ImageView portrait;
        private final Context context;
        private final boolean stacked;

        ZorroMessage(Context context) {
            this.context = context;
            stacked = context.getResources().getConfiguration().fontScale >= 1.8f;
            row = new LinearLayout(context);
            row.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            row.setGravity(stacked ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL);
            portrait = new ImageView(context);
            portrait.setScaleType(ImageView.ScaleType.FIT_CENTER);
            portrait.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            var portraitParams = new LinearLayout.LayoutParams(dp(context, 56), dp(context, 56));
            if (stacked) portraitParams.bottomMargin = dp(context, 6);
            row.addView(portrait, portraitParams);

            bubble = new LinearLayout(context);
            bubble.setOrientation(LinearLayout.VERTICAL);
            bubble.setPaddingRelative(dp(context, stacked ? 16 : 28), dp(context, stacked ? 22 : 12),
                    dp(context, 14), dp(context, 12));
            caption = new TextView(context, null, 0, R.style.E_Purl_Text_BubbleLabel);
            caption.setCompoundDrawablePadding(dp(context, 6));
            bubble.addView(caption, new LinearLayout.LayoutParams(-1, -2));
            body = new TextView(context, null, 0, R.style.E_Purl_Text_Bubble);
            bubble.addView(body, new LinearLayout.LayoutParams(-1, -2));
            row.addView(bubble, new LinearLayout.LayoutParams(stacked ? -1 : 0, -2, stacked ? 0 : 1));
        }

        void setRole(ZorroRole role) {
            int image = switch (role) {
                case LIMIT -> R.drawable.e_i2p_portrait_warning;
                case ERROR -> R.drawable.e_i2p_portrait_error;
                default -> R.drawable.e_i2p_portrait_info;
            };
            int background = switch (role) {
                case LIMIT -> stacked ? R.drawable.e_bg_bubble_limit_top : R.drawable.e_bg_bubble_limit;
                case ERROR -> stacked ? R.drawable.e_i2p_bubble_error_top : R.drawable.e_bg_bubble_stop;
                case DONE -> stacked ? R.drawable.e_i2p_bubble_tip_top : R.drawable.e_bg_bubble_tip;
                case TIP, INFO -> stacked ? R.drawable.e_speech_tip_top : R.drawable.e_speech_tip;
            };
            portrait.setImageResource(image);
            bubble.setBackgroundResource(background);
            boolean guidance = role == ZorroRole.TIP || role == ZorroRole.INFO;
            body.setTextColor(context.getColor(guidance ? R.color.e_speech_neutral_ink : R.color.e_on_bubble));
            caption.setTextColor(context.getColor(guidance ? R.color.e_speech_neutral_ink
                    : role == ZorroRole.ERROR ? R.color.e_label_stop : R.color.e_label_tip));
            caption.setCompoundDrawablesRelativeWithIntrinsicBounds(role.glyph, 0, 0, 0);
            caption.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(caption.getCurrentTextColor()));
            caption.setText(role.caption);
        }
    }

    static final class Sheet {
        private final Context context;
        private final boolean zorro;
        private final BottomSheetDialog dialog;
        private final LinearLayout content;

        Sheet(Context context, boolean zorro, int heading) {
            this.context = context;
            this.zorro = zorro;
            dialog = new BottomSheetDialog(context);
            var scroll = new ScrollView(context);
            content = new LinearLayout(context);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setBackgroundResource(zorro ? R.drawable.e_bg_panel : R.drawable.b_bg_dialog);
            if (zorro) scroll.setPaddingRelative(dp(context, 12), 0, dp(context, 12), dp(context, 4));
            int padding = dp(context, 16);
            content.setPaddingRelative(padding, padding, padding, padding);
            if (!zorro) {
                var handle = new View(context);
                handle.setBackground(rounded(context, R.color.b_on_surface_variant, 4));
                var position = new LinearLayout.LayoutParams(dp(context, 32), dp(context, 4));
                position.gravity = Gravity.CENTER_HORIZONTAL;
                position.bottomMargin = dp(context, 12);
                content.addView(handle, position);
            }
            scroll.addView(content);
            dialog.setContentView(scroll);
            var title = new TextView(context, null, 0, zorro ? R.style.E_Purl_Text_Title : R.style.B_Text_Title);
            title.setText(heading);
            title.setAccessibilityHeading(true);
            content.addView(title, new LinearLayout.LayoutParams(-1, -2));
            dialog.setOnShowListener(ignored -> {
                View frame = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                if (frame == null) return;
                frame.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior.from(frame).setState(BottomSheetBehavior.STATE_EXPANDED);
            });
        }

        void message(int label) {
            content.addView(text(context, zorro, label, false), params());
        }

        void zorroInfo(int label) {
            var message = new ZorroMessage(context);
            message.setRole(ZorroRole.INFO);
            message.body.setText(label);
            content.addView(message.row, params());
        }

        MaterialButton action(int label, Action kind, Runnable clicked) {
            var button = button(context, zorro, label, kind);
            content.addView(button, params());
            button.setOnClickListener(v -> {
                dialog.dismiss();
                if (clicked != null) clicked.run();
            });
            return button;
        }

        void show(View focusOnClose) { show(focusOnClose, () -> { }); }

        void show(View focusOnClose, Runnable dismissed) {
            dialog.setOnDismissListener(ignored -> {
                dismissed.run();
                if (focusOnClose == null) return;
                focusOnClose.post(() -> {
                    if (focusOnClose.isShown()) {
                        focusOnClose.requestFocus();
                        focusAccessibility(focusOnClose);
                    }
                });
            });
            ScreenCapturePolicy.showDialog(dialog, context);
        }

        private LinearLayout.LayoutParams params() {
            var params = new LinearLayout.LayoutParams(-1, -2);
            params.topMargin = dp(context, 8);
            params.gravity = Gravity.CENTER_HORIZONTAL;
            return params;
        }
    }
}
