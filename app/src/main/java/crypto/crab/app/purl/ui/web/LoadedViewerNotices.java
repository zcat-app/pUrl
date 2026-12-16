package crypto.crab.app.purl.ui.web;

import static android.view.View.GONE;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Consumer;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity.ViewerRoute;

/** Collapses the loaded viewer's diagnostics while keeping its active disclosures and actions reachable. */
final class LoadedViewerNotices {
    private final View root;
    private final boolean zorro;
    private TorWarningLead torLead;
    private final ShareScrollView scroller;
    private final ViewerWarningRow warnings;
    private Notice dns;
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
        if (lookupFailure == null) {
            var context = root.getContext();
            var card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(12), dp(12), dp(12));
            card.setBackgroundResource(zorro ? R.drawable.e_bg_bubble_banner_limit : R.drawable.b_bg_round12);
            if (!zorro) card.setBackgroundTintList(context.getColorStateList(R.color.b_warn_container));
            var text = new TextView(context);
            text.setId(R.id.web_dns_failure_message);
            text.setTextSize(16);
            text.setTextColor(context.getColor(zorro ? R.color.e_on_bubble : R.color.b_on_warn_container));
            text.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            text.setPadding(0, 0, 0, dp(8));
            text.setText(message);
            action.setId(R.id.web_dns_failure_action);
            card.addView(text, MATCH_PARENT, WRAP_CONTENT);
            card.addView(action, MATCH_PARENT, WRAP_CONTENT);
            ((ViewGroup) scroller.getChildAt(0)).addView(card, 0, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
            lookupFailure = new Notice(card, R.id.web_dns_failure_message, R.string.web_dns_title, true,
                    R.id.web_dns_failure_action);
        } else {
            lookupFailure.view.<TextView>findViewById(R.id.web_dns_failure_message).setText(message);
            lookupFailure.view.setVisibility(View.VISIBLE);
        }
        lookupFailure.place(isCollapsed(), 0);
        if (isCollapsed()) warnings.showFirst();
    }

    void clearLookupFailure() {
        if (lookupFailure == null) return;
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
