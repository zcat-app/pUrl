package crypto.crab.app.purl.ui.web;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import crypto.crab.app.purl.R;

/** Repackages the original Network observations into independently expandable cards. */
final class NymNetworkPanel {
    private final WebActivity activity;
    private final boolean zorro;
    private final TextView resolver, route, vpn, resolution;
    private final TextView resolutionHeading;

    NymNetworkPanel(WebActivity activity, LinearLayout panel, boolean zorro) {
        this.activity = activity;
        this.zorro = zorro;
        final TextView address = take(panel, R.id.viewer_details_url);
        final TextView routeDetail = take(panel, R.id.viewer_route_details);
        final TextView vpnDetails = take(panel, R.id.viewer_vpn_details);
        panel.removeAllViews();
        panel.setPadding(0, 0, 0, dp(4));
        panel.setBackground(null);

        final var connection = addCard(panel, R.id.nym_network_connection, R.string.nym_viewer_connection);
        route = fact(connection.summary(), R.string.nym_viewer_route_label, R.string.nym_route_name);
        resolver = fact(connection.summary(), R.string.nym_viewer_resolver, R.string.viewer_vpn_unknown);
        vpn = fact(connection.summary(), R.string.nym_viewer_vpn_label, R.string.nym_viewer_vpn_unknown);
        resolutionHeading = addHeading(connection.body(), R.string.nym_viewer_dns_resolution);
        resolution = text(14, false);
        connection.body().addView(resolution);
        addHeading(connection.body(), R.string.nym_viewer_vpn_observation);
        connection.body().addView(vpnDetails);
        addText(connection.body(), R.string.viewer_vpn_scope);
        addText(connection.body(), R.string.viewer_vpn_limits);
        addText(connection.body(), R.string.viewer_external_scope);
        addHeading(connection.body(), R.string.nym_viewer_route_conditions);
        connection.body().addView(routeDetail);

        final var leaks = addCard(panel, R.id.nym_network_leaks, R.string.nym_viewer_leak_checks);
        fact(leaks.summary(), R.string.nym_viewer_dns_leak, R.string.nym_viewer_not_tested);
        fact(leaks.summary(), R.string.nym_viewer_webrtc_leak, R.string.nym_viewer_not_tested);
        addHeading(leaks.body(), R.string.nym_viewer_privacy_limits);
        addText(leaks.body(), R.string.viewer_active_tests_unavailable);
        addText(leaks.body(), R.string.nym_viewer_leak_privacy);
        addText(leaks.body(), R.string.viewer_page_scope);

        final var page = addCard(panel, R.id.nym_network_address, R.string.nym_viewer_page_address);
        page.summary().setVisibility(GONE);
        address.setTextIsSelectable(true);
        if (address instanceof ViewerUrlTextView url) url.unbounded();
        page.body().addView(address);
    }

    void showConnection(String status, String resolverName, String dnsDetails, VpnObservation.Result originalVpn) {
        resolutionHeading.setVisibility(dnsDetails.isEmpty() ? GONE : VISIBLE);
        resolution.setVisibility(dnsDetails.isEmpty() ? GONE : VISIBLE);
        if (!dnsDetails.contentEquals(resolution.getText())) resolution.setText(dnsDetails);
        final int value = switch (originalVpn) {
            case VPN_REPORTED -> R.string.nym_viewer_vpn_reported;
            case NO_VPN_REPORTED -> R.string.nym_viewer_vpn_none;
            case NO_DEFAULT_NETWORK -> R.string.nym_viewer_vpn_no_default;
            case UNKNOWN -> R.string.nym_viewer_vpn_unknown;
        };
        if (!android.text.TextUtils.equals(vpn.getText(), activity.getText(value))) vpn.setText(value);
        if (!status.contentEquals(route.getText())) route.setText(status);
        if (!resolverName.contentEquals(resolver.getText())) resolver.setText(resolverName);
    }

    private TextView take(LinearLayout panel, int id) {
        final TextView view = panel.findViewById(id);
        ((ViewGroup) view.getParent()).removeView(view);
        view.setTextColor(color(R.color.b_on_bg, R.color.e_ink));
        return view;
    }

    private record Card(LinearLayout summary, LinearLayout body) { }

    private Card addCard(LinearLayout panel, int id, int title) {
        final var card = column();
        final var face = new GradientDrawable();
        face.setCornerRadius(dp(zorro ? 7 : 14));
        face.setColor(color(R.color.b_surface, R.color.e_surface));
        face.setStroke(dp(zorro ? 2 : 1), color(R.color.b_outline, R.color.e_outline));
        card.setBackground(face);
        if (zorro) card.setElevation(dp(2));
        final var params = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        params.bottomMargin = dp(10);
        panel.addView(card, params);
        final var header = text(16, true);
        header.setId(id);
        header.setText(title);
        header.setMinHeight(dp(48));
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPaddingRelative(dp(12), dp(4), dp(12), dp(4));
        androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(header, ColorStateList.valueOf(header.getCurrentTextColor()));
        header.setFocusable(true);
        card.addView(header);
        final var summary = column();
        summary.setPaddingRelative(dp(12), 0, dp(12), dp(7));
        card.addView(summary);
        final var body = column();
        body.setPaddingRelative(dp(12), dp(4), dp(12), dp(10));
        card.addView(body);
        disclose(header, body, false);
        header.setOnClickListener(view -> disclose(header, body, body.getVisibility() != VISIBLE));
        return new Card(summary, body);
    }

    private void disclose(TextView control, View body, boolean open) {
        body.setVisibility(open ? VISIBLE : GONE);
        control.setStateDescription(activity.getText(open ? R.string.viewer_network_details_hide : R.string.viewer_details_short));
        control.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0,
                zorro ? (open ? R.drawable.e_ic_expand_less : R.drawable.e_ic_expand_more)
                        : (open ? R.drawable.b_ic_expand_less_s : R.drawable.b_ic_expand_more_s), 0);
    }

    private TextView fact(LinearLayout summary, int name, int value) {
        final var text = text(14, false);
        text.setText(value);
        fact(summary, name, text);
        return text;
    }

    private void fact(LinearLayout summary, int name, TextView value) {
        final var row = new ViewerFactRow(activity);
        final var label = text(14, true);
        label.setText(name);
        row.addView(label, new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT));
        value.setGravity(Gravity.END);
        row.addView(value, new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT));
        row.setPadding(0, dp(3), 0, dp(3));
        summary.addView(row);
    }

    private TextView addHeading(LinearLayout body, int title) {
        final var heading = text(14, true);
        heading.setText(title);
        heading.setAccessibilityHeading(true);
        heading.setPadding(0, dp(8), 0, dp(3));
        body.addView(heading);
        return heading;
    }

    private void addText(LinearLayout body, int resource) {
        final var text = text(14, false);
        text.setText(resource);
        text.setPadding(0, dp(6), 0, 0);
        body.addView(text);
    }

    private LinearLayout column() {
        final var result = new LinearLayout(activity);
        result.setOrientation(LinearLayout.VERTICAL);
        return result;
    }

    private TextView text(float size, boolean bold) {
        final var view = new TextView(activity);
        view.setTextSize(size);
        view.setTextColor(color(R.color.b_on_bg, R.color.e_ink));
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private int color(int clear, int comic) { return activity.getColor(zorro ? comic : clear); }
    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }

    /** Let a wide fact fall below its label as a whole when the paired line cannot fit. */
    private static final class ViewerFactRow extends LinearLayout {
        ViewerFactRow(Context context) { super(context); }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            final var name = (TextView) getChildAt(0);
            final var value = (TextView) getChildAt(1);
            final int width = MeasureSpec.getSize(widthSpec) - getPaddingStart() - getPaddingEnd();
            final int gap = Math.round(8 * getResources().getDisplayMetrics().density);
            final float nameWidth = android.text.Layout.getDesiredWidth(name.getText(), name.getPaint());
            final float valueWidth = android.text.Layout.getDesiredWidth(value.getText(), value.getPaint());
            final boolean stacked = nameWidth + valueWidth + gap > width;
            if (getOrientation() != (stacked ? VERTICAL : HORIZONTAL)) setOrientation(stacked ? VERTICAL : HORIZONTAL);
            final var labelParams = (LayoutParams) name.getLayoutParams();
            labelParams.width = stacked ? MATCH_PARENT : 0;
            labelParams.weight = stacked ? 0 : 1;
            final int endPadding = stacked ? 0 : gap;
            if (name.getPaddingEnd() != endPadding) name.setPaddingRelative(0, 0, endPadding, 0);
            ((LayoutParams) value.getLayoutParams()).width = stacked ? MATCH_PARENT : WRAP_CONTENT;
            super.onMeasure(widthSpec, heightSpec);
        }
    }
}
