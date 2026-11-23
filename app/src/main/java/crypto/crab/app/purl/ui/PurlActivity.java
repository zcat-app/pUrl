package crypto.crab.app.purl.ui;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static android.view.View.GONE;
import static android.view.View.VISIBLE;

import static crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TYPED_ENTRY;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.view.inputmethod.InputMethodManager;
import android.text.Layout;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;


import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.ui.cleaning.CleaningRuleNames;
import crypto.crab.app.purl.ui.cleaning.CleaningSession;
import crypto.crab.app.purl.url.Parameter;
import crypto.crab.app.purl.url.UrlWithParams;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.NymDestinationPolicy;
import crypto.crab.app.purl.utils.ViewerDestination;

public class PurlActivity extends crypto.crab.app.purl.ui.AppearanceActivity {
    private static final String NON_HTTP_NOTICE = "cleaning.nonhttp";

    private Context context;
    private CleaningSession session;
    private boolean rendering;
    private TextView undoAction;
    private TextView outputExplanation;
    private TextView historyNotice;
    //UI
    private EditText originalUrlEditText;
    private EditText editedURLEditText;
    private CleaningRowsLayout dynamicLayout;
    private String rowsSource;
    private long rowsGeneration;
    private Switch torSwitch;
    private TextView torConnectionInfo;
    private View refreshImageView;
    private ImageView infoImageView;

    // data
    private String originalUrl;
    private UrlWithParams urlWithParams;
    private String resultUrl;
    private String customMessage = "";
    private boolean detailsVisible;
    private boolean originalOpen;
    private boolean originalEditing;
    private boolean isTriggeredFromOutside = false;

    private boolean automaticSwitch;
    private long timestampCheck;

    // Empty manual entry (clean_empty): the existing original_url field is hosted in the entry panel until Check/Clean is chosen.
    private static final String ENTRY_MODE = "cleaning.entry";
    private boolean entryMode;
    private ViewGroup fieldHome;
    private int fieldIndex;
    private ViewGroup.LayoutParams fieldParams;
    private android.graphics.drawable.Drawable fieldBackground;
    private CharSequence fieldHint;
    private final int[] fieldPadding = new int[4];
    private int fieldMinHeight;
    private View pinnedBar;
    /** The explanation or route sheet while it is open. Sheets are transient: recreation dismisses them and nothing is replayed. */
    private android.app.Dialog openSheet;
    private final NymOpenConfirmation nymOpen = new NymOpenConfirmation(this);

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);
        setContentView(R.layout.purl_activity);
        initLayout();

        context = this;
        dynamicLayout = findViewById(R.id.dynamicLayout);

        final Object retained = getLastCustomNonConfigurationInstance();
        if (savedInstanceState != null && savedInstanceState.containsKey("cleaning.visitTor"))
            visitTor = savedInstanceState.getBoolean("cleaning.visitTor");
        session = retained instanceof CleaningSession ? (CleaningSession) retained
                : savedInstanceState == null ? new CleaningSession(initialUrl())
                : new CleaningSession(readDraft(savedInstanceState));
        detailsVisible = savedInstanceState == null || savedInstanceState.getBoolean("cleaning.details");
        originalOpen = savedInstanceState == null ? getResources().getBoolean(R.bool.clean_original_expanded)
                : savedInstanceState.getBoolean("cleaning.originalOpen");
        originalEditing = savedInstanceState != null && savedInstanceState.getBoolean("cleaning.originalEditing");
        // A fresh draft with nothing yet entered is the designed clean_empty state; a recreated one keeps its own mode.
        entryMode = savedInstanceState == null ? session.state().source.isEmpty() : savedInstanceState.getBoolean(ENTRY_MODE);
        rendering = true;
        bindCountLine(findViewById(R.id.cleaning_counts));
        bindCountUnits(findViewById(R.id.cleaning_kept_count));
        bindCountUnits(findViewById(R.id.cleaning_dropped_count));
        initTor();
        initTextFields();
        processIntent();
        initButtons();
        // The entry panel and (in Zorro) the error bubble carry mascots: they are inflated only when the state actually needs them.
        if (entryMode) inflateStub(R.id.clean_entry_stub);
        initEntry();
        if (!zorro()) {
            // The section heading labels this EditText; its platform role communicates editability.
            // No duplicate outline legend or extra top inset is needed.
            bindLegendInset(findViewById(R.id.entry_legend), originalUrlEditText, 18, true, findViewById(R.id.entry_link_icon), findViewById(R.id.entry_error_icon));
        }
        rendering = false;
        renderState(true);
        // A fresh incoming link starts at its beginning. Keep restored drafts and focused edits
        // untouched; TextView otherwise scrolls its unfocused initial caret at the end into view.
        if (savedInstanceState == null && isTriggeredFromOutside) {
            final String initialOutput = resultUrl;
            androidx.core.view.OneShotPreDrawListener.add(editedURLEditText, () -> editedURLEditText.post(() -> {
                if (!editedURLEditText.hasFocus() && java.util.Objects.equals(resultUrl, initialOutput))
                    editedURLEditText.scrollTo(0, 0);
            }));
        }
        if (entryMode && savedInstanceState == null) originalUrlEditText.requestFocus();

        wrapWideDockButtonsWhole(findViewById(R.id.clean_dock));

        // Zorro adapts only when a complete label would split: a tall narrow screen gets a 2x2 grid with its labels; a short one
        // (height < 600dp) gets one row of icons whose labels remain content descriptions and tooltips, so the cleaned
        // link above stays visible in every locale. Normal text keeps four labelled columns.
        if (findViewById(R.id.clean_dock_grid) instanceof android.widget.GridLayout dock
                && getResources().getConfiguration().screenWidthDp < 600
                && dockWordWouldSplit(dock)) {
            final boolean short_ = getResources().getConfiguration().screenHeightDp < 600;
            dock.setColumnCount(short_ ? 4 : 2);
            final float density = getResources().getDisplayMetrics().density;
            for (int i = 0; i < dock.getChildCount(); i++) {
                if (!(dock.getChildAt(i) instanceof android.view.ViewGroup action) || action.getChildCount() < 2) continue;
                final var icon = action.getChildAt(0).getLayoutParams();
                icon.width = icon.height = Math.round((short_ ? 44 : 48) * density);
                action.getChildAt(0).setLayoutParams(icon);
                if (!short_ && action.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams params) params.bottomMargin = i < 2 ? dp(8) : 0;
                if (short_) {
                    action.setTooltipText(action.getContentDescription());
                    action.getChildAt(1).setVisibility(View.GONE);
                }
            }
        }

        // Compact Clear sections centre every wrapped action row and Open's explanatory copy.
        // Large-text pinned primary actions already fill their available width.
        if (!zorro() && getResources().getConfiguration().screenWidthDp < 600) {
            for (int id : new int[]{R.id.cleaning_primary_actions_flow, R.id.cleaning_open_actions_flow}) {
                if (findViewById(id) instanceof androidx.constraintlayout.helper.widget.Flow flow) {
                    flow.setHorizontalBias(0.5f);
                    flow.setFirstHorizontalBias(0.5f);
                    flow.setLastHorizontalBias(0.5f);
                }
            }
            for (int id : new int[]{R.id.cleaning_open_heading, R.id.route_scope_note})
                findViewById(id).setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        }
        pinActionsAtLargeText();
        widenCountsAtLargeText();

        final View back = findViewById(R.id.back_arrow);
        if (back != null) back.setOnClickListener(v->{
            session.closeField();
            getOnBackPressedDispatcher().onBackPressed();
        });
    }

    /**
     * Zorro at large text on a phone: the counts line leaves the column beside the pencil and takes the panel's whole width under the header, so a
     * localized "12 dropped, 0 kept" keeps each number with its label. The same views keep their ids; the polite live region moves with the line.
     */
    private void widenCountsAtLargeText() {
        final var configuration = getResources().getConfiguration();
        final View counts = findViewById(R.id.cleaning_counts);
        if (!zorro() || counts == null || configuration.fontScale < 1.3f || configuration.screenWidthDp >= 600) return;
        if (!(counts.getParent() instanceof LinearLayout line) || !(line.getParent() instanceof LinearLayout column)
                || !(column.getParent() instanceof LinearLayout header) || !(header.getParent() instanceof LinearLayout panel)) return;
        column.removeView(line);
        final var params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(2);
        panel.addView(line, panel.indexOfChild(header) + 1, params);
        line.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    }

    /**
     * Normal text on a narrow phone can still be too tight for four labelled columns in a longer language: when any
     * visible label's longest word, is wider than its column, the dock takes the same 2x2 grid as large text, so no word is split.
     */
    private boolean dockWordWouldSplit(final android.widget.GridLayout dock) {
        final float density = getResources().getDisplayMetrics().density;
        final float room = (getResources().getConfiguration().screenWidthDp - 16) * density / dock.getColumnCount() - 12 * density;
        for (int i = 0; i < dock.getChildCount(); i++) {
            if (!(dock.getChildAt(i) instanceof ViewGroup action) || action.getChildCount() < 2 || !(action.getChildAt(1) instanceof TextView label)) continue;
            final var texts = new java.util.ArrayList<String>();
            texts.add(label.getText().toString());
            for (final String text : texts)
                for (final String word : text.trim().split("\\s+")) if (label.getPaint().measureText(word) > room) return true;
        }
        return false;
    }

    /**
     * Clear's {@code clean_largetext} arrangement (fontScale >= 1.5 on a phone): Share is pinned full width above the destinations with
     * Copy and Save beside each other below it, so the cleaned link's commands never scroll away. The same three buttons keep their ids,
     * listeners and enabled state: they are only reparented out of the result card's wrapping row. Appearance only.
     */
    private void pinActionsAtLargeText() {
        final var configuration = getResources().getConfiguration();
        // A short screen keeps the commands in the card flow instead: the cleaned link must stay visible above them (design compact320).
        if (isZorro(this) || configuration.fontScale < 1.5f || configuration.screenWidthDp >= 600 || configuration.screenHeightDp < 600) return;
        final View share = findViewById(R.id.action_share), copy = findViewById(R.id.action_copy), save = findViewById(R.id.action_save);
        if (share == null || copy == null || save == null || share.getParent() != copy.getParent() || share.getParent() != save.getParent()
                || !(share.getParent() instanceof android.view.ViewGroup card) || !(findViewById(R.id.cleaning_scroll).getParent() instanceof LinearLayout column)) return;
        final float density = getResources().getDisplayMetrics().density;
        final var bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(getColor(R.color.b_surface_low));
        bar.setPadding(Math.round(16 * density), Math.round(8 * density), Math.round(16 * density), Math.round(4 * density));
        final var row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        card.removeView(share); card.removeView(copy); card.removeView(save);
        bar.addView(share, new LinearLayout.LayoutParams(-1, -2));
        final var left = new LinearLayout.LayoutParams(0, -2, 1); left.setMarginEnd(Math.round(4 * density));
        final var right = new LinearLayout.LayoutParams(0, -2, 1); right.setMarginStart(Math.round(4 * density));
        row.addView(copy, left); row.addView(save, right);
        final var rowParams = new LinearLayout.LayoutParams(-1, -2); rowParams.topMargin = Math.round(8 * density);
        bar.addView(row, rowParams);
        final View destinations = column.getChildAt(column.getChildCount() - 1);
        column.addView(bar, column.getChildCount() - 1); // directly above the destinations bar
        pinnedBar = bar;
        bar.setVisibility(entryMode ? GONE : VISIBLE);
        stackWhenAWordWouldSplit(row, density, (com.google.android.material.button.MaterialButton) copy, (com.google.android.material.button.MaterialButton) save);
        hideDestinationsOnScroll(findViewById(R.id.cleaning_scroll), destinations, density);
    }

    /**
     * Zorro's tablet dock (E design: labels are one line, the button flow wraps WHOLE buttons onto the next line). The flow alone would squeeze the last button of a
     * full row and wrap the words inside it, so the number of buttons per row is chosen from each button's own single-line width (text, icon and padding): the
     * leading buttons that fit share a row and the rest, each with its whole phrase and icon, move to the next one. Decided on every layout, so growing or
     * shrinking the window (or a new label after a route change) re-chooses it.
     */
    private void wrapWideDockButtonsWhole(final View dock) {
        if (!(dock instanceof ViewGroup group) || !(dock.findViewById(R.id.clean_dock_flow) instanceof androidx.constraintlayout.helper.widget.Flow flow)) return;
        final int gap = Math.round(12 * getResources().getDisplayMetrics().density);
        final int[] ids = {R.id.action_copy, R.id.action_share, R.id.action_preview};
        final int[] applied = {0};
        group.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            final int available = right - left - group.getPaddingLeft() - group.getPaddingRight();
            if (available <= 0) return;
            int used = 0, perRow = 0;
            for (final int id : ids) {
                if (!(dock.findViewById(id) instanceof com.google.android.material.button.MaterialButton button) || button.getVisibility() == GONE) continue;
                final int natural = (int) Math.ceil(button.getPaint().measureText(button.getText().toString().trim())) + button.getPaddingLeft() + button.getPaddingRight()
                        + button.getInsetLeft() + button.getInsetRight() + (button.getIcon() == null ? 0 : button.getIconSize() + button.getIconPadding());
                final int next = used + (perRow > 0 ? gap : 0) + natural;
                if (perRow > 0 && next > available) break;
                used = next;
                perRow++;
            }
            final int chosen = perRow;
            if (chosen > 0 && applied[0] != chosen) dock.post(() -> { if (applied[0] != chosen) { applied[0] = chosen; flow.setMaxElementsWrap(chosen); dock.requestLayout(); } });
        });
    }

    /**
     * Two actions share one row only while every word of each label fits its button; otherwise they stack at full width (the primary first), so a
     * localized word never splits mid-word, never ellipsizes and both targets stay equal. Decided from the real laid-out widths on every layout: a row
     * that stacked returns to one line when it has grown wide enough for the same test, so a short-lived narrow measure does not keep the stack.
     * {@code buttons} are in stacked (reading) order, the first being the primary action.
     */
    private void stackWhenAWordWouldSplit(final LinearLayout row, final float density, final com.google.android.material.button.MaterialButton... buttons) {
        final var sideBySide = new java.util.ArrayList<View>();
        final var sideBySideParams = new java.util.ArrayList<ViewGroup.LayoutParams>();
        for (int i = 0; i < row.getChildCount(); i++) { sideBySide.add(row.getChildAt(i)); sideBySideParams.add(row.getChildAt(i).getLayoutParams()); }
        final boolean[] stacked = {false};
        row.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            final int width = right - left - row.getPaddingLeft() - row.getPaddingRight();
            if (width <= 0) return;
            final boolean fits = wordsFitSideBySide(width, sideBySide, sideBySideParams);       // the same test in both states: no flip-flop
            if (fits == !stacked[0]) return;
            row.post(() -> {
                if (fits == !stacked[0]) return;
                stacked[0] = !fits;
                row.removeAllViews();
                if (stacked[0]) {
                    row.setOrientation(LinearLayout.VERTICAL);
                    for (int i = 0; i < buttons.length; i++) {
                        final var params = new LinearLayout.LayoutParams(-1, -2);
                        if (i > 0) params.topMargin = Math.round(8 * density);
                        row.addView(buttons[i], params);
                    }
                } else {
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    for (int i = 0; i < sideBySide.size(); i++) row.addView(sideBySide.get(i), sideBySideParams.get(i));
                }
                row.requestLayout();
            });
        });
    }

    /**
     * Whether, laid out in one row of {@code width} pixels in the given order, every button would keep each word of its label whole. A weighted button gets its
     * share of the row; a wrapped one its single-line width, or what the buttons before it leave. The icon's room counts only for a button that has an icon.
     */
    private static boolean wordsFitSideBySide(final int width, final java.util.List<View> views, final java.util.List<ViewGroup.LayoutParams> params) {
        float weights = 0; int margins = 0;
        for (final var p : params) if (p instanceof LinearLayout.LayoutParams l) { weights += l.weight; margins += l.leftMargin + l.rightMargin; }
        int remaining = width - margins;
        for (int i = 0; i < views.size(); i++) {
            if (!(views.get(i) instanceof com.google.android.material.button.MaterialButton button)) continue;
            final float weight = params.get(i) instanceof LinearLayout.LayoutParams l ? l.weight : 0;
            final int chrome = button.getPaddingLeft() + button.getPaddingRight() + (button.getIcon() == null ? 0 : button.getIconSize() + button.getIconPadding());
            final String text = button.getText().toString().trim();
            final int allotted = weight > 0 ? Math.round((width - margins) * weight / weights)
                    : Math.min(remaining, (int) Math.ceil(button.getPaint().measureText(text)) + chrome);
            remaining -= allotted;
            for (final String word : text.split("\\s+")) if (button.getPaint().measureText(word) > allotted - chrome) return false;
        }
        return true;
    }

    /**
     * The same arrangement: the destinations bar hides while the user reads down the parameters and returns when they scroll back up
     * (or reach the top), so Share stays pinned while the parameters get the room. Visibility only: the destinations keep their ids,
     * listeners and selected state, and a 400 ms settle window ignores the scroll change that hiding/showing itself causes (no flicker loop).
     */
    private void hideDestinationsOnScroll(View scroll, View destinations, float density) {
        if (!(scroll instanceof android.widget.ScrollView view) || destinations == null) return;
        final int slop = Math.round(48 * density);
        final long[] settleUntil = {0};
        final int[] anchor = {0};
        final boolean[] down = {false};
        view.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            if (android.os.SystemClock.uptimeMillis() < settleUntil[0]) { anchor[0] = y; return; }
            final boolean movingDown = y > oldY;
            if (y != oldY && movingDown != down[0]) { down[0] = movingDown; anchor[0] = oldY; }
            final boolean hidden = destinations.getVisibility() == View.GONE;
            final boolean wantHidden = y > 0 && (hidden ? !(!movingDown && Math.abs(y - anchor[0]) >= slop) : movingDown && Math.abs(y - anchor[0]) >= slop);
            if (wantHidden != hidden) {
                destinations.setVisibility(wantHidden ? View.GONE : View.VISIBLE);
                settleUntil[0] = android.os.SystemClock.uptimeMillis() + 400;
                anchor[0] = y;
            }
        });
    }

    private void initLayout() {
        final View root = findViewById(R.id.cleaning_root);
        final int left = root.getPaddingLeft(), top = root.getPaddingTop();
        final int right = root.getPaddingRight(), bottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            final var edges = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(left + edges.left, top + edges.top, right + edges.right, bottom + edges.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);

    }

    /** External shares arrive as URL_TO_PROCESS; text typed on the home screen is internal manual entry. */
    private String initialUrl() {
        final var shared = getIntent().getStringExtra(URL_TO_PROCESS);
        return shared != null ? shared : getIntent().getStringExtra(URL_TYPED_ENTRY);
    }

    private boolean zorro() {
        return presentation().skin() == crypto.crab.app.purl.utils.Appearance.Skin.ZORRO;
    }

    private Boolean visitTor;
    private void initTor() {
        final View route = findViewById(R.id.editor_route);
        if (route != null) route.setOnClickListener(view -> showRouteChoice(OpenTarget.NONE));
        final var group = (com.google.android.material.button.MaterialButtonToggleGroup) findViewById(R.id.route_toggle_group);
        if (group != null) group.addOnButtonCheckedListener((owner, id, checked) -> {
            if (checked && !rendering) { session.closeField(); visitTor = id == R.id.route_toggle_tor; updateRoute(); }
        });
        if (group != null) stackChoicesAtLargeText(group);
        if (group != null) for (int id : new int[]{R.id.route_toggle_direct, R.id.route_toggle_tor})
            findViewById(id).setOnClickListener(view -> session.closeField());
        final var toggle = findViewById(R.id.original_toggle);
        // Wide panes show the disclosure expanded and have no fold control.
        if (getResources().getBoolean(R.bool.clean_original_expanded)) {
            if (toggle != null) toggle.setVisibility(GONE);
            originalOpen = true;
        } else if (toggle != null) toggle.setOnClickListener(view -> {
            session.closeField();
            originalOpen = !originalOpen;
            renderOriginal();
        });
        findViewById(R.id.original_edit).setOnClickListener(view -> {
            session.closeField();
            originalEditing = !originalEditing;
            renderOriginal();
            if (originalEditing) focusAndShowKeyboard(originalUrlEditText);
        });
        final var edit = findViewById(R.id.edit_result);
        if (edit != null) edit.setOnClickListener(view -> { session.closeField(); focusAndShowKeyboard(editedURLEditText); });
    }

    private void focusAndShowKeyboard(final EditText field) {
        field.requestFocus();
        field.setSelection(field.getText().length());
        final var manager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (manager != null) manager.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
    }

    /** Read-only original with removed parts struck through; explicit Edit swaps in the editable field. */
    private void renderOriginal() {
        findViewById(R.id.original_source).setVisibility(originalOpen ? VISIBLE : GONE);
        final var toggle = findViewById(R.id.original_toggle);
        if (toggle instanceof com.google.android.material.button.MaterialButton button)
            button.setIconResource(originalOpen ? (zorro() ? R.drawable.e_ic_expand_less : R.drawable.b_ic_expand_less)
                    : (zorro() ? R.drawable.e_ic_expand_more : R.drawable.b_ic_expand_more));
        final var chevron = (ImageView) findViewById(R.id.original_chevron);
        if (chevron != null) chevron.setImageResource(originalOpen ? R.drawable.b_ic_expand_less : R.drawable.b_ic_expand_more);
        if (toggle != null) ViewCompat.setStateDescription(toggle, getString(originalOpen
                ? R.string.design_disclosure_expanded : R.string.design_disclosure_collapsed));
        final var view = (TextView) findViewById(R.id.original_view);
        view.setVisibility(originalEditing ? GONE : VISIBLE);
        originalUrlEditText.setVisibility(originalEditing || entryMode ? VISIBLE : GONE);
        final CharSequence marked = originalUrl == null ? "" : strikeRemoved(originalUrl);
        final boolean hasRemoved = marked instanceof android.text.Spanned spans
                && spans.getSpans(0, marked.length(), android.text.style.StrikethroughSpan.class).length > 0;
        findViewById(R.id.original_removed_note).setVisibility(!originalEditing && hasRemoved ? VISIBLE : GONE);
        // The label states only what the entry itself shows: another app handed the link over, it was entered here, or neither is known.
        ((TextView) findViewById(R.id.cleaning_source_label)).setText(originalEditing ? R.string.design_original_editing
                : getIntent().hasExtra(URL_TO_PROCESS) ? R.string.design_original_from_app
                : getIntent().hasExtra(URL_TYPED_ENTRY) ? R.string.design_original_entered : R.string.design_original_readonly);
        ((TextView) findViewById(R.id.original_edit)).setText(originalEditing
                ? R.string.design_original_done : R.string.design_original_edit);
        if (originalUrl != null) view.setText(marked);
    }

    /** Display-only strike-through over a copy of the source; the read-only view adds its own line-break units, and the editable and copied text is never changed. */
    private CharSequence strikeRemoved(final String source) {
        final var text = new SpannableString(source);
        if (urlWithParams == null || urlWithParams.parameters == null) return text;
        final int fragment = source.indexOf('#');
        final int query = source.indexOf('?');
        final int queryEnd = fragment < 0 ? source.length() : fragment;
        int queryCursor = query >= 0 && query < queryEnd ? query + 1 : -1;
        int fragmentCursor = fragment < 0 ? -1 : fragment + 1;
        for (final Parameter parameter : urlWithParams.parameters) {
            final String token = (parameter.key == null ? "" : parameter.key)
                    + (parameter.value == null ? "" : "=" + parameter.value);
            // The parser retains every raw token, including empty occurrences. Walk its own
            // component in order; equal text in a path or opaque fragment is never a match.
            final int at = parameter.inFragment ? fragmentCursor : queryCursor;
            final int end = parameter.inFragment ? source.length() : queryEnd;
            if (at < 0 || at + token.length() > end || !source.regionMatches(at, token, 0, token.length())) continue;
            if (!token.isEmpty() && !parameter.shouldBeAdded)
                text.setSpan(new StrikethroughSpan(), at, at + token.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (parameter.inFragment) fragmentCursor = at + token.length() + 1;
            else queryCursor = at + token.length() + 1;
        }
        return text;
    }

    private boolean forcedRoute() {
        final var kind = ViewerDestination.classifyUrl(resultUrl == null ? "" : resultUrl).kind();
        return kind == ViewerDestination.Kind.ONION || kind == ViewerDestination.Kind.UNSUPPORTED_I2P;
    }
    private boolean effectiveTor() {
        final var kind = ViewerDestination.classifyUrl(resultUrl == null ? "" : resultUrl).kind();
        if (kind == ViewerDestination.Kind.ONION) return true;
        return visitTor != null ? visitTor : SharedPreferencesUtils.isAppUseTor(this);
    }
    /** A whole phrase per route: a route noun cannot be slotted into one "Open via %s" sentence in every language. */
    private String openLabel(boolean i2p, boolean tor) {
        return getString(i2p ? R.string.design_open_via_i2p : tor ? R.string.design_open_via_tor : R.string.design_open_via_direct);
    }
    /** Short visible command; its route remains in the control/caption and accessible name. */
    private void setOpenLabel(final TextView label) {
        label.setText(R.string.appearance_open);
    }

    /** The pinned route caption always provides context for the short confirmation. */
    private void bindOpenConfirmation(final View sheet, final TextView confirm, final boolean i2p,
                                      final boolean tor, final boolean nym) {
        confirm.setText(R.string.appearance_open);
        confirm.setContentDescription(nym ? getString(R.string.nym_open) : openLabel(i2p, tor));
        final var note = (TextView) sheet.findViewById(R.id.route_sheet_open_route);
        final int route = nym ? R.string.nym_route_name : i2p ? R.string.design_route_i2p
                : tor ? R.string.archive_route_tor : R.string.archive_route_direct;
        note.setText(getString(R.string.design_open_route_caption, getString(route)));
        note.setVisibility(VISIBLE);
    }

    /** The one glyph for a route: the same meaning on the dock, the Open button and the route sheet's confirm button. */
    private static int routeIcon(final boolean i2p, final boolean tor) {
        return i2p ? R.drawable.e_ic_i2p : tor ? R.drawable.e_ic_tor : R.drawable.e_ic_direct;
    }
    private boolean isI2pDestination() {
        return ViewerDestination.classifyUrl(resultUrl == null ? "" : resultUrl).kind() == ViewerDestination.Kind.UNSUPPORTED_I2P;
    }
    private String routeName() {
        final var kind = ViewerDestination.classifyUrl(resultUrl == null ? "" : resultUrl).kind();
        if (kind == ViewerDestination.Kind.UNSUPPORTED_I2P) return getString(R.string.design_route_i2p);
        return getString(effectiveTor() ? R.string.archive_route_tor : R.string.archive_route_direct);
    }
    private enum OpenTarget { NONE, VIEWER, BROWSER }

    private void showRouteChoice(final OpenTarget target) {
        nymOpen.dismiss();
        session.closeField();
        final boolean zorro = zorro();
        final boolean viewer = target == OpenTarget.VIEWER;
        final boolean perVisit = zorro || viewer;
        final boolean forced = forcedRoute();
        final var dialog = new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        final View sheet = LayoutInflater.from(this).inflate(zorro ? R.layout.e_route_sheet : R.layout.route_sheet, null);
        dialog.setContentView(sheet);
        dialog.setOnShowListener(d -> {
            final View frame = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (frame != null) frame.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            if (frame != null) com.google.android.material.bottomsheet.BottomSheetBehavior.from(frame)
                    .setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        });
        final boolean globalTor = SharedPreferencesUtils.isAppUseTor(this);
        final var choices = (android.widget.RadioGroup) sheet.findViewById(R.id.route_sheet_group);
        final var tor = (android.widget.RadioButton) sheet.findViewById(R.id.route_choice_tor);
        final var direct = (android.widget.RadioButton) sheet.findViewById(R.id.route_choice_direct);
        final var nym = (android.widget.RadioButton) sheet.findViewById(R.id.route_choice_nym);
        final boolean nymEligible = viewer && !forced && NymDestinationPolicy.permitsExplicitVisit(resultUrl);
        nym.setVisibility(viewer ? VISIBLE : GONE);
        nym.setEnabled(nymEligible);
        nym.setAlpha(nymEligible ? 1f : 0.5f);
        final var nymDescription = (TextView) sheet.findViewById(R.id.route_nym_desc);
        nymDescription.setVisibility(viewer && !forced ? VISIBLE : GONE);
        if (!nymEligible) nymDescription.setText(R.string.nym_destination_unavailable);
        final var confirm = (TextView) sheet.findViewById(R.id.route_sheet_confirm);
        ((TextView) sheet.findViewById(R.id.route_sheet_scope)).setText(perVisit
                ? getString(R.string.design_sheet_route_global, getString(globalTor ? R.string.archive_route_tor : R.string.archive_route_direct))
                : getString(R.string.design_sheet_route_global_b, getString(globalTor ? R.string.archive_route_tor : R.string.archive_route_direct)));
        if (target == OpenTarget.BROWSER) {
            ((TextView) sheet.findViewById(R.id.route_sheet_title)).setText(R.string.cleaning_browser_title);
            final TextView scope = sheet.findViewById(R.id.route_sheet_scope);
            scope.append("\n\n" + getString(R.string.cleaning_open_link_description));
        }
        tor.setText(globalTor ? getString(R.string.design_route_default_suffix, getString(R.string.archive_route_tor)) : getString(R.string.archive_route_tor));
        direct.setText(!globalTor ? getString(R.string.design_route_default_suffix, getString(R.string.archive_route_direct)) : getString(R.string.archive_route_direct));
        final Runnable bind = () -> {
            // Settle the check drawables so a checked option never draws as an empty ring.
            tor.jumpDrawablesToCurrentState(); direct.jumpDrawablesToCurrentState(); nym.jumpDrawablesToCurrentState();
            if (perVisit) {
                final int selected = choices.getCheckedRadioButtonId();
                final boolean shownI2p = forced && isI2pDestination();
                final boolean shownTor = forced ? effectiveTor() : selected == R.id.route_choice_tor;
                final boolean shownNym = nymEligible && selected == R.id.route_choice_nym;
                bindOpenConfirmation(sheet, confirm, shownI2p, shownTor, shownNym);
                if (target == OpenTarget.BROWSER) confirm.setContentDescription(getString(
                        R.string.cleaning_browser_action_description, openLabel(shownI2p, shownTor)));
                if (zorro && confirm instanceof com.google.android.material.button.MaterialButton button)
                    button.setIconResource(shownNym ? R.drawable.ic_nym_mixnet : routeIcon(shownI2p, shownTor));
            }
        };
        if (forced) {
            choices.clearCheck();
            for (final var option : new android.widget.RadioButton[]{tor, direct, nym}) {
                option.setEnabled(false);
                option.setAlpha(0.5f);
            }
            ((TextView) sheet.findViewById(R.id.route_sheet_note)).setText(
                    ViewerDestination.classifyUrl(resultUrl).kind() == ViewerDestination.Kind.ONION
                            ? R.string.design_route_forced_onion : R.string.design_route_forced_i2p);
        } else {
            choices.check(effectiveTor() ? R.id.route_choice_tor : R.id.route_choice_direct);
            choices.setOnCheckedChangeListener((group, selected) -> bind.run());
        }
        bind.run();
        // Two actions that would squeeze a word stack at full width instead.
        if (confirm.getParent() instanceof LinearLayout actions && confirm instanceof com.google.android.material.button.MaterialButton ok
                && sheet.findViewById(R.id.route_sheet_cancel) instanceof com.google.android.material.button.MaterialButton cancel)
            stackWhenAWordWouldSplit(actions, getResources().getDisplayMetrics().density, ok, cancel);
        sheet.findViewById(R.id.route_sheet_cancel).setOnClickListener(v -> dialog.dismiss());
        confirm.setOnClickListener(v -> {
            final int selected = choices.getCheckedRadioButtonId();
            final boolean useNym = selected == R.id.route_choice_nym;
            if (useNym && (!nymEligible || !NymDestinationPolicy.permitsExplicitVisit(resultUrl))) {
                Toast.makeText(this, R.string.nym_destination_unavailable, Toast.LENGTH_LONG).show();
                return;
            }
            if (!forced && !useNym && selected != R.id.route_choice_direct && selected != R.id.route_choice_tor) return;
            final boolean useTor = forced ? effectiveTor() : selected == R.id.route_choice_tor;
            if (!forced && !useNym) {
                if (zorro) visitTor = useTor;
                else if (!viewer && !SharedPreferencesUtils.setAppUseTor(this, useTor)) {
                    Toast.makeText(this, R.string.appearance_failed, Toast.LENGTH_LONG).show(); return;
                }
            }
            dialog.dismiss();
            updateRoute();
            if (viewer && useNym) {
                final String targetUrl = resultUrl;
                nymOpen.open(targetUrl, zorro, () -> targetUrl.equals(resultUrl) && !isFinishing());
            } else if (viewer) openViewer(useTor);
            else if (target == OpenTarget.BROWSER) dispatchBrowser();
        });
        trackSheet(dialog);
        ScreenCapturePolicy.showDialog(dialog, this);
    }
    private void trackSheet(final android.app.Dialog dialog) {
        openSheet = dialog;
        dialog.setOnDismissListener(d -> { if (openSheet == d) openSheet = null; });
    }
    /** Binds the effective route to the Route control, Open label/icon, inline selector and scope note. */
    private void updateRoute() {
        final boolean tor = effectiveTor();
        final boolean i2p = ViewerDestination.classifyUrl(resultUrl == null ? "" : resultUrl).kind() == ViewerDestination.Kind.UNSUPPORTED_I2P;
        final var route = (TextView) findViewById(R.id.editor_route);
        if (route != null) {
            route.setText(!i2p && !tor ? getString(R.string.design_route_direct_short) : routeName());
            route.setContentDescription(getString(R.string.design_route_label, route.getText()));
        }
        final String open = openLabel(i2p, tor);
        final TextView browserRoute = findViewById(R.id.cleaning_browser_route);
        final String browserCaption = getString(R.string.design_route_label, routeName());
        if (!browserCaption.contentEquals(browserRoute.getText())) browserRoute.setText(browserCaption);
        findViewById(R.id.action_open_link).setContentDescription(getString(
                R.string.cleaning_browser_action_description, open));
        final var preview = findViewById(R.id.action_preview);
        if (preview instanceof TextView label) setOpenLabel(label);
        final var dockLabel = (TextView) findViewById(R.id.action_preview_label);
        if (dockLabel != null) setOpenLabel(dockLabel);
        if (preview != null) {
            preview.setContentDescription(open);
            if (preview.getTooltipText() != null) preview.setTooltipText(open);   // the icon-only dock's tooltip names the actual route too
        }
        if (preview instanceof com.google.android.material.button.MaterialButton button && zorro())
            button.setIconResource(routeIcon(i2p, tor));
        final var dockIcon = (ImageView) findViewById(R.id.action_preview_icon);
        if (dockIcon != null) dockIcon.setImageResource(routeIcon(i2p, tor));
        if (findViewById(R.id.action_preview_round) instanceof View round) {
            setOpenLabel(findViewById(R.id.action_preview_round_label));
            ((ImageView) findViewById(R.id.action_preview_round_icon)).setImageResource(routeIcon(i2p, tor));
            round.setContentDescription(open);
        }
        final var group = (com.google.android.material.button.MaterialButtonToggleGroup) findViewById(R.id.route_toggle_group);
        if (group != null) {
            final boolean was = rendering; rendering = true;
            group.check(tor ? R.id.route_toggle_tor : R.id.route_toggle_direct);
            findViewById(R.id.route_toggle_tor).setEnabled(!forcedRoute());
            findViewById(R.id.route_toggle_direct).setEnabled(!forcedRoute());
            rendering = was;
        }
        final var note = (TextView) findViewById(R.id.route_scope_note);
        if (note != null) note.setText(forcedRoute()
                ? (i2p ? R.string.design_route_forced_i2p : R.string.design_route_forced_onion)
                : zorro() ? R.string.design_route_scope_visit : R.string.design_route_scope_global);
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void enableLinkViewportScrolling(final TextView field) {
        final float[] lastY = {0}, downY = {0};
        final boolean[] ownsGesture = {false}, selectedAtDown = {false}, selecting = {false};
        final int touchSlop = android.view.ViewConfiguration.get(this).getScaledTouchSlop();
        field.setOnTouchListener((view, event) -> {
            if (!event.isFromSource(android.view.InputDevice.SOURCE_TOUCHSCREEN)) return false;
            final var parent = view.getParent();
            if (parent == null) return false;
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN -> {
                    downY[0] = lastY[0] = event.getY();
                    selectedAtDown[0] = field.getSelectionStart() >= 0 && field.getSelectionEnd() >= 0
                            && field.getSelectionStart() != field.getSelectionEnd();
                    selecting[0] = false;
                    ownsGesture[0] = view.canScrollVertically(-1) || view.canScrollVertically(1);
                    if (ownsGesture[0]) parent.requestDisallowInterceptTouchEvent(true);
                }
                case android.view.MotionEvent.ACTION_MOVE -> {
                    if (ownsGesture[0]) {
                        final boolean hasSelection = field.getSelectionStart() >= 0 && field.getSelectionEnd() >= 0
                                && field.getSelectionStart() != field.getSelectionEnd();
                        if (hasSelection && (!selectedAtDown[0] || event.getEventTime() - event.getDownTime()
                                >= android.view.ViewConfiguration.getLongPressTimeout())) selecting[0] = true;
                        final float dy = event.getY() - lastY[0];
                        // Once a long press or double tap starts selecting, the platform must keep
                        // the whole held-finger gesture even when the field is at its scroll edge.
                        if (selecting[0]) parent.requestDisallowInterceptTouchEvent(true);
                        else if (dy != 0 && Math.abs(event.getY() - downY[0]) >= touchSlop)
                            parent.requestDisallowInterceptTouchEvent(view.canScrollVertically(dy < 0 ? 1 : -1));
                        lastY[0] = event.getY();
                    }
                }
                case android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    if (ownsGesture[0]) parent.requestDisallowInterceptTouchEvent(false);
                    ownsGesture[0] = false;
                    selecting[0] = false;
                }
            }
            return false;
        });
    }

    private void initTextFields() {
        originalUrlEditText = findViewById(R.id.original_url);
        editedURLEditText = findViewById(R.id.base_url);
        // Long links have their own bounded viewport. Let it consume vertical swipes while it can
        // scroll, and return them to the page at either edge; taps and selection stay with TextView.
        final TextView originalView = findViewById(R.id.original_view);
        enableLinkViewportScrolling(originalView);
        enableLinkViewportScrolling(originalUrlEditText);
        enableLinkViewportScrolling(editedURLEditText);
        // A very short usable viewport (including with the keyboard open) should not be
        // consumed by five large text lines. Keep whole lines and recalculate on resize.
        findViewById(R.id.cleaning_scroll).addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            final int viewport = bottom - top;
            if (viewport <= 0) return;
            for (final TextView field : new TextView[]{originalView, originalUrlEditText, editedURLEditText}) {
                final int usable = viewport * 45 / 100 - field.getCompoundPaddingTop() - field.getCompoundPaddingBottom();
                final int lines = Math.max(2, Math.min(5, usable / Math.max(1, field.getLineHeight())));
                if (field.getMaxLines() != lines) field.setMaxLines(lines);
            }
        });
        originalUrlEditText.addTextChangedListener(fieldWatcher(CleaningSession.Field.SOURCE));
        editedURLEditText.addTextChangedListener(fieldWatcher(CleaningSession.Field.OUTPUT));
        originalUrlEditText.setOnFocusChangeListener((v, focused) -> {
            if (!rendering && !focused) session.closeField();
        });
        editedURLEditText.setOnFocusChangeListener((v, focused) -> {
            if (!rendering && !focused) session.closeField();
        });
        // Zorro's editable links show their break units only while unfocused; that display swap is not a user edit.
        for (final EditText field : new EditText[]{originalUrlEditText, editedURLEditText})
            if (field instanceof UrlEditText url) url.setQuietEdit(swap -> {
                final boolean was = rendering;
                rendering = true;
                try { swap.run(); } finally { rendering = was; }
            });
        if (findViewById(R.id.original_view) instanceof UrlTextView original) original.setExtendedBreaks(zorro());
        // A field whose padding or width changed after its first layout can keep the scroll offset of an earlier, shorter box.
        for (final EditText field : new EditText[]{originalUrlEditText, editedURLEditText})
            field.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> dropStaleScroll(field));
        undoAction = findViewById(R.id.action_undo);
        outputExplanation = findViewById(R.id.cleaning_output_explanation);
        historyNotice = findViewById(R.id.cleaning_history_notice);
        refreshImageView = findViewById(R.id.action_refresh);
        originalUrlEditText.setEnabled(true);
        editedURLEditText.setEnabled(true);
        infoImageView = findViewById(R.id.action_info);
        infoImageView.setOnClickListener(v -> {
            startActivity(new Intent(this, UserGuideActivity.class));
        });
    }
    private TextWatcher fieldWatcher(final CleaningSession.Field field) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                if (!rendering) captureSelections();
            }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (rendering) return;
                session.edit(field, s.toString());
                renderState(false);
            }
            @Override public void afterTextChanged(Editable s) {
                if (!rendering) captureSelections();
            }
        };
    }

    private void processIntent() {
        isTriggeredFromOutside = getIntent().hasExtra(URL_TO_PROCESS);
        if (isTriggeredFromOutside) {
            editedURLEditText.setHint(R.string.cleaning_output_hint);
            originalUrlEditText.setEnabled(true);
            refreshImageView.setOnClickListener(v -> {
                captureSelections();
                session.reset();
                detailsVisible = true;
                renderState(false);
            });
            detailsVisible = true;
        } else {
            editedURLEditText.setEnabled(true);
            originalUrlEditText.setHint(R.string.insert_url);
            refreshImageView.setOnClickListener(view -> { captureSelections(); session.reset(); renderState(false); });
        }
    }

    private void captureSelections() {
        session.selections(originalUrlEditText.getSelectionStart(), originalUrlEditText.getSelectionEnd(),
                editedURLEditText.getSelectionStart(), editedURLEditText.getSelectionEnd());
    }

    private void renderState(final boolean restoreSelections) {
        rendering = true;
        final var state = session.state();
        originalUrl = state.source;
        if (!java.util.Objects.equals(resultUrl, state.output)) nymOpen.dismiss();
        resultUrl = state.output;
        urlWithParams = state.parsed();
        if (!originalUrlEditText.getText().toString().equals(originalUrl)) originalUrlEditText.setText(originalUrl);
        if (!editedURLEditText.getText().toString().equals(resultUrl)) editedURLEditText.setText(resultUrl);
        if (restoreSelections) {
            originalUrlEditText.setSelection(state.sourceStart, state.sourceEnd);
            editedURLEditText.setSelection(state.outputStart, state.outputEnd);
        }
        int kept = 0;
        for (var parameter : urlWithParams.parameters) if (parameter.shouldBeAdded) kept++;
        final int dropped = urlWithParams.parameters.size() - kept;
        renderCounts(kept, dropped);
        setNotice(outputExplanation, R.id.cleaning_output_notice, state.directOutput);
        undoAction.setEnabled(session.canUndo());
        if (session.takeInterruption()) {
            setNotice(historyNotice, R.id.cleaning_history_box, true);
            Toast.makeText(context, R.string.cleaning_undo_interrupted, Toast.LENGTH_LONG).show();
        }
        if (detailsVisible) createDetailLayout();   // rows follow the draft live even while the entry panel is shown (hidden until Check/Clean)
        renderOriginal();
        updateRoute();
        renderStates();
        rendering = false;
    }

    // ----------------------------------- empty entry, error and already-clean states -----------------------------------
    private void setShown(final int id, final boolean shown) {
        final View view = findViewById(id);
        if (view != null) view.setVisibility(shown ? VISIBLE : GONE);
    }

    private int dp(final int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    /** One owner for what the screen shows: the entry panel while the draft is being entered, else the result; plus error and already-clean. */
    private void renderStates() {
        applyEntryMode();
        final var state = session.state();
        if (zorro() && state.output.isEmpty()) setShown(R.id.clean_dock, false);
        if (entryMode) {
            if (!state.source.isEmpty()) setErrorVisible(true, false);
            updateEntry();
        } else if (!state.output.isEmpty()) setErrorVisible(false, false);
        final int total = urlWithParams.parameters.size();
        final boolean clean = !entryMode && total == 0 && !state.output.isEmpty();
        setShown(R.id.cleaning_clean_note, clean);
        setShown(R.id.cleaning_heading_row, total > 0);
        // Undo/Restore/Detail only matter when there is something to act on: parameters, history or a direct edit.
        final boolean actionable = total > 0 || session.canUndo() || state.directOutput;
        // Zorro's Original toggle lives in the head: it stays while the source can still be read and edited (a wide pane shows the source open, with no toggle).
        final boolean sourceToggle = zorro() && findViewById(R.id.original_toggle) != null && !getResources().getBoolean(R.bool.clean_original_expanded);
        setShown(R.id.cleaning_head, actionable || sourceToggle);
        if (sourceToggle) { setShown(R.id.action_undo, actionable); setShown(R.id.action_refresh, actionable); }
        if (!zorro()) {
            setShown(R.id.cleaning_actions_label, total > 0);
            setShown(R.id.cleaning_parameter_hint, total > 0);
            setShown(R.id.cleaning_kept_count, total > 0);
            setShown(R.id.cleaning_dropped_count, total > 0);
        }
        syncRowsCard();
        centreTheResultWhenTheParametersPaneIsEmpty();
    }

    private int wideColumnMax = Integer.MIN_VALUE, resultPaneEndPadding, headerMax = Integer.MIN_VALUE;

    /**
     * The wide pane shows the result and the parameters side by side. When the parameters column has nothing to show (no parameter, notice, history or head: an already clean
     * link) both designs show the result as one centred column of the single-column width instead, so the empty pane is not drawn and the result column takes that width. Clear's
     * title and help then stand on that column too (B tablet design: they align with the centred card), Zorro keeps its full-width bar. Recomputed with every state; the same
     * views, ids and listeners throughout.
     */
    private void centreTheResultWhenTheParametersPaneIsEmpty() {
        final View pane = findViewById(R.id.cleaning_scroll);
        if (!(findViewById(R.id.clean_result_group) instanceof LinearLayout group) || group.getOrientation() != LinearLayout.HORIZONTAL || pane == null || pane.getParent() != group
                || !(group.getLayoutParams() instanceof ColumnLayout.LayoutParams column) || !(pane instanceof ViewGroup scroll) || scroll.getChildCount() == 0) return;
        final View result = group.getChildAt(0);
        if (wideColumnMax == Integer.MIN_VALUE) { wideColumnMax = column.columnMaxWidth; resultPaneEndPadding = result.getPaddingEnd(); }
        final boolean alone = !showsSomething(scroll.getChildAt(0));
        if (zorro()) presentWideAlreadyClean(alone);
        if ((pane.getVisibility() == GONE) == alone) return;
        pane.setVisibility(alone ? GONE : VISIBLE);
        column.columnMaxWidth = alone ? getResources().getDimensionPixelSize(zorro() ? R.dimen.e_column_max : R.dimen.b_column_max) : wideColumnMax;
        result.setPaddingRelative(result.getPaddingStart(), result.getPaddingTop(), alone ? 0 : resultPaneEndPadding, result.getPaddingBottom());
        group.setLayoutParams(column);
        if (findViewById(R.id.clean_header) instanceof View header && header.getLayoutParams() instanceof androidx.constraintlayout.widget.ConstraintLayout.LayoutParams bar) {
            if (headerMax == Integer.MIN_VALUE) headerMax = bar.matchConstraintMaxWidth;
            bar.matchConstraintMaxWidth = alone ? column.columnMaxWidth : headerMax;
            header.setLayoutParams(bar);
        }
    }

    /**
     * Zorro's wide already-clean link (E {@code clean_clean} tablet): the centred column and the round dock of Copy, Share, Save and Open, as on a phone, instead of the parameter
     * state's route panel and labelled bar. Nothing is removed: the route is chosen in the Open sheet (per visit, the phone's sheet), Save is in the dock and the Original stays open
     * below the result. The same command listeners serve both docks ({@link #bindCommand}); recomputed with every state, so an edit that brings parameters back restores the panel.
     */
    private void presentWideAlreadyClean(final boolean alone) {
        if (!(findViewById(R.id.clean_dock_round) instanceof View round) || !(findViewById(R.id.route_inline) instanceof View inline)) return;
        inline.setVisibility(alone ? GONE : VISIBLE);
        round.setVisibility(alone ? VISIBLE : GONE);
        for (final int id : new int[]{R.id.action_copy, R.id.action_share, R.id.action_preview}) setShown(id, !alone);
    }

    /** Whether {@code view} draws anything: it is visible and, for a container, one of its children does. */
    private static boolean showsSomething(final View view) {
        if (view.getVisibility() != VISIBLE) return false;
        if (view instanceof CleaningRowsLayout rows && rows.itemCount() > 0) return true;
        if (!(view instanceof ViewGroup group)) return true;
        for (int i = 0; i < group.getChildCount(); i++) if (showsSomething(group.getChildAt(i))) return true;
        return false;
    }

    /** Clear's rows card only exists while it has something to show (rows or the non-web notice). */
    private void syncRowsCard() {
        setShown(R.id.cleaning_rows_card, dynamicLayout.itemCount() > 0 || dynamicLayout.findViewWithTag(NON_HTTP_NOTICE) != null);
    }

    private void applyEntryMode() {
        placeOriginalField(entryMode);
        setShown(R.id.clean_entry_panel, entryMode);
        setShown(R.id.clean_entry_scroll, entryMode);
        setShown(R.id.clean_result_group, !entryMode);
        setShown(R.id.clean_dock, !entryMode);
        if (pinnedBar != null) pinnedBar.setVisibility(entryMode ? GONE : VISIBLE);
    }

    /** The one URL field moves between the Original disclosure and the entry panel; text, selection and the session are untouched. */
    private void placeOriginalField(final boolean entry) {
        final var host = (ViewGroup) findViewById(R.id.entry_field_host);
        if (host == null || fieldHome == null || (originalUrlEditText.getParent() == host) == entry) return;
        final boolean was = rendering;
        rendering = true;
        final int start = originalUrlEditText.getSelectionStart(), end = originalUrlEditText.getSelectionEnd();
        ((ViewGroup) originalUrlEditText.getParent()).removeView(originalUrlEditText);
        if (entry) {
            final var params = new FrameLayout.LayoutParams(-1, -2);
            if (!zorro()) params.topMargin = dp(8);
            host.addView(originalUrlEditText, 0, params);
            originalUrlEditText.setBackgroundResource(zorro() ? R.drawable.e_bg_entry_field : R.drawable.b_bg_field_outline);
            if (zorro()) { originalUrlEditText.setPadding(dp(12), dp(12), dp(12), dp(12)); originalUrlEditText.setHint(R.string.design_https); }
            else { originalUrlEditText.setPadding(dp(52), dp(18), dp(44), dp(14)); originalUrlEditText.setHint(null); }
            originalUrlEditText.setMinHeight(dp(zorro() ? 64 : 60));
        } else {
            fieldHome.addView(originalUrlEditText, Math.min(fieldIndex, fieldHome.getChildCount()), fieldParams);
            originalUrlEditText.setBackground(fieldBackground);
            originalUrlEditText.setPadding(fieldPadding[0], fieldPadding[1], fieldPadding[2], fieldPadding[3]);
            originalUrlEditText.setMinHeight(fieldMinHeight);
            originalUrlEditText.setHint(fieldHint);
            originalUrlEditText.setActivated(false);
        }
        final var legend = findViewById(R.id.entry_legend);
        if (legend instanceof TextView label) label.setLabelFor(entry ? originalUrlEditText.getId() : View.NO_ID);
        if (!entry) ((TextView) findViewById(R.id.cleaning_source_label)).setLabelFor(originalUrlEditText.getId());
        final int length = originalUrlEditText.getText().length();
        originalUrlEditText.setSelection(Math.max(0, Math.min(start, length)), Math.max(0, Math.min(end, length)));
        rendering = was;
    }

    private void initEntry() {
        fieldHome = (ViewGroup) originalUrlEditText.getParent();
        fieldIndex = fieldHome.indexOfChild(originalUrlEditText);
        fieldParams = originalUrlEditText.getLayoutParams();
        fieldBackground = originalUrlEditText.getBackground();
        fieldHint = originalUrlEditText.getHint();
        fieldPadding[0] = originalUrlEditText.getPaddingLeft(); fieldPadding[1] = originalUrlEditText.getPaddingTop();
        fieldPadding[2] = originalUrlEditText.getPaddingRight(); fieldPadding[3] = originalUrlEditText.getPaddingBottom();
        fieldMinHeight = originalUrlEditText.getMinHeight();
        final View paste = findViewById(R.id.entry_paste), check = findViewById(R.id.entry_check);
        if (paste != null) paste.setOnClickListener(v -> pasteFromClipboard());
        if (check != null) check.setOnClickListener(v -> commitEntry());
        applyEntryMode();
    }

    /** Clear locks Check parameters (with the reason beside it) until a link exists; Zorro's Clean link stays and refuses an empty field with the error. */
    private void updateEntry() {
        final boolean empty = session.state().source.isEmpty();
        final View check = findViewById(R.id.entry_check);
        if (check != null && !zorro()) {
            check.setEnabled(!empty);
            if (check instanceof com.google.android.material.button.MaterialButton button)
                button.setIconResource(empty ? R.drawable.b_ic_lock : R.drawable.b_ic_clean);
        }
        setShown(R.id.entry_reason_row, empty);
    }

    /**
     * A multi-line field scrolls vertically only to keep its caret line visible. When its padding grows after the first layout (Clear's legend inset) the
     * platform may have scrolled while the box was still too short, and it never scrolls back once the box is tall enough, so the first line stays hidden
     * under the padding. Whenever the whole text fits the visible box the offset is simply zero. No text, selection or listener is touched.
     */
    private static void dropStaleScroll(final EditText field) {
        final Layout layout = field.getLayout();
        if (layout == null || field.getScrollY() == 0) return;
        final int visible = field.getHeight() - field.getExtendedPaddingTop() - field.getExtendedPaddingBottom();
        if (layout.getHeight() <= visible) field.scrollTo(field.getScrollX(), 0);
    }

    /**
     * Clear's outlined fields carry their label on the border. At large text a label can take two lines, so the field's first line of text
     * starts below the label instead of under it, the label stops short of the field's far corner (the outline stays visible there), and the
     * field's leading/trailing icons stay centred on that first line. Appearance only: no text, selection or listener is touched.
     */
    private void bindLegendInset(final View legend, final EditText field, final int baseTopDp, final boolean onlyInEntry, final View... icons) {
        if (legend == null) return;
        legend.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (onlyInEntry && !(field.getParent() instanceof FrameLayout)) return;
            final int need = Math.max(dp(baseTopDp), bottom - top - dp(4));
            if (field.getPaddingTop() != need) field.setPadding(field.getPaddingLeft(), need, field.getPaddingRight(), field.getPaddingBottom());
            if (legend.getParent() instanceof View frame && frame.getWidth() > 0) {
                final int reach = frame.getWidth() - dp(12) - dp(40);
                if (legend instanceof TextView label && label.getMaxWidth() != reach) label.setMaxWidth(reach);
            }
            final int fieldTop = field.getParent() == legend.getParent() ? ((ViewGroup.MarginLayoutParams) field.getLayoutParams()).topMargin : dp(8);
            final int centre = fieldTop + need + field.getLineHeight() / 2 - dp(12);
            for (final View icon : icons) {
                if (icon == null || !(icon.getLayoutParams() instanceof FrameLayout.LayoutParams params) || params.topMargin == centre) continue;
                params.topMargin = centre;
                icon.setLayoutParams(params);
            }
        });
    }

    /** Leaves entry for the normal result; the typed text, selection and Undo history stay in the one session. */
    private void commitEntry() {
        captureSelections();
        session.closeField();
        if (session.state().source.isEmpty()) {
            showError(R.string.error_empty_url);
            return;
        }
        entryMode = false;
        originalOpen = getResources().getBoolean(R.bool.clean_original_expanded);
        originalEditing = false;
        detailsVisible = true;
        setErrorVisible(true, false);
        originalUrlEditText.clearFocus();
        final var manager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (manager != null) manager.hideSoftInputFromWindow(originalUrlEditText.getWindowToken(), 0);
        renderState(false);
    }

    /** The clipboard is read only here, on this explicit tap; plain text only, and never more than a draft can hold. */
    private void pasteFromClipboard() {
        final var clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        final var clip = clipboard == null ? null : clipboard.getPrimaryClip();
        final CharSequence text = clip != null && clip.getItemCount() > 0 ? clip.getItemAt(0).getText() : null;
        if (text == null || text.length() == 0) { showError(R.string.design_entry_clip_empty); return; }
        if (text.length() > CleaningSession.MAX_PAYLOAD / 8) { showError(R.string.design_entry_clip_long); return; }
        originalUrlEditText.setText(text.toString());
        originalUrlEditText.setSelection(originalUrlEditText.getText().length());
        originalUrlEditText.requestFocus();
    }

    private void inflateStub(final int id) {
        if (findViewById(id) instanceof android.view.ViewStub stub) stub.inflate();
    }

    private void showError(final int resource) {
        final boolean entry = entryMode;
        if (!entry) inflateStub(R.id.cleaning_error_stub);
        final TextView text = findViewById(entry ? R.id.entry_error_text : R.id.cleaning_error_text);
        if (text == null) return;
        // On the entry panel nothing has been edited yet: the refusal says that no link was entered.
        text.setText(entry && resource == R.string.error_empty_url ? R.string.design_entry_error_empty : resource);
        setErrorVisible(entry, true);
    }

    /** Clear marks the field itself (error stroke, icon, message under it); Zorro shows the stop mascot and an Error bubble. */
    private void setErrorVisible(final boolean entry, final boolean on) {
        final View group = findViewById(entry ? R.id.entry_error_group : R.id.cleaning_error_group);
        final View text = findViewById(entry ? R.id.entry_error_text : R.id.cleaning_error_text);
        final View icon = findViewById(entry ? R.id.entry_error_icon : R.id.cleaning_error_icon);
        if (group != null) group.setVisibility(on ? VISIBLE : GONE);
        else if (text != null) text.setVisibility(on ? VISIBLE : GONE);
        if (icon != null) icon.setVisibility(on ? VISIBLE : GONE);
        (entry ? originalUrlEditText : editedURLEditText).setActivated(on);
    }

    /** A notice body and, when its skin wraps it in a titled card, that card: one visibility owner. */
    private void setNotice(final TextView body, final int boxId, final boolean visible) {
        body.setVisibility(visible ? VISIBLE : GONE);
        final View box = findViewById(boxId);
        if (box != null) box.setVisibility(visible ? VISIBLE : GONE);
    }

    /** Live counts for the result card pills/line and the Clear heading; called after every state change. */
    private void renderCounts(final int kept, final int dropped) {
        final TextView keptCount = findViewById(R.id.cleaning_kept_count), droppedCount = findViewById(R.id.cleaning_dropped_count);
        final var resources = getResources();
        if (keptCount != null) keptCount.setText(resources.getQuantityString(R.plurals.design_kept_count, kept, kept));
        if (droppedCount != null) droppedCount.setText(resources.getQuantityString(R.plurals.design_dropped_count, dropped, dropped));
        final TextView counts = findViewById(R.id.cleaning_counts);
        if (counts != null) {
            final boolean direct = session.state().directOutput;
            final boolean nothing = kept + dropped == 0;
            // The two units sit on one line while they fit; otherwise one unit per line (see bindCountLine), never a separator or number alone.
            final String[] units = direct || nothing ? null : new String[]{resources.getQuantityString(R.plurals.design_dropped_count, dropped, dropped),
                    resources.getQuantityString(R.plurals.design_kept_inline, kept, kept)};
            counts.setTag(R.id.cleaning_counts, units);
            counts.setText(direct ? getString(R.string.design_edited_directly)
                    : nothing ? getString(R.string.design_nothing_to_remove) : getString(R.string.design_counts, units[0], units[1]));
            final var icon = (ImageView) findViewById(R.id.cleaning_counts_icon);
            final int ink = getColor(direct ? R.color.e_ink_soft : R.color.e_kept_text);
            counts.setTextColor(ink);
            if (icon != null) { icon.setImageResource(direct ? R.drawable.e_ic_edit : R.drawable.e_ic_check); icon.setImageTintList(ColorStateList.valueOf(ink)); }
        }
        if (!zorro()) {
            final var heading = (TextView) findViewById(R.id.cleaning_actions_label);
            final int total = kept + dropped;
            if (heading != null) heading.setText(getResources().getQuantityString(R.plurals.design_parameters_count, total, total));
        }
    }

    /**
     * Counts keep each number with its label (no-break space) so "0" never wraps alone. Where that whole unit is wider than the line, the platform would
     * have to cut a word, so this view falls back to ordinary spaces (the number may then wrap before its label, but no word is split).
     */
    private void bindCountUnits(final TextView count) {
        if (count == null) return;
        count.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            final Layout layout = count.getLayout();
            final CharSequence text = count.getText();
            if (layout == null || text.toString().indexOf('\u00A0') < 0) return;
            for (int line = 0; line + 1 < layout.getLineCount(); line++) {
                final int end = layout.getLineEnd(line);
                if (end > 0 && end < text.length() && Character.isLetterOrDigit(text.charAt(end - 1)) && Character.isLetterOrDigit(text.charAt(end))) {
                    count.setText(text.toString().replace('\u00A0', ' '));
                    return;
                }
            }
        });
    }

    /**
     * Zorro's counts line: "dropped, kept" while both units fit the line; otherwise each unit gets its own line (no separator is left alone at a line
     * end or start). A unit that is itself wider than the line keeps its words whole by letting its number wrap before its label (last resort).
     * Decided from the real measured width; the units are the localized plural strings of {@link #renderCounts}.
     */
    private void bindCountLine(final TextView count) {
        if (count == null) return;
        count.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            final String[] units = (String[]) count.getTag(R.id.cleaning_counts);
            final float room = count.getWidth() - count.getCompoundPaddingLeft() - count.getCompoundPaddingRight();
            if (units == null || room <= 0) return;
            final String joined = getString(R.string.design_counts, units[0], units[1]);
            String want = count.getPaint().measureText(joined) <= room ? joined : units[0] + "\n" + units[1];
            for (final String unit : units)
                if (count.getPaint().measureText(unit) > room) want = want.replace(unit, unit.replace('\u00A0', ' '));
            if (!want.contentEquals(count.getText())) count.setText(want);
        });
    }

    private void refreshCounts() {
        int kept = 0;
        for (var parameter : urlWithParams.parameters) if (parameter.shouldBeAdded) kept++;
        renderCounts(kept, urlWithParams.parameters.size() - kept);
    }

    private void showDetail() {
        if (resultUrl == null || resultUrl.isEmpty()) {
            showError(R.string.error_empty_url);
            return;
        }
        createDetailLayout();
    }

    /** One command's listener on its view and, where the layout has one, on the same command in Zorro's wide already-clean dock (see {@link #presentWideAlreadyClean}). */
    private void bindCommand(final int id, final int roundId, final View.OnClickListener listener) {
        findViewById(id).setOnClickListener(listener);
        if (findViewById(roundId) instanceof View round) round.setOnClickListener(listener);
    }

    private void initButtons() {
        undoAction.setOnClickListener(v -> {
            captureSelections();
            if (session.undo()) renderState(true);
        });
        bindCommand(R.id.action_copy, R.id.action_copy_round, view -> {
            session.closeField();
            if (resultUrl == null || resultUrl.isEmpty()) {
                showError(R.string.error_empty_url);
                return;
            }
            final var manager = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            manager.setPrimaryClip(android.content.ClipData.newPlainText("text", resultUrl));
            Toast.makeText(this, R.string.url_copied_private, Toast.LENGTH_SHORT).show();
        });
        bindCommand(R.id.action_save, R.id.action_save_round, view -> {
            session.closeField();
            if (resultUrl == null || resultUrl.isEmpty()) {
                showError(R.string.error_empty_url);
                return;
            }
            startActivity(new Intent(this, crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity.class)
                    .putExtra(crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity.EDIT_URL_DETAIL, resultUrl));
        });
        findViewById(R.id.action_detail).setOnClickListener(v->{
            session.closeField();
            showDetail();
        });
        bindCommand(R.id.action_preview, R.id.action_preview_round, v->{
            session.closeField();
            if (resultUrl == null || resultUrl.isEmpty()) {
                showError(R.string.error_empty_url);
                return;
            }
            showRouteChoice(OpenTarget.VIEWER);
        });
        findViewById(R.id.action_open_link).setOnClickListener(view -> {
            session.closeField();
            if (resultUrl == null || resultUrl.isEmpty()) {
                showError(R.string.error_empty_url);
                return;
            }
            // Keep the same per-visit route choice as in-app Open, but a distinct command target.
            if (zorro() && !(findViewById(R.id.route_inline) instanceof View inline && inline.getVisibility() == VISIBLE))
                showRouteChoice(OpenTarget.BROWSER);
            else dispatchBrowser();
        });
        bindCommand(R.id.action_share, R.id.action_share_round, v->{
            session.closeField();
            if (resultUrl == null || resultUrl.isEmpty()) {
                showError(R.string.error_empty_url);
                return;
            }
            share();
        });
        findViewById(R.id.action_info).setOnClickListener(v->{
            session.closeField();
            final var intent = new Intent(this, UserGuideActivity.class);
            startActivity(intent);
        });
    }

    private View createDynamicLayout(final int layoutId) {
        return LayoutInflater.from(context).inflate(skinLayout(this, layoutId), dynamicLayout, false);
    }

    // -------------------------------------Detail--------------------------------------------
    private void createDetailLayout() {
        detailsVisible = true;
        initDetail();
        syncRowsCard();
    }

    private void initDetail() {
        updateNonHttpNotice();
        final boolean replace = !java.util.Objects.equals(rowsSource, originalUrl);
        if (replace) {
            rowsSource = originalUrl;
            rowsGeneration++;
            if (openSheet != null && openSheet.isShowing()) openSheet.dismiss();
        }
        final long generation = rowsGeneration;
        dynamicLayout.submit(urlWithParams.parameters.size(), replace, new CleaningRowsLayout.Binder() {
            @Override public View create(ViewGroup parent) {
                final View row = createDynamicLayout(R.layout.parameter_layout);
                reflowRowForLargeText(row);
                return row;
            }
            @Override public void bind(View row, int index) { bindParameterRow(row, index, generation); }
        });
    }

    private boolean currentRow(View row, int index, long generation) {
        return generation == rowsGeneration && dynamicLayout.owns(row, index)
                && index < session.state().occurrences.size();
    }

    private void bindParameterRow(final View view, final int index, final long generation) {
        final var parameter = urlWithParams.parameters.get(index);
        final int occurrence = index + 1;
        view.setTag(R.id.cleaning_occurrence_index, index);
        final View rule = view.findViewById(R.id.cleaning_row_rule);
        if (rule != null) rule.setVisibility(index == 0 ? GONE : VISIBLE);

        // Row-local identity: controls keep their layout ids (and Flow references); the row never joins
        // hierarchy state saving, so duplicate ids across rows cannot cross-restore. Rows are rebuilt from the session.
        view.setSaveFromParentEnabled(false);
        final View actionView = view.findViewById(R.id.parameter_name_add);

        updateParameterControl(view, actionView, parameter, occurrence);
        actionView.setOnClickListener(v -> {
            if (!currentRow(view, index, generation)) return;
            captureSelections();
            session.toggle(occurrence - 1);
            // Keep the existing action identity and focus, as required by P-038.
            final var state = session.state();
            final var restored = state.occurrences.get(occurrence - 1);
            parameter.shouldBeAdded = restored.selected;
            if (!java.util.Objects.equals(resultUrl, state.output)) nymOpen.dismiss();
            resultUrl = state.output;
            rendering = true;
            editedURLEditText.setText(resultUrl);
            setNotice(outputExplanation, R.id.cleaning_output_notice, false);
            updateParameterControl(view, actionView, parameter, occurrence);
            updateExplanation(view, occurrence - 1);
            refreshCounts();
            renderOriginal();
            updateRoute();
            updateNonHttpNotice();
            syncRowsCard();
            undoAction.setEnabled(session.canUndo());
            if (session.takeInterruption()) {
                setNotice(historyNotice, R.id.cleaning_history_box, true);
                Toast.makeText(context, R.string.cleaning_undo_interrupted, Toast.LENGTH_LONG).show();
            }
            rendering = false;
        });
        updateExplanation(view, index);

        TextView nameTextView = view.findViewById(R.id.parameter_name);
        // The name and value break only where the skin's break table allows (never inside a letter or digit run while a delimiter break exists).
        if (nameTextView instanceof UrlTextView pair) { pair.setExtendedBreaks(zorro()); pair.setUrlText(false); }
        final String pairText = (parameter.key == null ? "" : parameter.key)
                + (parameter.value == null ? "" : " = " + parameter.value);
        if (!nameTextView.getText().toString().equals(pairText)) nameTextView.setText(pairText);
        final var spokenValue = parameter.value == null ? getString(R.string.cleaning_flag_value)
                : parameter.value.isEmpty() ? getString(R.string.cleaning_empty_value) : parameter.value;
        nameTextView.setContentDescription(getString(R.string.cleaning_parameter_name, parameterName(parameter))
                + ". " + getString(R.string.cleaning_parameter_value, spokenValue));
        // The explanation target names its exact occurrence, location and name. Zorro's whole row opens it too; the Keep/Drop
        // button inside keeps its own click, so the row never steals the command.
        final String explainName = getString(R.string.cleaning_explain_parameter, occurrence, urlWithParams.parameters.size(),
                getString(parameter.inFragment ? R.string.cleaning_fragment : R.string.cleaning_query), parameterName(parameter));
        final View why = view.findViewById(R.id.parameter_why);
        if (why != null) {
            why.setContentDescription(explainName);
            why.setOnClickListener(button -> { if (currentRow(view, index, generation)) showExplanation(view, actionView, index); });
        }
        final View rowTarget = view.findViewById(R.id.cleaning_parameter_row);
        if (rowTarget != null) {
            // No row description: it would replace the value, state, reason and occurrence text the row's children speak. The click action carries the name.
            rowTarget.setContentDescription(null);
            rowTarget.setFocusable(true);
            ViewCompat.replaceAccessibilityAction(rowTarget, androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK, explainName, null);
            rowTarget.setOnClickListener(button -> { if (currentRow(view, index, generation)) showExplanation(view, actionView, index); });
        }

    }

    /** Move the parameter controls below the reading area only when this row's actual pane needs it.
     * A wide window can contain a narrow pane; no screen-width or font-scale exception applies. */
    private void reflowRowForLargeText(final View row) {
        if (zorro()) return;
        final View why = row.findViewById(R.id.parameter_why), action = row.findViewById(R.id.parameter_name_add);
        if (why == null || action == null || why.getParent() != action.getParent() || !(why.getParent() instanceof LinearLayout line)) return;
        final View content = line.getChildAt(0);
        final var contentParams = new LinearLayout.LayoutParams((LinearLayout.LayoutParams) content.getLayoutParams());
        final var whyParams = new LinearLayout.LayoutParams((LinearLayout.LayoutParams) why.getLayoutParams());
        final var actionParams = new LinearLayout.LayoutParams((LinearLayout.LayoutParams) action.getLayoutParams());
        final var controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL);
        final boolean[] stacked = {false};
        line.addOnLayoutChangeListener((v, l, top, r, b, ol, ot, or, ob) -> {
            if (!(row.findViewById(R.id.parameter_name) instanceof TextView name)) return;
            final int room = r - l - line.getPaddingLeft() - line.getPaddingRight();
            final int controlWidth = Math.max(dp(48), why.getMeasuredWidth()) + Math.max(dp(48), action.getMeasuredWidth());
            final boolean next = room - controlWidth < 12 * name.getTextSize();
            if (next == stacked[0]) return;
            ((android.view.ViewGroup) why.getParent()).removeView(why);
            ((android.view.ViewGroup) action.getParent()).removeView(action);
            if (next) {
                line.setOrientation(LinearLayout.VERTICAL);
                content.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
                controls.addView(why, new LinearLayout.LayoutParams(whyParams));
                controls.addView(action, new LinearLayout.LayoutParams(actionParams));
                line.addView(controls, new LinearLayout.LayoutParams(-1, -2));
            } else {
                line.removeView(controls); line.setOrientation(LinearLayout.HORIZONTAL);
                content.setLayoutParams(new LinearLayout.LayoutParams(contentParams));
                line.addView(why, new LinearLayout.LayoutParams(whyParams));
                line.addView(action, new LinearLayout.LayoutParams(actionParams));
            }
            stacked[0] = next;
        });
    }

    private void updateNonHttpNotice() {
        final View existing = dynamicLayout.findViewWithTag(NON_HTTP_NOTICE);
        // An empty draft is not "a non-web link": nothing has been entered yet.
        final boolean needed = !resultUrl.isEmpty() && !(resultUrl.startsWith("http://") || resultUrl.startsWith("https://"));
        if (needed && existing == null) {
            final View notice = createDynamicLayout(R.layout.notice_layout);
            ((TextView) notice.findViewById(R.id.info_view)).setText(R.string.warning_not_http);
            notice.setTag(NON_HTTP_NOTICE);
            dynamicLayout.notice(notice);
        } else if (!needed && existing != null) {
            dynamicLayout.notice(null);
        }
    }

    /** The localized rule/manual/default reason of one occurrence, exactly as the session recorded it. */
    private String reasonText(final CleaningSession.Occurrence occurrence) {
        final int resource;
        switch (occurrence.reason) {
            case RULE_KEEP: resource = R.string.cleaning_reason_rule_keep; break;
            case RULE_LATER: resource = R.string.cleaning_reason_rule_later; break;
            case MANUAL_KEEP: resource = R.string.cleaning_reason_manual_keep; break;
            case MANUAL_DROP: resource = R.string.cleaning_reason_manual_drop; break;
            default: resource = R.string.cleaning_reason_default_drop;
        }
        if (occurrence.rule == null) return getString(resource);
        // The internal rule identity is never shown: a built-in rule is named by its site, any other identity gets the general wording.
        final int site = CleaningRuleNames.of(occurrence.rule);
        if (site != 0) return getString(resource, getString(site));
        return getString(resource == R.string.cleaning_reason_rule_keep ? R.string.cleaning_reason_rule_keep_general
                : resource == R.string.cleaning_reason_rule_later ? R.string.cleaning_reason_rule_later_general : resource);
    }

    /**
     * Why one occurrence is kept or dropped. A sheet over the same row: the facts are the occurrence's real session state; the Keep/Drop
     * control is the row's own command (it clicks the row's action), so history, output, counts and Undo are the existing owner's.
     */
    private void showExplanation(final View row, final View rowAction, final int index) {
        session.closeField();
        final long generation = rowsGeneration;
        final var dialog = new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        final View sheet = LayoutInflater.from(this).inflate(skinLayout(this, R.layout.clean_explain_sheet), null);
        dialog.setContentView(sheet);
        dialog.setOnShowListener(d -> {
            final View frame = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (frame != null) frame.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            if (frame != null) com.google.android.material.bottomsheet.BottomSheetBehavior.from(frame)
                    .setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        });
        final Runnable bind = () -> { if (currentRow(row, index, generation)) bindExplanation(sheet, index); };
        bind.run();
        final var done = sheet.findViewById(R.id.explain_done);
        done.setOnClickListener(v -> dialog.dismiss());
        final var toggle = sheet.findViewById(R.id.explain_toggle);
        if (toggle != null) toggle.setOnClickListener(v -> { rowAction.performClick(); bind.run(); });
        final var group = (com.google.android.material.button.MaterialButtonToggleGroup) sheet.findViewById(R.id.explain_group);
        if (group != null && getResources().getConfiguration().screenWidthDp < 600) stackChoicesAtLargeText(group);
        if (group != null) group.addOnButtonCheckedListener((owner, id, checked) -> {
            if (!checked || explaining || !currentRow(row, index, generation)) return;
            final boolean keep = id == R.id.explain_keep;
            if (session.state().occurrences.get(index).selected != keep) { rowAction.performClick(); bind.run(); }
        });
        trackSheet(dialog);
        ScreenCapturePolicy.showDialog(dialog, this);
    }

    /** Large text: two choices that would share half a row each stack at full width, so each label stays whole. */
    private void stackChoicesAtLargeText(final com.google.android.material.button.MaterialButtonToggleGroup group) {
        if (getResources().getConfiguration().fontScale < 1.3f) return;
        group.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < group.getChildCount(); i++) {
            final var params = (LinearLayout.LayoutParams) group.getChildAt(i).getLayoutParams();
            params.width = LinearLayout.LayoutParams.MATCH_PARENT; params.weight = 0;
            group.getChildAt(i).setLayoutParams(params);
        }
    }

    private boolean explaining;
    private void bindExplanation(final View sheet, final int index) {
        explaining = true;
        final var state = session.state();
        final var occurrence = state.occurrences.get(index);
        final boolean kept = occurrence.selected;
        final var location = getString(occurrence.inFragment ? R.string.cleaning_fragment : R.string.cleaning_query);
        final var name = occurrence.key == null || occurrence.key.isEmpty() ? getString(R.string.cleaning_empty_name) : occurrence.key;
        ((TextView) sheet.findViewById(R.id.explain_state)).setText(kept ? R.string.cleaning_kept : R.string.cleaning_dropped);
        ((TextView) sheet.findViewById(R.id.explain_location)).setText(
                getString(zorro() ? R.string.design_position_e : R.string.design_position, capitalized(location), index + 1, state.occurrences.size()));
        final var pair = (TextView) sheet.findViewById(R.id.explain_pair);
        if (pair instanceof UrlTextView breaks) { breaks.setExtendedBreaks(zorro()); breaks.setUrlText(false); }
        pair.setText(name + (occurrence.value == null ? "" : " = " + occurrence.value));
        ((TextView) sheet.findViewById(R.id.explain_why_label)).setText(kept ? R.string.design_explain_why_kept : R.string.design_explain_why_dropped);
        ((TextView) sheet.findViewById(R.id.explain_why)).setText(reasonText(occurrence));
        final var title = (TextView) sheet.findViewById(R.id.explain_title);
        if (title != null) title.setText(getString(kept ? R.string.design_explain_title_kept : R.string.design_explain_title_dropped, name));
        // Only an occurrence parsed after the # was read by the actual-host fragment rule; name that actual host.
        final var site = sheet.findViewById(R.id.explain_site_group);
        final String host = hostOf(state.base);
        site.setVisibility(occurrence.inFragment && host != null ? VISIBLE : GONE);
        if (host != null) ((TextView) sheet.findViewById(R.id.explain_site)).setText(getString(R.string.design_explain_fragment_body, host));
        final var keeps = (TextView) sheet.findViewById(R.id.explain_keeps);
        if (keeps != null) keeps.setText(keepsText(state));
        final var stamp = sheet.findViewById(R.id.explain_stamp);
        if (stamp != null) {
            final int ink = kept ? R.color.e_on_kept : R.color.e_on_cut;
            stamp.setBackgroundResource(kept ? R.drawable.e_bg_stamp_kept : R.drawable.e_bg_stamp_cut);
            final var icon = (ImageView) sheet.findViewById(R.id.explain_stamp_icon);
            icon.setImageResource(kept ? R.drawable.e_ic_check : R.drawable.e_ic_cut);
            icon.setImageTintList(ColorStateList.valueOf(getColor(ink)));
            ((TextView) sheet.findViewById(R.id.explain_state)).setTextColor(getColor(ink));
        } else {
            final var pill = (TextView) sheet.findViewById(R.id.explain_state);
            final int fill = kept ? R.color.b_primary_container : R.color.b_surface_container;
            final int ink = kept ? R.color.b_on_primary_container : R.color.b_on_bg;
            pill.setBackgroundTintList(ColorStateList.valueOf(getColor(fill)));
            pill.setTextColor(getColor(ink));
            pill.setCompoundDrawablesRelativeWithIntrinsicBounds(kept ? R.drawable.b_ic_check_circle_s : R.drawable.b_ic_remove_circle_s, 0, 0, 0);
            pill.setCompoundDrawableTintList(ColorStateList.valueOf(getColor(ink)));
        }
        final var toggle = (android.widget.CompoundButton) sheet.findViewById(R.id.explain_toggle);
        if (toggle != null) {
            toggle.setChecked(kept);
            toggle.setContentDescription(getString(R.string.design_explain_choice_keep));
        }
        final var group = (com.google.android.material.button.MaterialButtonToggleGroup) sheet.findViewById(R.id.explain_group);
        if (group != null) {
            group.check(kept ? R.id.explain_keep : R.id.explain_drop);
            // The chosen side carries a check (word + shape + fill), the other none.
            ((com.google.android.material.button.MaterialButton) group.findViewById(R.id.explain_keep)).setIconResource(kept ? R.drawable.e_ic_check : 0);
            ((com.google.android.material.button.MaterialButton) group.findViewById(R.id.explain_drop)).setIconResource(kept ? 0 : R.drawable.e_ic_check);
        }
        explaining = false;
    }

    /** What this site keeps, from the real built-in rule for this URL's actual host and the choices already made in this session. */
    private String keepsText(final CleaningSession.State state) {
        final String host = hostOf(state.base);
        final String where = host == null ? getString(R.string.design_explain_this_link) : host;
        final var rule = crypto.crab.app.purl.enums.FastCleanEnum.forUrl(state.base);
        final var text = new StringBuilder(rule == null ? getString(R.string.design_explain_keeps_none, where)
                : getString(R.string.design_explain_keeps_rule, where, getString(CleaningRuleNames.of(rule)), rule.keptParameter));
        final var chosen = new java.util.LinkedHashSet<String>();
        for (final var occurrence : state.occurrences)
            if (occurrence.reason == CleaningSession.Reason.MANUAL_KEEP) chosen.add(occurrence.key == null || occurrence.key.isEmpty() ? getString(R.string.cleaning_empty_name) : occurrence.key);
        if (!chosen.isEmpty()) text.append(' ').append(getString(R.string.design_explain_keeps_chosen, String.join(", ", chosen)));
        return text.toString();
    }

    private static String hostOf(final String base) {
        try { return base == null ? null : new java.net.URI(base).getHost(); } catch (java.net.URISyntaxException failure) { return null; }
    }

    private void updateExplanation(final View row, final int index) {
        final var occurrence = session.state().occurrences.get(index);
        final var reason = reasonText(occurrence);
        final var location = getString(occurrence.inFragment ? R.string.cleaning_fragment : R.string.cleaning_query);
        ((TextView) row.findViewById(R.id.cleaning_parameter_label)).setText(
                getString(zorro() ? R.string.design_position_e : R.string.design_position, capitalized(location), index + 1, session.state().occurrences.size()));
        // The occurrence and location are visible once, beside the state; the reason line shows only the reason. Assistive technology still
        // hears the full P-038 sentence (occurrence, location, reason) for this node.
        final var explanation = (TextView) row.findViewById(R.id.cleaning_parameter_explanation);
        explanation.setText(reason);
        explanation.setContentDescription(getString(R.string.cleaning_occurrence_reason, index + 1, location, reason));
    }

    private String capitalized(final String text) {
        return text.isEmpty() ? text : text.substring(0, 1).toUpperCase(getResources().getConfiguration().getLocales().get(0)) + text.substring(1);
    }

    private String parameterName(final Parameter parameter) {
        return parameter.key == null || parameter.key.isEmpty() ? getString(R.string.cleaning_empty_name) : parameter.key;
    }

    private void updateParameterControl(final View row, final View action,
                                        final Parameter parameter, final int occurrence) {
        final TextView state = row.findViewById(R.id.cleaning_parameter_state);
        final boolean kept = parameter.shouldBeAdded;
        state.setText(kept ? R.string.cleaning_kept : R.string.cleaning_dropped);
        final boolean zorro = zorro();
        if (action instanceof android.widget.CompoundButton toggle) toggle.setChecked(kept);
        if (action instanceof com.google.android.material.button.MaterialButton button) {
            button.setText(kept ? R.string.design_drop : R.string.design_keep);
            button.setIconResource(zorro
                    ? (kept ? R.drawable.e_ic_remove : R.drawable.e_ic_check)
                    : (kept ? R.drawable.b_ic_remove_circle : R.drawable.b_ic_add));
        }
        if (zorro) {
            // A lightly tinted card supports the explicit word and icon; the label is not a button.
            final var icon = (ImageView) row.findViewById(R.id.cleaning_parameter_stamp_icon);
            final int ink = kept ? R.color.e_parameter_kept_status : R.color.e_parameter_dropped_status;
            icon.setImageResource(kept ? R.drawable.e_ic_check : R.drawable.e_ic_cut);
            icon.setImageTintList(ColorStateList.valueOf(getColor(ink)));
            state.setTextColor(getColor(ink));
            row.findViewById(R.id.cleaning_parameter_row).setBackgroundResource(
                    kept ? R.drawable.e_bg_parameter_kept : R.drawable.e_bg_parameter_dropped);
        } else {
            // Clear's pill follows state too: tonal primary + check when kept, neutral + minus when dropped.
            final int fill = kept ? R.color.b_primary_container : R.color.b_surface_container;
            final int ink = kept ? R.color.b_on_primary_container : R.color.b_on_bg;
            state.setBackgroundTintList(ColorStateList.valueOf(getColor(fill)));
            state.setTextColor(getColor(ink));
            state.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    kept ? R.drawable.b_ic_check_circle_s : R.drawable.b_ic_remove_circle_s, 0, 0, 0);
            state.setCompoundDrawableTintList(ColorStateList.valueOf(getColor(ink)));
        }
        final var location = getString(parameter.inFragment ? R.string.cleaning_fragment : R.string.cleaning_query);
        action.setContentDescription(getString(kept ? R.string.cleaning_drop_parameter
                        : R.string.cleaning_keep_parameter,
                occurrence, urlWithParams.parameters.size(), location, parameterName(parameter)));
        ViewCompat.setStateDescription(action, getString(kept
                ? R.string.cleaning_kept : R.string.cleaning_dropped));
    }

    // -------------------------------------Preview--------------------------------------------
    private void openViewer(boolean tor) {
        if (isSafeContext(context))
            startActivity(crypto.crab.app.purl.utils.RequestUtils.viewerIntent(this, resultUrl, tor));
    }

    /** Browser discovery is explicit and local; the shared dispatcher retains special-route gates. */
    private void dispatchBrowser() {
        if (resultUrl == null || resultUrl.isEmpty()) {
            showError(R.string.error_empty_url);
            return;
        }
        if (isSafeContext(context)) crypto.crab.app.purl.utils.RequestUtils.websiteVisitRequest(
                this, resultUrl, effectiveTor());
    }

    // -------------------------------------Share---------------------------------------------
    private void share() {
        Intent sendIntent = new Intent();
        sendIntent.setAction(Intent.ACTION_SEND);
        sendIntent.putExtra(Intent.EXTRA_TEXT, resultUrl);
        sendIntent.setType("text/plain");

        Intent shareIntent = Intent.createChooser(sendIntent, null);
        context.startActivity(shareIntent);

        if (isTriggeredFromOutside) {
            finish();
        }
    }


    @Override
    protected void onSaveInstanceState(final Bundle state) {
        if (visitTor != null) state.putBoolean("cleaning.visitTor", visitTor);
        captureSelections();
        // Saving a background draft does not end a field step. Actual recreation
        // closes it in onRetainCustomNonConfigurationInstance below.
        final var draft = session.state();
        state.putString("cleaning.source", draft.source);
        state.putString("cleaning.output", draft.output);
        state.putBoolean("cleaning.details", detailsVisible);
        state.putBoolean("cleaning.originalOpen", originalOpen);
        state.putBoolean("cleaning.originalEditing", originalEditing);
        state.putBoolean(ENTRY_MODE, entryMode);
        state.putBoolean("cleaning.direct", draft.directOutput);
        final var selected = new boolean[draft.occurrences.size()];
        final var manual = new boolean[selected.length];
        for (int i = 0; i < selected.length; i++) {
            selected[i] = draft.occurrences.get(i).selected;
            manual[i] = draft.occurrences.get(i).manual();
        }
        state.putBooleanArray("cleaning.selected", selected);
        state.putBooleanArray("cleaning.manual", manual);
        state.putIntArray("cleaning.carets", new int[]{draft.sourceStart, draft.sourceEnd, draft.outputStart, draft.outputEnd});
        super.onSaveInstanceState(state);
    }

    private static CleaningSession.State readDraft(final Bundle state) {
        final var carets = state.getIntArray("cleaning.carets");
        return CleaningSession.draft(state.getString("cleaning.source", ""), state.getString("cleaning.output"),
                state.getBooleanArray("cleaning.selected"), state.getBooleanArray("cleaning.manual"),
                state.getBoolean("cleaning.direct"), carets == null ? 0 : carets[0],
                carets == null ? 0 : carets[1], carets == null ? 0 : carets[2], carets == null ? 0 : carets[3]);
    }

    @Override
    protected void onRestoreInstanceState(final Bundle state) {
        // Framework restores field text too; only the complete session draft is authoritative.
        rendering = true;
        super.onRestoreInstanceState(state);
        rendering = false;
        renderState(true);
    }

    @Override
    public Object onRetainCustomNonConfigurationInstance() {
        session.closeField();
        return session;
    }

    @Override
    protected void onDestroy() {
        // A sheet never outlives its Activity (no leaked window); dismissing runs no confirm, Open or route command.
        if (openSheet != null && openSheet.isShowing()) openSheet.dismiss();
        openSheet = null;
        if (!isChangingConfigurations()) session.clear();
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        nymOpen.dismiss();
        super.onPause();

    }

    @Override
    protected void onResume() {
        super.onResume();
        updateRoute();
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }
}
