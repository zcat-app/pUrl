package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ViewerDestination;

/**
 * Presentation of the archive Links list and its unavailable states (B {@code screen_archive_links_error}, E {@code screen_archive}
 * rows). Views only: the controller owns the document, generation and interactive guards, the immutable index selection and the
 * canonical destination; nothing here opens, resolves or routes.
 */
final class ViewerLinksUi {
    private ViewerLinksUi() { }

    /**
     * The Links list. The skin dialogs scroll their whole content, and a plain ListView inside such a scroller is measured one row tall;
     * this list takes up to half of the screen's height itself and scrolls its own rows, so every row is reachable and the dialog's Close
     * follows it.
     */
    static android.widget.ListView list(Context c, android.widget.ListAdapter adapter) {
        return list(c, adapter, 0.5f);
    }

    static android.widget.ListView list(Context c, android.widget.ListAdapter adapter, float viewportFraction) {
        final android.widget.ListView list = new android.widget.ListView(c) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                final int cap = Math.round(getResources().getConfiguration().screenHeightDp * getResources().getDisplayMetrics().density * viewportFraction);
                final int mode = View.MeasureSpec.getMode(heightSpec);
                if (mode == View.MeasureSpec.EXACTLY) super.onMeasure(widthSpec, heightSpec);
                else super.onMeasure(widthSpec, View.MeasureSpec.makeMeasureSpec(mode == View.MeasureSpec.AT_MOST
                        ? Math.min(cap, View.MeasureSpec.getSize(heightSpec)) : cap, View.MeasureSpec.AT_MOST));
            }
        };
        list.setAdapter(adapter);
        list.setVerticalScrollBarEnabled(true);
        list.setDivider(null);
        return list;
    }

    private static int dp(Context c, float value) { return Math.round(value * c.getResources().getDisplayMetrics().density); }

    private static int ink(Context c, boolean zorro) { return c.getColor(zorro ? R.color.e_ink : R.color.b_on_bg); }

    private static TextView text(Context c, boolean zorro, int style, boolean mono) {
        final TextView view = mono ? new ViewerUrlTextView(c) : new TextView(c);
        view.setTextAppearance(style);
        view.setTextDirection(View.TEXT_DIRECTION_LTR);
        return view;
    }

    private static ImageView glyph(Context c, int drawable, int color, float size) {
        final ImageView view = new ImageView(c);
        final Drawable d = c.getDrawable(drawable);
        if (d != null) { d.mutate().setTint(color); d.setAutoMirrored(true); view.setImageDrawable(d); }
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(c, size), dp(c, size)));
        return view;
    }

    static int kindGlyph(boolean zorro, ViewerDestination.Kind kind) {
        return switch (kind) {
            case ONION -> zorro ? R.drawable.e_ic_tor : R.drawable.b_ic_tor;
            case UNSUPPORTED_I2P -> zorro ? R.drawable.e_ic_i2p : R.drawable.b_ic_i2p;
            case INVALID -> zorro ? R.drawable.e_ic_link : R.drawable.b_ic_link;
            default -> zorro ? R.drawable.e_ic_globe : R.drawable.b_ic_globe;
        };
    }

    /** The views of one link row, kept as its tag so a recycled row is rebound instead of rebuilt. */
    private static final class RowViews {
        ImageView icon; TextView kind, label; ViewerUrlTextView url; boolean zorro;
    }

    /**
     * One link row: kind glyph and label, the link's own label (when it has one), the full destination in monospace with the viewer's
     * break rule, and a chevron. The whole row is the 48dp target the list provides and is the view with {@link android.R.id#text1}, the
     * id the platform list row had; its spoken text is the canonical lines. {@code recycled} is a row this method returned for the same
     * skin (a list's {@code convertView}), which is rebound in place; any other value builds a new row.
     */
    static View row(Context c, boolean zorro, View recycled, ViewerDestination.Kind kind, String kindLabel, String label, String url) {
        final RowViews views;
        final LinearLayout row;
        if (recycled instanceof LinearLayout old && old.getTag() instanceof RowViews held && held.zorro == zorro) { row = old; views = held; }
        else {
            row = new LinearLayout(c);
            row.setId(android.R.id.text1);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setMinimumHeight(dp(c, 48));
            row.setPadding(dp(c, 16), dp(c, 10), dp(c, 12), dp(c, 10));
            views = new RowViews();
            views.zorro = zorro;
            // The kind glyph, its word and the chevron share the first line, so the label and the whole destination below use the full row width
            // (a narrow column at large text would otherwise leave room for only a few characters of the address).
            final LinearLayout head = new LinearLayout(c);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            views.icon = glyph(c, kindGlyph(zorro, kind), ink(c, zorro), 24);
            ((LinearLayout.LayoutParams) views.icon.getLayoutParams()).setMarginEnd(dp(c, 8));
            head.addView(views.icon);
            views.kind = text(c, zorro, zorro ? R.style.E_Purl_Text_Label : R.style.B_Text_Label, false);
            head.addView(views.kind, new LinearLayout.LayoutParams(0, -2, 1));
            final ImageView chevron = glyph(c, zorro ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right, ink(c, zorro), 24);
            ((LinearLayout.LayoutParams) chevron.getLayoutParams()).setMarginStart(dp(c, 8));
            head.addView(chevron);
            row.addView(head, new LinearLayout.LayoutParams(-1, -2));
            views.label = text(c, zorro, zorro ? R.style.E_Purl_Text_Body : R.style.B_Text_Body, false);
            views.label.setTypeface(views.label.getTypeface(), android.graphics.Typeface.BOLD);
            views.label.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
            row.addView(views.label, new LinearLayout.LayoutParams(-1, -2));
            views.url = (ViewerUrlTextView) text(c, zorro, zorro ? R.style.E_Purl_Text_Mono : R.style.B_Text_MonoSmall, true);
            views.url.unbounded(); // the list scrolls; no row clips its destination
            row.addView(views.url, new LinearLayout.LayoutParams(-1, -2));
            row.setTag(views);
        }
        final Drawable glyph = c.getDrawable(kindGlyph(zorro, kind));
        if (glyph != null) { glyph.mutate().setTint(ink(c, zorro)); glyph.setAutoMirrored(true); views.icon.setImageDrawable(glyph); }
        views.kind.setText(kindLabel);
        final boolean labelled = label != null && !label.isEmpty();
        views.label.setVisibility(labelled ? View.VISIBLE : View.GONE);
        views.label.setText(labelled ? label : "");
        ViewerUrlBreaks.show(views.url, url, ViewerUrlBreaks.Kind.URL, false);
        row.setContentDescription(kindLabel + "\n" + (labelled ? label + "\n" : "") + url);
        return row;
    }

    /**
     * An unavailable Links state (B's tonal error box with "Why links can be unavailable"; E in its stop banner): the state's own existing
     * message in the box, then the existing explanations of the other three states, each with its severity glyph. No retry or action is offered.
     */
    static View stateView(Context c, boolean zorro, int stateMessage) {
        final LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 2), dp(c, 8), dp(c, 2), dp(c, 8)); // the dialog's own padding frames the content; no second inset narrows the explanations
        final boolean none = stateMessage == R.string.archive_links_empty;
        final LinearLayout tone = new LinearLayout(c);
        tone.setOrientation(LinearLayout.HORIZONTAL);
        tone.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        tone.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        final int toneInk;
        if (zorro) {
            tone.setBackgroundResource(none ? R.drawable.e_bg_bubble_banner_tip : R.drawable.e_bg_bubble_banner_stop);
            toneInk = c.getColor(none ? R.color.e_kept_text : R.color.e_on_bubble);
        } else {
            tone.setBackgroundResource(R.drawable.b_bg_round12);
            tone.setBackgroundTintList(ColorStateList.valueOf(c.getColor(none ? R.color.b_surface_container : R.color.b_error_container)));
            toneInk = c.getColor(none ? R.color.b_on_bg : R.color.b_on_error_container);
        }
        final ImageView toneIcon = glyph(c, none ? (zorro ? R.drawable.e_ic_info : R.drawable.b_ic_info) : (zorro ? R.drawable.e_ic_block : R.drawable.b_ic_error), toneInk, 20);
        ((LinearLayout.LayoutParams) toneIcon.getLayoutParams()).setMarginEnd(dp(c, 12));
        ((LinearLayout.LayoutParams) toneIcon.getLayoutParams()).topMargin = dp(c, 2);
        tone.addView(toneIcon);
        final TextView message = text(c, zorro, zorro ? R.style.E_Purl_Text_Body : R.style.B_Text_Body, false);
        message.setText(stateMessage);
        message.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
        message.setTextColor(toneInk);
        tone.addView(message, new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(tone, new LinearLayout.LayoutParams(-1, -2));
        final TextView why = text(c, zorro, zorro ? R.style.E_Purl_Text_Title : R.style.B_Text_TitleSmall, false);
        why.setText(R.string.archive_links_why);
        why.setAccessibilityHeading(true);
        why.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
        final var whyParams = new LinearLayout.LayoutParams(-1, -2);
        whyParams.topMargin = dp(c, 16); whyParams.bottomMargin = dp(c, 8);
        box.addView(why, whyParams);
        final int[][] reasons = {
                {R.string.archive_links_limited, zorro ? R.drawable.e_ic_warning : R.drawable.b_ic_warning},
                {R.string.archive_links_unavailable, zorro ? R.drawable.e_ic_warning : R.drawable.b_ic_warning},
                {R.string.archive_links_empty, zorro ? R.drawable.e_ic_info : R.drawable.b_ic_info},
                {R.string.archive_links_failed, zorro ? R.drawable.e_ic_block : R.drawable.b_ic_error}};
        for (final int[] reason : reasons) {
            if (reason[0] == stateMessage) continue; // the box above already states this one; the list explains the other states
            final LinearLayout line = new LinearLayout(c);
            line.setOrientation(LinearLayout.HORIZONTAL);
            final ImageView icon = glyph(c, reason[1], ink(c, zorro), 20);
            ((LinearLayout.LayoutParams) icon.getLayoutParams()).setMarginEnd(dp(c, 12));
            ((LinearLayout.LayoutParams) icon.getLayoutParams()).topMargin = dp(c, 2);
            line.addView(icon);
            final TextView reasonText = text(c, zorro, zorro ? R.style.E_Purl_Text_Body : R.style.B_Text_Body, false);
            reasonText.setText(reason[0]);
            reasonText.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
            line.addView(reasonText, new LinearLayout.LayoutParams(0, -2, 1));
            final var lineParams = new LinearLayout.LayoutParams(-1, -2);
            lineParams.bottomMargin = dp(c, 10);
            box.addView(line, lineParams);
        }
        final var scroll = new android.widget.ScrollView(c);
        scroll.addView(box, new android.widget.ScrollView.LayoutParams(-1, -2));
        return scroll;
    }
}
