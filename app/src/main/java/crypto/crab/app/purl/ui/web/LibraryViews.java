package crypto.crab.app.purl.ui.web;

import android.content.Context;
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
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.DisplayBreaks;

/**
 * Reusable B/E presentation components for the private Library and live transfer: note with Limits disclosure,
 * decision card, tiles, list rows, route pill and metadata panel. Pure view construction: callers keep every
 * session, worker, quota and payload decision, and every id and click handler.
 */
final class LibraryViews {
    private LibraryViews() { }

    static boolean zorro(Context c) { return AppearanceActivity.isZorro(c); }
    static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    private static int ink(Context c) { return AppearanceResources.color(c, R.attr.purlText); }
    private static int soft(Context c) { return AppearanceResources.color(c, R.attr.purlMuted); }

    /**
     * Shows a non-editable fact with the design's break rule (unit groups, HTML/MHT and URLs). The canonical string stays the accessibility
     * name whenever invisible break characters were inserted, and is never changed.
     */
    static void display(TextView view, CharSequence canonical) {
        final String shown = DisplayBreaks.text(canonical);
        view.setText(shown);
        final String original = canonical == null ? "" : canonical.toString();
        view.setContentDescription(shown.indexOf(DisplayBreaks.ZWSP) >= 0 || shown.indexOf(DisplayBreaks.WJ) >= 0 ? original : null);
    }

    static void closeGlyph(Context context, Button button) {
        final Drawable cross = context.getDrawable(icon(context, R.drawable.b_ic_close, R.drawable.e_ic_close)).mutate();
        final int size = dp(context, 18);
        cross.setBounds(0, 0, size, size);
        cross.setTint(button.getCurrentTextColor());
        final CharSequence name = context.getText(R.string.close);
        final var label = new SpannableStringBuilder("\uFFFC ").append(name);
        label.setSpan(new android.text.style.ImageSpan(cross, android.text.style.DynamicDrawableSpan.ALIGN_BASELINE),
                0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        button.setText(label);
        button.setContentDescription(name);
    }

    /** Skin icon: Zorro has its own glyph set; a missing counterpart falls back to the named Zorro equivalent. */
    @DrawableRes static int icon(Context c, int clear, int zorro) { return zorro(c) ? zorro : clear; }

    static LinearLayout.LayoutParams match(Context c, int top) {
        final var p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(c, top); return p;
    }

    /** Circular tonal icon holder (Clear tonal disc / Zorro ink outline). */
    static View iconDisc(Context c, @DrawableRes int icon, boolean warn) {
        final var box = new FrameLayout(c);
        final int size = dp(c, 40);
        box.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        if (zorro(c)) box.setBackgroundResource(R.drawable.e_bg_icon_button);
        else {
            box.setBackgroundResource(R.drawable.b_bg_icon_tonal);
            box.setBackgroundTintList(ColorStateList.valueOf(c.getColor(warn ? R.color.b_warn_container : R.color.b_primary_container)));
        }
        final var image = new ImageView(c);
        image.setImageResource(icon);
        image.setTag(R.id.library_glyph, icon);
        image.setImageTintList(ColorStateList.valueOf(zorro(c) ? c.getColor(R.color.e_ink)
                : c.getColor(warn ? R.color.b_on_warn_container : R.color.b_on_primary_container)));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final int glyph = dp(c, 22);
        box.addView(image, new FrameLayout.LayoutParams(glyph, glyph, Gravity.CENTER));
        box.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return box;
    }

    static void tone(Context c, View v, boolean warn) {
        if (zorro(c)) v.setBackgroundResource(warn ? R.drawable.e_bg_bubble_banner_limit : R.drawable.e_bg_bubble_banner_tip);
        else {
            v.setBackgroundResource(R.drawable.b_bg_round12);
            v.setBackgroundTintList(ColorStateList.valueOf(c.getColor(warn ? R.color.b_warn_container : R.color.b_surface_container)));
        }
    }

    static int onTone(Context c, boolean warn) {
        return zorro(c) ? c.getColor(R.color.e_on_bubble) : c.getColor(warn ? R.color.b_on_warn_container : R.color.b_on_bg);
    }

    /** Warning/tonal note with a leading icon. The body is the full, unshortened localized text. */
    static LinearLayout note(Context c, @DrawableRes int icon, CharSequence body, boolean warn) {
        final var row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        tone(c, row, warn);
        row.setLayoutParams(match(c, 8));
        final var image = new ImageView(c);
        image.setImageResource(icon);
        image.setImageTintList(ColorStateList.valueOf(onTone(c, warn)));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(image, new LinearLayout.LayoutParams(dp(c, 24), dp(c, 24)));
        final var text = new TextView(c);
        if(body instanceof Spanned)text.setText(body);else display(text,body);
        text.setTextSize(15);
        text.setTextColor(onTone(c, warn));
        text.setSaveEnabled(false);
        final var params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        params.setMarginStart(dp(c, 12));
        row.addView(text, params);
        return row;
    }

    /** Illustrated caution or error for an opaque file already received on this device. */
    static View receivedSpeech(Context context, TextView message, boolean error) {
        return illustratedSpeech(context,message,error,false);
    }
    static View warningHeading(Context context,TextView heading){
        if(context.getResources().getConfiguration().fontScale<1.5f)
            return illustratedSpeech(context,heading,false,true);
        final var column=new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        final var portrait=new ImageView(context);
        portrait.setImageResource(R.drawable.settings_zorro_warning);
        portrait.setScaleType(ImageView.ScaleType.FIT_CENTER);
        portrait.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        column.addView(portrait,new LinearLayout.LayoutParams(dp(context,60),dp(context,60)));
        heading.setBackgroundResource(R.drawable.e_bg_bubble_limit_top);
        heading.setTextColor(context.getColor(R.color.e_on_bubble));
        heading.setGravity(Gravity.CENTER);
        heading.setPadding(dp(context,12),dp(context,15),dp(context,12),dp(context,10));
        column.addView(heading,match(context,8));
        return column;
    }
    private static View illustratedSpeech(Context context,TextView message,boolean error,boolean heading){
        final var row = new crypto.crab.app.purl.ui.ResponsiveIllustrationRow(context,
                error ? R.drawable.e_bg_bubble_stop_top : R.drawable.e_bg_bubble_limit_top, heading);
        row.setLayoutParams(match(context, 8));
        row.setBaselineAligned(false);
        final var portrait = new ImageView(context);
        portrait.setImageResource(error ? R.drawable.e_mascot_stop : R.drawable.settings_zorro_warning);
        if (error) portrait.setBackgroundResource(R.drawable.e_deco_spot_stop);
        portrait.setScaleType(ImageView.ScaleType.FIT_CENTER);
        portrait.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final var portraitPosition = new LinearLayout.LayoutParams(dp(context, heading?60:56), dp(context, heading?60:56));
        portraitPosition.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        portraitPosition.topMargin = dp(context, 6);
        row.addView(portrait, portraitPosition);
        message.setTextColor(context.getColor(R.color.e_on_bubble));
        message.setLineSpacing(0, 1.12f);
        message.setBackgroundResource(error ? R.drawable.e_bg_bubble_stop : R.drawable.e_bg_bubble_limit);
        message.setPaddingRelative(dp(context, 24), dp(context, 20), dp(context, 14), dp(context, 12));
        row.addView(message, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return row;
    }

    /** Full-width controls share the tallest wrapped label at the current reading width. */
    static LinearLayout localActions(Context context) {
        final var column = new LinearLayout(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                final int width = MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthSpec), MeasureSpec.EXACTLY);
                int tallest = 0;
                for (int i = 0; i < getChildCount(); i++) {
                    final var child = getChildAt(i);
                    child.measure(width, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                    tallest = Math.max(tallest, child.getMeasuredHeight());
                }
                for (int i = 0; i < getChildCount(); i++) getChildAt(i).getLayoutParams().height = tallest;
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    enum TransferStatus {
        ACK(R.string.live_ack_title, R.string.live_ack, R.drawable.b_ic_check_circle, R.drawable.e_ic_check,
                R.color.b_ok_container, R.color.b_on_ok_container, R.color.b_ok_container, R.color.e_kept_text),
        CANCELLING(R.string.live_cancelling, R.string.live_cancelling_detail, R.drawable.b_ic_hourglass, R.drawable.e_ic_wait,
                R.color.b_warn_container, R.color.b_on_warn_container, R.color.e_bubble_limit, R.color.e_route_pending),
        EXPIRED(R.string.live_expired_title, R.string.live_expired, R.drawable.b_ic_hourglass, R.drawable.e_ic_timer_off,
                R.color.b_warn_container, R.color.b_on_warn_container, R.color.e_bubble_limit, R.color.e_route_pending),
        FAILED(R.string.live_failed_title, R.string.live_failed, R.drawable.b_ic_error, R.drawable.e_ic_warning,
                R.color.b_error_container, R.color.b_on_error_container, R.color.e_bubble_stop, R.color.e_danger_text),
        LISTENING(R.string.live_wait_offer, R.string.live_stay_active, R.drawable.b_ic_info, R.drawable.e_ic_info,
                R.color.b_primary_container, R.color.b_on_primary_container, R.color.e_surface_selected, R.color.e_primary_text),
        WAITING(R.string.live_wait_peer, R.string.live_stay_active, R.drawable.b_ic_info, R.drawable.e_ic_info,
                R.color.b_primary_container, R.color.b_on_primary_container, R.color.e_surface_selected, R.color.e_primary_text);

        final int title, detail, clearIcon, zorroIcon, clearFill, clearText, zorroFill, zorroText;

        TransferStatus(int title, int detail, int clearIcon, int zorroIcon, int clearFill, int clearText,
                       int zorroFill, int zorroText) {
            this.title = title;
            this.detail = detail;
            this.clearIcon = clearIcon;
            this.zorroIcon = zorroIcon;
            this.clearFill = clearFill;
            this.clearText = clearText;
            this.zorroFill = zorroFill;
            this.zorroText = zorroText;
        }
    }

    static LinearLayout transferStatus(Context c, TransferStatus status) {
        final boolean z = zorro(c);
        final var panel = card(c, false);
        final int accent = c.getColor(z ? status.zorroText : status.clearText);
        final var background = new android.graphics.drawable.GradientDrawable();
        background.setColor(c.getColor(z ? status.zorroFill : status.clearFill));
        background.setCornerRadius(z ? c.getResources().getDimension(R.dimen.e_radius_panel) : dp(c, 16));
        if (z) background.setStroke(c.getResources().getDimensionPixelSize(R.dimen.e_stroke_panel), accent);
        panel.setBackground(background);
        final var heading = section(c, c.getText(status.title));
        heading.setPadding(0, 0, 0, dp(c, 2));
        if (!z) heading.setTextSize(17);
        heading.setTextColor(accent);
        final var glyph = c.getDrawable(z ? status.zorroIcon : status.clearIcon).mutate();
        glyph.setTint(accent);
        glyph.setBounds(0, 0, dp(c, 24), dp(c, 24));
        heading.setCompoundDrawablesRelative(glyph, null, null, null);
        heading.setCompoundDrawablePadding(dp(c, 10));
        panel.addView(heading);
        final var detail = line(c, c.getText(status.detail), 15, false, false);
        if (!z) detail.setTextColor(accent);
        panel.addView(detail);
        if (status == TransferStatus.CANCELLING) {
            final var bar = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
            bar.setIndeterminate(true);
            bar.setIndeterminateTintList(ColorStateList.valueOf(accent));
            bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            final var params = match(c, 10);
            params.height = dp(c, 6);
            panel.addView(bar, params);
        }
        return panel;
    }

    static LinearLayout card(Context c, boolean decision) {
        final var card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        card.setBackgroundResource(zorro(c) ? (decision ? R.drawable.e_bg_panel_selected : R.drawable.e_bg_panel_flat) : (decision ? R.drawable.b_bg_decision : R.drawable.b_bg_round16_outline));
        card.setLayoutParams(match(c, 12));
        return card;
    }

    static TextView line(Context c, CharSequence value, int sp, boolean bold, boolean muted) {
        final var t = new TextView(c);
        display(t, value);
        t.setTextSize(sp);
        t.setTextColor(muted ? soft(c) : ink(c));
        if (bold) t.setTypeface(zorro(c) ? Typeface.create("sans-serif-medium", Typeface.BOLD) : Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setSaveEnabled(false);
        t.setAutoLinkMask(0);
        t.setLinksClickable(false);
        t.setLayoutParams(match(c, 4));
        return t;
    }

    /** Status line of a pending decision: hourglass plus the localized "Decide" wording. */
    static TextView statusLine(Context c, @DrawableRes int icon, CharSequence label) {
        final var t = line(c, label, 14, true, false);
        t.setCompoundDrawablePadding(dp(c, 8));
        final Drawable d = c.getDrawable(icon);
        d.mutate().setTint(ink(c));
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(d, null, null, null);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    /** Section label ("Kept items"). */
    static TextView section(Context c, CharSequence value) {
        final var t = new TextView(c);
        t.setText(value);
        t.setTextSize(zorro(c) ? 20 : 15);
        t.setTypeface(zorro(c) ? Typeface.create("serif", Typeface.BOLD_ITALIC) : Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextColor(zorro(c) ? ink(c) : AppearanceResources.color(c, R.attr.purlLink));
        t.setPadding(0, dp(c, 16), 0, dp(c, 4));
        t.setAccessibilityHeading(true);
        t.setSaveEnabled(false);
        return t;
    }

    /** A clickable group is announced as a Button, as the original design's rows and tiles were buttons. */
    static void asButton(View v) {
        ViewCompat.setAccessibilityDelegate(v, new AccessibilityDelegateCompat() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
    }

    private static TextView plain(Context c, CharSequence value, int sp, boolean bold, boolean muted) {
        final var t = new TextView(c);
        display(t, value);
        t.setTextSize(sp);
        t.setTextColor(muted ? soft(c) : ink(c));
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", zorro(c) ? Typeface.BOLD : Typeface.NORMAL));
        t.setSaveEnabled(false);
        t.setAutoLinkMask(0);
        t.setLinksClickable(false);
        return t;
    }

    /** Leading glyph: Clear's tonal disc, Zorro's bare glyph (its rows carry no disc). */
    private static View lead(Context c, @DrawableRes int icon, boolean warn) {
        if (!zorro(c)) return iconDisc(c, icon, warn);
        final var image = new ImageView(c);
        image.setImageResource(icon);
        image.setTag(R.id.library_glyph, icon);
        image.setImageTintList(ColorStateList.valueOf(ink(c)));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        image.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 28), dp(c, 28)));
        return image;
    }

    /**
     * List row: leading disc/glyph, bold title, secondary lines, trailing chevron. The id, tag and click stay the caller's.
     * {@code roomy} drops the 72dp minimum and side padding for dialogs, which already inset their content.
     */
    static LinearLayout itemRow(Context c, @DrawableRes int icon, boolean warn, String title, String meta, boolean roomy, Runnable click) {
        final var row = new LinearLayout(c);
        // At large text or on a narrow window the facts (a number with its unit never separates) need the whole row width: they sit under the title.
        final var config = c.getResources().getConfiguration();
        final boolean below = config.fontScale >= 1.3f || config.screenWidthDp < 360;
        row.setOrientation(below ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        row.setGravity(below ? Gravity.START : Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(c, roomy ? 56 : 72));
        row.setPadding(dp(c, roomy ? 10 : 14), dp(c, 10), dp(c, roomy ? 6 : 10), dp(c, 10));
        row.setBackgroundResource(zorro(c) ? R.drawable.e_bg_panel_flat : R.drawable.b_bg_round16_outline);
        final var disc = lead(c, icon, warn);
        final var head = plain(c, title, 16, true, false);
        final var chevron = new ImageView(c);
        chevron.setImageResource(icon(c, R.drawable.b_ic_chevron_right, R.drawable.e_ic_chevron_right));
        chevron.setImageTintList(ColorStateList.valueOf(soft(c)));
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final var sub = meta.isEmpty() ? null : plain(c, meta, 14, false, true);
        final LinearLayout top = below ? new LinearLayout(c) : row;
        if (below) {
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        top.addView(disc);
        final LinearLayout column;
        if (below) column = null;
        else { column = new LinearLayout(c); column.setOrientation(LinearLayout.VERTICAL); column.addView(head); if (sub != null) column.addView(sub); }
        final var p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.setMarginStart(dp(c, roomy ? 10 : 14));
        p.setMarginEnd(dp(c, 6));
        top.addView(below ? head : column, p);
        top.addView(chevron, new LinearLayout.LayoutParams(dp(c, 24), dp(c, 24)));
        if (below && sub != null) row.addView(sub, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setClickable(true);
        row.setFocusable(true);
        row.setSaveEnabled(false);
        row.setLayoutParams(match(c, 8));
        row.setOnClickListener(v -> click.run());
        asButton(row);
        return row;
    }

    static LinearLayout itemRow(Context c, @DrawableRes int icon, String title, String meta, Runnable click) {
        return itemRow(c, icon, false, title, meta, false, click);
    }

    /** Action tile: icon disc over the label (Zorro: glyph beside the label); stacked tiles are full-width rows so labels stay whole. */
    static LinearLayout tile(Context c, @DrawableRes int icon, CharSequence label, boolean stacked) {
        final var t = new LinearLayout(c);
        final boolean row = stacked || zorro(c);
        t.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        t.setGravity(row ? (zorro(c) && !stacked ? Gravity.CENTER : Gravity.CENTER_VERTICAL) : Gravity.CENTER_HORIZONTAL);
        t.setMinimumHeight(dp(c, zorro(c) ? 56 : 72));
        t.setPadding(dp(c, 10), dp(c, 10), dp(c, 10), dp(c, 10));
        final var disc = lead(c, icon, false);
        t.addView(disc);
        final var text = plain(c, label, 15, zorro(c), false);
        text.setGravity(row ? Gravity.START : Gravity.CENTER_HORIZONTAL);
        final var p = row ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1) : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (row) p.setMarginStart(dp(c, 12)); else p.topMargin = dp(c, 6);
        t.addView(text, p);
        t.setBackgroundResource(zorro(c) ? R.drawable.e_bg_panel_flat : R.drawable.b_bg_round16_outline);
        t.setClickable(true);
        t.setFocusable(true);
        t.setSaveEnabled(false);
        t.setContentDescription(label);
        asButton(t);
        return t;
    }

    /** Pending stamp of a decision that has not been taken: pause glyph and word (Zorro's signal stamp). */
    static TextView pendingStamp(Context c) {
        final var t = plain(c, c.getString(R.string.library_stamp_pending), 14, true, false);
        t.setBackgroundResource(R.drawable.e_bg_stamp_signal);
        t.setPadding(dp(c, 10), dp(c, 4), dp(c, 12), dp(c, 4));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setCompoundDrawablePadding(dp(c, 6));
        final Drawable d = c.getDrawable(R.drawable.e_ic_pause);
        d.mutate().setTint(ink(c));
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(d, null, null, null);
        return t;
    }

    private static View meter(Context c, long done, long total, CharSequence name) {
        final var bar = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgress((int) Math.min(1000, Math.max(0, total <= 0 ? 0 : done * 1000 / total)));
        // The labelled fact above is the accessible node; the bar only draws it.
        bar.setContentDescription(name);
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final var p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 10));
        p.topMargin = dp(c, 6);
        bar.setLayoutParams(p);
        return bar;
    }

    /**
     * Storage card from the real owner status only. Each meter has its own named fact line (bytes, items) and no fact is repeated:
     * pending bytes and hidden cleanup follow, and the caller adds the existing retry command when cleanup is pending.
     */
    static LinearLayout quotaCard(Context c, OwnedLibraryClient.Status status) {
        final var card = card(c, false);
        final var title = section(c, c.getString(R.string.library_storage_title));
        title.setPadding(0, 0, 0, dp(c, 4));
        card.addView(title);
        final String bytes = c.getString(R.string.library_meter_bytes, status.kept());
        final var bytesLine = line(c, bytes, 15, true, false);
        card.addView(bytesLine);
        final var bytesBar = meter(c, status.kept(), 256L * 1024 * 1024, bytes);
        bytesBar.setId(R.id.library_meter_bytes_bar);
        card.addView(bytesBar);
        final String items = c.getString(R.string.library_meter_items, status.items());
        final var itemsLine = line(c, items, 15, true, false);
        ((LinearLayout.LayoutParams) itemsLine.getLayoutParams()).topMargin = dp(c, 10);
        card.addView(itemsLine);
        final var itemsBar = meter(c, status.items(), 128, items);
        itemsBar.setId(R.id.library_meter_items_bar);
        card.addView(itemsBar);
        card.addView(line(c, c.getString(R.string.library_pending_bytes, status.pending()), 14, false, true));
        if (status.tombstones() > 0) card.addView(line(c, c.getString(R.string.library_pending_cleanup, status.tombstones()), 14, true, false));
        return card;
    }

    /** The image-bearing glyph when the approved summary counted at least one image occurrence; the document glyph otherwise (text-only and unknown). */
    @DrawableRes static int postGlyph(Context c, LibrarySummary.Summary summary) {
        final boolean images = summary != null && summary.images() > 0;
        return images ? icon(c, R.drawable.b_ic_image, R.drawable.e_ic_image) : icon(c, R.drawable.b_ic_file, R.drawable.e_ic_file);
    }

    /** A row inside one grouped card (Zorro's Kept list): no outline of its own, divided from its neighbours by the card. */
    static LinearLayout groupedRow(Context c, @DrawableRes int icon, String title, String meta, boolean clickable, Runnable click) {
        final var row = itemRow(c, icon, false, title, meta, false, click);
        row.setBackgroundResource(R.drawable.e_bg_row_focus);
        row.setPadding(0, dp(c, 10), 0, dp(c, 10));
        row.setMinimumHeight(dp(c, 56));
        row.setLayoutParams(match(c, 0));
        if (!clickable) {
            row.setClickable(false);
            row.setFocusable(false);
            row.setOnClickListener(null);
            ViewCompat.setAccessibilityDelegate(row, null);
        }
        return row;
    }

    /** Stamp and its caption: side by side normally; at large text or on a narrow window the caption (a number with its unit) takes the full width under the stamp. */
    static LinearLayout stampHead(Context c, View stamp, View caption) {
        final var config = c.getResources().getConfiguration();
        final boolean stack = config.fontScale >= 1.3f || config.screenWidthDp < 360;
        final var head = new LinearLayout(c);
        head.setOrientation(stack ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        head.setGravity(stack ? Gravity.START : Gravity.CENTER_VERTICAL);
        head.addView(stamp);
        final var p = stack ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        if (stack) p.topMargin = dp(c, 4); else p.setMarginStart(dp(c, 10));
        head.addView(caption, p);
        return head;
    }

    /** One card with a heading and divided rows (the design's Kept list). */
    static LinearLayout groupedCard(Context c, CharSequence heading, java.util.List<View> rows) {
        final var card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setId(R.id.library_kept_card);
        card.setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));
        card.setBackgroundResource(R.drawable.e_bg_panel_flat);
        card.setLayoutParams(match(c, 12));
        final var title = section(c, heading);
        title.setPadding(0, dp(c, 8), 0, dp(c, 4));
        card.addView(title);
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) {
                final var divider = new View(c);
                divider.setBackgroundResource(R.drawable.e_bg_divider);
                divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                final var p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 2) * 3 / 4));
                p.topMargin = dp(c, 2);
                p.bottomMargin = dp(c, 2);
                divider.setLayoutParams(p);
                card.addView(divider);
            }
            card.addView(rows.get(i));
        }
        return card;
    }

    /**
     * Work in progress (both skins): status line with the in-progress glyph, the dashed no-estimate progress track and optional reason, with
     * Cancel inside the card. {@code cancel} is null while the work can no longer be cancelled.
     */
    static LinearLayout workingCard(Context c, CharSequence title, CharSequence reason, View cancel) {
        return workingCard(c, title, reason, cancel, true);
    }

    static LinearLayout workingCard(Context c, CharSequence title, CharSequence reason, View cancel, boolean showReason) {
        final var card = card(c, false);
        card.setId(R.id.library_working_card);
        card.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        final var head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        final var glyph = new ImageView(c);
        glyph.setImageResource(icon(c, R.drawable.b_ic_hourglass, R.drawable.e_ic_progress));
        glyph.setTag(R.id.library_glyph, icon(c, R.drawable.b_ic_hourglass, R.drawable.e_ic_progress));
        glyph.setImageTintList(ColorStateList.valueOf(zorro(c) ? c.getColor(R.color.e_route_pending) : ink(c)));
        glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        head.addView(glyph, new LinearLayout.LayoutParams(dp(c, 24), dp(c, 24)));
        final var label = line(c, title, 16, true, false);
        if (zorro(c)) label.setTextColor(c.getColor(R.color.e_route_pending));
        final var lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMarginStart(dp(c, 12));
        head.addView(label, lp);
        card.addView(head);
        appendWorkingProgress(c, card, reason, cancel, showReason);
        return card;
    }

    static void appendWorkingProgress(Context c, LinearLayout card, CharSequence reason, View cancel) {
        appendWorkingProgress(c, card, reason, cancel, true);
    }

    static void appendWorkingProgress(Context c, LinearLayout card, CharSequence reason, View cancel, boolean showReason) {
        final var track = new ImageView(c);
        track.setId(R.id.library_working_progress);
        track.setContentDescription(reason);
        track.setScaleType(ImageView.ScaleType.FIT_XY);
        if (zorro(c)) track.setImageResource(R.drawable.e_bg_progress_indeterminate);
        else {
            track.setImageResource(R.drawable.b_bg_pill);
            track.setImageTintList(ColorStateList.valueOf(c.getColor(R.color.b_primary_container)));
        }
        final var tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 8));
        tp.topMargin = dp(c, 12);
        track.setLayoutParams(tp);
        card.addView(track);
        if (showReason) card.addView(line(c, reason, 14, false, true));
        if (cancel != null) card.addView(cancel);
    }

    /** Retain the original Library row semantics while it waits on its owner. */
    static void disableLandingRow(View row) {
        row.setEnabled(false);
        row.setFocusable(false);
        muteLandingContent(row, soft(row.getContext()));
    }

    private static void muteLandingContent(View view, int color) {
        if (view instanceof TextView text) text.setTextColor(color);
        if (view instanceof ImageView icon) icon.setAlpha(0.72f);
        if (view instanceof ViewGroup group)
            for (int i = 0; i < group.getChildCount(); i++)
                muteLandingContent(group.getChildAt(i), color);
    }

    /** Route pill: Direct or Tor, with a leading icon and the same localized words as the route control. */
    static TextView routePill(Context c, boolean tor) {
        final var t = new TextView(c);
        t.setText(tor ? R.string.live_tor : R.string.live_direct);
        t.setTextSize(14);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(c, 32));
        t.setPadding(dp(c, 10), dp(c, 4), dp(c, 12), dp(c, 4));
        t.setCompoundDrawablePadding(dp(c, 6));
        final Drawable d = c.getDrawable(zorro(c) ? (tor ? R.drawable.e_ic_tor : R.drawable.e_ic_direct) : (tor ? R.drawable.b_ic_tor : R.drawable.b_ic_globe));
        final int color = zorro(c) ? c.getColor(R.color.e_on_header_band) : c.getColor(tor ? R.color.b_on_tor_container : R.color.b_on_direct_container);
        d.mutate().setTint(color);
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(d, null, null, null);
        t.setTextColor(color);
        if (zorro(c)) {
            t.setBackgroundResource(R.drawable.e_bg_stamp_primary);
        } else {
            t.setBackgroundResource(R.drawable.b_bg_pill);
            t.setBackgroundTintList(ColorStateList.valueOf(c.getColor(tor ? R.color.b_tor_container : R.color.b_direct_container)));
        }
        final var p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(c, 8);
        t.setLayoutParams(p);
        t.setSaveEnabled(false);
        return t;
    }

    /** Direction header of the live screen: icon disc, title and the route pill's host row. */
    static LinearLayout directionHeader(Context c, @DrawableRes int icon, CharSequence title) {
        final var row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(match(c, 4));
        row.addView(iconDisc(c, icon, false));
        final var t = new TextView(c);
        t.setText(title);
        t.setTextSize(zorro(c) ? 22 : 20);
        t.setTypeface(zorro(c) ? Typeface.create("serif", Typeface.BOLD_ITALIC) : Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextColor(ink(c));
        t.setAccessibilityHeading(true);
        t.setSaveEnabled(false);
        final var p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.setMarginStart(dp(c, 12));
        row.addView(t, p);
        return row;
    }

    /** Bordered metadata box for offers/confirmations: one labelled row per exact fact. */
    static LinearLayout metadata(Context c) {
        final var box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
        box.setBackgroundResource(zorro(c) ? R.drawable.e_bg_well : R.drawable.b_bg_round12);
        if (!zorro(c)) box.setBackgroundTintList(ColorStateList.valueOf(c.getColor(R.color.b_surface_container)));
        box.setLayoutParams(match(c, 8));
        return box;
    }
}
