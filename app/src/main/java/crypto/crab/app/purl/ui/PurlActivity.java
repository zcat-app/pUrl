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
import android.graphics.Rect;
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
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.core.view.WindowInsetsCompat;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ViewUtils;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.ui.cleaning.CleaningRuleNames;
import crypto.crab.app.purl.ui.cleaning.CleaningAddress;
import crypto.crab.app.purl.ui.cleaning.CleaningSession;
import crypto.crab.app.purl.ui.cleaning.RawSharedLinks;
import crypto.crab.app.purl.url.Parameter;
import crypto.crab.app.purl.url.UrlWithParams;
import crypto.crab.app.purl.utils.NymDestinationPolicy;
import crypto.crab.app.purl.utils.RequestUtils;

public class PurlActivity extends crypto.crab.app.purl.ui.AppearanceActivity {

    private Context context;
    private CleaningSession session;
    private boolean rendering;
    private TextView undoAction;
    private final java.util.Map<Integer, Runnable> restoreActionStyles = new java.util.HashMap<>();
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
    private boolean cleared;
    record Editor(CleaningSession session, String message, java.util.List<String> links, boolean cleared) { }
    private Editor editor;

    private boolean automaticSwitch;
    private long timestampCheck;

    // Empty manual entry (clean_empty): the existing original_url field is hosted in the entry panel until Check/Clean is chosen.
    private static final String ENTRY_MODE = "cleaning.entry";
    private static final String CLEARED_STATE = "cleaning.cleared";
    private boolean entryMode;
    private boolean entryBound;
    private ViewGroup fieldHome;
    private int fieldIndex;
    private ViewGroup.LayoutParams fieldParams;
    private android.graphics.drawable.Drawable fieldBackground;
    private android.content.res.ColorStateList fieldTextColors;
    private android.content.res.ColorStateList fieldHintTextColors;
    private CharSequence fieldHint;
    private final int[] fieldPadding = new int[4];
    private int fieldMinHeight;
    private View pinnedBar;
    /** An editor sheet while it is open. Sheets are transient: recreation dismisses them and nothing is replayed. */
    private android.app.Dialog openSheet;
    private final NymOpenConfirmation nymOpen = new NymOpenConfirmation(this);
    private CleaningDesign cleaningDesign;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);
        setContentView(R.layout.purl_activity);
        initLayout();

        context = this;
        dynamicLayout = findViewById(R.id.dynamicLayout);

        editor = restoreEditor(getIntent(), savedInstanceState, getLastCustomNonConfigurationInstance());
        cleared = editor.cleared();
        session = editor.session();
        if (!editor.links().isEmpty()) {
            final View choose = findViewById(R.id.clean_choose_link);
            choose.setVisibility(VISIBLE);
            choose.setOnClickListener(this::chooseSharedLink);
        }
        detailsVisible = savedInstanceState == null || savedInstanceState.getBoolean("cleaning.details");
        originalOpen = savedInstanceState == null ? getResources().getBoolean(R.bool.clean_original_expanded)
                : savedInstanceState.getBoolean("cleaning.originalOpen");
        originalEditing = savedInstanceState != null && savedInstanceState.getBoolean("cleaning.originalEditing");
        // External text remains available for explicit Copy and Share even if it is all whitespace.
        if (savedInstanceState != null) entryMode = savedInstanceState.getBoolean(ENTRY_MODE);
        else if (!cleared && getIntent().hasExtra(URL_TO_PROCESS)) entryMode = session.state().source.isEmpty();
        else entryMode = CleaningInput.blank(session.state().source);
        rendering = true;
        bindCountLine(findViewById(R.id.cleaning_counts));
        bindCountUnits(findViewById(R.id.cleaning_kept_count));
        bindCountUnits(findViewById(R.id.cleaning_dropped_count));
        bindOriginalControls();
        initTextFields();
        bindOutputWarning();
        processIntent();
        initButtons();
        // The entry panel carries a mascot and is inflated only when entry is needed.
        initEntry();
        if (entryMode) ensureEntryInflated();
        applyEntryMode();
        cleaningDesign = new CleaningDesign(this, zorro());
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
            // Once the keyboard has resized the pane, keep the explicit completion
            // above the source field visible. This does not move the text caret.
            if (originalEditing && insets.isVisible(WindowInsetsCompat.Type.ime()))
                view.post(this::revealOriginalDone);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);

    }

    /** External shares arrive as URL_TO_PROCESS; text typed on the home screen is internal manual entry. */
    private static String initialUrl(final Intent intent) {
        final var shared = intent.getStringExtra(URL_TO_PROCESS);
        return shared != null ? shared : intent.getStringExtra(URL_TYPED_ENTRY);
    }

    /** Restore editor ownership from retained instance, saved draft after process loss, or fresh intent. */
    static Editor restoreEditor(final Intent intent, final Bundle savedInstanceState, final Object retained) {
        if (retained instanceof Editor existing) return existing;
        final boolean wasCleared = savedInstanceState != null && savedInstanceState.getBoolean(CLEARED_STATE);
        final String input = wasCleared ? "" : initialUrl(intent);
        final java.util.List<String> links = !wasCleared
                && Intent.ACTION_SEND.equals(intent.getAction())
                && intent.hasExtra(URL_TO_PROCESS) ? RawSharedLinks.candidates(input) : java.util.List.of();
        final String message = links.isEmpty() ? null : input;
        final CleaningSession owner;
        if (savedInstanceState != null) owner = new CleaningSession(readDraft(savedInstanceState), message);
        else if (message != null) owner = new CleaningSession(
                CleaningSession.messageDraft(message, message, false, false), message);
        else owner = new CleaningSession(input);
        return new Editor(owner, message, links, wasCleared);
    }

    private boolean zorro() {
        return presentation().skin() == crypto.crab.app.purl.utils.Appearance.Skin.ZORRO;
    }

    private void bindOriginalControls() {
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
            captureSelections();
            session.closeField();
            originalEditing = !originalEditing;
            if (!originalEditing) originalUrlEditText.clearFocus();
            renderOriginal();
            if (originalEditing) {
                focusAndShowKeyboard(originalUrlEditText);
                originalUrlEditText.post(this::revealOriginalDone);
            } else {
                final var manager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (manager != null) manager.hideSoftInputFromWindow(originalUrlEditText.getWindowToken(), 0);
            }
        });
        final var edit = findViewById(R.id.edit_result);
        if (edit != null) edit.setOnClickListener(view -> { session.closeField(); focusAndShowKeyboard(editedURLEditText); });
        final var clear = findViewById(R.id.clear_link);
        if (clear != null) {
            clear.setTooltipText(getString(R.string.clean_clear_link));
            clear.setOnClickListener(this::confirmClearLink);
        }
    }

    private void confirmClearLink(final View trigger) {
        if (entryMode || hasPendingEditorSheet() || !isSafeContext(this)) return;
        final View previousFocus = getCurrentFocus();
        final View returnFocus = previousFocus != null ? previousFocus : trigger;
        final int focusStart = previousFocus instanceof EditText et ? et.getSelectionStart() : -1;
        final int focusEnd = previousFocus instanceof EditText et ? et.getSelectionEnd() : -1;
        captureSelections();
        session.closeField();
        nymOpen.dismiss();
        final int style = zorro() ? R.style.E_Dialog_Pinned : R.style.B_Dialog_Pinned;
        final var dialog = new androidx.appcompat.app.AlertDialog.Builder(this, style)
                .setTitle(R.string.clean_clear_confirm_title)
                .setMessage(R.string.clean_clear_confirm_body)
                .setPositiveButton(R.string.clean_clear_confirm_action, (d, which) -> {
                    if (openSheet == d && isSafeContext(this)) clearAndLeaveOrReset();
                })
                .setNegativeButton(R.string.clean_clear_confirm_cancel, null)
                .create();
        openSheet = dialog;
        dialog.setOnDismissListener(d -> {
            if (openSheet != d) return;
            openSheet = null;
            if (!entryMode && returnFocus != null && ViewUtils.isSafeContext(this)
                    && returnFocus.isAttachedToWindow() && returnFocus.isShown()) {
                returnFocus.requestFocus();
                if (returnFocus instanceof EditText et && focusStart >= 0 && focusEnd >= 0
                        && focusStart <= et.length() && focusEnd <= et.length()) {
                    et.setSelection(focusStart, focusEnd);
                }
            }
        });
        ScreenCapturePolicy.showDialog(dialog, this);
        crypto.crab.app.purl.ui.web.ViewerPresentation.adaptDialog(dialog, this);
    }

    /** True only when Android authenticated MainActivity in this package as the caller and the originating Home is still present. */
    private boolean canReturnClearToHome() {
        if (isTriggeredFromOutside) return false;
        final android.content.ComponentName caller = getCallingActivity();
        if (caller == null || !getPackageName().equals(caller.getPackageName())
                || !MainActivity.class.getName().equals(caller.getClassName())) return false;
        final String token = getIntent().getStringExtra(MainActivity.HOME_CLEAR_TOKEN);
        final String typed = getIntent().getStringExtra(URL_TYPED_ENTRY);
        if (token == null || typed == null || isTaskRoot()) return false;
        // Home cancels this empty result sender on finish. The system keeps it
        // across process loss without persisting any draft data in the sender.
        final android.app.PendingIntent owner = androidx.core.content.IntentCompat.getParcelableExtra(
                getIntent(), MainActivity.HOME_OWNER, android.app.PendingIntent.class);
        if (owner == null || owner.getCreatorUid() != android.os.Process.myUid()) return false;
        try {
            owner.send(); // RESULT_CANCELED on a separate, unused request code
            return true;
        } catch (android.app.PendingIntent.CanceledException gone) {
            return false;
        }
    }

    /** When launched from a live Home, confirmed Clear returns RESULT_OK to that originating Home (reordering it to front when it is the foremost Home in this task); standalone or orphaned launches reset to empty entry. */
    private void clearAndLeaveOrReset() {
        if (canReturnClearToHome()) {
            final String token = getIntent().getStringExtra(MainActivity.HOME_CLEAR_TOKEN);
            final String typed = getIntent().getStringExtra(URL_TYPED_ENTRY);
            nymOpen.dismiss();
            session.clear();
            cleared = true;
            setResult(RESULT_OK, new Intent()
                    .putExtra(MainActivity.HOME_CLEAR_TOKEN, token)
                    .putExtra(MainActivity.CLEAR_DRAFT, typed));
            if (MainActivity.mayReorderHome(this, token)) {
                startActivity(new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            }
            finish();
            return;
        }
        resetToEmptyEntry();
    }

    /** Confirmed Clear discards the current link and returns cleanly to the initial empty entry screen. */
    private void resetToEmptyEntry() {
        nymOpen.dismiss();
        session.clear();
        cleared = true;
        editor = new Editor(new CleaningSession(""), null, java.util.List.of(), true);
        session = editor.session();
        isTriggeredFromOutside = false;
        final var cleanIntent = new Intent(getIntent());
        cleanIntent.removeExtra(URL_TO_PROCESS);
        cleanIntent.removeExtra(MainActivity.HOME_ENTRY);
        cleanIntent.removeExtra(MainActivity.HOME_CLEAR_TOKEN);
        cleanIntent.removeExtra(MainActivity.HOME_OWNER);
        cleanIntent.putExtra(URL_TYPED_ENTRY, "");
        setIntent(cleanIntent);
        final View choose = findViewById(R.id.clean_choose_link);
        if (choose != null) choose.setVisibility(GONE);
        setNotice(historyNotice, R.id.cleaning_history_box, false);
        // Unconditionally replace widget text so Android's native TextView Undo history is also wiped.
        rendering = true;
        originalUrlEditText.setText("");
        editedURLEditText.setText("");
        rendering = false;
        entryMode = true;
        originalOpen = getResources().getBoolean(R.bool.clean_original_expanded);
        originalEditing = false;
        detailsVisible = true;
        ensureEntryInflated();
        setEntryErrorVisible(false);
        renderState(true);
        originalUrlEditText.requestFocus();
    }

    private void bindOutputWarning() {
        final View dismiss = findViewById(R.id.cleaning_dismiss_output_warning);
        dismiss.setOnClickListener(view -> {
            session.dismissOutputWarning();
            renderOutputWarning(session.state());
            if (view.isInTouchMode()) return;
            final View next = findViewById(originalOpen ? R.id.original_edit : R.id.original_toggle);
            next.requestFocus();
        });
        alignFirstLine(findViewById(R.id.cleaning_output_warning_icon),
                zorro() ? findViewById(R.id.cleaning_caution_title) : outputExplanation);
        alignFirstLine(findViewById(R.id.cleaning_error_icon),
                zorro() ? findViewById(R.id.cleaning_input_feedback) : editedURLEditText);
    }

    /** Anchor decorative cues to the first line, including a wrapped hint, without moving the editable text. */
    private static void alignFirstLine(View icon, TextView text) {
        ((View) icon.getParent()).addOnLayoutChangeListener((parent, l, t, r, b, ol, ot, or, ob) -> {
            if (icon.getVisibility() != VISIBLE || text.getHeight() == 0) return;
            final var metrics = text.getPaint().getFontMetricsInt();
            // The empty editable has its own centered baseline. A wrapped hint instead begins at
            // the top inset, so use the first baseline without the editable's vertical offset.
            final int room = text.getWidth() - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
            final boolean wrappedHint = text.length() == 0 && text.getHint() != null && text.getLayout() != null
                    && Math.ceil(Layout.getDesiredWidth(text.getHint(), text.getPaint())) > room;
            final int baseline = wrappedHint ? text.getCompoundPaddingTop() + text.getLayout().getLineBaseline(0)
                    : text.getBaseline();
            final float center = baseline + (metrics.ascent + metrics.descent) / 2f;
            // The one-line Zorro correction can be shorter than its icon. Keep the whole
            // drawable inside the measured row, even with asymmetric text font padding.
            final float top = text.getTop() + center - icon.getHeight() / 2f;
            final int lastTop = parent.getHeight() - icon.getHeight();
            icon.setTranslationY(Math.max(0, Math.min(top, lastTop)) - icon.getTop());
        });
    }

    private void focusAndShowKeyboard(final EditText field) {
        field.requestFocus();
        field.setSelection(field.getText().length());
        final var manager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (manager != null) manager.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
    }

    private void revealOriginalDone() {
        if (!originalEditing || entryMode || !originalUrlEditText.hasFocus()) return;
        final View done = findViewById(R.id.original_edit);
        done.requestRectangleOnScreen(new android.graphics.Rect(0, 0, done.getWidth(), done.getHeight()), true);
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
                : isTriggeredFromOutside ? R.string.design_original_from_app
                : (cleared || getIntent().hasExtra(URL_TYPED_ENTRY)) ? R.string.design_original_entered : R.string.design_original_readonly);
        final TextView edit = findViewById(R.id.original_edit);
        edit.setText(originalEditing ? R.string.design_original_done : R.string.ux_cleaning_edit);
        edit.setContentDescription(getString(originalEditing
                ? R.string.ux_cleaning_finish_original : R.string.design_original_edit));
        if (edit instanceof com.google.android.material.button.MaterialButton button)
            button.setIconResource(originalEditing ? (zorro() ? R.drawable.e_ic_check : R.drawable.b_ic_check)
                    : (zorro() ? R.drawable.e_ic_edit : R.drawable.b_ic_edit));
        if (originalUrl != null) view.setText(marked);
    }

    /** Display-only strike-through over a copy of the source; the read-only view adds its own line-break units, and the editable and copied text is never changed. */
    private CharSequence strikeRemoved(final String source) {
        final var text = new SpannableString(source);
        if (urlWithParams == null || urlWithParams.parameters == null) return text;
        final int fragment = source.indexOf('#');
        final int query = source.indexOf('?');
        int end = source.length();
        while (end > 0 && CleaningAddress.space(source.charAt(end - 1))) end--;
        // Literal drafts have no parsed components. An opaque fragment, including its
        // punctuation, must never be treated as a second query.
        if (query >= 0 && (fragment < 0 || query < fragment) && urlWithParams.baseUrl.indexOf('?') < 0)
            markComponent(text, query, fragment < 0 ? end : fragment, false);
        if (fragment >= 0 && urlWithParams.fragmentSuffix.isEmpty() && urlWithParams.baseUrl.indexOf('#') < 0)
            markComponent(text, fragment, end, true);
        return text;
    }

    /** Mirror rebuildURL's separators by occurrence. Keep the introducer for the first
     * surviving token and the ampersand immediately before each subsequent survivor. */
    private void markComponent(SpannableString text, int marker, int end, boolean fragment) {
        int cursor = marker + 1;
        int keptEnd = marker;
        for (final Parameter parameter : urlWithParams.parameters) {
            if (parameter.inFragment != fragment) continue;
            final int length = parameter.key.length() + (parameter.value == null ? 0 : 1 + parameter.value.length());
            if (parameter.shouldBeAdded) {
                if (keptEnd == marker) strike(text, marker + 1, cursor);
                else strike(text, keptEnd, cursor - 1);
                keptEnd = cursor + length;
            }
            cursor += length + 1;
        }
        strike(text, keptEnd, end);
    }

    private static void strike(SpannableString text, int start, int end) {
        if (start < end) text.setSpan(new StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private static int cleaningFeedback(String source) {
        return switch (CleaningAddress.problem(source)) {
            case TEXT -> R.string.clean_text_input;
            case MULTIPLE -> R.string.clean_multiple_input;
            case SCHEME -> R.string.clean_scheme_input;
            case MISSING_HOST -> R.string.clean_missing_host;
            case MISSING_SCHEME -> R.string.clean_missing_scheme;
            case MALFORMED -> R.string.clean_malformed_input;
            case NONE -> CleaningAddress.core(source).equals(source)
                    ? R.string.feedback_output_invalid : R.string.clean_padded_input;
        };
    }

    private boolean wholeMessage() {
        return editor.message() != null && editor.message().equals(resultUrl);
    }

    private void chooseSharedLink(View trigger) {
        if (hasPendingEditorSheet() || !isSafeContext(this)) return;
        captureSelections();
        session.closeField();
        SharedLinkSheet.show(this, trigger, zorro(), editor.message(), editor.links(), link -> {
            if (link.equals(session.state().source)) return;
            session.chooseLink(link);
            renderState(true);
        });
    }

    private boolean canSaveOutput() {
        return !wholeMessage() && crypto.crab.app.purl.utils.BookmarkUrlValidator.isValid(resultUrl);
    }

    private OpeningPresentation openingPresentation() {
        if (wholeMessage()) return OpeningPresentation.forInput("", false);
        return OpeningPresentation.forInput(resultUrl, false);
    }

    final void returnToExistingHome() {
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }

    final boolean hasPendingEditorSheet() { return openSheet != null && openSheet.isShowing(); }

    private void trackSheet(final android.app.Dialog dialog) { trackCleaningSheet(dialog, null); }

    final void finishCleaningFieldStep() { session.closeField(); }

    final void trackCleaningSheet(final android.app.Dialog dialog, final View returnFocus) {
        openSheet = dialog;
        dialog.setOnDismissListener(d -> {
            if (openSheet != d) return;
            openSheet = null;
            if (returnFocus != null && ViewUtils.isSafeContext(this)
                    && returnFocus.isAttachedToWindow() && returnFocus.isShown())
                returnFocus.requestFocus();
        });
    }
    private void updateRoute() {
        if (cleaningDesign != null) cleaningDesign.opening(openingPresentation(), resultUrl);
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
        // The current draft owns both selections and exact text. Do not save extra editable
        // text snapshots (including display spans and framework undo) in the view hierarchy.
        originalView.setSaveEnabled(false);
        for (final EditText field : new EditText[]{originalUrlEditText, editedURLEditText}) {
            field.setSaveEnabled(false);
            ViewCompat.setOnReceiveContentListener(field, new String[]{"text/*"}, (view, payload) -> {
                if (payload.getSource() != androidx.core.view.ContentInfoCompat.SOURCE_CLIPBOARD
                        || Math.abs(field.getSelectionEnd() - field.getSelectionStart()) != field.length())
                    return payload;
                final var clip = payload.getClip();
                for (int i = 0; i < clip.getItemCount(); i++) {
                    final var text = clip.getItemAt(i).getText();
                    if (text == null || !CleaningInput.blank(text)) return payload;
                }
                Toast.makeText(this, R.string.design_entry_clip_empty, Toast.LENGTH_SHORT).show();
                return null;
            });
        }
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
        isTriggeredFromOutside = !cleared && getIntent().hasExtra(URL_TO_PROCESS);
        if (isTriggeredFromOutside) {
            originalUrlEditText.setEnabled(true);
            // Fresh editors start expanded; recreation keeps the saved disclosure choice.
        } else {
            editedURLEditText.setEnabled(true);
            originalUrlEditText.setHint(R.string.insert_url);
        }
        refreshImageView.setOnClickListener(v -> {
            captureSelections();
            session.reset();
            if (isTriggeredFromOutside) detailsVisible = true;
            renderState(false);
        });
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
        undoAction.setEnabled(session.canUndo());
        if (session.takeInterruption()) {
            setNotice(historyNotice, R.id.cleaning_history_box, true);
            Toast.makeText(context, R.string.cleaning_undo_interrupted, Toast.LENGTH_LONG).show();
        }
        // Keep occurrence ownership current even while the disclosure is closed:
        // a callback retained by an older source must never act on a new one.
        initDetail();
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

    // Raw Copy and Share keep their inline empty-output correction. Save has its
    // own admission rule, independent of both clipboard text and viewer eligibility.
    private void renderActionEmphasis(boolean empty, boolean canSave) {
        if (zorro()) return;
        for (int id : new int[]{R.id.action_share, R.id.action_copy, R.id.action_save}) {
            if (id == R.id.action_save ? canSave : !empty) {
                Runnable restore = restoreActionStyles.remove(id);
                if (restore != null) restore.run();
                continue;
            }
            if (restoreActionStyles.containsKey(id)) continue;
            final com.google.android.material.button.MaterialButton action = findViewById(id);
            // Material resolves outlined fills differently across themes. Restore the
            // actual selectors when text returns, including raw whitespace.
            final var text = action.getTextColors();
            final var background = action.getBackgroundTintList();
            final var stroke = action.getStrokeColor();
            final int width = action.getStrokeWidth();
            restoreActionStyles.put(id, () -> {
                action.setTextColor(text);
                action.setBackgroundTintList(background);
                action.setStrokeColor(stroke);
                action.setStrokeWidth(width);
            });
            action.setTextColor(getColorStateList(R.color.b_on_disabled));
            action.setBackgroundTintList(getColorStateList(R.color.b_disabled_container));
            action.setStrokeColor(getColorStateList(R.color.b_disabled_outline));
            action.setStrokeWidth(dp(1));
        }
    }

    /** One owner for what the screen shows: the entry panel while the draft is being entered, else the result; plus error and already-clean. */
    private void renderStates() {
        applyEntryMode();
        final var state = session.state();
        final boolean canSave = canSaveOutput();
        renderActionEmphasis(state.output.isEmpty(), canSave);
        if (zorro() && state.output.isEmpty()) setShown(R.id.clean_dock, false);
        if (entryMode) {
            if (!CleaningInput.blank(state.source)) setEntryErrorVisible(false);
            updateEntry();
        }
        final int total = urlWithParams.parameters.size();
        final boolean sourceSupported = OpeningPresentation.forInput(state.source, false).supported();
        final boolean outputSupported = openingPresentation().supported();
        final boolean message = wholeMessage();
        final boolean outputError = !entryMode && !outputSupported && !message;
        if (editedURLEditText.isActivated() != outputError) {
            editedURLEditText.setActivated(outputError);
            // Leave room inside Zorro's 3dp error stroke even when the font outgrows the minimum height.
            final int vertical = zorro() && !outputError ? 0 : dp(8);
            editedURLEditText.setPaddingRelative(outputError ? dp(zorro() ? 12 : 8) : 0, vertical,
                    outputError ? dp(zorro() ? 12 : 30) : 0, vertical);
        }
        setShown(R.id.cleaning_error_icon, outputError);
        final TextView feedback = findViewById(R.id.cleaning_input_feedback);
        feedback.setTextColor(getColor(message ? (zorro() ? R.color.e_ink_soft : R.color.b_on_primary_container)
                : (zorro() ? R.color.e_cut_text : R.color.b_error)));
        if (!entryMode) setShown(R.id.cleaning_browser_section, !message);
        renderOutputWarning(state);
        for (int id : new int[]{R.id.action_save, R.id.action_save_round}) {
            final var action = findViewById(id);
            if (action != null) action.setEnabled(canSave);
        }
        feedback.setText(message ? R.string.clean_shared_hint
                : state.output.isEmpty() ? R.string.feedback_output_empty
                : !state.directOutput && !outputSupported ? cleaningFeedback(state.source)
                : !outputSupported ? R.string.feedback_output_invalid : R.string.feedback_source_invalid);
        feedback.setVisibility(!entryMode && (!outputSupported || !sourceSupported) ? VISIBLE : GONE);
        final boolean neutralOutput = !sourceSupported || !outputSupported || state.directOutput;
        final boolean unchanged = !sourceSupported && !state.directOutput && state.source.equals(state.output)
                && !CleaningInput.blank(state.output);
        final int textLabel = unchanged ? R.string.cleaning_unchanged_text : R.string.feedback_output_label;
        ((TextView) findViewById(R.id.cleaning_output_label)).setText(message ? R.string.clean_shared_message : neutralOutput
                ? textLabel : R.string.design_cleaned_link);
        final CharSequence outputHint = neutralOutput
                ? getString(state.output.isEmpty() ? R.string.cleaning_empty_output_hint : R.string.feedback_edit_output)
                : isTriggeredFromOutside ? getString(R.string.cleaning_output_hint) : null;
        if (!android.text.TextUtils.equals(editedURLEditText.getHint(), outputHint)) editedURLEditText.setHint(outputHint);
        final View editOutput = findViewById(R.id.edit_result);
        if (editOutput != null) editOutput.setContentDescription(getString(neutralOutput
                ? R.string.feedback_edit_output : R.string.design_edit_result));
        final TextView legend = findViewById(R.id.cleaning_output_legend);
        if (legend != null) legend.setText(neutralOutput
                ? textLabel : R.string.design_cleaned_link_editable);
        final boolean clean = !entryMode && sourceSupported && outputSupported && !state.directOutput && total == 0;
        setShown(R.id.cleaning_clean_note, clean);
        // The factual no-parameters result is already in the card below the URL.
        // Keep warning/direct-edit counts, but do not repeat this result above it.
        setShown(R.id.cleaning_counts, !clean && !message);
        setShown(R.id.cleaning_counts_icon, false);
        setShown(R.id.cleaning_heading_row, total > 0);
        final boolean actionable = total > 0 || session.canUndo() || state.directOutput
                || session.legacyResetChangesResult();
        setShown(R.id.cleaning_head, actionable);
        setShown(R.id.action_undo, actionable);
        setShown(R.id.action_refresh, actionable);
        if (!zorro()) {
            setShown(R.id.cleaning_actions_label, actionable);
            setShown(R.id.cleaning_parameter_hint, false);
            setShown(R.id.cleaning_kept_count, total > 0 && sourceSupported && outputSupported && !state.directOutput);
            setShown(R.id.cleaning_dropped_count, total > 0 && sourceSupported && outputSupported && !state.directOutput);
        }
        syncRowsCard();
        renderDetailDisclosure();
        centreTheResultWhenTheParametersPaneIsEmpty();
        if (cleaningDesign != null) cleaningDesign.render(entryMode, state.source,
                !entryMode && sourceSupported && outputSupported && !state.directOutput && total > 0);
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

    /** Whether {@code view} draws anything: it is visible and, for a container, one of its children does. */
    private static boolean showsSomething(final View view) {
        if (view.getVisibility() != VISIBLE) return false;
        if (view instanceof CleaningRowsLayout rows && rows.itemCount() > 0) return true;
        if (!(view instanceof ViewGroup group)) return true;
        for (int i = 0; i < group.getChildCount(); i++) if (showsSomething(group.getChildAt(i))) return true;
        return false;
    }

    /** Clear's rows card only exists while it has source parameter rows. */
    private void syncRowsCard() {
        dynamicLayout.setVisibility(detailsVisible ? VISIBLE : GONE);
        setShown(R.id.cleaning_rows_card, detailsVisible && dynamicLayout.itemCount() > 0);
    }

    private void renderDetailDisclosure() {
        final TextView detail = findViewById(R.id.action_detail);
        detail.setText(detailsVisible ? R.string.ux_cleaning_hide : R.string.ux_cleaning_details);
        detail.setContentDescription(getString(detailsVisible
                ? R.string.ux_cleaning_hide_details : R.string.ux_cleaning_show_details));
        ViewCompat.setStateDescription(detail, getString(detailsVisible
                ? R.string.design_disclosure_expanded : R.string.design_disclosure_collapsed));
        if (cleaningDesign != null) cleaningDesign.disclosure(detailsVisible);
    }

    private void applyEntryMode() {
        placeOriginalField(entryMode);
        setShown(R.id.clean_entry_panel, entryMode);
        setShown(R.id.clean_entry_scroll, entryMode);
        final View resultGroup = findViewById(R.id.clean_result_group);
        final View entryScroll = findViewById(R.id.clean_entry_scroll);
        if (resultGroup != null) resultGroup.setVisibility(entryMode ? GONE : VISIBLE);
        // Wide Zorro wraps clean_result_group in its own sibling ColumnLayout; hide it in entry mode so entry gets full height.
        if (resultGroup != null && resultGroup.getParent() instanceof ColumnLayout column
                && (entryScroll == null || entryScroll.getParent() != column)) {
            column.setVisibility(entryMode ? GONE : VISIBLE);
        }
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
            host.addView(originalUrlEditText, 0, params);
            originalUrlEditText.setBackgroundResource(zorro() ? R.drawable.e_bg_entry_field : R.drawable.b_bg_field_outline);
            final int pad = dp(zorro() ? 12 : 14);
            originalUrlEditText.setPadding(pad, pad, pad, pad);
            originalUrlEditText.setHint(R.string.design_https);
            originalUrlEditText.setTextColor(getColor(zorro() ? R.color.e_ink : R.color.b_on_bg));
            originalUrlEditText.setHintTextColor(getColor(zorro() ? R.color.e_ink_soft : R.color.b_on_surface_variant));
            originalUrlEditText.setMinHeight(dp(52));
        } else {
            fieldHome.addView(originalUrlEditText, Math.min(fieldIndex, fieldHome.getChildCount()), fieldParams);
            originalUrlEditText.setBackground(fieldBackground);
            originalUrlEditText.setPadding(fieldPadding[0], fieldPadding[1], fieldPadding[2], fieldPadding[3]);
            originalUrlEditText.setMinHeight(fieldMinHeight);
            originalUrlEditText.setHint(fieldHint);
            if (fieldTextColors != null) originalUrlEditText.setTextColor(fieldTextColors);
            if (fieldHintTextColors != null) originalUrlEditText.setHintTextColor(fieldHintTextColors);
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
        fieldTextColors = originalUrlEditText.getTextColors();
        fieldHintTextColors = originalUrlEditText.getHintTextColors();
        fieldHint = originalUrlEditText.getHint();
        fieldPadding[0] = originalUrlEditText.getPaddingLeft(); fieldPadding[1] = originalUrlEditText.getPaddingTop();
        fieldPadding[2] = originalUrlEditText.getPaddingRight(); fieldPadding[3] = originalUrlEditText.getPaddingBottom();
        fieldMinHeight = originalUrlEditText.getMinHeight();
    }

    /** Inflate and bind the entry panel lazily once so populated editors can also return cleanly to empty entry. */
    private void ensureEntryInflated() {
        inflateStub(R.id.clean_entry_stub);
        if (entryBound) return;
        final View paste = findViewById(R.id.entry_paste), check = findViewById(R.id.entry_check);
        if (paste == null && check == null) return;
        entryBound = true;
        if (paste != null) paste.setOnClickListener(v -> pasteFromClipboard());
        if (check != null) check.setOnClickListener(v -> commitEntry());
        final View clipNotice = findViewById(R.id.entry_clip_notice);
        if (clipNotice instanceof TextView notice && paste instanceof TextView label)
            notice.setText(getString(R.string.clean_clip_note, label.getText()));
    }

    /** Clear locks Clean (with the reason beside it) until a link exists; Zorro's Clean stays enabled and refuses an empty field with the error. */
    private void updateEntry() {
        final boolean empty = CleaningInput.blank(session.state().source);
        final View check = findViewById(R.id.entry_check);
        if (check != null && !zorro()) {
            check.setEnabled(!empty);
        }
        setShown(R.id.entry_reason_row, empty);
    }

    /**
     * A multi-line field scrolls vertically only to keep its caret line visible. If its padding grows after the first layout the
     * platform may have scrolled while the box was still too short, and it never scrolls back once the box is tall enough, so the first line stays hidden
     * under the padding. Whenever the whole text fits the visible box the offset is simply zero. No text, selection or listener is touched.
     */
    private static void dropStaleScroll(final EditText field) {
        final Layout layout = field.getLayout();
        if (layout == null || field.getScrollY() == 0) return;
        final int visible = field.getHeight() - field.getExtendedPaddingTop() - field.getExtendedPaddingBottom();
        if (layout.getHeight() <= visible) field.scrollTo(field.getScrollX(), 0);
    }

    /** Leaves entry for the normal result; the typed text, selection and Undo history stay in the one session. */
    private void commitEntry() {
        captureSelections();
        session.closeField();
        if (CleaningInput.blank(session.state().source)) {
            showEntryError(R.string.design_entry_error_empty);
            return;
        }
        entryMode = false;
        originalOpen = getResources().getBoolean(R.bool.clean_original_expanded);
        originalEditing = false;
        detailsVisible = true;
        setEntryErrorVisible(false);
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
        if (CleaningInput.blank(text)) { showEntryError(R.string.design_entry_clip_empty); return; }
        if (text.length() > CleaningSession.MAX_PAYLOAD / 8) { showEntryError(R.string.design_entry_clip_long); return; }
        originalUrlEditText.setText(text.toString());
        originalUrlEditText.setSelection(originalUrlEditText.getText().length());
        originalUrlEditText.requestFocus();
    }

    private void inflateStub(final int id) {
        if (findViewById(id) instanceof android.view.ViewStub stub) stub.inflate();
    }

    private void showEntryError(final int resource) {
        final TextView text = findViewById(R.id.entry_error_text);
        text.setText(resource);
        setEntryErrorVisible(true);
    }

    private void setEntryErrorVisible(final boolean on) {
        final View group = findViewById(R.id.entry_error_group);
        if (group != null) group.setVisibility(on ? VISIBLE : GONE);
        else setShown(R.id.entry_error_text, on);
        originalUrlEditText.setActivated(on);
    }

    private boolean hasOutputForAction() {
        return hasOutputForAction(false);
    }

    /** Raw Copy and Share accept whitespace. URL actions still require nonblank input. */
    private boolean hasOutputForAction(boolean raw) {
        if (raw ? resultUrl != null && !resultUrl.isEmpty() : !CleaningInput.blank(resultUrl)) return true;
        if (entryMode) {
            showEntryError(R.string.design_entry_error_empty);
        } else {
            // The same correction serves both validation and an explicit refusal. Bring it
            // into view and repeat it for accessibility without adding a second message.
            final TextView feedback = findViewById(R.id.cleaning_input_feedback);
            feedback.requestRectangleOnScreen(new Rect(0, 0, feedback.getWidth(), feedback.getHeight()), true);
            feedback.announceForAccessibility(feedback.getText());
        }
        return false;
    }

    private void renderOutputWarning(final CleaningSession.State state) {
        final boolean visible = state.directOutput && !state.outputWarningDismissed;
        final boolean compactZorroEmpty = visible && zorro() && state.output.isEmpty();
        if (zorro()) {
            final TextView title = findViewById(R.id.cleaning_caution_title);
            if (title != null) {
                final String heading = getString(compactZorroEmpty
                        ? R.string.cleaning_empty_edit_warning : R.string.design_notice_direct_title);
                if (!heading.contentEquals(title.getText())) title.setText(heading);
                title.setAccessibilityLiveRegion(compactZorroEmpty
                        ? View.ACCESSIBILITY_LIVE_REGION_POLITE : View.ACCESSIBILITY_LIVE_REGION_NONE);
            }
            if (visible && !compactZorroEmpty) {
                final String warning = getString(R.string.cleaning_direct_output_warning);
                if (!warning.contentEquals(outputExplanation.getText())) outputExplanation.setText(warning);
            }
            final View box = findViewById(R.id.cleaning_output_notice);
            final View browser = findViewById(R.id.cleaning_browser_section);
            if (browser != null && browser.getLayoutParams() instanceof ViewGroup.MarginLayoutParams blp) {
                final int bottom = compactZorroEmpty ? dp(8) : dp(16);
                if (blp.bottomMargin != bottom) {
                    blp.bottomMargin = bottom;
                    browser.setLayoutParams(blp);
                }
            }
            if (box != null && box.getLayoutParams() instanceof ViewGroup.MarginLayoutParams lp) {
                final int top = browser != null && browser.getVisibility() == VISIBLE ? 0 : dp(10);
                if (lp.topMargin != top) {
                    lp.topMargin = top;
                    box.setLayoutParams(lp);
                }
            }
            outputExplanation.setVisibility(visible && !compactZorroEmpty ? VISIBLE : GONE);
            if (box != null) box.setVisibility(visible ? VISIBLE : GONE);
        } else {
            if (visible) {
                final String warning = getString(state.output.isEmpty()
                        ? R.string.cleaning_empty_edit_warning : R.string.cleaning_direct_output_warning);
                if (!warning.contentEquals(outputExplanation.getText())) outputExplanation.setText(warning);
            }
            setNotice(outputExplanation, R.id.cleaning_output_notice, visible);
        }
        setShown(R.id.cleaning_output_warning_detail, state.outputWarningDismissed);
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
            final boolean sourceSupported = OpeningPresentation.forInput(originalUrl, false).supported();
            final boolean outputSupported = openingPresentation().supported();
            final boolean unsupported = !sourceSupported || !outputSupported;
            final boolean nothing = kept + dropped == 0;
            // The two units sit on one line while they fit; otherwise one unit per line (see bindCountLine), never a separator or number alone.
            final String[] units = unsupported || direct || nothing ? null : new String[]{resources.getQuantityString(R.plurals.design_dropped_count, dropped, dropped),
                    resources.getQuantityString(R.plurals.design_kept_inline, kept, kept)};
            counts.setTag(R.id.cleaning_counts, units);
            counts.setText(!outputSupported ? getString(R.string.feedback_output_unsupported_short)
                    : direct ? getString(R.string.design_edited_directly)
                    : !sourceSupported ? getString(R.string.feedback_source_unsupported_short)
                    : nothing ? getString(R.string.feedback_no_parameters) : getString(R.string.design_counts, units[0], units[1]));
            final var icon = (ImageView) findViewById(R.id.cleaning_counts_icon);
            final int ink = getColor(R.color.e_ink_soft);
            counts.setTextColor(ink);
            if (icon != null) { icon.setImageResource(unsupported ? R.drawable.e_ic_warning : direct ? R.drawable.e_ic_edit : nothing ? R.drawable.e_ic_tip : R.drawable.e_ic_check); icon.setImageTintList(ColorStateList.valueOf(ink)); }
        }
        if (!zorro()) {
            final var heading = (TextView) findViewById(R.id.cleaning_actions_label);
            final int total = kept + dropped;
            if (heading != null) heading.setText(R.string.design_parameters);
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
        // This is a disclosure of the source occurrences, independent of edited output admission.
        detailsVisible = !detailsVisible;
        if (detailsVisible) createDetailLayout();
        syncRowsCard();
        renderDetailDisclosure();
    }

    /** Bind a command to its standard action and optional round action. */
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
            if (!hasOutputForAction(true)) return;
            crypto.crab.app.purl.utils.LinkCopy.copy(this, resultUrl);
        });
        bindCommand(R.id.action_save, R.id.action_save_round, view -> {
            session.closeField();
            if (!hasOutputForAction() || !canSaveOutput()) return;
            startActivity(new Intent(this, crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity.class)
                    .putExtra(crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity.EDIT_URL_DETAIL, resultUrl));
        });
        findViewById(R.id.action_detail).setOnClickListener(v->{
            session.closeField();
            showDetail();
        });
        bindCommand(R.id.action_preview, R.id.action_preview_round, v -> openExplicitViewer(false));
        findViewById(R.id.clean_open_tor).setOnClickListener(v -> openExplicitViewer(true));
        findViewById(R.id.clean_open_nym).setOnClickListener(v -> openNym());
        findViewById(R.id.action_open_link).setOnClickListener(view -> {
            session.closeField();
            dispatchBrowser();
        });
        bindCommand(R.id.action_share, R.id.action_share_round, v->{
            session.closeField();
            if (!hasOutputForAction(true)) return;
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
        if (rule != null) rule.setVisibility(GONE);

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
            updateParameterControl(view, actionView, parameter, occurrence);
            updateExplanation(view, occurrence - 1);
            refreshCounts();
            renderOriginal();
            updateRoute();
            renderStates();
            undoAction.setEnabled(session.canUndo());
            if (session.takeInterruption()) {
                setNotice(historyNotice, R.id.cleaning_history_box, true);
                Toast.makeText(context, R.string.cleaning_undo_interrupted, Toast.LENGTH_LONG).show();
            }
            rendering = false;
        });
        final View explanation = view.findViewById(R.id.cleaning_parameter_explanation);
        explanation.setOnClickListener(button -> {
            if (currentRow(view, index, generation)) showExplanation(view, actionView, index);
        });
        final String explainName = getString(R.string.cleaning_explain_parameter, occurrence, urlWithParams.parameters.size(),
                getString(parameter.inFragment ? R.string.cleaning_fragment : R.string.cleaning_query), parameterName(parameter));
        // Keep the reason as the node description and label the same click that opens its sheet.
        ViewCompat.replaceAccessibilityAction(explanation, AccessibilityActionCompat.ACTION_CLICK, explainName, null);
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
        final View rowTarget = view.findViewById(R.id.cleaning_parameter_row);
        if (rowTarget != null) rowTarget.setFocusable(false);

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
        // State, exact occurrence and applied reason each appear once. The site
        // section below describes bundled defaults, not the user's override.
        sheet.findViewById(R.id.explain_why_label).setVisibility(GONE);
        ((TextView) sheet.findViewById(R.id.explain_why)).setText(reasonText(occurrence));
        final var title = (TextView) sheet.findViewById(R.id.explain_title);
        if (title != null) title.setVisibility(GONE);
        pair.setAccessibilityHeading(true);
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

    /** Bundled defaults for this actual host; the occurrence's manual choice is explained separately above. */
    private String keepsText(final CleaningSession.State state) {
        final String host = hostOf(state.base);
        final String where = host == null ? getString(R.string.design_explain_this_link) : host;
        final var rule = crypto.crab.app.purl.enums.FastCleanEnum.forUrl(state.base);
        if (rule == null) return getString(R.string.design_explain_keeps_none, where);
        final var keys = new java.util.ArrayList<String>();
        if (state.legacyDefaults) {
            for (final var row : state.occurrences) {
                if (rule.keptParameter.equals(row.key)) {
                    keys.add(row.key);
                    break;
                }
            }
        } else {
            for (final var parameter : crypto.crab.app.purl.utils.ParseURLUtils.parseURLWithParams(
                    CleaningAddress.core(state.source)).parameters) {
                if (parameter.shouldBeAdded) keys.add(parameter.key);
            }
        }
        return keys.isEmpty() ? getString(R.string.clean_no_defaults, where)
                : getString(R.string.design_explain_keeps_rule, where, getString(CleaningRuleNames.of(rule)),
                        String.join(", ", keys));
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
        explanation.setText(switch (occurrence.reason) {
            case MANUAL_KEEP, MANUAL_DROP -> R.string.clean_reason_manual;
            case RULE_KEEP, RULE_LATER -> R.string.clean_reason_rule;
            default -> R.string.clean_reason_default;
        });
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
        final int ink = crypto.crab.app.purl.utils.AppearanceResources.color(this,
                kept ? R.attr.purlCleanKeptText : R.attr.purlCleanDroppedText);
        state.setTextColor(ink);
        state.setBackgroundTintList(null);
        state.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
        final View card = row.findViewById(R.id.cleaning_parameter_row);
        card.setBackgroundResource(zorro ? (kept ? R.drawable.e_clean_kept : R.drawable.e_clean_dropped)
                : (kept ? R.drawable.b_clean_kept : R.drawable.b_clean_dropped));
        final var location = getString(parameter.inFragment ? R.string.cleaning_fragment : R.string.cleaning_query);
        action.setContentDescription(getString(kept ? R.string.cleaning_drop_parameter
                        : R.string.cleaning_keep_parameter,
                occurrence, urlWithParams.parameters.size(), location, parameterName(parameter)));
        ViewCompat.setStateDescription(action, getString(kept
                ? R.string.cleaning_kept : R.string.cleaning_dropped));
    }

    // -------------------------------------Preview--------------------------------------------
    private void openExplicitViewer(final boolean tor) {
        session.closeField();
        nymOpen.dismiss();
        if (!hasOutputForAction() || !openingPresentation().supported()) return;
        if (isSafeContext(this)) startActivity(RequestUtils.viewerIntent(this, resultUrl, tor));
    }

    private void openNym() {
        session.closeField();
        final String target = resultUrl;
        if (!openingPresentation().supported() || isFinishing() || !isSafeContext(this) || !NymDestinationPolicy.permitsExplicitVisit(target)) return;
        nymOpen.open(target, zorro(), () -> target.equals(resultUrl) && !isFinishing() && isSafeContext(this));
    }

    /** Browser discovery is explicit and local; the shared dispatcher retains special-route gates. */
    private void dispatchBrowser() {
        nymOpen.dismiss();
        if (!hasOutputForAction() || !openingPresentation().supported()) return;
        if (isSafeContext(context)) RequestUtils.websiteVisitRequest(
                this, resultUrl, false);
    }

    // -------------------------------------Share---------------------------------------------
    private void share() {
        Intent sendIntent = new Intent();
        sendIntent.setAction(Intent.ACTION_SEND);
        sendIntent.putExtra(Intent.EXTRA_TEXT, resultUrl);
        sendIntent.setType("text/plain");

        Intent shareIntent = Intent.createChooser(sendIntent, null);
        captureSelections();
        context.startActivity(shareIntent);
    }


    @Override
    protected void onSaveInstanceState(final Bundle state) {
        captureSelections();
        // Saving a background draft does not end a field step. Actual recreation
        // closes it in onRetainCustomNonConfigurationInstance below.
        final var draft = session.state();
        CleaningDraftState.write(state, draft, draft.source.equals(editor.message()));
        state.putBoolean("cleaning.details", detailsVisible);
        state.putBoolean("cleaning.originalOpen", originalOpen);
        state.putBoolean("cleaning.originalEditing", originalEditing);
        state.putBoolean(ENTRY_MODE, entryMode);
        state.putBoolean(CLEARED_STATE, cleared);
        super.onSaveInstanceState(state);
    }

    private static CleaningSession.State readDraft(final Bundle state) {
        return CleaningDraftState.read(state);
    }

    @Override
    protected void onRestoreInstanceState(final Bundle state) {
        // A legacy framework snapshot may also carry field text. The session remains authoritative.
        rendering = true;
        super.onRestoreInstanceState(state);
        rendering = false;
        renderState(true);
    }

    @Override
    public Object onRetainCustomNonConfigurationInstance() {
        session.closeField();
        return editor;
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
        if (refreshLanguage()) return;
        updateRoute();
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }
}
