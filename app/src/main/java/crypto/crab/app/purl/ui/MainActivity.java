package crypto.crab.app.purl.ui;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.addressbook.AddressBookActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.ui.web.PrivateLibraryActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/**
 * Home screen activity with the main menu.
 */
public class MainActivity extends crypto.crab.app.purl.ui.AppearanceActivity {

    private static final String FINISHED_PREFS = "purl_home_clear_state";
    private static final String FINISHED_KEY = "finished_tokens";
    private static final int MAX_FINISHED_TOKENS = 16;
    private static final Object TOKEN_LOCK = new Object();
    private static java.util.ArrayDeque<String> finishedTokensCache;

    private HomeRoutePicker homeRoutes;
    private UrlDraftEditText field;
    private String clearToken;
    private final androidx.activity.result.ActivityResultLauncher<Intent> cleanLauncher =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
                    this::onCleanResult);

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);

        setContentView(R.layout.main_activity);
        clearToken = savedInstanceState != null ? savedInstanceState.getString(HOME_CLEAR_TOKEN) : null;
        if (clearToken == null) clearToken = java.util.UUID.randomUUID().toString();
        click(R.id.guide, v -> startActivity(new Intent(this, UserGuideActivity.class)));
        click(R.id.action_info, v -> startActivity(new Intent(this, UserGuideActivity.class)));

        click(R.id.manual, v -> openEditor());
        field = findViewById(R.id.home_field);
        if (field != null) {
            // Bound the visible editor, never its exact native value or selection. Longer links scroll inside the field.
            field.setMaxLines(5);
            field.setVerticalScrollBarEnabled(true);
            field.restoreDraft(savedInstanceState, "home.url");
            field.setOnEditorActionListener((view, action, event) -> {
                if (action != android.view.inputmethod.EditorInfo.IME_ACTION_GO) return false;
                openEditor();
                return true;
            });
            // The multiline input type can expose Enter even while scrolling horizontally. Treat it as Go.
            field.setOnKeyListener((view, keyCode, event) -> {
                if (keyCode != android.view.KeyEvent.KEYCODE_ENTER && keyCode != android.view.KeyEvent.KEYCODE_NUMPAD_ENTER) return false;
                if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) openEditor();
                return true;
            });
            final com.google.android.material.textfield.TextInputLayout fieldBox = findViewById(R.id.home_route_field_box);
            if (fieldBox != null) {
                fieldBox.setEndIconMode(com.google.android.material.textfield.TextInputLayout.END_ICON_CUSTOM);
                fieldBox.setEndIconDrawable(isZorro(this) ? R.drawable.e_ic_close : R.drawable.b_ic_close);
                fieldBox.setEndIconTintList(android.content.res.ColorStateList.valueOf(
                        getColor(isZorro(this) ? R.color.e_ink : R.color.b_on_surface_variant)));
                fieldBox.setEndIconContentDescription(R.string.home_clear_link);
                fieldBox.setEndIconVisible(field.length() > 0);
                fieldBox.setEndIconOnClickListener(v -> field.setText(""));
                field.addTextChangedListener(new android.text.TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
                    @Override public void afterTextChanged(android.text.Editable s) {
                        fieldBox.setEndIconVisible(s != null && s.length() > 0);
                    }
                });
            }
        }
        final var clipboardNote = (android.widget.TextView) findViewById(R.id.home_clip_note);
        if (clipboardNote != null) clipboardNote.setText(getString(R.string.home_clip_summary, getString(R.string.paste_clip)));
        stackPanesWhenTheirWordsDoNotFit();
        compactTipRowsWhenTheirWordsDoNotFit();
        // Clear's Hide only folds the tip card for this screen visit; nothing is persisted or sent.
        click(R.id.tips_hide, v -> setTipsHidden(findViewById(R.id.tips_card).getVisibility() == android.view.View.VISIBLE));
        if (savedInstanceState != null && savedInstanceState.getBoolean(TIPS_HIDDEN) && findViewById(R.id.tips_card) != null)
            setTipsHidden(true);

        click(R.id.home_settings, view -> startActivity(new Intent(this, SettingsActivity.class)));
        homeRoutes = new HomeRoutePicker(this, field);
        click(R.id.home_visit, view -> homeRoutes.open());
        click(R.id.home_tools, view -> showTools());
        click(R.id.home_paste, view -> paste());
        click(R.id.address, v->{
            final var intent = new Intent(this, AddressBookActivity.class);
            startActivity(intent);
        });

        click(R.id.archive, v->{
            final var intent = new Intent(this, WebActivity.class);
            startActivity(intent);
        });
        click(R.id.live_receive, v -> showMenu(true));
        click(R.id.home_overflow, v -> showOverflow());
        click(R.id.private_library, v->startActivity(libraryIntent()));

        click(R.id.settings, v->{
            final var intent = new Intent(this, SettingsActivity.class);
            startActivity(intent);
        });

        click(R.id.about, v->{
            final var intent = new Intent(this, AboutActivity.class);
            startActivity(intent);
        });

        click(R.id.exit, v->{
            finish();
        });

    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && clearToken != null) recordFinishedToken(getApplicationContext(), clearToken);
        super.onDestroy();
    }

    private static java.util.ArrayDeque<String> loadFinishedTokensLocked(final Context appContext) {
        if (finishedTokensCache != null) return finishedTokensCache;
        final var loaded = new java.util.ArrayDeque<String>(MAX_FINISHED_TOKENS);
        final String saved = appContext.getSharedPreferences(FINISHED_PREFS, MODE_PRIVATE)
                .getString(FINISHED_KEY, "");
        if (saved != null && !saved.isEmpty()) {
            for (final String part : saved.split(",")) {
                if (!part.isEmpty() && !loaded.contains(part)) {
                    while (loaded.size() >= MAX_FINISHED_TOKENS) loaded.removeFirst();
                    loaded.addLast(part);
                }
            }
        }
        finishedTokensCache = loaded;
        return loaded;
    }

    private static void recordFinishedToken(final Context appContext, final String token) {
        synchronized (TOKEN_LOCK) {
            final var tokens = loadFinishedTokensLocked(appContext);
            tokens.remove(token);
            while (tokens.size() >= MAX_FINISHED_TOKENS) tokens.removeFirst();
            tokens.addLast(token);
            appContext.getSharedPreferences(FINISHED_PREFS, MODE_PRIVATE)
                    .edit()
                    .putString(FINISHED_KEY, String.join(",", tokens))
                    .commit();
        }
    }

    static boolean isHomeOriginGone(final android.app.Activity activity, @Nullable final String token) {
        if (token == null || activity.isTaskRoot()) return true;
        synchronized (TOKEN_LOCK) {
            return loadFinishedTokensLocked(activity.getApplicationContext()).contains(token);
        }
    }

    static boolean isForemostHome(final AppearanceActivity from, @Nullable final String token) {
        if (token == null) return false;
        final AppearanceActivity latest = from.foremostWindow(MainActivity.class);
        return latest instanceof MainActivity home && token.equals(home.clearToken);
    }

    static void resetFinishedTokensCacheForTest() {
        synchronized (TOKEN_LOCK) {
            finishedTokensCache = null;
        }
    }

    private void onCleanResult(final androidx.activity.result.ActivityResult result) {
        if (result.getResultCode() != RESULT_OK || result.getData() == null || clearToken == null) return;
        final Intent data = result.getData();
        final String token = data.getStringExtra(HOME_CLEAR_TOKEN);
        final String expected = data.getStringExtra(CLEAR_DRAFT);
        if (!clearToken.equals(token) || expected == null) return;
        if (field != null && expected.equals(field.getText().toString())) {
            field.setText("");
            field.showRefusal(0);
        }
    }

    private static final String TIPS_HIDDEN = "home.tipsHidden";
    private android.app.Dialog choice;

    private Intent libraryIntent() {
        // The Clean tab can leave Library stopped below Home in this task.
        return new Intent(this, PrivateLibraryActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
    }

    private void openTransfer(String direction) {
        startActivity(libraryIntent().putExtra(direction, true));
    }

    /** Both Home menu controls expose the same original destinations, through distinct skin layouts. */
    private void showTools() { showMenu(false); }

    private void showMenu(boolean transfer) {
        if (!crypto.crab.app.purl.utils.ViewUtils.isSafeContext(this)) return;
        dismissChoice();
        final var dialog = new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        final var sheet = getLayoutInflater().inflate(isZorro(this) ? R.layout.ux_home_zorro_tools : R.layout.ux_home_clear_tools, null);
        final int title = transfer ? R.string.ux_home_transfer : R.string.ux_home_tools;
        if (transfer) {
            sheet.<android.widget.TextView>findViewById(R.id.home_tools_title).setText(title);
            crypto.crab.app.purl.ui.web.TransferChoices.bind(sheet.findViewById(R.id.home_tools_rows));
        }
        dialog.setContentView(sheet);
        androidx.core.view.ViewCompat.setAccessibilityPaneTitle(sheet, getString(title));
        final int[] ids = transfer ? new int[]{R.id.library_send_kept, R.id.live_receive}
                : new int[]{R.id.address, R.id.archive, R.id.private_library, R.id.live_receive, R.id.guide, R.id.about, R.id.exit};
        final Runnable[] actions = transfer ? new Runnable[]{
                () -> openTransfer(PrivateLibraryActivity.SEND_LIVE),
                () -> openTransfer(PrivateLibraryActivity.RECEIVE_LIVE)} : new Runnable[]{
                () -> startActivity(new Intent(this, AddressBookActivity.class)),
                () -> startActivity(new Intent(this, WebActivity.class)),
                () -> startActivity(libraryIntent()),
                () -> showMenu(true),
                () -> startActivity(new Intent(this, UserGuideActivity.class)),
                () -> startActivity(new Intent(this, AboutActivity.class)),
                this::finish};
        for (int i = 0; i < ids.length; i++) {
            final int index = i;
            final var row = sheet.findViewById(ids[i]);
            row.setTag(CHOICE_ROW);
            androidx.core.view.ViewCompat.setAccessibilityDelegate(row, new androidx.core.view.AccessibilityDelegateCompat() {
                @Override public void onInitializeAccessibilityNodeInfo(android.view.View host,
                        androidx.core.view.accessibility.AccessibilityNodeInfoCompat info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName(android.widget.Button.class.getName());
                }
            });
            row.setOnClickListener(view -> {
                if (choice != dialog || !dialog.isShowing() || !crypto.crab.app.purl.utils.ViewUtils.isSafeContext(this)) return;
                dialog.dismiss();
                actions[index].run();
            });
        }
        sheet.findViewById(R.id.home_tools_close).setOnClickListener(view -> dialog.dismiss());
        dialog.setOnShowListener(ignored -> {
            final var frame = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (frame != null) {
                frame.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                final var behavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(frame);
                behavior.setMaxWidth(Math.round(640 * getResources().getDisplayMetrics().density));
                behavior.setMaxHeight(Math.round(getResources().getDisplayMetrics().heightPixels * 0.9f));
                behavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
            }
        });
        choice = dialog;
        dialog.setOnDismissListener(ignored -> {
            if (choice != dialog) return;
            choice = null;
            final var anchor = findViewById(isZorro(this) ? R.id.home_tools : R.id.home_overflow);
            if (anchor != null && anchor.isAttachedToWindow()) anchor.requestFocus();
        });
        ScreenCapturePolicy.showDialog(dialog, this);
    }

    /** Clear's overflow and Zorro's labelled Menu differ only in their entry affordance and skin. */
    private void showOverflow() { showTools(); }

    static final String CHOICE_ROW = "home.choice.row";

    private void dismissChoice() {
        final var prior = choice;
        choice = null;
        if (prior != null) prior.dismiss();
    }

    @Override
    protected void onStop() {
        dismissChoice();
        super.onStop();
    }

    /** Explicit Paste only: the clipboard is not read by create/resume/restore. Nothing usable leaves the current text alone. */
    private void paste() {
        field.pasteFromClipboard(false, true);
    }

    private void setTipsHidden(final boolean hide) {
        findViewById(R.id.tips_card).setVisibility(hide ? android.view.View.GONE : android.view.View.VISIBLE);
        final var toggle = (android.widget.TextView) findViewById(R.id.tips_hide);
        toggle.setText(hide ? R.string.action_show : R.string.action_hide);
        toggle.setContentDescription(getString(hide ? R.string.cd_show_tips : R.string.cd_hide_tips));
    }

    @Override
    protected void onSaveInstanceState(final Bundle state) {
        final var card = findViewById(R.id.tips_card);
        if (card != null) state.putBoolean(TIPS_HIDDEN, card.getVisibility() == android.view.View.GONE);
        homeRoutes.save(state);
        field.saveDraft(state, "home.url");
        state.putString(HOME_CLEAR_TOKEN, clearToken);
        super.onSaveInstanceState(state);
    }

    private void openEditor() {
        final var typed = field.getText().toString();
        if (CleaningInput.blank(typed)) {
            field.showRefusal(R.string.design_entry_error_empty);
            return;
        }
        if (typed.length() > HomeDraftLimit.MAX_UNITS) { // not reachable through the field's filter; a defensive refusal, never a truncation
            field.showRefusal(R.string.home_too_long);
            return;
        }
        final var intent = new Intent(this, PurlActivity.class)
                .putExtra(crypto.crab.app.purl.utils.ViewUtils.URL_TYPED_ENTRY, typed)
                .putExtra(HOME_CLEAR_TOKEN, clearToken);
        enterDraft(intent, PurlActivity.class, crypto.crab.app.purl.utils.ViewUtils.URL_TYPED_ENTRY,
                SharedPreferencesUtils.isAppUseTor(this) ? R.id.visit_route_tor : R.id.visit_route_direct,
                cleanLauncher);
    }

    /** Per live Home, including configuration changes. No identity survives process loss. */
    public static final class HomeEntry extends androidx.lifecycle.ViewModel {
        private final String id = java.util.UUID.randomUUID().toString();
    }

    static final String HOME_ENTRY = "home.entry";
    static final String HOME_CLEAR_TOKEN = "home.clearToken";
    static final String CLEAR_DRAFT = "home.clearDraft";
    private static final String HOME_ROUTE = "home.route";

    void enterDraft(Intent intent, Class<? extends AppearanceActivity> target, String inputKey, int route) {
        enterDraft(intent, target, inputKey, route, null);
    }

    private void enterDraft(Intent intent, Class<? extends AppearanceActivity> target, String inputKey, int route,
                            @Nullable androidx.activity.result.ActivityResultLauncher<Intent> launcher) {
        final String entry = new androidx.lifecycle.ViewModelProvider(this).get(HomeEntry.class).id;
        final Intent previous = foremostDraft(target);
        intent.putExtra(HOME_ENTRY, entry).putExtra(HOME_ROUTE, route);
        final boolean reorder = previous != null && entry.equals(previous.getStringExtra(HOME_ENTRY))
                && route == previous.getIntExtra(HOME_ROUTE, 0)
                && intent.getStringExtra(inputKey).equals(previous.getStringExtra(inputKey));
        if (reorder) {
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            startActivity(intent);
        } else if (launcher != null) {
            launcher.launch(intent);
        } else {
            startActivity(intent);
        }
    }

    private boolean panesStacked;

    /**
     * Wide Home shows the clean pane and the ways (Zorro: tools) pane side by side. On a small landscape window at large text, the widened navigation rail
     * leaves each pane too narrow for its own words (a heading, a tip title or a button label would break inside itself). The decision is made on the real
     * laid-out text, never on assumed sizes: once any word of a shown text is wider than its own text column, the second pane moves under the first
     * (Clear: inside the one scroller, as on a phone; Zorro: the row becomes one column), keeping the same views and ids. Windows where every word fits keep the pair; a pane folded away is re-judged when it returns.
     */
    private void stackPanesWhenTheirWordsDoNotFit() {
        final var row = findViewById(R.id.home_pane_row);
        if (row == null) return;
        row.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (panesStacked || right - left <= 0 || everyWordFits(view)) return;
            panesStacked = true;
            view.post(this::stackPanes);
        });
    }

    private boolean tipRowsCompact;

    /**
     * Clear's tip rows (Share, Select-and-cut, Select-and-edit, Receive) put a 40dp icon column beside the text, and Receive also a chevron after it. At large text on
     * a 320dp phone that leaves the text a column of about 150dp, narrower than an ordinary word ("Открывается"), which would break inside itself. The decision is
     * made on the real laid-out text of the card, never on assumed sizes: once any word is wider than its own text box, every tip row stacks its icon above its text
     * (Receive's chevron sits at the end of the icon line). The same views, ids, icon, text, typography, chevron and click owner are kept and all copy is shown; rows
     * whose words fit keep the original beside-the-text arrangement. A pane that is about to stack is judged afterwards, with the wider column it will get, and tips
     * that are folded away are judged when they return.
     */
    private void compactTipRowsWhenTheirWordsDoNotFit() {
        final var card = findViewById(R.id.tips_card);
        if (card == null) return;
        card.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (tipRowsCompact || right - left <= 0 || everyWordFits(view)) return;
            final var paneRow = findViewById(R.id.home_pane_row);
            if (paneRow != null && !panesStacked && !everyWordFits(paneRow)) return; // the panes stack first and give the rows a wider column
            tipRowsCompact = true;
            view.post(this::compactTipRows);
        });
    }

    private void compactTipRows() {
        final var column = (android.view.ViewGroup) ((android.view.ViewGroup) findViewById(R.id.tips_card)).getChildAt(0);
        final float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < column.getChildCount(); i++) {
            final var child = column.getChildAt(i);
            if (child instanceof android.widget.LinearLayout row && row.getOrientation() == android.widget.LinearLayout.HORIZONTAL && row.getChildCount() >= 2) {
                final var icon = row.getChildAt(0);
                final var text = row.getChildAt(1);
                final var chevron = row.getChildCount() > 2 ? row.getChildAt(2) : null;
                row.setOrientation(android.widget.LinearLayout.VERTICAL);
                row.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
                final var textParams = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                text.setLayoutParams(textParams);
                final var iconParams = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                if (chevron == null) {
                    iconParams.bottomMargin = Math.round(8 * density);
                    icon.setLayoutParams(iconParams);
                    continue;
                }
                // the icon line: icon at the start, chevron at the end
                row.removeView(icon);
                row.removeView(chevron);
                final var head = new android.widget.LinearLayout(row.getContext());
                head.setOrientation(android.widget.LinearLayout.HORIZONTAL);
                head.setGravity(android.view.Gravity.CENTER_VERTICAL);
                head.addView(icon, iconParams);
                head.addView(new android.view.View(row.getContext()), new android.widget.LinearLayout.LayoutParams(0, 0, 1f));
                head.addView(chevron, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
                final var headParams = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                headParams.bottomMargin = Math.round(8 * density);
                row.addView(head, 0, headParams);
            } else if (!(child instanceof android.view.ViewGroup) && child.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams divider) {
                divider.setMarginStart(0); // the divider no longer starts at a text column that sits beside an icon
                child.setLayoutParams(divider);
            }
        }
    }

    /** Whether every word of the shown texts under {@code view} fits its own text box. */
    private boolean everyWordFits(final android.view.View view) {
        if (view.getVisibility() != android.view.View.VISIBLE) return true;
        if (view instanceof android.widget.TextView text && !(text instanceof android.widget.EditText) && text.getLayout() != null && text.getWidth() > 0) {
            final var layout = text.getLayout();
            for (final var word : layout.getText().toString().split("\\s+"))
                if (text.getPaint().measureText(word) > layout.getWidth()) return false;
        }
        if (view instanceof android.view.ViewGroup group)
            for (int i = 0; i < group.getChildCount(); i++) if (!everyWordFits(group.getChildAt(i))) return false;
        return true;
    }

    private void stackPanes() {
        if (findViewById(R.id.home_pane_ways_column) == null) { // Zorro: the same two panes in one row become one column
            if (findViewById(R.id.home_pane_row) instanceof android.widget.LinearLayout row) {
                row.setOrientation(android.widget.LinearLayout.VERTICAL);
                for (int i = 0; i < row.getChildCount(); i++) {
                    final var params = (android.widget.LinearLayout.LayoutParams) row.getChildAt(i).getLayoutParams();
                    params.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
                    params.weight = 0;
                    params.setMarginEnd(0);
                    row.getChildAt(i).setLayoutParams(params);
                }
            }
            return;
        }
        final var clean = (android.view.ViewGroup) findViewById(R.id.home_pane_clean_column);
        final var ways = (android.view.ViewGroup) findViewById(R.id.home_pane_ways_column);
        final var waysScroller = findViewById(R.id.home_pane_ways);
        if (clean == null || ways == null || waysScroller == null) return;
        final var focused = ways.findFocus();
        ((android.view.ViewGroup) ways.getParent()).removeView(ways);
        clean.setPadding(clean.getPaddingLeft(), clean.getPaddingTop(), clean.getPaddingRight(), 0); // the moved column brings its own bottom padding
        clean.addView(ways, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        waysScroller.setVisibility(android.view.View.GONE);
        findViewById(R.id.home_pane_gap).setVisibility(android.view.View.GONE);
        if (focused != null) focused.requestFocus();
    }

    private void click(int id, android.view.View.OnClickListener action) {
        // Clear and Zorro compose different screens; a control the active skin does not place is absent.
        final var view = findViewById(id);
        if (view != null) view.setOnClickListener(action);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!refreshLanguage()) homeRoutes.resume();
    }

    @Override protected void onBrowsingChange(Preference key) {
        if (key == Preference.TOR) homeRoutes.resume();
    }

    @Override protected void onPostCreate(Bundle state) {
        super.onPostCreate(state);
        homeRoutes.restore(state);
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }
}
