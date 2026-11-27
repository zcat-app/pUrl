package crypto.crab.app.purl.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.constraintlayout.widget.ConstraintSet;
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
    private static final String HOME_ADDRESS = "visit.homeAddress";
    private static final String HOME_ROUTE = "visit.homeRoute";

    static android.content.Intent intentForHomeDraft(Context context, String exact, int route) {
        return new android.content.Intent(context, VisitActivity.class)
                .putExtra(HOME_ADDRESS, exact)
                .putExtra(HOME_ROUTE, route);
    }

    private static final int[] ROUTE_OPTIONS = {R.id.visit_route_direct, R.id.visit_route_tor, R.id.visit_route_nym};
    private final NymOpenConfirmation nymOpen = new NymOpenConfirmation(this);
    private EditText input;
    private MaterialButtonToggleGroup routes;
    private boolean zorro;
    private boolean urlErrorShown;
    private String originalLanguage;
    private final java.util.List<RowFlow> rowFlows = new java.util.ArrayList<>();
    private int hintBasis; // the edit-area width the current link label was chosen for
    /** Only the fact that the shown reason judged the saved text; the reason itself is always re-derived from the literal text. */
    private static final String STATE_URL_ERROR = "visit_url_error_shown";

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale(base));
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScreenCapturePolicy.attachActivity(this);
        originalLanguage = SharedPreferencesUtils.getAppLanguage(this);
        zorro = presentation().skin() == crypto.crab.app.purl.utils.Appearance.Skin.ZORRO;
        setContentView(R.layout.visit_activity);
        input = findViewById(R.id.visit_url);
        // The link wraps to show the whole value but stays one logical line: Go/Enter opens, never inserts a newline.
        input.setHorizontallyScrolling(false);
        input.setMaxLines(Integer.MAX_VALUE);
        // Android supplies a smaller single-line filter by default. Keep a Home draft exact.
        if (getIntent().hasExtra(HOME_ADDRESS))
            input.setFilters(new android.text.InputFilter[]{HomeDraftLimit.refuseOverlongEdits(this)});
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
        rowFlows.add(new RowFlow(R.id.visit_snapshot, R.id.visit_snapshot_tile, R.id.visit_snapshot_text, R.id.visit_snapshot_chevron));
        rowFlows.add(new RowFlow(R.id.visit_i2p, R.id.visit_i2p_tile, R.id.visit_i2p_text, R.id.visit_i2p_chevron));
        rowFlows.add(new RowFlow(R.id.visit_i2p_names, R.id.visit_i2p_names_tile, R.id.visit_i2p_names_text, R.id.visit_i2p_names_chevron));
        final View snapshot = findViewById(R.id.visit_snapshot);
        button(snapshot);
        snapshot.setOnClickListener(view ->
                startActivity(new android.content.Intent(this, crypto.crab.app.purl.ui.web.WebActivity.class)));
        // The I2P visit needs a destination: this entry only moves to the link field. It grants no Start, naming or request.
        final View i2p = findViewById(R.id.visit_i2p);
        button(i2p);
        i2p.setContentDescription(getString(R.string.visit_i2p_row_description));
        i2p.setOnClickListener(view -> {
            input.requestFocus();
            revealField(); // an already focused field that was scrolled away still has to come into view
            WindowCompat.getInsetsController(getWindow(), input).show(WindowInsetsCompat.Type.ime());
        });
        final View names = findViewById(R.id.visit_i2p_names);
        button(names);
        names.setOnClickListener(view -> startActivity(new android.content.Intent(this, I2pNamesActivity.class)));
        final var back = findViewById(R.id.back_arrow);
        if (back != null) back.setOnClickListener(view -> getOnBackPressedDispatcher().onBackPressed());
        if (state == null) seedHomeDraft();
        renderRoute();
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
        if (state != null && state.getBoolean(STATE_URL_ERROR) && !BookmarkUrlValidator.isValid(input.getText().toString())) renderUrlError(true);
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(STATE_URL_ERROR, urlErrorShown);
    }

    @Override protected void onPause() {
        nymOpen.dismiss();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (!originalLanguage.equals(SharedPreferencesUtils.getAppLanguage(this))) {
            recreate(); // ordinary saved hierarchy retains the draft, route and validation state
            return;
        }
        renderRoute(); // refresh the saved default without changing this visit's selected route
    }

    /**
     * Brings the link field (label, text and caret as they are) into the scroll viewport; no focus, text or Intent change. A field that fits
     * is shown whole; a longer wrapped link (large text, small screen) is shown at its caret line, as typing would.
     */
    private void revealField() {
        final View box = findViewById(R.id.visit_url_layout);
        final View viewport = findViewById(R.id.visit_scroll);
        final Runnable reveal = () -> {
            final var layout = input.getLayout();
            if (box.getHeight() <= viewport.getHeight() || layout == null) {
                box.requestRectangleOnScreen(new android.graphics.Rect(0, 0, box.getWidth(), box.getHeight()), true);
                return;
            }
            final int line = layout.getLineForOffset(input.getSelectionEnd());
            input.requestRectangleOnScreen(new android.graphics.Rect(0, input.getTotalPaddingTop() + layout.getLineTop(line),
                    input.getWidth(), input.getTotalPaddingTop() + layout.getLineBottom(line)), true);
        };
        reveal.run();
        box.post(reveal); // again once the keyboard has resized the viewport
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

    /**
     * One saved-destination row (the three rows share one arrangement): the framed icon, the text column and the chevron sit side by side while every word of the title and summary fits
     * the column; when a word would not, the text takes the row's full width under the icon (chevron stays at the end), so words are never split.
     * The choice depends only on the row's width and the text's own paint, so it is stable and never changes the row's command or target.
     */
    private final class RowFlow {
        private final ConstraintLayout row;
        private final View tile, chevron;
        private final TextView[] texts;
        private final ConstraintSet beside = new ConstraintSet(), stacked = new ConstraintSet();
        private final int besideExtra;
        private boolean isStacked, placed;

        RowFlow(int rowId, int tileId, int textId, int chevronId) {
            row = findViewById(rowId);
            tile = findViewById(tileId);
            chevron = findViewById(chevronId);
            final android.view.ViewGroup column = findViewById(textId);
            texts = new TextView[]{(TextView) column.getChildAt(0), (TextView) column.getChildAt(1)};
            final var textMargins = (android.view.ViewGroup.MarginLayoutParams) column.getLayoutParams();
            besideExtra = tile.getLayoutParams().width + chevron.getLayoutParams().width + textMargins.getMarginStart() + textMargins.getMarginEnd();
            beside.clone(row);
            stacked.clone(row);
            final int gap = Math.round(8 * getResources().getDisplayMetrics().density);
            stacked.clear(tileId, ConstraintSet.BOTTOM);
            stacked.connect(textId, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START, 0);
            stacked.connect(textId, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END, 0);
            stacked.connect(textId, ConstraintSet.TOP, tileId, ConstraintSet.BOTTOM, gap);
            stacked.connect(chevronId, ConstraintSet.TOP, tileId, ConstraintSet.TOP, 0);
            stacked.connect(chevronId, ConstraintSet.BOTTOM, tileId, ConstraintSet.BOTTOM, 0);
            row.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                if (right - left != oldRight - oldLeft || !placed) arrange();
            });
        }
        /** True when a word of the title or summary is as wide as the column left beside the icon and chevron at this row width. */
        boolean wordWouldSplit(int rowWidth) {
            final int inner = rowWidth - row.getPaddingLeft() - row.getPaddingRight();
            if (inner <= 0) return false;
            final float room = inner - besideExtra;
            float widest = 0;
            for (TextView text : texts)
                for (String word : text.getText().toString().split("\\s+")) widest = Math.max(widest, text.getPaint().measureText(word));
            return widest >= room - 1;
        }
        /**
         * The rows form one list and share one arrangement: all stacked as soon as any row needs the width, otherwise all beside. Every row reaches
         * the same answer from its own width (the rows are equally wide) and applies it only to itself, inside its own layout callback.
         */
        private void arrange() {
            boolean stack = false;
            for (RowFlow flow : rowFlows) stack |= flow.wordWouldSplit(row.getWidth());
            if (stack != isStacked || !placed) (stack ? stacked : beside).applyTo(row);
            isStacked = stack;
            placed = true;
        }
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

    private static int requiredRouteDescription(ViewerDestination.Kind kind) {
        return switch (kind) {
            case ONION -> R.string.design_route_forced_onion;
            case UNSUPPORTED_I2P -> R.string.design_route_forced_i2p;
            default -> 0;
        };
    }

    /** Display the same Nym destination admission the fixed viewer enforces. */
    private void renderDestination() {
        if (routes == null) return;
        final String typed = input.getText().toString();
        final var kind = ViewerDestination.classifyUrl(typed).kind();
        final int requiredDescription = requiredRouteDescription(kind);
        final var nymOption = findViewById(R.id.visit_route_nym);
        final boolean nymEligible = NymDestinationPolicy.permitsExplicitVisit(typed);
        nymOption.setEnabled(nymEligible);
        nymOption.setAlpha(nymEligible ? 1f : 0.5f);
        final int nymDescription = requiredDescription != 0 ? requiredDescription : R.string.nym_destination_unavailable;
        ViewCompat.setStateDescription(nymOption, nymEligible ? null : getString(nymDescription));
        final int selected = routes.getCheckedButtonId();
        final boolean nym = selected == R.id.visit_route_nym;
        final int description = requiredDescription != 0 ? requiredDescription
                : nym ? (nymEligible ? R.string.nym_route_choice_description : nymDescription)
                : selected == R.id.visit_route_tor ? R.string.design_route_tor_desc : R.string.design_route_direct_desc;
        ((TextView) findViewById(R.id.visit_route_desc)).setText(description);
        findViewById(R.id.visit_route_note).setVisibility(nym ? View.GONE : View.VISIBLE);

        final var open = (com.google.android.material.button.MaterialButton) findViewById(R.id.visit_open);
        open.setEnabled(!nym || nymOption.isEnabled());
        if (nym) {
            open.setText(R.string.nym_open);
            open.setIconResource(R.drawable.ic_nym_mixnet);
            return;
        }
        if (!zorro) {
            open.setText(R.string.design_sheet_route_title);
            open.setIconResource(R.drawable.b_ic_open);
            return;
        }
        final boolean i2p = kind == ViewerDestination.Kind.UNSUPPORTED_I2P;
        final boolean tor = kind == ViewerDestination.Kind.ONION || !i2p && selected == R.id.visit_route_tor;
        // A link the field admits but the dispatcher refuses (e.g. an .onion with a bad identity) goes to no route, so no route is named.
        final boolean refused = kind == ViewerDestination.Kind.INVALID && BookmarkUrlValidator.isValid(typed);
        open.setText(refused ? R.string.design_sheet_route_title : i2p ? R.string.design_open_via_i2p : tor ? R.string.design_open_via_tor : R.string.design_open_via_direct);
        open.setIconResource(refused ? R.drawable.e_ic_open : i2p ? R.drawable.e_ic_i2p : tor ? R.drawable.e_ic_tor : R.drawable.e_ic_direct);
    }

    /** Validates the literal text locally, then enters the existing viewer flow; no clipboard, connection or load before this. */
    private void open() {
        final String url = input.getText().toString();
        if (!BookmarkUrlValidator.isValid(url)) {
            renderUrlError(true);
            input.requestFocus();
            // The reason is the answer to the command: keep it on screen under a long wrapped link at large text.
            final View shown = findViewById(zorro ? R.id.visit_url_error_row : R.id.visit_url_error);
            revealAfterLayout(shown);
            return;
        }
        renderUrlError(false);
        final int selected = routes.getCheckedButtonId();
        if (selected == R.id.visit_route_nym) {
            nymOpen.open(url, zorro, () -> routes.getCheckedButtonId() == R.id.visit_route_nym
                    && url.contentEquals(input.getText()) && !isFinishing());
        } else if (selected == R.id.visit_route_direct || selected == R.id.visit_route_tor) {
            startActivity(RequestUtils.viewerIntent(this, url, selected == R.id.visit_route_tor));
        }
    }

    private void renderUrlError(final boolean error) {
        urlErrorShown = error;
        final TextView reason = findViewById(R.id.visit_url_error);
        reason.setText(error ? getString(R.string.error_add_not_valid_url) : "");
        final TextInputLayout layout = findViewById(R.id.visit_url_layout);
        final float density = getResources().getDisplayMetrics().density;
        final int errorColor = getColor(zorro ? R.color.e_cut_text : R.color.b_error);
        layout.setBoxStrokeColorStateList(error ? new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{errorColor, errorColor})
                : getColorStateList(zorro ? R.color.e_field_stroke : R.color.b_field_stroke));
        if (zorro) {
            layout.setBoxStrokeWidth(Math.round((error ? 3 : 2) * density));
            layout.setBoxStrokeWidthFocused(Math.round(3 * density));
            findViewById(R.id.visit_url_error_row).setVisibility(error ? View.VISIBLE : View.GONE);
            ((TextView) findViewById(R.id.visit_url_label)).setTextColor(getColor(error ? R.color.e_cut_text : R.color.e_ink));
        } else {
            layout.setBoxStrokeWidth(Math.round((error ? 2 : 1) * density));
            layout.setBoxStrokeWidthFocused(Math.round(2 * density));
            layout.setHintTextColor(ColorStateList.valueOf(error ? errorColor : getColor(R.color.b_primary)));
            layout.setDefaultHintTextColor(ColorStateList.valueOf(error ? errorColor : getColor(R.color.b_on_surface_variant)));
            layout.setEndIconVisible(error);
            reason.setVisibility(error ? View.VISIBLE : View.GONE);
        }
    }

    /** Next-visit scope and the selected route's own meaning; the saved default is only read, never written. */
    private void renderRoute() {
        if (routes == null) return;
        final boolean globalTor = SharedPreferencesUtils.isAppUseTor(this);
        ((TextView) findViewById(R.id.visit_route_scope)).setText(getString(R.string.design_sheet_route_global,
                getString(globalTor ? R.string.archive_route_tor : R.string.archive_route_direct)));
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
