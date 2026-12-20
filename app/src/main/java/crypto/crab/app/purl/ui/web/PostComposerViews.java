package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.ResponsiveIllustrationRow;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Presentation only. The current Rows instance binds every edit and action. */
final class PostComposerViews {
    private final Context context;
    private final boolean comic;

    PostComposerViews(Context context) {
        this.context = context;
        comic = LibraryViews.zorro(context);
    }

    private int dp(int size) { return LibraryViews.dp(context, size); }

    View guidance() {
        String message = context.getString(R.string.library_select_notice);
        if (!comic) return LibraryViews.note(context, R.drawable.b_ic_info, message, false);
        var row = new ResponsiveIllustrationRow(context, R.drawable.e_library_neutral_bubble_top, false);
        row.setLayoutParams(LibraryViews.match(context, 12));
        row.setBaselineAligned(false);
        var portrait = new ImageView(context);
        portrait.setImageResource(R.drawable.e_mascot_calm);
        portrait.setBackgroundResource(R.drawable.e_deco_spot_calm);
        portrait.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        var size = new LinearLayout.LayoutParams(dp(64), dp(64));
        size.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        size.topMargin = dp(6);
        row.addView(portrait, size);
        var speech = LibraryViews.line(context, message, 15, false, false);
        speech.setTextColor(context.getColor(R.color.e_speech_neutral_ink));
        speech.setBackgroundResource(R.drawable.e_library_neutral_bubble);
        speech.setPaddingRelative(dp(22), dp(10), dp(10), dp(10));
        speech.setLineSpacing(0, 1.12f);
        row.setStackedProseTopInset(dp(10));
        row.addView(speech, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        return row;
    }

    private TextView marker(int number) {
        var badge = LibraryViews.line(context, String.valueOf(number), 15, true, false);
        badge.setGravity(Gravity.CENTER);
        badge.setMinWidth(dp(32));
        badge.setMinHeight(dp(32));
        badge.setPadding(dp(7), dp(3), dp(7), dp(3));
        var shape = new GradientDrawable();
        shape.setCornerRadius(dp(comic ? 4 : 32));
        shape.setColor(context.getColor(comic ? R.color.e_rule_gold : R.color.b_primary_container));
        badge.setTextColor(comic ? Color.rgb(28,21,23) : context.getColor(R.color.b_on_primary_container));
        if (comic) {
            shape.setStroke(dp(2), Color.rgb(28,21,23));
            badge.setTypeface(Typeface.create("serif", Typeface.BOLD_ITALIC));
            badge.setRotation(-4);
        }
        badge.setBackground(shape);
        return badge;
    }

    LinearLayout chapter(int number, int title) {
        var panel = LibraryViews.card(context, false);
        if (comic) panel.setBackgroundResource(R.drawable.e_bg_panel);
        var heading = new LinearLayout(context);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setBaselineAligned(false);
        heading.addView(marker(number), WRAP_CONTENT, WRAP_CONTENT);
        var name = LibraryViews.section(context, context.getString(title));
        name.setTextSize(comic ? 21 : 18);
        name.setPaddingRelative(dp(12), 0, 0, 0);
        heading.addView(name, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        panel.addView(heading);
        return panel;
    }

    View tools(int number, MaterialButton up, MaterialButton down, MaterialButton remove) {
        var bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBaselineAligned(false);
        bar.addView(marker(number), WRAP_CONTENT, WRAP_CONTENT);
        if (comic) bar.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1));
        else bar.addView(new View(context), dp(12), 1);
        for (var button : new MaterialButton[]{up, down, remove}) {
            boolean danger = button == remove;
            if (danger) bar.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1));
            int glyph = danger ? LibraryViews.icon(context, R.drawable.b_ic_delete, R.drawable.e_ic_delete)
                    : button == up ? LibraryViews.icon(context, R.drawable.b_ic_arrow_up, R.drawable.e_ic_chevron_up)
                    : LibraryViews.icon(context, R.drawable.b_ic_arrow_down, R.drawable.e_ic_chevron_down);
            String action = context.getString(R.string.composer_action, button.getText(), number);
            button.setText(null);
            button.setContentDescription(action);
            button.setTooltipText(action);
            button.setIconResource(glyph);
            button.setIconSize(dp(24));
            button.setIconPadding(0);
            button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            button.setInsetTop(0);
            button.setInsetBottom(0);
            button.setPadding(0, 0, 0, 0);
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setCornerRadius(dp(comic ? 8 : 24));
            button.setStrokeWidth(comic ? dp(2) : 0);
            button.setBackgroundTintList(ColorStateList.valueOf(comic ? context.getColor(R.color.e_surface_alt) : Color.TRANSPARENT));
            int tint = context.getColor(danger ? (comic ? R.color.e_danger_text : R.color.b_error)
                    : (comic ? R.color.e_ink : R.color.b_primary));
            button.setIconTint(ColorStateList.valueOf(tint));
            button.setStrokeColor(ColorStateList.valueOf(tint));
            if (!button.isEnabled()) button.setAlpha(.38f);
            var params = new LinearLayout.LayoutParams(dp(48), dp(48));
            if (comic && button != up) params.setMarginStart(dp(6));
            bar.addView(button, params);
        }
        if (comic) {
            var margins = LibraryViews.match(context, 0);
            margins.bottomMargin = dp(8);
            bar.setLayoutParams(margins);
        }
        return bar;
    }

    View decisions(MaterialButton preview, MaterialButton discard) {
        if (comic) {
            preview.setBackgroundTintList(context.getColorStateList(R.color.e_rule_gold));
            preview.setTextColor(Color.rgb(28,21,23));
            preview.setIconTint(preview.getTextColors());
        }
        var dock = new LinearLayout(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int natural = 0;
                for (var action : new MaterialButton[]{preview, discard}) {
                    action.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
                    natural = Math.max(natural, action.getMeasuredWidth());
                }
                boolean stack = natural * 2 + dp(12) > MeasureSpec.getSize(widthSpec);
                setOrientation(stack ? VERTICAL : HORIZONTAL);
                for (var action : new MaterialButton[]{preview, discard}) {
                    var p = (LayoutParams) action.getLayoutParams();
                    p.width = stack ? MATCH_PARENT : 0;
                    p.height = stack ? WRAP_CONTENT : MATCH_PARENT;
                    p.weight = stack ? 0 : 1;
                    p.topMargin = stack && action == discard ? dp(8) : 0;
                    p.setMarginStart(!stack && action == discard ? dp(12) : 0);
                    p.resolveLayoutDirection(getLayoutDirection());
                }
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        dock.setBaselineAligned(false);
        for (var action : new MaterialButton[]{preview, discard}) {
            action.setInsetTop(0);
            action.setInsetBottom(0);
            action.setPaddingRelative(dp(10), dp(6), dp(10), dp(6));
            action.setMaxLines(Integer.MAX_VALUE);
            action.setEllipsize(null);
            dock.addView(action);
        }
        return dock;
    }
}
