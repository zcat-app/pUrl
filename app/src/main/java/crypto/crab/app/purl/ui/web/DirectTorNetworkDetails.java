package crypto.crab.app.purl.ui.web;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import crypto.crab.app.purl.R;

/** Presentation of the Direct and Tor observations in the existing Details sheet. */
final class DirectTorNetworkDetails {
    private final Context context;
    private final WebActivity activity;
    private final LinearLayout directDns;
    private final boolean zorro;
    private final TextView route, vpn, warning, scripts, bodyInspection, formsLimitations, pageStatus;
    private final View warningCard, inspectionCard;
    private final LinearLayout routeChecks;

    DirectTorNetworkDetails(WebActivity activity, View root, boolean zorro) {
        this.activity = activity;
        context = root.getContext();
        this.zorro = zorro;
        final LinearLayout panel = root.findViewById(R.id.viewer_network_details);
        final var address = (ViewerUrlTextView) take(panel, R.id.viewer_details_url);
        final TextView routeDescription = take(panel, R.id.viewer_route_details);
        final TextView vpnDetails = take(panel, R.id.viewer_vpn_details);
        warning = take(panel, R.id.viewer_privacy_full);
        formsLimitations = take(panel, R.id.viewer_forms_full);
        panel.removeAllViews();
        panel.setBackground(null);
        panel.setPadding(0, 0, 0, dp(4));
        ViewerPresentation.setVisible(root.findViewById(R.id.viewer_details_subtitle), false);

        final var connection = section(panel, R.id.viewer_details_connection, R.string.nym_viewer_connection);
        route = fact(connection.summary(), R.string.nym_viewer_route_label);
        vpn = fact(connection.summary(), R.string.nym_viewer_vpn_label);
        add(connection.body(), routeDescription);
        directDns = column();
        if (activity.viewerRoute() == WebActivity.ViewerRoute.DIRECT) {
            add(connection.body(), directDns);
            var active = body();
            active.setText(activity.directDnsDescription());
            add(directDns, active);
            add(directDns, R.string.web_dns_note);
            add(directDns, R.string.web_dns_recovery);
            add(directDns, activity.webDnsAction());
        }
        add(connection.body(), vpnDetails);
        add(connection.body(), R.string.viewer_vpn_scope);
        add(connection.body(), R.string.viewer_vpn_limits);
        add(connection.body(), R.string.viewer_external_scope);
        routeChecks = column();
        routeChecks.setId(R.id.viewer_details_route_checks);
        routeChecks.setVisibility(GONE);
        add(connection.body(), routeChecks);

        warningCard = addWarning(activity, panel);
        showWarning(false);

        final var leaks = section(panel, R.id.viewer_details_leak_checks, R.string.nym_viewer_leak_checks);
        fact(leaks.summary(), R.string.nym_viewer_dns_leak).setText(R.string.nym_viewer_not_tested);
        fact(leaks.summary(), R.string.nym_viewer_webrtc_leak).setText(R.string.nym_viewer_not_tested);
        add(leaks.body(), R.string.viewer_active_tests_unavailable);
        add(leaks.body(), R.string.viewer_leak_limits);

        final var page = section(panel, R.id.viewer_details_address, R.string.nym_viewer_page_address);
        page.summary().setVisibility(GONE);
        address.setTextIsSelectable(true);
        address.unbounded();
        page.body().addView(address, spacing(0, 0));
        pageStatus = body();
        add(page.body(), pageStatus);
        add(page.body(), R.string.viewer_page_scope);

        final var inspection = section(panel, R.id.viewer_details_request_inspection, R.string.viewer_request_inspection);
        inspection.summary().setVisibility(GONE);
        inspectionCard = inspection.card();
        scripts = body();
        bodyInspection = body();
        add(inspection.body(), scripts);
        add(inspection.body(), bodyInspection);
        styleBody(formsLimitations);
        add(inspection.body(), formsLimitations);
        showDiagnostics(root);
    }

    void showConnection(CharSequence routeLabel, VpnObservation.Result observation) {
        // A pending onion confirmation can convert this same viewer to Tor.
        ViewerPresentation.setVisible(directDns, activity.viewerRoute() == WebActivity.ViewerRoute.DIRECT);
        final String text = routeLabel.toString();
        final int lineEnd = text.indexOf('\n');
        changed(route, ViewerPresentation.plain(lineEnd < 0 ? text : text.substring(0, lineEnd)));
        changed(vpn, context.getText(switch (observation) {
            case VPN_REPORTED -> R.string.nym_viewer_vpn_reported;
            case NO_VPN_REPORTED -> R.string.nym_viewer_vpn_none;
            case NO_DEFAULT_NETWORK -> R.string.nym_viewer_vpn_no_default;
            case UNKNOWN -> R.string.nym_viewer_vpn_unknown;
        }));
    }

    void showWarning(boolean shown) {
        ViewerPresentation.setVisible(warningCard, shown);
    }

    void showDiagnostics(View root) {
        final var compatibility = root.findViewById(R.id.tor_javascript_panel);
        final var requestBody = (TextView) root.findViewById(R.id.request_body_inspection_notice);
        setDiagnostic(scripts, compatibility.getVisibility() == VISIBLE
                ? ((TextView) root.findViewById(R.id.tor_javascript_notice)).getText() : "");
        setDiagnostic(bodyInspection, requestBody.getVisibility() == VISIBLE ? requestBody.getText() : "");
        setDiagnostic(pageStatus, ((TextView) root.findViewById(R.id.status)).getText());
        ViewerPresentation.setVisible(inspectionCard, scripts.getVisibility() == VISIBLE
                || bodyInspection.getVisibility() == VISIBLE || formsLimitations.getVisibility() == VISIBLE);
    }

    private static void setDiagnostic(TextView view, CharSequence content) {
        changed(view, content);
        ViewerPresentation.setVisible(view, content.length() != 0);
    }

    private static void changed(TextView view, CharSequence content) {
        if (!TextUtils.equals(view.getText(), content)) view.setText(content);
    }

    private record Section(LinearLayout summary, LinearLayout body, View card) {}

    private Section section(LinearLayout panel, int id, int title) {
        final var card = column();
        final var face = new GradientDrawable();
        face.setColor(color(R.color.b_surface, R.color.e_surface));
        face.setCornerRadius(dp(zorro ? 4 : 16));
        face.setStroke(dp(zorro ? 2 : 1), color(R.color.b_outline_variant, R.color.e_outline));
        card.setBackground(face);
        panel.addView(card, spacing(0, 10));

        final var header = new TextView(context);
        header.setId(id);
        header.setTextAppearance(zorro ? R.style.E_Purl_Text_Section : R.style.B_Text_TitleSmall);
        header.setTextColor(color(R.color.b_on_bg, R.color.e_ink));
        if (zorro) header.setTypeface(header.getTypeface(), Typeface.BOLD_ITALIC);
        header.setText(title);
        header.setAccessibilityHeading(true);
        header.setMinHeight(dp(48));
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPaddingRelative(dp(12), dp(6), dp(12), dp(6));
        header.setCompoundDrawablePadding(dp(8));
        header.setCompoundDrawableTintList(ColorStateList.valueOf(header.getCurrentTextColor()));
        header.setFocusable(true);
        card.addView(header, spacing(0, 0));

        final var summary = column();
        summary.setPaddingRelative(dp(12), 0, dp(12), dp(10));
        card.addView(summary, spacing(0, 0));
        final var body = column();
        body.setPaddingRelative(dp(12), dp(2), dp(12), dp(12));
        card.addView(body, spacing(0, 0));
        disclose(header, body, false);
        header.setOnClickListener(v -> disclose(header, body, body.getVisibility() != VISIBLE));
        return new Section(summary, body, card);
    }

    private void disclose(TextView header, View body, boolean open) {
        body.setVisibility(open ? VISIBLE : GONE);
        header.setStateDescription(header.getContext().getText(open
                ? R.string.design_disclosure_expanded : R.string.design_disclosure_collapsed));
        header.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0,
                zorro ? (open ? R.drawable.e_ic_chevron_up : R.drawable.e_ic_chevron_down)
                        : (open ? R.drawable.b_ic_chevron_up : R.drawable.b_ic_chevron_down), 0);
    }

    private View addWarning(WebActivity activity, LinearLayout panel) {
        final var box = new LinearLayout(context);
        box.setGravity(Gravity.TOP);
        box.setBackgroundResource(zorro ? R.drawable.e_bg_bubble_banner_limit : R.drawable.b_bg_round12);
        if (!zorro) box.setBackgroundTintList(ColorStateList.valueOf(context.getColor(R.color.b_warn_container)));
        box.setPaddingRelative(dp(12), dp(12), dp(12), dp(12));
        final int ink = color(R.color.b_on_warn_container, R.color.e_on_bubble);
        final var icon = new ImageView(context);
        icon.setImageResource(zorro ? R.drawable.e_ic_warning : R.drawable.b_ic_warning);
        icon.setColorFilter(ink);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final var iconSize = new LinearLayout.LayoutParams(dp(20), dp(20));
        iconSize.topMargin = dp(3);
        iconSize.setMarginEnd(dp(10));
        box.addView(icon, iconSize);
        styleBody(warning);
        warning.setTextColor(ink);
        var detail = column();
        detail.addView(warning, spacing(0, 0));
        add(detail, crypto.crab.app.purl.ui.WebDnsPicker.ordinaryVisitsAction(activity));
        box.addView(detail, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        panel.addView(box, spacing(0, 10));
        return box;
    }

    private TextView fact(LinearLayout parent, int label) {
        final var row = new ViewerFactRow(context);
        final var name = body();
        name.setText(label);
        name.setTypeface(name.getTypeface(), Typeface.BOLD);
        row.addView(name, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        final var value = body();
        value.setTextColor(color(R.color.b_on_surface_variant, R.color.e_ink_soft));
        row.addView(value, new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT));
        parent.addView(row, spacing(5, 0));
        return value;
    }

    private TextView take(LinearLayout panel, int id) {
        final TextView view = panel.findViewById(id);
        panel.removeView(view);
        return view;
    }

    private TextView body() {
        final var view = new TextView(context);
        styleBody(view);
        return view;
    }

    private void styleBody(TextView view) {
        view.setTextAppearance(zorro ? R.style.E_Purl_Text_Small : R.style.B_Text_Body);
        view.setTextColor(color(R.color.b_on_bg, R.color.e_ink));
    }

    private void add(LinearLayout parent, int text) {
        final var view = body();
        view.setText(text);
        add(parent, view);
    }

    private void add(LinearLayout parent, View view) {
        parent.addView(view, spacing(7, 0));
    }

    private LinearLayout.LayoutParams spacing(int top, int bottom) {
        final var size = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        size.topMargin = dp(top);
        size.bottomMargin = dp(bottom);
        return size;
    }

    private LinearLayout column() {
        final var layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private int color(int clear, int comic) { return context.getColor(zorro ? comic : clear); }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
}
