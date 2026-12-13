package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;

/** Read-only projection. Neither the clock nor a displayed milestone grants route or GET authority. */
final class VisitProgressPanel extends LinearLayout {
    enum Stage { LOCAL, STARTING, CONNECTING, CLIENT, TUNNELS, VIEWER, PAGE }

    private final boolean zorro, large, i2p, nym;
    private final String route;
    private final Context palette;
    private final int ink, accent, surface, edge, tint;
    private final TextView label, timer, title, explanation, active, first, second, warning, details, next;
    private final LinearLayout completed, connectionDetails;
    private final Paint statusBand;
    private final ImageView portrait;
    private final Button tools, stop;
    private Stage stage;
    private boolean automatic, expired;
    private long seconds = -1;

    VisitProgressPanel(Context context, String route, String url, Runnable cancel) {
        super(context);
        this.route = route;
        palette = context instanceof AppearanceActivity activity ? activity.presentationPalette() : context;
        i2p = "I2P".equals(route);
        nym = "Nym".equals(route);
        zorro = AppearanceActivity.isZorro(context);
        final var config = getResources().getConfiguration();
        large = config.fontScale >= 1.5f || config.screenWidthDp < 350;
        ink = color(R.color.b_on_bg, R.color.e_ink);
        accent = color(R.color.b_primary, R.color.e_primary);
        surface = color(R.color.b_surface, R.color.e_surface);
        edge = color(R.color.vp_edge, R.color.e_speech_neutral_outline);
        tint = color(R.color.vp_tint, R.color.e_surface_alt);
        setOrientation(VERTICAL);
        setBackgroundColor(color(R.color.b_bg, R.color.e_paper));
        // The full-window panel covers AppearanceActivity’s inset. Paint only
        // our own top padding so removing the panel restores the viewer as-is.
        if (zorro && context instanceof AppearanceActivity owner && !owner.presentation().dark()) {
            statusBand = new Paint();
            statusBand.setColor(palette.getColor(R.color.e_header_band));
            setWillNotDraw(false);
        } else statusBand = null;
        final var scroll = new ScrollView(context);
        addView(scroll, new LayoutParams(-1, 0, 1));
        final var body = column();
        scroll.addView(body);
        final int side = large ? 14 : zorro ? 17 : 20;
        body.setPadding(dp(side), dp(15), dp(side), dp(16));

        final var header = row();
        if (!large) {
            final var badge = icon(R.drawable.vp_route, zorro ? palette.getColor(R.color.e_on_primary) : accent);
            badge.setBackground(box(zorro ? accent : tint, 0, 0, zorro ? 5 : 23));
            badge.setRotation(zorro ? -4 : 0);
            pad(badge, 9);
            header.addView(badge, square(46, 13));
        }
        final var heading = heading(large ? 22 : 25);
        heading.setText(format(R.string.vp_visit));
        header.addView(heading, match(0));
        body.addView(header, match(0));
        if (zorro) {
            rule(body, accent, large ? 6 : 13);
            rule(body, accent, 1);
        }
        final var address = text(14, zorro ? ink : palette.getColor(R.color.b_on_surface_variant), false);
        address.setTypeface(Typeface.MONOSPACE);
        address.setTextDirection(TEXT_DIRECTION_LTR);
        address.setText(url);
        address.setTextIsSelectable(true);
        address.setSaveEnabled(false);
        ViewerStartChoice.outlineAddress(address, palette, zorro);
        if (!large || !zorro) body.addView(address, match(6));

        final var card = column();
        if (zorro) {
            final var layers = new LayerDrawable(new GradientDrawable[]{
                    box(edge, 0, 0, 5), box(surface, edge, 2, 5)});
            layers.setLayerInset(0, dp(4), dp(4), 0, 0);
            layers.setLayerInset(1, 0, 0, dp(4), dp(4));
            card.setBackground(layers);
        } else card.setBackground(box(surface, edge, 1, 21));
        final int inset = dp(large ? 16 : 19);
        card.setPadding(inset, inset, inset + (zorro ? dp(4) : 0), inset + (zorro ? dp(4) : 0));
        body.addView(card, match(zorro && large ? 10 : 18));
        final var clock = row();
        label = text(large ? 15 : 16, accent, true);
        timer = text(large ? 15 : 16, accent, true);
        timer.setGravity(Gravity.END);
        timer.setFontFeatureSettings("tnum");
        timer.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_NONE);
        glyph(timer, R.drawable.vp_clock, 21);
        clock.addView(label, new LayoutParams(0, -2, 1));
        clock.addView(timer, new LayoutParams(-2, -2));
        card.addView(clock, match(0));
        title = heading(large ? 21 : 26);
        title.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        card.addView(title, match(large ? 11 : 16));

        explanation = text(zorro ? 17 : 15, zorro ? palette.getColor(R.color.e_speech_neutral_ink)
                : palette.getColor(R.color.b_on_surface_variant), zorro);
        portrait = new ImageView(context);
        if (zorro) {
            final var speech = large ? column() : row();
            speech.setGravity(large ? Gravity.CENTER_HORIZONTAL : Gravity.TOP);
            portrait.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            speech.addView(portrait, square(large ? 68 : 78, large ? 0 : 6));
            explanation.setBackground(palette.getDrawable(large
                    ? R.drawable.e_i2p_neutral_bubble_top : R.drawable.e_i2p_neutral_bubble));
            explanation.setPadding(dp(large ? 16 : 28), dp(large ? 24 : 14), dp(18), dp(17));
            speech.addView(explanation, match(0));
            card.addView(speech, match(large ? 8 : 16));
        } else if (!large) card.addView(explanation, match(9));

        completed = column();
        first = step(completed, false);
        second = step(completed, false);
        if (!large) {
            rule(card, edge, 18);
            card.addView(completed, match(8));
        }
        active = step(card, true);
        active.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        if (large) {
            rule(card, edge, 5);
            card.addView(completed, match(7));
            if (!zorro) {
                rule(card, edge, 6);
                card.addView(explanation, match(12));
            }
        }
        if (large && zorro) disclosure(body, R.string.vp_address, address);
        final var notice = row();
        notice.setGravity(Gravity.TOP);
        notice.setBackground(box(color(R.color.b_warn_container, R.color.e_bubble_limit), 0, 0, zorro ? 5 : 21));
        pad(notice, 14);
        final int warningInk = color(R.color.b_on_warn_container, R.color.e_label_limit);
        notice.addView(icon(R.drawable.vp_shield, warningInk), square(22, 10));
        warning = text(15, warningInk, false);
        warning.setText(nym ? context.getString(R.string.vp_nym_dns) : format(R.string.vp_dns));
        notice.addView(warning, match(0));
        body.addView(notice, match(16));
        if (nym && context instanceof WebActivity viewer) {
            final var action = viewer.webDnsAction();
            if (action != null) body.addView(action, match(8));
        }
        connectionDetails = column();
        connectionDetails.setVisibility(GONE);
        body.addView(connectionDetails, match(0));
        details = text(15, ink, false);
        disclosure(connectionDetails, R.string.vp_details, details);
        tools = button();
        tools.setText(R.string.visit_more);
        tools.setVisibility(GONE);
        body.addView(tools, match(16));

        final var footer = column();
        footer.setBackgroundColor(surface);
        footer.setPadding(dp(18), 0, dp(18), dp(9));
        rule(this, edge, 0);
        next = text(15, accent, true);
        next.setGravity(Gravity.CENTER);
        footer.addView(next, match(12));
        stop = button();
        stop.setOnClickListener(v -> cancel.run());
        footer.addView(stop, match(11));
        addView(footer, match(0));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (statusBand != null && getPaddingTop() > 0)
            canvas.drawRect(0, 0, getWidth(), getPaddingTop(), statusBand);
    }

    void setTools(Runnable revealViewer) {
        tools.setVisibility(revealViewer == null ? GONE : VISIBLE);
        tools.setOnClickListener(revealViewer == null ? null : v -> revealViewer.run());
    }

    /** A managed resolver supplies its actual host. Empty means requester DNS, null means unknown. */
    void setNymWarning(String hostname) {
        final var context = getContext();
        connectionDetails.setVisibility(hostname == null ? GONE : VISIBLE);
        if (hostname == null) {
            warning.setText(R.string.vp_nym_dns);
        } else if (hostname.isEmpty()) {
            warning.setText(R.string.vp_requester);
            details.setText(R.string.nym_start_requester_resolves);
        } else {
            warning.setText(context.getString(R.string.vp_resolver, hostname));
            details.setText(TextUtils.concat(context.getString(R.string.nym_start_managed_lookup, hostname), " ", context.getText(R.string.nym_start_resolver_visibility)));
        }
    }

    void render(Stage observed, long elapsedMillis, boolean automatic, boolean expired, CharSequence info) {
        if (i2p) {
            connectionDetails.setVisibility(TextUtils.isEmpty(info) ? GONE : VISIBLE);
            update(details, info);
        }
        if (observed == stage && this.automatic == automatic && this.expired == expired) {
            setElapsed(elapsedMillis);
            return;
        }
        final boolean lostAutomaticOpen = i2p && this.automatic && expired && observed != Stage.PAGE;
        stage = observed;
        this.automatic = automatic;
        this.expired = expired;
        final boolean page = observed == Stage.PAGE;
        label.setText(page && !zorro ? R.string.vp_page_wait : R.string.vp_elapsed);
        stop.setText(page ? R.string.viewer_stop_loading : R.string.i2p_visit_cancel);
        next.setVisibility(page ? GONE : VISIBLE);
        // The footer alone states the consequence, including on narrow Clear
        // layouts without the explanation. Never rewrite it for clock ticks.
        next.setAccessibilityLiveRegion(lostAutomaticOpen ? ACCESSIBILITY_LIVE_REGION_POLITE : ACCESSIBILITY_LIVE_REGION_NONE);
        update(next, automatic && !expired ? getContext().getString(R.string.vp_auto)
                : getContext().getString(R.string.vp_manual, getContext().getString(nym ? R.string.nym_viewer_load : R.string.load_page)));
        completed.setVisibility(observed == Stage.LOCAL || observed == Stage.STARTING ? GONE : VISIBLE);
        if (page) first.setText(i2p ? R.string.wait_i2p_page : nym ? R.string.wait_nym_page : R.string.wait_tor_page);
        else first.setText(i2p ? getContext().getString(R.string.vp_router) : format(R.string.vp_started));
        ((View) second.getParent()).setVisibility(i2p && (observed == Stage.CLIENT || observed == Stage.TUNNELS || observed == Stage.VIEWER)
                ? VISIBLE : GONE);
        second.setText(R.string.vp_peers);
        update(active, format(switch (observed) {
            case LOCAL -> R.string.i2p_check_local;
            case STARTING -> R.string.vp_services;
            case CONNECTING -> i2p ? R.string.wait_i2p_check : nym ? R.string.vp_connect : R.string.vp_check;
            case CLIENT -> R.string.vp_client;
            case TUNNELS -> R.string.vp_tunnels;
            case VIEWER -> R.string.vp_viewer;
            case PAGE -> R.string.vp_website;
        }));
        seconds = -1;
        setElapsed(elapsedMillis);
    }

    void setTorChoicePending(boolean pending) {
        next.setVisibility(pending || stage == Stage.PAGE ? GONE : VISIBLE);
    }

    void setElapsed(long elapsedMillis) {
        final long value = Math.max(0, elapsedMillis / 1000);
        if (value == seconds || stage == null) return;
        final long threshold = stage == Stage.PAGE ? 25 : 60;
        final boolean milestone = seconds < 0 || (seconds < threshold) != (value < threshold)
                || i2p && stage != Stage.PAGE && seconds < 120 && value >= 120;
        seconds = value;
        timer.setText(String.format(Locale.ROOT, "%02d:%02d", value / 60, value % 60));
        if (!milestone) return;
        final boolean page = stage == Stage.PAGE;
        final boolean local = stage == Stage.LOCAL;
        final boolean starting = stage == Stage.STARTING;
        final boolean prolonged = page ? value >= threshold : i2p && (expired || value >= threshold);
        update(title, format(local ? prolonged ? R.string.i2p_check_still : R.string.i2p_check_preparing
                : page ? prolonged ? zorro ? R.string.vp_z_slow : R.string.vp_slow : R.string.vp_page
                : prolonged ? R.string.vp_still : starting ? R.string.vp_start : R.string.vp_connect));
        final int copy;
        if (local) copy = expired ? R.string.i2p_check_expired
                : !automatic && value >= 120 ? R.string.i2p_check_long
                : prolonged ? R.string.i2p_check_running : R.string.i2p_check_before_network;
        else if (page) copy = !zorro ? R.string.vp_respond : prolonged ? R.string.vp_z_respond : R.string.vp_z_page;
        else if (expired) copy = zorro ? R.string.vp_z_expired : R.string.vp_expired;
        else if (i2p && !automatic && value >= 120) copy = R.string.vp_long_manual;
        else if (prolonged) copy = zorro ? R.string.vp_z_long : R.string.i2p_visit_still_connecting;
        else if (starting) copy = zorro ? R.string.vp_z_start : R.string.vp_getting_ready;
        else if (zorro && !automatic && (i2p || nym)) copy = R.string.vp_z_empty;
        else if (i2p) copy = zorro ? R.string.vp_z_i2p : R.string.vp_i2p;
        else if (nym) copy = zorro ? R.string.vp_z_nym : R.string.vp_nym;
        else copy = zorro ? R.string.vp_z_tor : R.string.vp_tor;
        update(explanation, format(copy));
        if (zorro) portrait.setImageResource(prolonged && !page
                ? R.drawable.e_i2p_portrait_warning : R.drawable.e_i2p_portrait_info);
    }

    private TextView step(LinearLayout parent, boolean current) {
        final var line = row();
        final int size = large ? 32 : 29;
        if (current) {
            final var spinner = new ProgressBar(getContext());
            spinner.setIndeterminateTintList(ColorStateList.valueOf(accent));
            spinner.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            line.addView(spinner, square(size, 14));
        } else {
            final var check = icon(zorro ? R.drawable.e_ic_check : R.drawable.b_ic_check, accent);
            check.setBackground(box(tint, 0, 0, size));
            pad(check, 5);
            line.addView(check, square(size, 14));
        }
        final var text = text(large ? 15 : 16, current ? accent : ink, true);
        line.addView(text, match(0));
        line.setMinimumHeight(dp(zorro ? 49 : 55));
        line.setPadding(0, dp(9), 0, dp(9));
        parent.addView(line, match(0));
        return text;
    }

    private void disclosure(LinearLayout body, int name, View content) {
        rule(body, edge, 16);
        final var toggle = button();
        toggle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        toggle.setBackground(new RippleDrawable(ColorStateList.valueOf(tint), null, box(Color.WHITE, 0, 0, 4)));
        toggle.setPadding(0, dp(6), 0, dp(6));
        toggle.setText(name);
        toggle.setOnClickListener(v -> {
            final boolean open = content.getVisibility() != VISIBLE;
            content.setVisibility(open ? VISIBLE : GONE);
            toggle.setStateDescription(getContext().getString(open ? R.string.design_disclosure_expanded
                    : R.string.design_disclosure_collapsed));
            glyph(toggle, open ? R.drawable.vp_down : R.drawable.vp_right, 11);
        });
        toggle.setStateDescription(getContext().getString(R.string.design_disclosure_collapsed));
        glyph(toggle, R.drawable.vp_right, 11);
        body.addView(toggle, match(0));
        content.setVisibility(GONE);
        body.addView(content, match(0));
    }

    private Button button() {
        final var button = new Button(getContext());
        button.setAllCaps(false);
        button.setSingleLine(false);
        button.setMaxLines(Integer.MAX_VALUE);
        button.setEllipsize(null);
        button.setTextColor(accent);
        button.setTextSize(16);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setLetterSpacing(0);
        button.setMinimumHeight(dp(52));
        button.setMinHeight(dp(52));
        button.setStateListAnimator(null);
        button.setElevation(0);
        button.setBackgroundTintList(null);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(tint),
                box(surface, accent, 1, zorro ? 4 : 40), null));
        pad(button, 8);
        return button;
    }

    private TextView heading(int sp) {
        final var heading = text(sp, ink, true);
        if (zorro) heading.setTypeface(Typeface.SERIF, Typeface.BOLD_ITALIC);
        else heading.setLetterSpacing(-0.03f);
        heading.setAccessibilityHeading(true);
        return heading;
    }

    private TextView text(int sp, int color, boolean bold) {
        final var text = new TextView(getContext());
        text.setTextSize(sp);
        text.setTextColor(color);
        text.setIncludeFontPadding(false);
        text.setLineSpacing(0, 1.12f);
        if (bold) text.setTypeface(Typeface.DEFAULT_BOLD);
        return text;
    }

    private void glyph(TextView view, int resource, int size) {
        final var icon = getContext().getDrawable(resource).mutate();
        icon.setTint(accent);
        icon.setBounds(0, 0, dp(size), dp(size));
        view.setCompoundDrawablesRelative(icon, null, null, null);
        view.setCompoundDrawablePadding(dp(6));
    }

    private ImageView icon(int resource, int color) {
        final var icon = new ImageView(getContext());
        icon.setImageResource(resource);
        icon.setImageTintList(ColorStateList.valueOf(color));
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    private GradientDrawable box(int fill, int stroke, int width, int radius) {
        final var box = new GradientDrawable();
        box.setColor(fill);
        box.setCornerRadius(dp(radius));
        if (width > 0) box.setStroke(dp(width), stroke);
        return box;
    }

    private void rule(LinearLayout parent, int color, int margin) {
        final var line = new View(getContext());
        line.setBackgroundColor(color);
        final var params = match(margin);
        params.height = dp(1);
        parent.addView(line, params);
    }

    private LinearLayout row() {
        final var row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        return row;
    }

    private LinearLayout column() {
        final var column = new LinearLayout(getContext());
        column.setOrientation(VERTICAL);
        return column;
    }

    private LayoutParams match(int top) {
        final var params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(top);
        return params;
    }

    private LayoutParams square(int size, int end) {
        final var params = new LayoutParams(dp(size), dp(size));
        params.setMarginEnd(dp(end));
        return params;
    }

    private void pad(View view, int value) {
        final int p = dp(value);
        view.setPadding(p, p, p, p);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int color(int clear, int comic) {
        return palette.getColor(zorro ? comic : clear);
    }

    private String format(int id) {
        return getContext().getString(id, route);
    }

    private static void update(TextView view, CharSequence text) {
        if (!TextUtils.equals(view.getText(), text)) view.setText(text);
    }
}
