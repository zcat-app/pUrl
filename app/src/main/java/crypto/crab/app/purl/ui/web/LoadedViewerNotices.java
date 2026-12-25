package crypto.crab.app.purl.ui.web;

import static android.view.View.GONE;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.Spanned;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Consumer;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.OperationFailure;
import crypto.crab.app.purl.ui.web.WebActivity.ViewerRoute;

/** Collapses the loaded viewer's diagnostics while keeping its active disclosures and actions reachable. */
final class LoadedViewerNotices {
    private final View root;
    private final boolean zorro;
    private TorWarningLead torLead;
    private final ShareScrollView scroller;
    private final ViewerWarningRow warnings;
    private Notice dns;
    private Runnable restoreOfflineActions;
    private final Notice script, forms, cookies, inspectionFailure;
    private final TextView i2pWarning;
    private Notice i2pLimit, i2pForms, lookupFailure;
    private CharSequence currentI2pLimit = "";

    LoadedViewerNotices(View root, ViewerRoute route, Consumer<View> openI2pPrivacy) {
        this.root = root;
        zorro = ViewerPresentation.zorro(root);
        scroller = root.findViewById(R.id.viewer_notices);
        final LinearLayout stage = (LinearLayout) scroller.getParent();
        warnings = new ViewerWarningRow(root.getContext());
        warnings.setId(R.id.viewer_active_warnings);
        warnings.setVisibility(GONE);
        stage.addView(warnings, stage.indexOfChild(scroller),
                new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));

        if (route == ViewerRoute.TOR) bindTorWarning();
        script = new Notice(root.findViewById(R.id.tor_javascript_panel), R.id.tor_javascript_notice,
                R.string.js_title, false, R.id.tor_javascript_choice);
        forms = new Notice(root.findViewById(R.id.native_forms_notice), R.id.native_forms_status,
                R.string.forms_section_title, false, R.id.native_forms_enable, R.id.native_forms_javascript, R.id.native_forms_help);
        cookies = new Notice(root.findViewById(R.id.redirect_cookie_notice), R.id.info_view,
                R.string.viewer_details_short, false);
        inspectionFailure = new Notice(root.findViewById(R.id.request_body_failure_notice), R.id.info_view,
                R.string.viewer_request_inspection, false);
        i2pWarning = route == ViewerRoute.I2P ? i2pWarning(root.getContext(), zorro, openI2pPrivacy) : null;
    }

    // A Direct entry can become Tor after onion confirmation. Keep the existing banner,
    // dismissal owner and warning row when that happens.
    void bindTorWarning() {
        if (dns != null) return;
        torLead = root.findViewById(R.id.tor_privacy_notice);
        final View banner = root.findViewById(R.id.tor_privacy_banner);
        dns = new Notice(banner != null ? banner : torLead, 0, 0, false);
    }

    void showLookupFailure(TextView action, int message) {
        final var palette = windowPalette();
        final var copy = failureText(palette, zorro, root.getContext().getString(message));
        if (lookupFailure == null) {
            var context = root.getContext();
            var card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(12), dp(12), dp(12));
            var text = new TextView(context);
            text.setId(R.id.web_dns_failure_message);
            text.setTextSize(16);
            OperationFailure.surface(palette, zorro, card, text);
            text.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            text.setPadding(0, 0, 0, dp(8));
            text.setText(copy);
            action.setId(R.id.web_dns_failure_action);
            card.addView(text, MATCH_PARENT, WRAP_CONTENT);
            card.addView(action, MATCH_PARENT, WRAP_CONTENT);
            ((ViewGroup) scroller.getChildAt(0)).addView(card, 0, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
            lookupFailure = new Notice(card, R.id.web_dns_failure_message, R.string.web_dns_title, true,
                    R.id.web_dns_failure_action);
        } else {
            lookupFailure.view.<TextView>findViewById(R.id.web_dns_failure_message).setText(copy);
            lookupFailure.view.setVisibility(View.VISIBLE);
        }
        if (message == R.string.web_dns_offline) emphasizeLoad(palette);
        else restoreLookupActions();
        lookupFailure.place(isCollapsed(), 0);
        if (isCollapsed()) warnings.showFirst();
    }

    // WebView can reset live qualifiers after inflation. Keep the Activity's selected palette.
    private Context windowPalette() {
        final var context = root.getContext();
        return ViewerPresentation.activityOf(context)
                instanceof crypto.crab.app.purl.ui.AppearanceActivity owner ? owner.presentationPalette() : context;
    }

    static CharSequence failureText(Context palette, boolean zorro, String text) {
        final var styled = OperationFailure.copy(palette, zorro, text);
        final var glyph = palette.getDrawable(zorro ? R.drawable.e_ic_block : R.drawable.b_ic_error).mutate();
        glyph.setTint(OperationFailure.accent(palette, zorro));
        final int size = palette.getResources().getDimensionPixelSize(R.dimen.notice_glyph);
        final int gap = Math.round(8 * palette.getResources().getDisplayMetrics().density);
        final int body = text.indexOf('\n') + 1;
        styled.setSpan(new ViewerPresentation.RouteGlyphSpan(glyph, size, gap, 0),
                0, body > 0 ? body : styled.length(), Spanned.SPAN_PARAGRAPH);
        if (body > 0) styled.setSpan(new android.text.style.LeadingMarginSpan.Standard(size + gap),
                body, styled.length(), Spanned.SPAN_PARAGRAPH);
        return styled;
    }

    // Keep both original views and their focus, listeners, sizing and accessibility roles.
    // The DNS action can be reused for a different reason during the same visit.
    private void emphasizeLoad(Context palette) {
        if (restoreOfflineActions != null) return;
        final ViewerWordButton load = root.findViewById(R.id.tor_load_page);
        final TextView change = lookupFailure.view.findViewById(R.id.web_dns_failure_action);
        final var fill = load.getBackgroundTintList();
        final var label = load.getTextColors();
        final var icon = load.getIconTint();
        final int stroke = load.getStrokeWidth();
        final var background = change.getBackground();
        final var colors = change.getTextColors();
        final var typeface = change.getTypeface();
        final int flags = change.getPaintFlags();
        final var animator = change.getStateListAnimator();
        final var restorePanel = styleRecoveryPanel(palette);
        final var restoreDock = alignRecoveryActions(palette);
        final var strip = PrivateViewerStatusStrip.find(root);
        if (strip != null) strip.showOfflineEdges(palette);
        restoreOfflineActions = () -> {
            restorePanel.run();
            restoreDock.run();
            if (strip != null) strip.showOfflineEdges(null);
            load.setBackgroundTintList(fill);
            load.setTextColor(label);
            load.setIconTint(icon);
            load.setStrokeWidth(stroke);
            change.setBackground(background);
            change.setTextColor(colors);
            change.setTypeface(typeface);
            change.setPaintFlags(flags);
            change.setStateListAnimator(animator);
        };

        load.setBackgroundTintList(palette.getColorStateList(zorro ? R.color.e_btn_bg_primary : R.color.b_btn_filled_bg));
        final var ink = palette.getColorStateList(zorro ? R.color.e_btn_text_primary : R.color.b_btn_filled_fg);
        load.setTextColor(ink);
        load.setIconTint(ink);
        if (!zorro) load.setStrokeWidth(0);

        final int link = palette.getColor(zorro ? R.color.e_primary_text : R.color.b_on_error_container);
        final var focus = new android.graphics.drawable.GradientDrawable();
        focus.setCornerRadius(dp(zorro ? 6 : 24));
        focus.setStroke(dp(2), link);
        final var states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focus);
        states.addState(new int[]{android.R.attr.state_pressed}, focus);
        change.setStateListAnimator(null);
        change.setBackground(states);
        change.setTextColor(link);
        change.setTypeface(android.graphics.Typeface.DEFAULT);
        change.setPaintFlags(flags | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
    }

    private Runnable alignRecoveryActions(Context palette) {
        final View bar = root.findViewById(R.id.viewer_state_bar);
        final int start = bar.getPaddingStart(), end = bar.getPaddingEnd();
        final View load = root.findViewById(R.id.tor_load_page);
        final var margins = (ViewGroup.MarginLayoutParams) load.getLayoutParams();
        final int gutter = palette.getResources().getDimensionPixelSize(zorro ? R.dimen.e_gutter : R.dimen.b_gutter);
        bar.setPaddingRelative(gutter - margins.getMarginStart(), bar.getPaddingTop(),
                gutter - margins.getMarginEnd(), bar.getPaddingBottom());

        // Clear's text-scaled request count grows above the other icon wells at 200%.
        // Reserve that height for all four wells so all captions share a baseline.
        final int[] ids = {R.id.action_reload_icon_pill, R.id.add_address_icon_pill,
                R.id.advanced_icon_pill, R.id.viewer_network_details_toggle_icon_pill};
        final int[] previous = new int[ids.length];
        final boolean large = palette.getResources().getConfiguration().fontScale >= ViewerPresentation.LARGEST_TEXT;
        if (!zorro && large) {
            final TextView count = root.findViewById(R.id.request_counter_value);
            final var metrics = count.getPaint().getFontMetricsInt();
            final int height = metrics.bottom - metrics.top + count.getPaddingTop() + count.getPaddingBottom();
            for (int i = 0; i < ids.length; i++) {
                final View well = root.findViewById(ids[i]);
                previous[i] = well.getMinimumHeight();
                well.setMinimumHeight(Math.max(previous[i], height));
            }
        }
        return () -> {
            bar.setPaddingRelative(start, bar.getPaddingTop(), end, bar.getPaddingBottom());
            if (!zorro && large) for (int i = 0; i < ids.length; i++)
                root.findViewById(ids[i]).setMinimumHeight(previous[i]);
        };
    }

    private Runnable styleRecoveryPanel(Context palette) {
        final View card = lookupFailure.view;
        final TextView message = card.findViewById(R.id.web_dns_failure_message);
        final int oldBreaks = message.getBreakStrategy();
        final int oldHyphenation = message.getHyphenationFrequency();
        final var config = palette.getResources().getConfiguration();
        final boolean balance = zorro && (config.screenWidthDp >= 600 || config.fontScale >= ViewerPresentation.LARGEST_TEXT);
        if (balance) {
            message.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
            message.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        }
        final View slot = lookupFailure.marker == null ? card : lookupFailure.marker;
        final var layout = (LinearLayout.LayoutParams) slot.getLayoutParams();
        final var originalLayout = new LinearLayout.LayoutParams(layout);
        if (zorro) {
            // This notice is app guidance, outside the padded column that owns Network details.
            final int gutter = palette.getResources().getDimensionPixelSize(R.dimen.e_gutter);
            layout.setMarginStart(gutter);
            layout.setMarginEnd(gutter);
            card.setPaddingRelative(dp(16), dp(14), dp(16), dp(14));
        }
        layout.topMargin = dp(8);
        slot.setLayoutParams(layout);

        // Keep the entire details action within its single outer card.
        final View details = root.findViewById(R.id.viewer_state_details);
        final var detailBackground = details.getBackground();
        final var detailTint = details.getBackgroundTintList();
        final var params = (LinearLayout.LayoutParams) details.getLayoutParams();
        final int top = params.topMargin;
        final var column = (View) details.getParent();
        final int start = column.getPaddingStart(), end = column.getPaddingEnd();
        final int above = column.getPaddingTop(), below = column.getPaddingBottom();
        column.setPaddingRelative(0, 0, 0, 0);
        params.topMargin = 0;
        details.setLayoutParams(params);
        final var selection = new android.util.TypedValue();
        details.setBackgroundTintList(null);
        if (palette.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, selection, true))
            details.setBackgroundResource(selection.resourceId);
        else details.setBackground(null);
        return () -> {
            card.setPadding(dp(12), dp(12), dp(12), dp(12));
            final View currentSlot = lookupFailure.marker == null ? card : lookupFailure.marker;
            currentSlot.setLayoutParams(originalLayout);
            if (balance) {
                message.setBreakStrategy(oldBreaks);
                message.setHyphenationFrequency(oldHyphenation);
            }
            details.setBackground(detailBackground);
            details.setBackgroundTintList(detailTint);
            params.topMargin = top;
            details.setLayoutParams(params);
            column.setPaddingRelative(start, above, end, below);
        };
    }

    private void restoreLookupActions() {
        if (restoreOfflineActions == null) return;
        restoreOfflineActions.run();
        restoreOfflineActions = null;
    }

    void clearLookupFailure() {
        if (lookupFailure == null) return;
        restoreLookupActions();
        lookupFailure.place(false);
        ((ViewGroup) lookupFailure.view.getParent()).removeView(lookupFailure.view);
        lookupFailure = null;
    }

    void update(boolean collapsed, boolean scriptDisclosure, boolean formsDisclosure) {
        if (collapsed != isCollapsed()) warnings.showFirst();
        if (torLead != null) torLead.setFixedPreview(collapsed);
        if (i2pWarning != null) updateI2pNotices(collapsed);
        if (dns != null) dns.place(collapsed);
        if (lookupFailure != null) lookupFailure.place(collapsed, 0);
        script.place(collapsed && scriptDisclosure);
        forms.place(collapsed && formsDisclosure);
        cookies.place(collapsed);
        inspectionFailure.place(collapsed);
        ViewerPresentation.setVisible(i2pWarning, collapsed);
        ViewerPresentation.setVisible(warnings, collapsed);
        ViewerPresentation.setVisible(scroller, !collapsed);
    }

    private void updateI2pNotices(boolean collapsed) {
        // I2P creates these views after the common Activity has installed this presenter.
        final View limitPanel = root.findViewById(R.id.i2p_visit_limit_panel);
        final View forms = root.findViewById(R.id.i2p_connection_forms_notice);
        if (i2pLimit == null && limitPanel != null) i2pLimit = new Notice(limitPanel,
                R.id.i2p_visit_notice, R.string.i2p_visit_title, true);
        if (i2pForms == null && forms != null) i2pForms = new Notice(forms,
                R.id.i2p_connection_forms_limits, R.string.forms_section_title, false, R.id.i2p_connection_forms_script);
        if (i2pLimit != null) {
            i2pLimit.place(collapsed, 0);
            final TextView text = root.findViewById(R.id.i2p_visit_notice);
            final CharSequence limit = collapsed && i2pLimit.view.getVisibility() == View.VISIBLE
                    ? text.getText() : "";
            if (!TextUtils.equals(currentI2pLimit, limit)) {
                currentI2pLimit = limit;
                if (limit.length() != 0) warnings.showFirst();
            }
        }
        if (i2pForms != null) i2pForms.place(collapsed);
        ViewerPresentation.setVisible(root.findViewById(R.id.i2p_loaded_options), collapsed);
    }

    boolean isCollapsed() {
        return scroller.getVisibility() == GONE;
    }

    static boolean canCollapse(boolean pageVisible, ViewerPageState.Outcome outcome, ViewerNetworkDisplay.Stage stage) {
        return pageVisible && outcome == ViewerPageState.Outcome.LOADED
                && (stage == ViewerNetworkDisplay.Stage.READY || stage == ViewerNetworkDisplay.Stage.DIRECT);
    }

    /**
     * Following a link inside an already loaded page keeps the diagnostics folded while the next page loads, so the initial
     * Load/Options/Checks panel does not reappear over the page. Only an already collapsed viewer on a still available route
     * qualifies; a first Load, a failure or a lost route expands as before.
     */
    static boolean staysCollapsedWhileNavigating(boolean wasCollapsed, boolean pageVisible,
                                                 ViewerPageState.Outcome outcome, ViewerNetworkDisplay.Stage stage) {
        return wasCollapsed && pageVisible && outcome == ViewerPageState.Outcome.LOADING
                && (stage == ViewerNetworkDisplay.Stage.READY || stage == ViewerNetworkDisplay.Stage.DIRECT);
    }

    private TextView i2pWarning(Context context, boolean zorro, Consumer<View> open) {
        final var notice = new androidx.appcompat.widget.AppCompatTextView(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                final int contentWidth = MeasureSpec.getSize(widthSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight();
                if (contentWidth > 0) {
                    final CharSequence preview = ViewerWarningRow.twoLineText(this,
                            getContext().getText(R.string.viewer_i2p_dns_warning_short), contentWidth);
                    if (!TextUtils.equals(getText(), preview)) setText(preview);
                }
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        notice.setId(R.id.viewer_loaded_i2p_warning);
        notice.setContentDescription(context.getText(R.string.i2p_visit_privacy_limits));
        ViewerWarningRow.fitPreview(notice);
        notice.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        notice.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        notice.setPaddingRelative(dp(12), dp(8), dp(12), dp(8));
        notice.setCompoundDrawablePadding(dp(10));
        notice.setBackgroundResource(zorro ? R.drawable.e_bg_bubble_banner_limit : R.drawable.b_bg_round12);
        if (!zorro) notice.setBackgroundTintList(ColorStateList.valueOf(context.getColor(R.color.b_warn_container)));
        final int ink = context.getColor(zorro ? R.color.e_on_bubble : R.color.b_on_warn_container);
        notice.setTextColor(ink);
        notice.setCompoundDrawableTintList(ColorStateList.valueOf(ink));
        notice.setCompoundDrawablesRelativeWithIntrinsicBounds(
                zorro ? R.drawable.e_ic_warning : R.drawable.b_ic_warning, 0,
                zorro ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right_s, 0);
        notice.setFocusable(true);
        notice.setOnClickListener(open::accept);
        notice.setVisibility(GONE);
        warnings.addNotice(notice, notice, -1);
        return notice;
    }

    private int dp(int value) {
        return Math.round(value * root.getResources().getDisplayMetrics().density);
    }

    private final class Notice {
        private final View view;
        private final int messageId, title;
        private final boolean warning;
        private final int[] actions;
        private View marker;
        private ViewerNoticePreview preview;

        Notice(View view, int messageId, int title, boolean warning, int... actions) {
            this.view = view;
            this.messageId = messageId;
            this.title = title;
            this.warning = warning;
            this.actions = actions;
        }

        void place(boolean standalone) { place(standalone, -1); }

        void place(boolean standalone, int position) {
            if (view == null || standalone == (marker != null)) return;
            if (standalone) {
                final var owner = (ViewGroup) view.getParent();
                final int index = owner.indexOfChild(view);
                final var size = view.getLayoutParams();
                marker = new View(view.getContext());
                marker.setVisibility(GONE);
                owner.removeView(view);
                owner.addView(marker, index, size);
                TextView message = messageId == 0 ? null : view.findViewById(messageId);
                if (message == null && messageId != 0 && view instanceof TextView text) message = text;
                preview = message == null ? null : new ViewerNoticePreview(view, message, zorro, title, warning, actions);
                warnings.addNotice(view, preview == null ? view
                        : preview.withDismissButton(view.findViewById(R.id.native_forms_dismiss)), position);
            } else {
                final var owner = (ViewGroup) marker.getParent();
                final int index = owner.indexOfChild(marker);
                final var size = marker.getLayoutParams();
                if (preview != null) preview.dispose();
                warnings.removeNotice(view);
                owner.removeView(marker);
                owner.addView(view, index, size);
                marker = null;
                preview = null;
            }
        }
    }
}
