package crypto.crab.app.purl.ui;

import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.RelativeSizeSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.nym.NymVisitActivity;
import crypto.crab.app.purl.utils.NymDestinationPolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewerDestination;

/** Home draft presentation. Visit is the only owner of Open and downstream route decisions. */
final class HomeRoutePicker implements TextWatcher {
    private static final String CHOICE = "home.visitRoute";
    private static final String EXPANDED = "home.visitRoutesExpanded";
    private static final int[] CHOICES = {R.id.visit_route_direct, R.id.visit_route_tor, R.id.visit_route_nym};

    private final MainActivity home;
    private final EditText field;
    private final TextView visit;
    private final int visitPaddingStart;
    private final LinearLayout visitGroup;
    private final TextView toggle;
    private final View chooser;
    private final RadioGroup radios;
    private final TextView nymReason;
    private final TextView addressError;
    private final boolean zorro;
    private boolean expanded;
    private int nymRefusal;
    private int override = View.NO_ID;
    private String renderedAddress;
    private int renderedRoute;

    HomeRoutePicker(MainActivity home, EditText field) {
        this.home = home;
        this.field = field;
        this.zorro = AppearanceActivity.isZorro(home);
        visit = home.findViewById(R.id.home_visit);
        visitPaddingStart = visit.getPaddingStart();
        visitGroup = home.findViewById(R.id.home_visit_group);
        toggle = home.findViewById(R.id.home_route_toggle);
        chooser = home.findViewById(R.id.home_route_chooser);
        radios = chooser.findViewById(R.id.home_route_choices);
        final int lineWidth = Math.max(1, Math.round(home.getResources().getDisplayMetrics().density));
        final var split = new GradientDrawable();
        split.setSize(lineWidth, lineWidth);
        split.setColor(home.getColor(zorro ? R.color.e_on_primary : R.color.b_on_primary));
        split.setAlpha(130);
        visitGroup.setDividerDrawable(split);
        visitGroup.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        final var separator = new GradientDrawable();
        separator.setSize(lineWidth, lineWidth);
        separator.setColor(home.getColor(zorro ? R.color.e_outline_soft : R.color.b_outline_variant));
        radios.setDividerDrawable(separator);
        radios.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        nymReason = chooser.findViewById(R.id.home_route_reason);
        addressError = home.findViewById(R.id.home_route_error);
        final int outline = home.getColor(zorro ? R.color.e_outline_soft : R.color.b_outline);
        final int selection = home.getColor(zorro ? R.color.e_ink : R.color.b_primary);
        final var indicatorTint = new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{selection, outline});
        for (int route : CHOICES) {
            final RadioButton row = radios.findViewById(route);
            row.setCompoundDrawableTintList(indicatorTint);
            row.setOnClickListener(v -> select(route));
        }
        toggle.setOnClickListener(v -> {
            if (!isOrdinary(field.getText().toString())) return;
            expanded = !expanded;
            render();
            if (expanded) androidx.core.view.OneShotPreDrawListener.add(chooser, () -> {
                if (!expanded || !chooser.isShown()) return;
                // At large text the whole chooser can exceed the viewport. Reveal the refusal at its end.
                final View target = nymReason.isShown() ? nymReason : chooser;
                target.requestRectangleOnScreen(new android.graphics.Rect(0, 0, target.getWidth(), target.getHeight()),
                        target == nymReason);
            });
        });
        if (home.getResources().getConfiguration().fontScale >= 2f) fitLargeText();
        field.addTextChangedListener(this);
        resume();
    }

    void resume() {
        nymRefusal = NymVisitActivity.offerRefusal(home);
        render();
    }

    void restore(Bundle state) {
        if (state == null || field.length() == 0) return;
        final int saved = state.getInt(CHOICE, View.NO_ID);
        if (saved == R.id.visit_route_direct || saved == R.id.visit_route_tor || saved == R.id.visit_route_nym) override = saved;
        expanded = state.getBoolean(EXPANDED) && isOrdinary(field.getText().toString());
        render();
    }

    void save(Bundle state) {
        state.putInt(CHOICE, override);
        state.putBoolean(EXPANDED, expanded);
    }

    void open() {
        final String exact = field.getText().toString();
        if (exact.isEmpty()) {
            home.startActivity(new android.content.Intent(home, VisitActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            return;
        }
        final var kind = validKind(exact);
        if (kind == ViewerDestination.Kind.INVALID) return;
        // A worker can install a new default before the main thread receives its callback.
        // Dispatch only the route presented for this tap.
        final int route = kind == ViewerDestination.Kind.ORDINARY ? renderedRoute : View.NO_ID;
        if (route == R.id.visit_route_nym && (!NymDestinationPolicy.permitsExplicitVisit(exact)
                || !NymVisitActivity.isAvailableForVisit(home))) {
            resume();
            return;
        }
        home.enterDraft(VisitActivity.intentForHomeDraft(home, exact, route),
                VisitActivity.class, VisitActivity.HOME_ADDRESS, route);
        resetChoice();
        render();
    }

    private void select(int route) {
        final String exact = field.getText().toString();
        if (!expanded || !isOrdinary(exact)) return;
        if (route == R.id.visit_route_nym && !nymSelectable(exact)) {
            render();
            return;
        }
        override = route;
        expanded = false;
        render();
        if (toggle.isInTouchMode()) return;
        toggle.requestFocus();
    }

    private int chosenRoute() {
        if (override != View.NO_ID) return override;
        return SharedPreferencesUtils.isAppUseTor(home) ? R.id.visit_route_tor : R.id.visit_route_direct;
    }

    private boolean nymSelectable(String exact) {
        return nymRefusal == 0 && NymDestinationPolicy.permitsExplicitVisit(exact);
    }

    static boolean isOrdinary(String exact) {
        return validKind(exact) == ViewerDestination.Kind.ORDINARY;
    }

    private static ViewerDestination.Kind validKind(String exact) {
        final var shown = OpeningPresentation.forInput(exact, false);
        return shown.supported() ? shown.kind() : ViewerDestination.Kind.INVALID;
    }

    private void render() {
        final String exact = field.getText().toString();
        renderedAddress = exact;
        final var kind = validKind(exact);
        final boolean web = kind == ViewerDestination.Kind.ORDINARY;
        final boolean invalid = !exact.isEmpty() && kind == ViewerDestination.Kind.INVALID;
        final boolean nymValid = web && NymDestinationPolicy.permitsExplicitVisit(exact);
        final int route = chosenRoute();
        renderedRoute = route;
        final int routeText = switch (kind) {
            case ORDINARY -> route == R.id.visit_route_nym ? R.string.home_visit_via_nym
                    : route == R.id.visit_route_tor ? R.string.home_visit_via_tor : R.string.design_route_direct_short;
            case ONION -> R.string.home_visit_via_tor;
            case UNSUPPORTED_I2P -> R.string.home_visit_via_i2p;
            case INVALID -> 0;
        };
        final String label = home.getString(R.string.appearance_visit);
        if (routeText == 0) {
            visit.setText(label);
        } else {
            final var caption = new SpannableString(label + "\n" + home.getString(routeText));
            caption.setSpan(new RelativeSizeSpan(0.82f), label.length() + 1, caption.length(), 0);
            visit.setText(caption);
        }
        visit.setEnabled(!invalid && !(web && route == R.id.visit_route_nym && (!nymValid || nymRefusal != 0)));
        visitGroup.setEnabled(!invalid);
        toggle.setVisibility(web ? View.VISIBLE : View.GONE);
        // On wide Home the caption is centred in the whole action, including the separate route target.
        final boolean wideSplit = web && home.getResources().getConfiguration().screenWidthDp >= 600;
        final int paddingStart = visitPaddingStart + (wideSplit
                ? toggle.getLayoutParams().width + visitGroup.getDividerDrawable().getIntrinsicWidth() : 0);
        if (visit.getPaddingStart() != paddingStart)
            visit.setPaddingRelative(paddingStart, visit.getPaddingTop(), visit.getPaddingEnd(), visit.getPaddingBottom());
        chooser.setVisibility(web && expanded ? View.VISIBLE : View.GONE);
        toggle.setText(expanded ? "▴" : "▾");
        toggle.setStateDescription(home.getString(expanded ? R.string.home_visit_routes_expanded : R.string.home_visit_routes_collapsed));
        radios.findViewById(R.id.visit_route_nym).setEnabled(nymValid && nymRefusal == 0);
        radios.check(route);
        nymReason.setVisibility(nymValid && nymRefusal == 0 ? View.GONE : View.VISIBLE);
        final int reason = nymValid ? nymRefusal : R.string.nym_destination_unavailable;
        if (reason != 0) nymReason.setText(reason);
        addressError.setVisibility(invalid ? View.VISIBLE : View.GONE);
        if (invalid) {
            final String message = home.getString(OpeningPresentation.correction(exact));
            if (!message.contentEquals(addressError.getText())) addressError.setText(message);
        }
    }

    /** Recover room from margins and leading at large text while keeping labels and targets full-size. */
    private void fitLargeText() {
        final View homeGroup = home.findViewById(R.id.home_group);
        final View taskCard = home.findViewById(R.id.home_task_panel);
        final TextView intro = home.findViewById(R.id.home_intro);
        final View guidance = home.findViewById(R.id.home_intro_spacing);
        final TextView clipboard = home.findViewById(R.id.home_clip_note);
        verticalPadding(homeGroup, 8);
        verticalPadding(taskCard, 12);
        verticalPadding(field, 12);
        margins(home.findViewById(R.id.home_route_field_box), 0, 8);
        margins(guidance, zorro ? 0 : 6, 10);
        margins(clipboard, 8, 8);
        margins(chooser, 8, 0);
        intro.setIncludeFontPadding(false);
        if (guidance instanceof TextView guidanceText) {
            guidanceText.setIncludeFontPadding(false);
            guidanceText.setLineSpacing(0, 1.15f);
        } else {
            verticalPadding(intro, 12);
            intro.setLineSpacing(0, 1.15f);
        }
        clipboard.setIncludeFontPadding(false);
        clipboard.setLineSpacing(0, 1.15f);
    }

    private void verticalPadding(View view, int vertical) {
        view.setPaddingRelative(view.getPaddingStart(), dp(vertical), view.getPaddingEnd(), dp(vertical));
    }

    private void margins(View view, int top, int bottom) {
        final var params = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        params.topMargin = dp(top);
        params.bottomMargin = dp(bottom);
        view.setLayoutParams(params);
    }

    private int dp(int value) {
        return Math.round(value * home.getResources().getDisplayMetrics().density);
    }

    private void resetChoice() {
        override = View.NO_ID;
        expanded = false;
    }

    @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
    @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
    @Override public void afterTextChanged(Editable text) {
        if (TextUtils.equals(renderedAddress, text)) return;
        // A one-visit choice belongs to the draft, including incomplete edits. A fixed
        // destination always takes precedence and open() still consumes the choice.
        if (text.length() == 0) resetChoice();
        else expanded = override == R.id.visit_route_nym && isOrdinary(text.toString())
                && !nymSelectable(text.toString());
        render();
    }
}
