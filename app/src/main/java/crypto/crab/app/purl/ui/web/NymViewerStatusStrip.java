package crypto.crab.app.purl.ui.web;

import static android.view.View.ACCESSIBILITY_LIVE_REGION_NONE;
import static android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE;
import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import crypto.crab.app.purl.R;

/** Fixed-order status presentation for a Nym visit. Its inputs come from the existing viewer owners. */
final class NymViewerStatusStrip {
    private final Context context;
    private final boolean zorro;
    private final TextView route, page, scripts, requests;
    private final TextView routeReason, pageReason;
    private final View routeNotice;
    private final LinearLayout noticeColumn;
    private final int ink;
    private final ViewerStatusScrollControls scrollControls;
    private boolean progressVisible;

    NymViewerStatusStrip(View root, boolean zorro) {
        context = root.getContext();
        this.zorro = zorro;
        ink = context.getColor(zorro ? R.color.e_on_header_band : R.color.b_on_bg);
        final var scroll = new HorizontalScrollView(context);
        scroll.setId(R.id.nym_viewer_status_strip);
        scroll.setTag(R.id.nym_viewer_status_strip, this);
        scroll.setFillViewport(true);
        scroll.setFocusable(true);
        scroll.setScrollbarFadingEnabled(false);

        final var row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setPaddingRelative(dp(8), 0, dp(8), dp(6));
        scroll.addView(row, new HorizontalScrollView.LayoutParams(WRAP_CONTENT, WRAP_CONTENT));

        final ViewGroup oldBand = (ViewGroup) root.findViewById(R.id.viewer_status_flow).getParent();
        route = takeStatus(oldBand, R.id.viewer_route_summary, row);
        page = takeStatus(oldBand, R.id.viewer_page_summary, row);
        scripts = takeStatus(oldBand, R.id.viewer_scripts_pill, row);
        requests = new TextView(context);
        requests.setId(R.id.nym_viewer_status_requests);
        addStatus(row, requests);
        oldBand.setVisibility(GONE);
        ((View) oldBand.getParent()).setPadding(0, 0, 0, 0);
        root.findViewById(R.id.request_counter_value).setVisibility(GONE);

        // Keep complete failure explanations in the notice viewport, independent of the strip's scroll position.
        final var notices = (ViewGroup) root.findViewById(R.id.viewer_notices);
        noticeColumn = (LinearLayout) notices.getChildAt(0);
        final TextView originalReason = root.findViewById(R.id.viewer_route_reason);
        ((ViewGroup) originalReason.getParent()).removeView(originalReason);
        if (zorro) {
            routeNotice = LayoutInflater.from(context).inflate(R.layout.e_nym_mixnet_guidance, noticeColumn, false);
            routeReason = routeNotice.findViewById(R.id.nym_mixnet_explanation);
            routeReason.setId(R.id.viewer_route_reason);
        } else {
            routeNotice = routeReason = originalReason;
            routeReason.setTextAppearance(R.style.B_Text_Secondary);
            routeReason.setTextColor(context.getColor(R.color.b_on_bg));
            routeReason.setBackgroundResource(R.drawable.b_bg_round16_outline);
            routeReason.setPaddingRelative(dp(12), dp(10), dp(12), dp(10));
        }
        routeReason.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        routeNotice.setVisibility(GONE);
        addRouteNotice(noticeColumn);
        pageReason = new TextView(context);
        pageReason.setId(R.id.nym_viewer_page_reason);
        addPageNotice(noticeColumn);

        final var header = (LinearLayout) root.findViewById(R.id.viewer_top);
        scrollControls = new ViewerStatusScrollControls(scroll, row, zorro, ink);
        header.addView(scrollControls.view(), 1, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        scrollControls.view().addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (progressVisible && right - left != oldRight - oldLeft) fitProgressLabel(right - left);
        });
    }

    static NymViewerStatusStrip find(View root) {
        final View scroll = root.findViewById(R.id.nym_viewer_status_strip);
        return scroll == null ? null : (NymViewerStatusStrip) scroll.getTag(R.id.nym_viewer_status_strip);
    }

    private TextView takeStatus(ViewGroup from, int id, LinearLayout row) {
        final TextView label = from.findViewById(id);
        from.removeView(label);
        addStatus(row, label);
        return label;
    }

    private void addStatus(LinearLayout row, TextView label) {
        styleLabel(label, ink);
        final var params = new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT);
        if (row.getChildCount() > 0) params.setMarginStart(dp(12));
        row.addView(label, params);
    }

    static void styleLabel(TextView label, int ink) {
        label.setBackground(null);
        androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(label, null);
        label.setPaddingRelative(0, 0, 0, 0);
        label.setSingleLine(true);
        label.setEllipsize(null);
        label.setMaxWidth(Integer.MAX_VALUE);
        label.setGravity(Gravity.CENTER_VERTICAL);
        label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        label.setTextSize(13);
        label.setTextColor(ink);
    }

    private void addRouteNotice(LinearLayout column) {
        final var params = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        params.setMarginStart(dp(8));
        params.setMarginEnd(dp(8));
        params.topMargin = dp(8);
        params.bottomMargin = dp(4);
        column.addView(routeNotice, 0, params);
    }

    private void addPageNotice(LinearLayout column) {
        pageReason.setTextColor(context.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        pageReason.setTextSize(14);
        pageReason.setPaddingRelative(0, dp(4), 0, dp(4));
        pageReason.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        pageReason.setVisibility(GONE);
        column.addView(pageReason, 1, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
    }

    void showRoute(String detail, ViewerNetworkDisplay.Stage stage) {
        final String full = ViewerPresentation.plain(detail);
        final boolean blocked = stage == ViewerNetworkDisplay.Stage.BLOCKED;
        if (!blocked) showRouteReason("");
        final String summary = switch (stage) {
            case READY -> context.getString(R.string.nym_route_name);
            case NOT_STARTED, OFF -> context.getString(R.string.nym_viewer_route_off);
            case BLOCKED -> context.getString(R.string.nym_viewer_route_blocked);
            default -> full;
        };
        final boolean inProgress = stage == ViewerNetworkDisplay.Stage.PREPARING
                || stage == ViewerNetworkDisplay.Stage.CONNECTING;
        if (progressVisible != inProgress) {
            progressVisible = inProgress;
            route.setSingleLine(!inProgress);
            route.setEllipsize(null);
            fitProgressLabel(scrollControls.view().getWidth());
        }
        String spoken = blocked ? summary : full;
        if (inProgress) {
            // The live status reads its text directly, without a second copy in the description.
            if (route.getContentDescription() != null) route.setContentDescription(null);
            spoken = null;
        }
        // A visible blocked reason announces the refusal in place of the route label.
        final int liveRegion = blocked ? ACCESSIBILITY_LIVE_REGION_NONE : ACCESSIBILITY_LIVE_REGION_POLITE;
        if (route.getAccessibilityLiveRegion() != liveRegion) route.setAccessibilityLiveRegion(liveRegion);
        showLabel(route, summary, spoken);
        switch (stage) {
            case READY -> statusDot(route, true, color(R.color.b_ok, R.color.e_route_ready));
            case OFF, NOT_STARTED -> statusDot(route, false, ink);
            case BLOCKED -> statusDot(route, true, color(R.color.b_error, R.color.e_route_blocked));
            default -> statusDot(route, true, color(R.color.b_warn, R.color.e_route_pending));
        }
        if (blocked) showRouteReason(full);
    }

    private void showRouteReason(String reason) {
        if (reason.isEmpty()) routeNotice.setVisibility(GONE);
        showNotice(routeReason, reason);
        if (!reason.isEmpty() && routeNotice != routeReason) routeNotice.setVisibility(VISIBLE);
    }

    private void fitProgressLabel(int viewportWidth) {
        // Keep the entire first status readable before the chevron, including at large font sizes.
        final int width = progressVisible && viewportWidth > 0
                ? Math.max(1, viewportWidth - scrollControls.targetWidth() - dp(16)) : Integer.MAX_VALUE;
        if (route.getMaxWidth() != width) route.setMaxWidth(width);
    }

    void showPage(String detail, ViewerPageState.Outcome outcome) {
        final int label = switch (outcome) {
            case NOT_LOADED -> R.string.nym_viewer_page_not_loaded;
            case LOADING -> R.string.nym_viewer_page_loading;
            case LOADED -> R.string.nym_viewer_page_loaded;
            case FAILED -> R.string.nym_viewer_page_failed;
        };
        final String summary = context.getString(label);
        showLabel(page, summary, summary);
        switch (outcome) {
            case LOADED -> statusDot(page, true, color(R.color.b_ok, R.color.e_route_ready));
            case NOT_LOADED -> statusDot(page, false, ink);
            case LOADING -> statusDot(page, true, color(R.color.b_warn, R.color.e_route_pending));
            case FAILED -> statusDot(page, true, color(R.color.b_error, R.color.e_route_blocked));
        }
        final int reasonStart = detail.indexOf('\n');
        showNotice(pageReason, outcome == ViewerPageState.Outcome.FAILED && reasonStart >= 0
                ? detail.substring(reasonStart + 1) : "");
    }

    void showScripts(String label, boolean on) {
        showLabel(scripts, label, label);
        statusDot(scripts, on, on ? color(R.color.b_warn, R.color.e_route_pending) : ink);
    }

    void showRequests(int count) {
        final String label = context.getString(R.string.nym_viewer_requests, count);
        if (!TextUtils.equals(requests.getText(), label)) requests.setText(label);
    }

    void placeReasons(LinearLayout inspector) {
        final var target = inspector == null ? noticeColumn : inspector;
        if (routeNotice.getParent() == target) return;
        ((ViewGroup) routeNotice.getParent()).removeView(routeNotice);
        ((ViewGroup) pageReason.getParent()).removeView(pageReason);
        addRouteNotice(target);
        target.addView(pageReason, 1, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
    }

    void scriptAction(boolean actionable) {
        scripts.setMinimumHeight(actionable ? dp(48) : 0);
    }

    private static void showLabel(TextView view, String label, String spoken) {
        if (!TextUtils.equals(view.getText(), label)) view.setText(label);
        if (!TextUtils.equals(view.getContentDescription(), spoken)) view.setContentDescription(spoken);
    }

    private static void showNotice(TextView view, String value) {
        if (!TextUtils.equals(view.getText(), value)) view.setText(value);
        view.setVisibility(value.isEmpty() ? GONE : VISIBLE);
    }

    static void statusDot(TextView label, boolean filled, int color) {
        final float density = label.getResources().getDisplayMetrics().density;
        final var dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        final int diameter = Math.round(8 * density);
        dot.setSize(diameter, diameter);
        dot.setColor(filled ? color : Color.TRANSPARENT);
        if (!filled) dot.setStroke(Math.round(2 * density), color);
        label.setCompoundDrawablePadding(Math.round(5 * density));
        label.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
    }

    private int color(int clear, int zorro) {
        return context.getColor(this.zorro ? zorro : clear);
    }

    private int dp(int px) {
        return Math.round(px * context.getResources().getDisplayMetrics().density);
    }
}
