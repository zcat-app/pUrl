package crypto.crab.app.purl.ui.web;

import static android.view.View.GONE;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.view.Gravity;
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
    private final LinearLayout stage, warnings;
    private final TorWarningLead torLead;
    private final ShareScrollView scroller, warningScroll;
    private final Notice dns, script, forms, cookies, inspectionFailure;
    private final TextView i2pWarning;
    private Notice i2pLimit, i2pForms;
    private CharSequence currentI2pLimit = "";

    LoadedViewerNotices(View root, ViewerRoute route, Consumer<View> openI2pPrivacy) {
        this.root = root;
        scroller = root.findViewById(R.id.viewer_notices);
        stage = (LinearLayout) scroller.getParent();
        warningScroll = new ShareScrollView(root.getContext());
        warningScroll.setId(R.id.viewer_active_warnings);
        warningScroll.setVisibility(GONE);
        warningScroll.setShare(ViewerPresentation.PAGE_SHARE_LARGE, 0);
        warningScroll.setNextNoticePeek(dp(20));
        warningScroll.setCollapseWhenEmpty(true);
        warningScroll.setVerticalScrollBarEnabled(true);
        warningScroll.setScrollbarFadingEnabled(false);
        warnings = new LinearLayout(root.getContext());
        warnings.setOrientation(LinearLayout.VERTICAL);
        warningScroll.addView(warnings, new android.widget.ScrollView.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        stage.addView(warningScroll, stage.indexOfChild(scroller),
                new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));

        final View banner = root.findViewById(R.id.tor_privacy_banner);
        torLead = route == ViewerRoute.TOR ? root.findViewById(R.id.tor_privacy_notice) : null;
        dns = new Notice(route != ViewerRoute.TOR ? null
                : banner != null ? banner : root.findViewById(R.id.tor_privacy_notice));
        script = new Notice(root.findViewById(R.id.tor_javascript_panel));
        forms = new Notice(root.findViewById(R.id.native_forms_notice));
        cookies = new Notice(root.findViewById(R.id.redirect_cookie_notice));
        inspectionFailure = new Notice(root.findViewById(R.id.request_body_failure_notice));
        i2pWarning = route == ViewerRoute.I2P ? i2pWarning(root.getContext(), ViewerPresentation.zorro(root), openI2pPrivacy) : null;
    }

    void update(boolean collapsed, boolean scriptDisclosure, boolean formsDisclosure) {
        if (collapsed != isCollapsed()) warningScroll.scrollTo(0, 0);
        if (torLead != null) torLead.setLoadedStageHeight(collapsed ? stage.getHeight() : 0);
        if (i2pWarning != null) updateI2pNotices(collapsed);
        dns.place(collapsed);
        script.place(collapsed && scriptDisclosure);
        forms.place(collapsed && formsDisclosure);
        cookies.place(collapsed);
        inspectionFailure.place(collapsed);
        ViewerPresentation.setVisible(i2pWarning, collapsed);
        ViewerPresentation.setVisible(warningScroll, collapsed);
        ViewerPresentation.setVisible(scroller, !collapsed);
    }

    private void updateI2pNotices(boolean collapsed) {
        // I2P creates these views after the common Activity has installed this presenter.
        final View limitPanel = root.findViewById(R.id.i2p_visit_limit_panel);
        final View forms = root.findViewById(R.id.i2p_connection_forms_notice);
        if (i2pLimit == null && limitPanel != null) i2pLimit = new Notice(limitPanel);
        if (i2pForms == null && forms != null) i2pForms = new Notice(forms);
        if (i2pLimit != null) {
            i2pLimit.place(collapsed, 0, dp(6));
            final TextView text = root.findViewById(R.id.i2p_visit_notice);
            final CharSequence limit = collapsed && i2pLimit.view.getVisibility() == View.VISIBLE
                    ? text.getText() : "";
            if (!TextUtils.equals(currentI2pLimit, limit)) {
                currentI2pLimit = limit;
                if (limit.length() != 0) warningScroll.scrollTo(0, 0);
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

    private TextView i2pWarning(Context context, boolean zorro, Consumer<View> open) {
        final var notice = new TextView(context);
        notice.setId(R.id.viewer_loaded_i2p_warning);
        notice.setText(R.string.viewer_i2p_dns_warning_short);
        notice.setContentDescription(context.getText(R.string.i2p_visit_privacy_limits));
        notice.setTextSize(13);
        notice.setGravity(Gravity.CENTER_VERTICAL);
        notice.setMinHeight(dp(48));
        notice.setPaddingRelative(dp(12), dp(6), dp(12), dp(6));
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
        warnings.addView(notice, warningSpacing());
        return notice;
    }

    private LinearLayout.LayoutParams warningSpacing() {
        final var size = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        size.setMargins(dp(16), dp(6), dp(16), dp(6));
        return size;
    }

    private int dp(int value) {
        return Math.round(value * root.getResources().getDisplayMetrics().density);
    }

    private final class Notice {
        private final View view;
        private View marker;
        private int originalTopPadding, originalBottomPadding;

        Notice(View view) {
            this.view = view;
        }

        void place(boolean standalone) { place(standalone, -1, -1); }

        void place(boolean standalone, int position, int verticalPadding) {
            if (view == null || standalone == (marker != null)) return;
            if (standalone) {
                final var owner = (ViewGroup) view.getParent();
                final int index = owner.indexOfChild(view);
                final var size = view.getLayoutParams();
                marker = new View(view.getContext());
                marker.setVisibility(GONE);
                owner.removeView(view);
                owner.addView(marker, index, size);
                final var spacing = warningSpacing();
                if (verticalPadding >= 0) {
                    originalTopPadding = view.getPaddingTop();
                    originalBottomPadding = view.getPaddingBottom();
                    view.setPaddingRelative(view.getPaddingStart(), verticalPadding, view.getPaddingEnd(), verticalPadding);
                    spacing.bottomMargin = dp(2);
                }
                warnings.addView(view, position, spacing);
            } else {
                final var owner = (ViewGroup) marker.getParent();
                final int index = owner.indexOfChild(marker);
                final var size = marker.getLayoutParams();
                warnings.removeView(view);
                owner.removeView(marker);
                owner.addView(view, index, size);
                if (verticalPadding >= 0)
                    view.setPaddingRelative(view.getPaddingStart(), originalTopPadding, view.getPaddingEnd(), originalBottomPadding);
                marker = null;
            }
        }
    }
}
