package crypto.crab.app.purl.ui;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.appcompat.widget.SwitchCompat;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.AndroidI2pNamingSession;
import crypto.crab.app.purl.i2p.I2pNamingSession;
import crypto.crab.app.purl.nym.NymMixnetSettingsActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/**
 * Setting activity to set pURL app preferences
 */
public class SettingsActivity extends crypto.crab.app.purl.ui.AppearanceActivity implements ScreenCapturePolicy.SettingsOwner {

    private Context context;
    private View czech;
    private View english;
    private View spanish;
    private View russian;
    private SwitchCompat torSwitch;
    private SwitchCompat jsSwitch;
    private SwitchCompat safeBrowsingSwitch;
    private SwitchCompat screenCaptureSwitch;
    private TextView screenCaptureStatus;
    private boolean renderingScreenCapture;


    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);
        this.context = this;

        setContentView(R.layout.settings_activity);

        initAppearance();
        // The help names the two skin buttons with their exact current labels, so the sentence and the buttons cannot disagree.
        if (findViewById(R.id.appearance_skin_help_text) instanceof TextView help)
            help.setText(getString(R.string.appearance_skin_help, getString(R.string.appearance_clear), getString(R.string.appearance_zorro)));
        dropIconTilesAtLargeText();
        widenRailForLargeText();
        hyphenateAtLargeText();
        alignWideSectionHeadings();
        composeFullDescriptions();

        findViewById(R.id.back_arrow).setOnClickListener(v->{
            getOnBackPressedDispatcher().onBackPressed();
        });
        findViewById(R.id.guide).setOnClickListener(v -> startActivity(new Intent(this, UserGuideActivity.class)));
        findViewById(R.id.about).setOnClickListener(v -> startActivity(new Intent(this, AboutActivity.class)));
        // Exit keeps its old meaning: close this task's screens. Nothing is replayed.
        findViewById(R.id.exit).setOnClickListener(v -> finishAffinity());

        findViewById(R.id.sharing_servers_open).setOnClickListener(view -> startActivity(new Intent(this, SharingServersActivity.class)));
        findViewById(R.id.i2p_names_open).setOnClickListener(view -> startActivity(new Intent(this, I2pNamesActivity.class)));
        findViewById(R.id.nym_settings_open).setOnClickListener(view -> startActivity(new Intent(this, NymMixnetSettingsActivity.class)));

        czech = findViewById(R.id.czech);
        czech.setOnClickListener(v -> {
            SharedPreferencesUtils.setAppLanguage(context, "cs");
            setActiveLanguage(czech);
            changeLanguage("cs");
        });
        english = findViewById(R.id.english);
        english.setOnClickListener(v -> {
            SharedPreferencesUtils.setAppLanguage(context, "en");
            setActiveLanguage(english);
            changeLanguage("en");
        });
        spanish = findViewById(R.id.spanish);
        spanish.setOnClickListener(v -> {
            SharedPreferencesUtils.setAppLanguage(context, "es");
            setActiveLanguage(spanish);
            changeLanguage("es");
        });
        russian = findViewById(R.id.russian);
        russian.setOnClickListener(v -> {
            SharedPreferencesUtils.setAppLanguage(context, "ru");
            setActiveLanguage(russian);
            changeLanguage("ru");
        });
        for (final View row : new View[]{czech, english, spanish, russian}) bindLanguageRow(row);

        screenCaptureSwitch = findViewById(R.id.screen_capture_switch);
        screenCaptureStatus = findViewById(R.id.screen_capture_status);
        screenCaptureSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (renderingScreenCapture) return;
            ScreenCapturePolicy.requestChange(this, checked);
            renderScreenCaptureSetting();
        });
        renderScreenCaptureSetting();

        // Clear: a short explanation is shown; its text block is the Details control and swaps in the complete wording (full text plus every
        // short-line caveat). Zorro always draws that complete wording.
        bindDetails(savedInstanceState != null ? savedInstanceState.getBooleanArray(STATE_DETAILS) : null);

        torSwitch = findViewById(R.id.tor_switch);
        torSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            SharedPreferencesUtils.setAppUseTor(context, isChecked);
        });
        jsSwitch = findViewById(R.id.js_switch);
        jsSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            SharedPreferencesUtils.setAppUseJavascript(context, isChecked);
        });
        safeBrowsingSwitch = findViewById(R.id.safe_browsing_switch);
        safeBrowsingSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, isChecked);
        });
    }


    private static final String STATE_DETAILS = "settings.details";
    private static final int[][] DETAILS = { // text block (the Details control), short text, full text, "Details" label, setting title
        {R.id.tor_switch_text, R.id.tor_switch_short, R.id.tor_switch_full, R.id.tor_switch_more, R.string.settings_tor_title},
        {R.id.js_switch_text, R.id.js_switch_short, R.id.js_switch_full, R.id.js_switch_more, R.string.enable_javascript},
        {R.id.safe_browsing_switch_text, R.id.safe_browsing_switch_short, R.id.safe_browsing_switch_full, R.id.safe_browsing_switch_more, R.string.safe_browsing}};
    private final boolean[] detailsOpen = new boolean[DETAILS.length];

    /**
     * The complete wording of each setting, in both skins: the unchanged full description followed by the one statement the short line
     * adds. Both Tor and I2P viewers ask first (WebActivity.needsTorJavaScriptChoice), and the Safe Browsing lookup route is unverified
     * (P-049), so Details and Zorro never show less than the collapsed Clear line does.
     */
    private void composeFullDescriptions() {
        if (findViewById(R.id.js_switch_full) instanceof TextView js)
            js.setText(getString(R.string.enable_javascript_description) + " " + getString(R.string.settings_js_ask_first));
        if (findViewById(R.id.safe_browsing_switch_full) instanceof TextView safeBrowsing)
            safeBrowsing.setText(getString(R.string.safe_browsing_description) + " " + getString(R.string.settings_sb_route_unverified));
    }

    /** Clear only (Zorro has no Details control). Expansion is view state: kept through recreation, never a preference. */
    private void bindDetails(@Nullable final boolean[] restored) {
        for (int i = 0; i < DETAILS.length; i++) {
            final int index = i;
            final View toggle = findViewById(DETAILS[i][0]);
            if (toggle == null) continue;
            detailsOpen[i] = restored != null && restored.length == DETAILS.length && restored[i];
            toggle.setOnClickListener(v -> { detailsOpen[index] = !detailsOpen[index]; renderDetails(index); });
            // One compact disclosure in the existing text block: a button with an expanded/collapsed state. Its name is the block's own
            // text (title, short or full wording, and the visible Details label), so the label is part of the name.
            androidx.core.view.ViewCompat.setAccessibilityDelegate(toggle, new androidx.core.view.AccessibilityDelegateCompat() {
                @Override public void onInitializeAccessibilityNodeInfo(final View host, final androidx.core.view.accessibility.AccessibilityNodeInfoCompat info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName(android.widget.Button.class.getName());
                }
            });
            renderDetails(i);
        }
    }

    private void renderDetails(final int index) {
        final View toggle = findViewById(DETAILS[index][0]);
        final View shortText = findViewById(DETAILS[index][1]), full = findViewById(DETAILS[index][2]);
        final var label = (TextView) findViewById(DETAILS[index][3]);
        final boolean open = detailsOpen[index];
        full.setVisibility(open ? View.VISIBLE : View.GONE);
        shortText.setVisibility(open ? View.GONE : View.VISIBLE);
        label.setText(open ? R.string.settings_hide_details : R.string.settings_details);
        label.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, open ? R.drawable.b_ic_expand_less_s : R.drawable.b_ic_expand_more_s, 0);
        androidx.core.view.ViewCompat.setStateDescription(toggle, getString(open ? R.string.settings_state_expanded : R.string.settings_state_collapsed));
    }

    @Override protected void onSaveInstanceState(final Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBooleanArray(STATE_DETAILS, detailsOpen);
    }

    private I2pNamingSession.Watch namesWatch;
    // The session holds observers weakly: this strong reference keeps the display refresh alive while the screen is started.
    private final Runnable namesChanged = () -> runOnUiThread(this::renderNamesSummary);

    /** The existing process naming owner; package-private so excluded host tests can supply a controlled owner. Display observation only. */
    I2pNamingSession namingSession() { return AndroidI2pNamingSession.get(this); }

    @Override protected void onStart() {
        super.onStart();
        APPEARANCE_OWNERS.add(this);
        if (skinChoices != null) renderAppearance();
        namesWatch = namingSession().observe(namesChanged);
        renderNamesSummary();
    }

    @Override protected void onStop() {
        APPEARANCE_OWNERS.remove(this);
        if (namesWatch != null) { namesWatch.close(); namesWatch = null; }
        super.onStop();
    }

    /**
     * "N names, stored on this phone" only while the naming owner reports the last accepted list it observed (no I/O, no Editor, no
     * admission effect). Unknown (cold process, edit in flight, error, never initialized) keeps the neutral summary and is never shown as 0.
     */
    private void renderNamesSummary() {
        final var summary = (TextView) findViewById(R.id.i2p_names_summary);
        if (summary == null || !isSafeContext(this)) return;
        final int count = namingSession().observedAcceptedCount();
        summary.setText(count < 0 ? getString(R.string.settings_names_summary)
                : getResources().getQuantityString(R.plurals.settings_names_count, count, count));
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (isSafeContext(this)) {
            final var localeCode = SharedPreferencesUtils.getAppLanguage(this);
            switch (localeCode) {
                case "cs":
                    setActiveLanguage(czech);
                    break;
                case "es":
                    setActiveLanguage(spanish);
                    break;
                case "ru":
                    setActiveLanguage(russian);
                    break;
                case "en":
                default:
                    setActiveLanguage(english);

            }

            torSwitch.setChecked(SharedPreferencesUtils.isAppUseTor(this));
            jsSwitch.setChecked(SharedPreferencesUtils.isAppUseJavascript(this));
            safeBrowsingSwitch.setChecked(SharedPreferencesUtils.isAppUseSafeBrowsing(this));
            renderScreenCaptureSetting();
            if (skinChoices != null) renderAppearance();
            renderSharingSummary();
            renderNamesSummary();
        }
    }

    private static final java.util.concurrent.ExecutorService SUMMARY_READER =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                final var worker = new Thread(r, "settings-summary"); worker.setDaemon(true); return worker;
            });
    /**
     * The Sharing servers row names the pair really saved (official or custom), read once per resume through the existing bounded
     * config owner and off the UI thread. An unreadable record keeps the neutral summary: nothing is claimed and nothing is replaced.
     */
    private void renderSharingSummary() {
        final var summary = (TextView) findViewById(R.id.sharing_servers_summary);
        if (summary == null) return;
        final var application = getApplicationContext();
        SUMMARY_READER.execute(() -> {
            int text;
            try {
                text = SharedPreferencesUtils.getSharingServerConfig(application).mode() == crypto.crab.app.purl.utils.SharingServerConfig.Mode.OFFICIAL
                        ? R.string.sharing_official : R.string.sharing_custom;
            } catch (java.io.IOException | RuntimeException unreadable) { text = R.string.settings_sharing_summary; }
            final int shown = text;
            runOnUiThread(() -> { if (isSafeContext(this)) summary.setText(shown); });
        });
    }

    @Override
    public void renderScreenCaptureSetting() {
        if (screenCaptureSwitch == null || !isSafeContext(this)) return;
        renderingScreenCapture = true;
        try {
            screenCaptureSwitch.setChecked(SharedPreferencesUtils.isAppProtectScreenContent(this));
            screenCaptureSwitch.setEnabled(!ScreenCapturePolicy.isPending());
        } finally { renderingScreenCapture = false; }
        final int message = ScreenCapturePolicy.isPending() ? R.string.screen_capture_saving
                : ScreenCapturePolicy.didSaveFail() ? R.string.screen_capture_save_failed
                : SharedPreferencesUtils.didScreenCaptureLoadFail(this) ? R.string.screen_capture_load_failed : 0;
        screenCaptureStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) screenCaptureStatus.setText(message);
    }

    private com.google.android.material.button.MaterialButtonToggleGroup skinChoices, modeChoices;
    private TextView appearanceStatus;
    private boolean renderingAppearance;
    // The write outlives its initiating window. Success/failure and pending controls belong
    // to that same process operation, including replacement Settings windows.
    private static boolean savingAppearance, appearanceSaveFailed;
    private static final java.util.Set<SettingsActivity> APPEARANCE_OWNERS =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static final java.util.concurrent.ExecutorService APPEARANCE_WRITER =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                final var worker = new Thread(r, "appearance-save"); worker.setDaemon(true); return worker;
            });
    private void initAppearance() {
        skinChoices = findViewById(R.id.appearance_skin);
        modeChoices = findViewById(R.id.appearance_mode);
        appearanceStatus = findViewById(R.id.appearance_status);
        // Durable preferences own the checked choices; old widget hierarchy state must not
        // become a new save command after an in-flight write succeeds during recreation.
        skinChoices.setSaveFromParentEnabled(false);
        modeChoices.setSaveFromParentEnabled(false);
        renderAppearance();
        for (var group : new com.google.android.material.button.MaterialButtonToggleGroup[]{skinChoices, modeChoices})
            group.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> stackWhenALabelDoesNotFit(group));
        // The group is still mid-update inside its own callback, so the request is queued: the save (and the re-render of the effective
        // choice it starts) never re-enters the group's checked bookkeeping.
        skinChoices.addOnButtonCheckedListener((group, id, checked) -> {
            if (checked && !renderingAppearance && !savingAppearance) group.post(() -> {
                if (savingAppearance || isDestroyed() || group.getCheckedButtonId() != id) return;
                saveAppearance(current -> current.select(id == R.id.skin_zorro ? crypto.crab.app.purl.utils.Appearance.Skin.ZORRO
                            : crypto.crab.app.purl.utils.Appearance.Skin.CLEAR));
            });
        });
        modeChoices.addOnButtonCheckedListener((group, id, checked) -> {
            if (checked && !renderingAppearance && !savingAppearance) group.post(() -> {
                if (savingAppearance || isDestroyed() || group.getCheckedButtonId() != id) return;
                final var target = SharedPreferencesUtils.getAppearance(this).skin();
                saveAppearance(current -> current.mode(target, id == R.id.mode_light
                        ? crypto.crab.app.purl.utils.Appearance.Mode.LIGHT : id == R.id.mode_dark
                        ? crypto.crab.app.purl.utils.Appearance.Mode.DARK : crypto.crab.app.purl.utils.Appearance.Mode.SYSTEM));
            });
        });
    }
    /**
     * Measured, not estimated: when any segment label of a laid-out row is cut or wrapped (cs/ru at large text on a narrow phone),
     * the same buttons, ids, checked state and listeners are stacked one per row so every label is whole. One-way, no replay.
     */
    private void stackWhenALabelDoesNotFit(final com.google.android.material.button.MaterialButtonToggleGroup group) {
        if (group.getWidth() == 0) return;
        boolean cut = false;
        for (int i = 0; i < group.getChildCount(); i++) {
            if (!(group.getChildAt(i) instanceof com.google.android.material.button.MaterialButton button) || button.getLayout() == null) continue;
            final var layout = button.getLayout();
            if (layout.getLineCount() > 1 && group.getOrientation() != android.widget.LinearLayout.VERTICAL) cut = true;
            for (int line = 0; line < layout.getLineCount(); line++) if (layout.getEllipsisCount(line) > 0) cut = true;
        }
        if (!cut) return;
        group.setOrientation(android.widget.LinearLayout.VERTICAL);
        for (int i = 0; i < group.getChildCount(); i++) {
            // One full-width row per choice; a label longer than the row wraps between words instead of being cut.
            if (group.getChildAt(i) instanceof com.google.android.material.button.MaterialButton button) button.setMaxLines(4);
            if (group.getChildAt(i).getLayoutParams() instanceof android.widget.LinearLayout.LayoutParams params) {
                params.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT; params.weight = 0;
                group.getChildAt(i).setLayoutParams(params);
            }
        }
        group.post(group::requestLayout);
    }
    @Override protected void onRestoreInstanceState(Bundle state) {
        renderingAppearance = true;
        try { super.onRestoreInstanceState(state); }
        finally { renderingAppearance = false; }
        renderAppearance();
    }

    private void renderAppearance() {
        final var value = SharedPreferencesUtils.getAppearance(this);
        renderingAppearance = true;
        showChoice(skinChoices, value.skin() == crypto.crab.app.purl.utils.Appearance.Skin.CLEAR ? R.id.skin_clear : R.id.skin_zorro);
        showChoice(modeChoices, switch(value.mode()) {
            case SYSTEM -> R.id.mode_system; case LIGHT -> R.id.mode_light; case DARK -> R.id.mode_dark;
        });
        for (var group : new com.google.android.material.button.MaterialButtonToggleGroup[]{skinChoices, modeChoices})
            for (int i = 0; i < group.getChildCount(); i++) group.getChildAt(i).setEnabled(!savingAppearance);
        renderingAppearance = false;
        appearanceStatus.setText(savingAppearance ? R.string.appearance_saving
                : appearanceSaveFailed ? R.string.appearance_failed : R.string.appearance_deferred);
    }
    /**
     * Shows the effective stored choice: exactly this button checked (group id and each button's own state, hence the accessibility
     * state too) and no other. If the group's bookkeeping and the buttons disagree, it is cleared and re-checked explicitly.
     */
    private void showChoice(final com.google.android.material.button.MaterialButtonToggleGroup group, final int id) {
        group.check(id);
        boolean agrees = group.getCheckedButtonId() == id;
        for (int i = 0; i < group.getChildCount(); i++)
            if (group.getChildAt(i) instanceof com.google.android.material.button.MaterialButton button && button.isChecked() != (button.getId() == id)) agrees = false;
        if (!agrees) { group.clearChecked(); group.check(id); }
    }

    private void saveAppearance(java.util.function.UnaryOperator<crypto.crab.app.purl.utils.Appearance> change) {
        if (savingAppearance) return;
        savingAppearance = true;
        appearanceSaveFailed = false;
        refreshAppearanceOwners();
        final var application = getApplicationContext();
        APPEARANCE_WRITER.execute(() -> {
            final boolean accepted = SharedPreferencesUtils.updateAppearance(application, change);
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                savingAppearance = false;
                appearanceSaveFailed = !accepted;
                AppearanceActivity.appearanceSaved();
                refreshAppearanceOwners();
            });
        });
    }

    private static void refreshAppearanceOwners() {
        for (var owner : new java.util.ArrayList<>(APPEARANCE_OWNERS))
            if (!owner.isDestroyed() && owner.skinChoices != null) owner.renderAppearance();
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }

    private void setActiveLanguage(final View activeView) {
        // Selected language is a radio plus a selected row, never colour alone.
        for (final View row : new View[]{czech, english, spanish, russian}) {
            final boolean active = row == activeView;
            row.setSelected(active);
            final var radio = (android.widget.CompoundButton) row.findViewWithTag("language_radio");
            if (radio != null) radio.setChecked(active);
            // The chosen language is also the medium-weight label (radio + outline + weight, never colour alone).
            if (row instanceof android.view.ViewGroup rowGroup) for (int i = 0; i < rowGroup.getChildCount(); i++)
                if (rowGroup.getChildAt(i) instanceof TextView label && !(label instanceof android.widget.CompoundButton))
                    label.setTypeface(active ? android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL) : android.graphics.Typeface.DEFAULT);
            row.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
        }
    }

    /**
     * A language row is one mutually exclusive choice, not a navigation destination: it is exposed as a single radio button named by
     * its visible label, checked while selected. The inner drawn radio is hidden from accessibility so the row is the only node.
     */
    private static void bindLanguageRow(final View row) {
        final var radio = (android.widget.CompoundButton) row.findViewWithTag("language_radio");
        CharSequence label = radio != null && radio.getText().length() > 0 ? radio.getText() : null;
        if (label == null && row instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount() && label == null; i++)
            if (group.getChildAt(i) instanceof TextView text && !(text instanceof android.widget.CompoundButton)) label = text.getText();
        if (radio != null) radio.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (label != null) row.setContentDescription(label);
        androidx.core.view.ViewCompat.setStateDescription(row, null);
        androidx.core.view.ViewCompat.setAccessibilityDelegate(row, new androidx.core.view.AccessibilityDelegateCompat() {
            @Override public void onInitializeAccessibilityNodeInfo(final View host, final androidx.core.view.accessibility.AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.RadioButton.class.getName());
                info.setCheckable(true);
                info.setChecked(host.isSelected());
            }
        });
    }

    private void changeLanguage(final String languageCode) {
        SharedPreferencesUtils.setAppLanguage(context, languageCode);
        updateBaseContextLocale(context);
        var intent = new Intent(this, SettingsActivity.class);
        intent.putExtra("reloadLocale", true);
        startActivity(intent);
        finish();
    }

    /**
     * Clear's large-text Settings (fontScale >= 1.5): the decorative 40dp leading icon tiles are dropped so each title and
     * description gets the full row beside its switch, and the 56dp indent that aligned details, dividers and language rows
     * with the tile text is removed with them. Appearance only: titles, descriptions, switches, Details links and all ids stay.
     */
    private void dropIconTilesAtLargeText() {
        if (getResources().getConfiguration().fontScale < 1.5f || isZorro(this)) return;
        dropIconTiles(findViewById(R.id.settings_root), Math.round(56 * getResources().getDisplayMetrics().density));
    }

    /**
     * Clear's wide rail is 96dp. At large text a destination label (Settings in medium weight, Сохранённое, Biblioteca) is wider than
     * its cell and would break inside the word, so the rail takes the width of its longest label; nothing else about it changes.
     */
    private void widenRailForLargeText() {
        if (isZorro(this) || getResources().getConfiguration().screenWidthDp < 600 || findViewById(R.id.nav_settings) == null) return;
        float longest = 0;
        for (final int id : new int[]{R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings})
            if (findViewById(id) instanceof TextView label) longest = Math.max(longest, label.getPaint().measureText(label.getText().toString()));
        final int need = Math.round(longest) + Math.round(16 * getResources().getDisplayMetrics().density) + 2;
        View rail = findViewById(R.id.nav_settings);
        for (int depth = 0; depth < 3 && rail.getParent() instanceof View parent; depth++) rail = parent; // button -> group -> scroll -> rail column
        if (rail.getLayoutParams() != null && rail.getLayoutParams().width < need) {
            rail.getLayoutParams().width = need;
            rail.requestLayout();
        }
    }

    /**
     * At large text on a narrow phone a single word (cs/ru "перенаправляется", "Использовать") can be wider than its column. Every
     * text of this screen then breaks at proper hyphenation points instead of a bare mid-word cut; wording and copied text unchanged.
     */
    private void hyphenateAtLargeText() {
        if (getResources().getConfiguration().fontScale < 1.3f) return;
        hyphenate(findViewById(R.id.settings_root));
    }

    /**
     * Clear's two wide columns start with a section heading each. When one heading wraps (ru at 200%) and the other does not, both reserve
     * the longer one's line count so the two card tops stay level. Appearance only; the headings, their text and their order are unchanged.
     */
    private void alignWideSectionHeadings() {
        if (!(findViewById(R.id.section_privacy) instanceof TextView left) || !(findViewById(R.id.section_appearance) instanceof TextView right)) return;
        left.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (left.getLayout() == null || right.getLayout() == null) return;
            final boolean side = findViewById(R.id.responsive_settings_columns) instanceof android.widget.LinearLayout columns && columns.getOrientation() == android.widget.LinearLayout.HORIZONTAL;
            final int lines = side ? Math.max(left.getLayout().getLineCount(), right.getLayout().getLineCount()) : 1;
            if (left.getMinLines() != lines || right.getMinLines() != lines) { left.setMinLines(lines); right.setMinLines(lines); }
        });
    }

    private static void hyphenate(final View view) {
        if (view instanceof TextView text && !(view instanceof android.widget.EditText)) {
            text.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_FULL);
            text.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
        }
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) hyphenate(group.getChildAt(i));
    }

    private static void dropIconTiles(View view, int indent) {
        if ("b_row_icon".equals(view.getTag())) { view.setVisibility(View.GONE); return; }
        if (view.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams margins && margins.getMarginStart() == indent) {
            margins.setMarginStart(0);
            view.setLayoutParams(margins);
        }
        if (view.getPaddingStart() == indent) view.setPaddingRelative(0, view.getPaddingTop(), view.getPaddingEnd(), view.getPaddingBottom());
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) dropIconTiles(group.getChildAt(i), indent);
    }
}
