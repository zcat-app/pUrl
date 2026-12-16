package crypto.crab.app.purl.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.textfield.TextInputLayout;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.BookmarkUrlValidator;
import crypto.crab.app.purl.utils.NymDestinationPolicy;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewerDestination;

/** Local navigation destination; only the explicit Open action enters the existing viewer flow. */
public final class VisitActivity extends AppearanceActivity {
    static final String HOME_ADDRESS = "visit.homeAddress";
    private static final String HOME_ROUTE = "visit.homeRoute";

    static android.content.Intent intentForHomeDraft(Context context, String exact, int route) {
        return new android.content.Intent(context, VisitActivity.class)
                .putExtra(HOME_ADDRESS, exact)
                .putExtra(HOME_ROUTE, route);
    }

    private static final int[] ROUTE_OPTIONS = {R.id.visit_route_direct, R.id.visit_route_tor, R.id.visit_route_nym};
    private final NymOpenConfirmation nymOpen = new NymOpenConfirmation(this);
    private UrlDraftEditText input;
    private MaterialButtonToggleGroup routes;
    private boolean zorro;
    private boolean urlErrorShown;
    private boolean invalidStyle;
    private android.app.Dialog presentationDialog;
    private boolean resumed;
    private int hintBasis; // the edit-area width the current link label was chosen for
    /** Only the fact that the shown reason judged the saved text; the reason itself is always re-derived from the literal text. */
    private static final String STATE_URL_ERROR = "visit_url_error_shown";

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale(base));
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScreenCapturePolicy.attachActivity(this);
        zorro = presentation().skin() == crypto.crab.app.purl.utils.Appearance.Skin.ZORRO;
        setContentView(R.layout.visit_activity);
        if (zorro) arrangeZorroGuide();
        input = findViewById(R.id.visit_url);
        // Keep one logical line. Show up to five wrapped lines or scroll very long links horizontally.
        input.setMaxLines(5);
        input.setVerticalScrollBarEnabled(true);
        if (!zorro) {
            final TextInputLayout layout = findViewById(R.id.visit_url_layout);
            layout.setEndIconMode(TextInputLayout.END_ICON_CUSTOM);
            layout.setEndIconOnClickListener(null); // a status mark, not a button: the reason below is the announced text
            layout.setEndIconVisible(false);
            // The collapsed/expanded label is the full "Link to open" wherever its drawn width fits, the short one only where it would be cut.
            layout.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                if (input.getWidth() != hintBasis || right - left != oldRight - oldLeft) fitHint(layout);
            });
        }
        // Start with the saved Direct/Tor default. This choice belongs to the current visit.
        routes = findViewById(R.id.visit_route_group);
        routes.check(SharedPreferencesUtils.isAppUseTor(this) ? R.id.visit_route_tor : R.id.visit_route_direct);
        routes.addOnButtonCheckedListener((group, id, checked) -> {
            nymOpen.dismiss();
            if (checked) renderRoute();
        });
        routes.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> fitRouteOptions());
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
            @Override public void afterTextChanged(android.text.Editable text) {
                nymOpen.dismiss();
                // A shown reason belongs to the text it judged: editing clears it rather than leaving a stale error.
                if (urlErrorShown) renderUrlError(false);
                renderDestination();
            }
        });
        input.setOnEditorActionListener((view, action, event) -> {
            // TextView reports a hardware Enter with the field's Go action AND the key event, so the event decides first.
            final boolean enter = event != null
                    && (event.getKeyCode() == KeyEvent.KEYCODE_ENTER || event.getKeyCode() == KeyEvent.KEYCODE_NUMPAD_ENTER);
            if (enter) {
                // One physical press opens once: auto-repeats and the key-up are consumed (never a second viewer, never a newline).
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) open();
                return true;
            }
            if (action == EditorInfo.IME_ACTION_GO) { open(); return true; }
            return false;
        });
        findViewById(R.id.visit_open).setOnClickListener(view -> open());
        findViewById(R.id.visit_info).setOnClickListener(this::showInfo);
        findViewById(R.id.visit_more).setOnClickListener(this::showMore);
        final var back = findViewById(R.id.back_arrow);
        if (back != null) back.setOnClickListener(view -> getOnBackPressedDispatcher().onBackPressed());
        if (state == null) seedHomeDraft();
        else input.restoreDraft(state, "visit.url");
        renderRoute();
    }

    private void arrangeZorroGuide() {
        final var configuration = getResources().getConfiguration();
        if (configuration.fontScale < 1.3f && configuration.screenWidthDp >= 360) return;

        final LinearLayout guide = findViewById(R.id.visit_zorro_guide);
        guide.setOrientation(LinearLayout.VERTICAL);
        final TextView message = findViewById(R.id.visit_zorro_guide_text);
        message.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        message.setBackgroundResource(R.drawable.e_i2p_neutral_bubble_top);
        final float density = getResources().getDisplayMetrics().density;
        final int horizontalPadding = Math.round(12 * density);
        message.setPaddingRelative(horizontalPadding, Math.round(18 * density),
                horizontalPadding, Math.round(10 * density));
    }

    private void seedHomeDraft() {
        final String exact = getIntent().getStringExtra(HOME_ADDRESS);
        if (exact == null || exact.length() > HomeDraftLimit.MAX_UNITS) return;
        input.setText(exact);
        input.setSelection(input.length());
        final int route = getIntent().getIntExtra(HOME_ROUTE, View.NO_ID);
        if (HomeRoutePicker.isOrdinary(exact) && (route == R.id.visit_route_direct || route == R.id.visit_route_tor
                || route == R.id.visit_route_nym && NymDestinationPolicy.permitsExplicitVisit(exact))) {
            routes.check(route);
        }
    }

    @Override protected void onPostCreate(Bundle state) {
        super.onPostCreate(state);
        renderRoute(); // after a restored selection
        // The restored text is the text the reason judged; a reason is only shown again while that text is still invalid.
        if (state != null && state.getBoolean(STATE_URL_ERROR) && !OpeningPresentation.forInput(input.getText().toString(), false).supported()) renderUrlError(true);
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        input.saveDraft(state, "visit.url");
        state.putBoolean(STATE_URL_ERROR, urlErrorShown);
    }

    @Override protected void onPause() {
        resumed = false;
        if (presentationDialog != null) presentationDialog.dismiss();
        nymOpen.dismiss();
        super.onPause();
    }

    @Override protected void onBrowsingChange(Preference key) {
        if (key == Preference.TOR) renderRoute();
    }

    @Override protected void onResume() {
        super.onResume();
        if (refreshLanguage()) return;
        resumed = true;
        renderRoute(); // refresh the saved default without changing this visit's selected route
    }

    /** Reading/navigation surfaces only. Neither opening nor dismissal grants a visit. */
    private void track(android.app.Dialog dialog, View anchor) {
        presentationDialog = dialog;
        dialog.setOnDismissListener(ignored -> {
            if (presentationDialog != dialog) return;
            presentationDialog = null;
            if (resumed && anchor.isAttachedToWindow()) {
                anchor.requestFocus();
                anchor.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
            }
        });
        ScreenCapturePolicy.showDialog(dialog, this);
    }

    private void showInfo(View anchor) {
        if (presentationDialog != null) presentationDialog.dismiss();
        // Read the current literal draft and this visit's retained choice; help grants no route or action.
        final String exact = input.getText().toString();
        final var shown = OpeningPresentation.forInput(exact, routes.getCheckedButtonId() == R.id.visit_route_tor);
        final int title;
        final int[] sections;
        if (exact.isEmpty()) {
            title = R.string.visit_help_title;
            sections = new int[]{R.string.visit_help_link_heading, R.string.visit_help_link,
                    R.string.visit_help_route_heading, R.string.visit_help_routes};
        } else if (!shown.supported()) {
            title = R.string.visit_help_invalid_title;
            sections = new int[]{R.string.visit_help_check_heading, R.string.visit_help_invalid,
                    R.string.visit_help_route_heading, R.string.visit_help_invalid_route};
        } else if (shown.route() == OpeningPresentation.Route.I2P) {
            title = R.string.visit_help_i2p_title;
            final var destination = crypto.crab.app.purl.i2p.I2pVisitDestination.parse(exact);
            sections = new int[]{R.string.visit_help_next_heading, R.string.visit_help_i2p_steps,
                    R.string.visit_help_address_heading,
                    destination.kind == crypto.crab.app.purl.i2p.I2pVisitDestination.Kind.READABLE
                            ? R.string.visit_help_i2p_name : R.string.visit_help_i2p_b32,
                    R.string.visit_help_session_heading, R.string.visit_help_i2p_session};
        } else if (shown.kind() == crypto.crab.app.purl.utils.ViewerDestination.Kind.ONION) {
            title = R.string.visit_help_onion_title;
            sections = new int[]{R.string.visit_help_next_heading, R.string.visit_help_onion,
                    R.string.visit_help_privacy_heading, R.string.visit_help_tor_limits};
        } else if (routes.getCheckedButtonId() == R.id.visit_route_nym) {
            title = R.string.nym_route_name;
            sections = new int[]{R.string.visit_help_route_heading,
                    NymDestinationPolicy.permitsExplicitVisit(exact) ? R.string.nym_route_choice_description
                            : R.string.nym_destination_unavailable,
                    R.string.visit_help_privacy_heading, R.string.nym_route_details};
        } else {
            final boolean tor = shown.route() == OpeningPresentation.Route.TOR;
            title = tor ? R.string.visit_help_tor_title : R.string.visit_help_direct_title;
            sections = new int[]{R.string.visit_help_route_heading,
                    tor ? R.string.visit_help_tor : R.string.visit_help_direct,
                    R.string.visit_help_privacy_heading,
                    tor ? R.string.visit_help_tor_limits : R.string.visit_help_direct_limits};
        }
        // The body alone scrolls; the dialog title and Close remain outside it at every text size.
        final var scroll = new android.widget.ScrollView(this) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                final int ceiling = Math.round(getResources().getDisplayMetrics().heightPixels * 0.52f);
                final int available = View.MeasureSpec.getMode(heightSpec) == View.MeasureSpec.UNSPECIFIED
                        ? ceiling : Math.min(ceiling, View.MeasureSpec.getSize(heightSpec));
                super.onMeasure(widthSpec, View.MeasureSpec.makeMeasureSpec(available, View.MeasureSpec.AT_MOST));
            }
        };
        scroll.setId(R.id.visit_info_scroll);
        scroll.setFillViewport(false);
        final var column = new android.widget.LinearLayout(this);
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        final int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        column.setPadding(pad, pad / 3, pad, pad / 3);
        scroll.addView(column);
        final int[] ids = {R.id.visit_info_heading1, R.id.visit_info_body1, R.id.visit_info_heading2,
                R.id.visit_info_body2, R.id.visit_info_heading3, R.id.visit_info_body3};
        for (int i = 0; i < sections.length; i++) {
            final boolean heading = i % 2 == 0;
            final int style = zorro ? (heading ? R.style.E_Purl_Text_Section : R.style.E_Purl_Text_Body)
                    : (heading ? R.style.B_Text_TitleSmall : R.style.B_Text_Body);
            final var text = new TextView(this, null, 0, style);
            text.setId(ids[i]);
            text.setText(sections[i]);
            text.setAccessibilityHeading(heading);
            text.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
            final var params = new android.widget.LinearLayout.LayoutParams(-1, -2);
            params.topMargin = heading ? (i == 0 ? 0 : pad * 2 / 3) : pad / 4;
            column.addView(text, params);
        }
        final var dialog = new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(title).setView(scroll)
                .setPositiveButton(R.string.visit_close, null).create();
        track(dialog, anchor);
        crypto.crab.app.purl.ui.web.ViewerPresentation.adaptDialog(dialog, this);
        final View heading = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (heading != null) {
            heading.setAccessibilityHeading(true);
            heading.setFocusableInTouchMode(true);
            heading.requestFocus(); // input focus; accessibility uses the titled dialog's normal announcement and headings
        }
    }

    private void showMore(View anchor) {
        if (presentationDialog != null) presentationDialog.dismiss();
        final var dialog = new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        final View sheet = getLayoutInflater().inflate(zorro ? R.layout.e_visit_options_sheet : R.layout.visit_options_sheet, null);
        dialog.setContentView(sheet);
        ViewCompat.setAccessibilityPaneTitle(sheet, getString(R.string.visit_more_title));
        final View snapshot = sheet.findViewById(R.id.visit_snapshot);
        button(snapshot);
        snapshot.setOnClickListener(view -> {
            dialog.dismiss();
            startActivity(new android.content.Intent(this, crypto.crab.app.purl.ui.web.WebActivity.class));
        });
        final View names = sheet.findViewById(R.id.visit_i2p_names);
        button(names);
        names.setOnClickListener(view -> {
            dialog.dismiss();
            I2pNamesActivity.open(this);
        });
        sheet.findViewById(R.id.visit_options_close).setOnClickListener(view -> dialog.dismiss());
        dialog.setOnShowListener(ignored -> {
            final View frame = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (frame != null) {
                frame.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                final var behavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(frame);
                behavior.setMaxHeight(Math.round(getResources().getDisplayMetrics().heightPixels * 0.9f));
                behavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
            }
        });
        track(dialog, anchor);
    }

    /**
     * Brings the validation reason fully into the scroll viewport once its own layout is final (it was just made visible, so its bounds are not yet
     * known); focus, selection, text and route are untouched.
     */
    private static void revealAfterLayout(final View shown) {
        final Runnable reveal = () -> shown.requestRectangleOnScreen(new android.graphics.Rect(0, 0, shown.getWidth(), shown.getHeight()), true);
        if (!shown.isLayoutRequested() && shown.getHeight() > 0) { reveal.run(); return; }
        shown.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View view, int left, int top, int right, int bottom, int oldLeft, int oldTop, int oldRight, int oldBottom) {
                view.removeOnLayoutChangeListener(this);
                view.post(reveal); // after the pass that gave the reason its place
            }
        });
    }

    private void fitHint(final TextInputLayout layout) {
        if (input.getWidth() == 0) return;
        hintBasis = input.getWidth();
        final String full = getString(R.string.visit_link_to_open);
        final var paint = new android.text.TextPaint(input.getPaint());
        final float density = getResources().getDisplayMetrics().density;
        // expanded: the field's own text size inside the edit area, which Material insets by its 12dp box padding (measured: a label 21px under the
        // area at 2x was already cut), so 14dp is kept free; collapsed: the smaller label on the border between the corners
        final float expanded = paint.measureText(full);
        paint.setTextSize(input.getTextSize() * 0.75f);
        final float collapsed = paint.measureText(full);
        final float room = input.getWidth() - input.getPaddingLeft() - input.getPaddingRight();
        final float border = layout.getWidth() - 32 * density;
        final String hint = expanded + 14 * density <= room && collapsed + 8 * density <= border ? full : getString(R.string.visit_link_hint);
        if (!hint.contentEquals(layout.getHint() == null ? "" : layout.getHint())) layout.setHint(hint);
    }

    /** Keep the ordinary choice while the destination temporarily selects a fixed route. */
    private void renderDestination() {
        final String exact = input.getText().toString();
        final int selected = routes.getCheckedButtonId();
        final var shown = OpeningPresentation.forInput(exact, selected == R.id.visit_route_tor);
        final boolean ordinary = shown.kind() == ViewerDestination.Kind.ORDINARY;
        final boolean nym = ordinary && selected == R.id.visit_route_nym;
        final boolean nymEligible = NymDestinationPolicy.permitsExplicitVisit(exact);
        final View nymOption = findViewById(R.id.visit_route_nym);
        nymOption.setEnabled(nymEligible);
        nymOption.setAlpha(nymEligible ? 1f : 0.5f);
        ViewCompat.setStateDescription(nymOption, nymEligible ? null : getString(R.string.nym_destination_unavailable));
        routes.setVisibility(exact.isEmpty() || ordinary ? View.VISIBLE : View.GONE);

        final boolean i2p = shown.route() == OpeningPresentation.Route.I2P;
        final boolean globalTor = SharedPreferencesUtils.isAppUseTor(this);
        final String scope = shown.fixedByDestination()
                ? getString(R.string.visit_required_short, getString(i2p ? R.string.design_route_i2p : R.string.archive_route_tor))
                : !shown.supported() && !exact.isEmpty() ? getString(R.string.visit_route_unavailable)
                : getString(R.string.visit_scope_short, getString(globalTor ? R.string.archive_route_tor : R.string.design_route_direct_short));
        ((TextView) findViewById(R.id.visit_route_scope)).setText(scope);
        final TextView description = findViewById(R.id.visit_route_desc);
        final int explanation = exact.isEmpty() ? R.string.visit_route_empty
                : nym ? nymEligible ? R.string.nym_route_choice_description : R.string.nym_destination_unavailable
                : !shown.supported() ? OpeningPresentation.correction(exact)
                : i2p ? R.string.visit_i2p_next
                : shown.fixedByDestination() ? R.string.visit_onion_next
                : shown.route() == OpeningPresentation.Route.TOR
                        ? R.string.design_route_tor_desc : R.string.design_route_direct_desc;
        final boolean invalid = !exact.isEmpty() && (!shown.supported() || nym && !nymEligible);
        if (invalid != invalidStyle) {
            invalidStyle = invalid;
            styleUrlField(invalid);
            final int ink = getColor(invalid ? zorro ? R.color.e_cut_text : R.color.b_error
                    : zorro ? R.color.e_ink_soft : R.color.b_on_surface_variant);
            description.setTextColor(ink);
            final var icon = invalid ? getDrawable(zorro ? R.drawable.e_ic_warning : R.drawable.b_ic_error) : null;
            if (icon != null) icon.mutate().setTint(ink);
            description.setCompoundDrawablePadding(Math.round(8 * getResources().getDisplayMetrics().density));
            description.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null);
        }
        if (!android.text.TextUtils.equals(description.getText(), getText(explanation))) description.setText(explanation);
        description.setVisibility(nym || !exact.isEmpty() && (shown.fixedByDestination() || !shown.supported())
                ? View.VISIBLE : View.GONE);

        final var open = (com.google.android.material.button.MaterialButton) findViewById(R.id.visit_open);
        final int label = nym ? R.string.nym_open : !shown.supported() ? R.string.visit_open_action
                : i2p ? R.string.design_open_via_i2p : shown.route() == OpeningPresentation.Route.TOR
                        ? R.string.design_open_via_tor : R.string.design_open_via_direct;
        open.setText(R.string.visit_open_action);
        open.setContentDescription(getString(label));
        open.setIcon(null);
        open.setEnabled((exact.isEmpty() || shown.supported()) && (!nym || nymEligible));
    }

    /** Validates the literal text locally, then enters the existing viewer flow; no clipboard, connection or load before this. */
    private void open() {
        final String url = input.getText().toString();
        final int selected = routes.getCheckedButtonId();
        final var destination = OpeningPresentation.forInput(url, selected == R.id.visit_route_tor);
        if (!destination.supported()) {
            renderUrlError(true);
            input.requestFocus();
            if (input instanceof VisitLinkEditText edit) edit.prioritizeValidationFeedback(true);
            // Keep the reason visible below the link field at large text sizes.
            final View shown = findViewById(zorro ? R.id.visit_url_error_row : R.id.visit_url_error);
            revealAfterLayout(shown);
            return;
        }
        renderUrlError(false);
        if (destination.kind() == ViewerDestination.Kind.ORDINARY && selected == R.id.visit_route_nym) {
            if (!NymDestinationPolicy.permitsExplicitVisit(url)) { renderDestination(); return; }
            nymOpen.open(url, zorro, () -> routes.getCheckedButtonId() == R.id.visit_route_nym
                    && url.contentEquals(input.getText()) && !isFinishing());
        } else {
            startActivity(RequestUtils.viewerIntent(this, url, selected == R.id.visit_route_tor));
        }
    }

    private void renderUrlError(final boolean error) {
        urlErrorShown = error;
        if (!error && input instanceof VisitLinkEditText edit) edit.prioritizeValidationFeedback(false);
        final TextView reason = findViewById(R.id.visit_url_error);
        reason.setText(error ? getString(BookmarkUrlValidator.isValid(input.getText().toString())
                ? OpeningPresentation.correction(input.getText().toString()) : R.string.error_add_not_valid_url) : "");
        findViewById(zorro ? R.id.visit_url_error_row : R.id.visit_url_error).setVisibility(error ? View.VISIBLE : View.GONE);
        styleUrlField(error || invalidStyle);
    }

    private void styleUrlField(boolean error) {
        final TextInputLayout layout = findViewById(R.id.visit_url_layout);
        final float density = getResources().getDisplayMetrics().density;
        final int errorColor = getColor(zorro ? R.color.e_cut_text : R.color.b_error);
        layout.setBoxStrokeColorStateList(error ? new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{errorColor, errorColor})
                : getColorStateList(zorro ? R.color.e_field_stroke : R.color.b_field_stroke));
        if (zorro) {
            layout.setBoxStrokeWidth(Math.round((error ? 3 : 2) * density));
            layout.setBoxStrokeWidthFocused(Math.round(3 * density));
            ((TextView) findViewById(R.id.visit_url_label)).setTextColor(getColor(error ? R.color.e_cut_text : R.color.e_ink));
        } else {
            layout.setBoxStrokeWidth(Math.round((error ? 2 : 1) * density));
            layout.setBoxStrokeWidthFocused(Math.round(2 * density));
            layout.setHintTextColor(ColorStateList.valueOf(error ? errorColor : getColor(R.color.b_primary)));
            layout.setDefaultHintTextColor(ColorStateList.valueOf(error ? errorColor : getColor(R.color.b_on_surface_variant)));
            layout.setEndIconVisible(error);
        }
    }

    /** Next-visit scope and the selected route's own meaning; the saved default is only read, never written. */
    private void renderRoute() {
        if (routes == null) return;
        if (!zorro) {
            // The chosen Clear segment is outlined (2dp primary, medium weight); the other keeps the thin neutral outline.
            final float density = getResources().getDisplayMetrics().density;
            for (int id : ROUTE_OPTIONS) {
                final var segment = (com.google.android.material.button.MaterialButton) findViewById(id);
                final boolean checked = routes.getCheckedButtonId() == id;
                segment.setStrokeWidth(Math.round((checked ? 2 : 1) * density));
                segment.setTypeface(checked ? android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL) : android.graphics.Typeface.DEFAULT);
            }
        }
        renderDestination();
        fitRouteOptions();
    }

    private void fitRouteOptions() {
        final int width = routes.getWidth();
        if (width == 0) return;
        int widest = 0;
        for (int id : ROUTE_OPTIONS) {
            final var button = (com.google.android.material.button.MaterialButton) findViewById(id);
            final int icon = button.getIcon() == null ? 0 : button.getIconPadding()
                    + (button.getIconSize() > 0 ? button.getIconSize() : button.getIcon().getIntrinsicWidth());
            final int label = (int) Math.ceil(android.text.Layout.getDesiredWidth(button.getText(), button.getPaint()));
            widest = Math.max(widest, label + button.getPaddingStart() + button.getPaddingEnd() + icon);
        }
        final boolean stack = widest * ROUTE_OPTIONS.length > width;
        final int orientation = stack ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL;
        if (routes.getOrientation() == orientation) return;
        routes.setOrientation(orientation);
        for (int id : ROUTE_OPTIONS) {
            final var button = findViewById(id);
            final var params = (LinearLayout.LayoutParams) button.getLayoutParams();
            params.width = stack ? LinearLayout.LayoutParams.MATCH_PARENT : 0;
            params.weight = stack ? 0f : 1f;
            button.setLayoutParams(params);
        }
    }

    /** A clickable row is announced as a button. */
    private static void button(final View row) {
        ViewCompat.setAccessibilityDelegate(row, new AccessibilityDelegateCompat() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
    }
}
