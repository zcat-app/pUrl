package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.textfield.TextInputLayout;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.AddressTextView;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.SharingServerConfig;
import crypto.crab.app.purl.utils.SharingServerSaveGate;

/** Local configuration draft only: opening/editing/saving/restoring never starts a sharing operation. */
public final class SharingServersActivity extends crypto.crab.app.purl.ui.AppearanceActivity {
    private static final String DRAFT = "sharing_draft", CUSTOM = "sharing_custom", MAILBOX = "sharing_mailbox",
            HOST = "sharing_host", PORT = "sharing_port", SAVED_VIEW = "sharing_saved_view";
    private final ExecutorService files = Executors.newSingleThreadExecutor(runnable -> {
        final var thread = new Thread(runnable, "purl-sharing-settings"); thread.setDaemon(true); return thread;
    });
    // The two mode radios; this Activity owns their mutual exclusion (Clear nests Custom's fields in its card, so no RadioGroup can join them).
    private CompoundButton official, custom;
    private View officialCard, customCard;
    // The chosen mode has one owner. Reading the other radio's state is unsafe inside a listener: a RadioGroup unchecks the previous radio only after this Activity's listener ran.
    private boolean customMode;
    private EditText mailbox, host, port;
    private TextView status;
    private AddressTextView effective, officialAddresses;
    private AddressTextView[] savedValues;
    // Presentation handles. Clear wraps each field in a TextInputLayout; Zorro draws an Error row under it. Either set is null in the other skin.
    private EditText[] fields;
    private TextInputLayout[] boxes;
    private View[] errorRows;
    private TextView[] errorTexts, fieldLabels;
    private boolean zorro, savedView;
    private boolean rendering, loading = true, saving, draftReady, loadFailed;
    private SharingServerConfig candidate;
    private SharingServerSaveGate.Watch saveWatch;
    private boolean pendingFeedback;
    private final Runnable saveStateChanged = () -> runOnUiThread(() -> {
        if (saveWatch == null || !isSafeContext(this)) return;
        controls();
        if (!loading && !saving) {
            if (SharingServerSaveGate.isBusy()) { pendingFeedback = true; setStatus(R.string.sharing_save_pending); }
            else if (pendingFeedback) {
                pendingFeedback = false;
                setStatus(savedView ? R.string.sharing_saved : loadFailed ? R.string.sharing_load_failed : R.string.sharing_draft_notice);
            }
        }
    });

    /**
     * Clear's wide rail is 96dp. At large text a destination label (Settings in medium weight, Сохранённое, Biblioteca) is wider than
     * its cell and would be cut, so this screen's rail takes the width of its longest label; nothing else about it changes.
     */
    private void widenRailForLargeText() {
        if (getResources().getConfiguration().screenWidthDp < 600 || findViewById(R.id.nav_settings) == null) return;
        float longest = 0;
        for (final int id : new int[]{R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings})
            if (findViewById(id) instanceof TextView label) longest = Math.max(longest, label.getPaint().measureText(label.getText().toString()));
        final int need = Math.round(longest) + Math.round(16 * getResources().getDisplayMetrics().density) + 2;
        View rail = findViewById(R.id.nav_settings);
        for (int depth = 0; depth < 3 && rail.getParent() instanceof View parent; depth++) { // button -> group -> rail column
            rail = parent;
            if (rail.getLayoutParams() != null && rail.getLayoutParams().width > 0) break;
        }
        if (rail.getLayoutParams() != null && rail.getLayoutParams().width > 0 && rail.getLayoutParams().width < need) {
            rail.getLayoutParams().width = need;
            rail.requestLayout();
        }
    }

    @Override public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState); ScreenCapturePolicy.attachActivity(this);
        setContentView(R.layout.sharing_servers_activity);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.sharing_main), (view, insets) -> {
            final Insets space = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(space.left, space.top, space.right, space.bottom); return insets;
        });
        findViewById(R.id.sharing_back).setOnClickListener(view -> finish());
        official = findViewById(R.id.sharing_official); custom = findViewById(R.id.sharing_custom);
        officialCard = findViewById(R.id.sharing_official_card); customCard = findViewById(R.id.sharing_custom_card);
        officialAddresses = findViewById(R.id.sharing_official_addresses);
        savedValues = new AddressTextView[]{findViewById(R.id.sharing_saved_mailbox), findViewById(R.id.sharing_saved_mailbox_host), findViewById(R.id.sharing_saved_relay)};
        mailbox = findViewById(R.id.sharing_mailbox);
        host = findViewById(R.id.sharing_host); port = findViewById(R.id.sharing_port);
        // Numeric IME hint only; pasted invalid characters must reach validation unchanged.
        port.setRawInputType(InputType.TYPE_CLASS_NUMBER);
        effective = findViewById(R.id.sharing_effective); status = findViewById(R.id.sharing_status);
        zorro = presentation().skin() == crypto.crab.app.purl.utils.Appearance.Skin.ZORRO;
        fields = new EditText[]{mailbox, host, port};
        boxes = new TextInputLayout[]{findViewById(R.id.sharing_mailbox_layout), findViewById(R.id.sharing_host_layout), findViewById(R.id.sharing_port_layout)};
        errorRows = new View[]{findViewById(R.id.sharing_mailbox_error_row), findViewById(R.id.sharing_host_error_row), findViewById(R.id.sharing_port_error_row)};
        errorTexts = new TextView[]{findViewById(R.id.sharing_mailbox_error), findViewById(R.id.sharing_host_error), findViewById(R.id.sharing_port_error)};
        fieldLabels = new TextView[]{findViewById(R.id.sharing_mailbox_label), findViewById(R.id.sharing_host_label), findViewById(R.id.sharing_port_label)};
        // The official pair stays visible and selectable whichever mode is chosen (it is not part of the radio's label, so it can be copied).
        final String officialPair = getString(R.string.sharing_effective_pair, SharingServerConfig.OFFICIAL_MAILBOX,
                SharingServerConfig.official().mailbox().authority(), SharingServerConfig.official().fileRelay().authority());
        officialAddresses.setAddress(zorro ? labelled(officialPair) : officialPair);
        if (!zorro) {
            // Clear's Custom row is a radio inside its card (RadioGroup only joins direct children): title plus its caption.
            custom.setText(choiceText(R.string.sharing_custom, getString(R.string.sharing_custom_caption)));
            installModeGroupSemantics();
            placeSaveBar();
            widenRailForLargeText();
        }
        official.setOnCheckedChangeListener(this::modeChecked); custom.setOnCheckedChangeListener(this::modeChecked);
        final View edit = findViewById(R.id.sharing_edit);
        if (edit != null) edit.setOnClickListener(view -> { showSaved(false); updateDraft(); });
        final var watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { if (!rendering) updateDraft(); }
            @Override public void afterTextChanged(Editable text) { }
        };
        mailbox.addTextChangedListener(watcher); host.addTextChangedListener(watcher); port.addTextChangedListener(watcher);
        findViewById(R.id.sharing_save).setOnClickListener(view -> save(false));
        findViewById(R.id.sharing_restore).setOnClickListener(view -> save(true));
        final boolean restored = savedInstanceState != null && savedInstanceState.getBoolean(DRAFT);
        if (restored) {
            rendering = true;
            checkMode(savedInstanceState.getBoolean(CUSTOM));
            mailbox.setText(savedInstanceState.getString(MAILBOX, "")); host.setText(savedInstanceState.getString(HOST, ""));
            port.setText(savedInstanceState.getString(PORT, "")); rendering = false; draftReady = true;
            // The saved composition is a presentation state of an already installed pair; it returns after recreation, the pair is not re-saved.
            if (savedInstanceState.getBoolean(SAVED_VIEW)) { candidate = draftOrNull(); updateDraftTexts(); showSaved(true); }
        }
        // Capture the enabled look before the first (loading) disable, so enabling later restores the exact original paint.
        DisabledActionStyle.apply(findViewById(R.id.sharing_save), zorro, DisabledActionStyle.Kind.LATER);
        controls(); setStatus(R.string.sharing_loading);
        final Context application = getApplicationContext();
        try { files.execute(() -> {
            SharingServerConfig loaded = null;
            try { loaded = SharedPreferencesUtils.getSharingServerConfig(application); }
            catch (IOException | RuntimeException failure) { /* Corruption remains untouched; localized fixed feedback. */ }
            final var result = loaded;
            runOnUiThread(() -> {
                if (!isSafeContext(this)) return;
                loading = false; loadFailed = result == null;
                // A saved composition never outlives a failed read: the current store cannot be shown as installed, the kept draft is shown with the failure.
                if (loadFailed && savedView) showSaved(false);
                // Nor does it outlive a different stored pair (another writer): only the still-installed pair is presented as Saved; the draft stays in the form.
                if (savedView && result != null && !samePair(result, candidate)) showSaved(false);
                if (!restored) {
                    if (result != null) setDraft(result);
                    else { rendering = true; checkMode(true); rendering = false; draftReady = true; }
                }
                updateDraft(); pendingFeedback = SharingServerSaveGate.isBusy();
                setStatus(pendingFeedback ? R.string.sharing_save_pending : savedView ? R.string.sharing_saved
                        : result == null ? R.string.sharing_load_failed : R.string.sharing_local_notice);
            });
        }); } catch (RuntimeException refused) {
            loading = false; draftReady = true; loadFailed = true; setStatus(R.string.sharing_load_failed); updateDraft();
        }
    }
    @Override protected void attachBaseContext(Context context) { super.attachBaseContext(updateBaseContextLocale(context)); }
    @Override protected void onSaveInstanceState(Bundle state) {
        if (draftReady) {
            state.putBoolean(DRAFT, true); state.putBoolean(CUSTOM, customMode); state.putBoolean(SAVED_VIEW, savedView);
            state.putString(MAILBOX, mailbox.getText().toString()); state.putString(HOST, host.getText().toString());
            state.putString(PORT, port.getText().toString());
        }
        super.onSaveInstanceState(state);
    }
    @Override protected void onStart() {
        super.onStart(); saveWatch = SharingServerSaveGate.observe(saveStateChanged); saveStateChanged.run();
    }
    @Override protected void onStop() {
        if (saveWatch != null) { saveWatch.close(); saveWatch = null; }
        super.onStop();
    }
    @Override protected void onDestroy() {
        if (saveWatch != null) saveWatch.close();
        files.shutdown(); super.onDestroy();
    }
    private static boolean samePair(SharingServerConfig stored, @Nullable SharingServerConfig shown) {
        return shown != null && stored.mode() == shown.mode() && stored.mailboxUrl().equals(shown.mailboxUrl())
                && stored.fileRelay().authority().equals(shown.fileRelay().authority());
    }
    private void setDraft(SharingServerConfig config) {
        rendering = true;
        try {
            checkMode(config.mode() != SharingServerConfig.Mode.OFFICIAL);
            mailbox.setText(config.mailboxUrl()); host.setText(config.fileRelay().host()); port.setText(Integer.toString(config.fileRelay().port()));
            draftReady = true;
        } finally { rendering = false; }
        updateDraft();
    }
    private void updateDraft() {
        for (int i = 0; i < fields.length; i++) showFieldError(i, null);
        candidate = null;
        try {
            if (!customMode) candidate = SharingServerConfig.official();
            else candidate = SharingServerConfig.custom(mailbox.getText().toString(), host.getText().toString(), port.getText().toString());
        } catch (SharingServerConfig.Invalid invalid) {
            showError(invalid);
        }
        updateDraftTexts();
        controls();
        if (!loading && !saving && !loadFailed && !savedView) {
            pendingFeedback = SharingServerSaveGate.isBusy();
            setStatus(pendingFeedback ? R.string.sharing_save_pending : R.string.sharing_draft_notice);
        }
    }
    /** The pair the current mode and fields describe, or null when a field is invalid. No view is touched. */
    private SharingServerConfig draftOrNull() {
        try {
            return !customMode ? SharingServerConfig.official()
                    : SharingServerConfig.custom(mailbox.getText().toString(), host.getText().toString(), port.getText().toString());
        } catch (SharingServerConfig.Invalid invalid) { return null; }
    }
    /** Effective-address text, in the form panel and in Zorro's saved composition. Text only: it never changes the candidate. */
    private void updateDraftTexts() {
        effective.setTypeface(candidate == null ? Typeface.DEFAULT : Typeface.MONOSPACE);
        if (candidate == null) effective.setText(R.string.sharing_invalid_pair);
        else effective.setAddress(labelled(getString(R.string.sharing_effective_pair, candidate.mailboxUrl(), candidate.mailbox().authority(), candidate.fileRelay().authority())));
        // Zorro's saved composition shows each address under its own label; only a valid candidate has addresses to show.
        if (zorro) {
            final String[] values = candidate == null ? new String[]{"", "", ""}
                    : new String[]{candidate.mailboxUrl(), candidate.mailbox().authority(), candidate.fileRelay().authority()};
            for (int i = 0; i < savedValues.length; i++) savedValues[i].setAddress(values[i]);
        }
    }
    private void checkMode(boolean customChosen) {
        customMode = customChosen;
        official.setChecked(!customChosen); custom.setChecked(customChosen);
        syncCards();
    }
    private void syncCards() {
        if (officialCard != null) officialCard.setActivated(!customMode);
        if (customCard != null) customCard.setActivated(customMode);
    }
    /** Mutual exclusion and the draft reaction for both skins (Zorro's RadioGroup excludes after this listener; Clear has no group). */
    private void modeChecked(CompoundButton button, boolean checked) {
        if (!checked) return;
        customMode = button == custom; // the radio that was just chosen, not the other radio's state, which may not have been cleared yet
        final CompoundButton other = button == official ? custom : official;
        if (other.isChecked() && !(button.getParent() instanceof RadioGroup)) other.setChecked(false);
        syncCards();
        if (rendering) return;
        if (button == official) setDraft(SharingServerConfig.official());
        else updateDraft();
    }
    /**
     * Zorro's saved composition (Saved card, labelled effective addresses, Edit, Restore) replaces the form after a confirmed install.
     * Presentation only: the same views, status owner and Restore command move; Edit returns to the unchanged form and draft.
     */
    private void showSaved(boolean saved) {
        savedView = saved && zorro;
        if (!zorro) return;
        findViewById(R.id.sharing_saved_group).setVisibility(savedView ? View.VISIBLE : View.GONE);
        findViewById(R.id.sharing_form_group).setVisibility(savedView ? View.GONE : View.VISIBLE);
        findViewById(R.id.sharing_form_actions).setVisibility(savedView ? View.GONE : View.VISIBLE);
        moveTo(findViewById(R.id.sharing_status_panel), findViewById(savedView ? R.id.sharing_saved_slot : R.id.sharing_form_status_slot), -1);
        final ViewGroup savedGroup = findViewById(R.id.sharing_saved_group);
        moveTo(findViewById(R.id.sharing_restore), savedView ? savedGroup : findViewById(R.id.sharing_restore_home), -1);
    }
    private static void moveTo(View view, View target, int index) {
        final ViewGroup to = (ViewGroup) target;
        if (view.getParent() == to) return;
        ((ViewGroup) view.getParent()).removeView(view);
        to.addView(view, index);
    }
    private void controls() {
        final boolean enabled = !loading && !saving;
        findViewById(R.id.sharing_official).setEnabled(enabled); findViewById(R.id.sharing_custom).setEnabled(enabled);
        for (int i = 0; i < fields.length; i++) {
            if (boxes[i] != null) boxes[i].setEnabled(enabled && customMode); else fields[i].setEnabled(enabled && customMode);
            fields[i].setEnabled(enabled && customMode);
            fields[i].setAlpha(enabled && customMode ? 1f : 0.7f);
        }
        final boolean waiting = !enabled || SharingServerSaveGate.isBusy();
        final boolean canSave = !waiting && candidate != null;
        final View save = findViewById(R.id.sharing_save);
        save.setEnabled(canSave);
        // Clear: an hourglass only while a step is pending; invalid input keeps the design's check glyph (Zorro keeps its wait glyph).
        DisabledActionStyle.apply(save, zorro, waiting || zorro ? DisabledActionStyle.Kind.LATER : DisabledActionStyle.Kind.DONE);
        // The restored tint list is resolved against the drawable's current state; re-deliver the enabled state so no disabled fill lingers.
        save.refreshDrawableState(); if (save.getBackground() != null) save.getBackground().setState(save.getDrawableState());
        // A disabled Save always says why (the reason is not colour or the dimmed look alone).
        findViewById(R.id.sharing_save_reason_row).setVisibility(canSave ? View.GONE : View.VISIBLE);
        ((TextView) findViewById(R.id.sharing_save_reason)).setText(waiting ? R.string.sharing_save_reason_wait : R.string.sharing_save_reason_invalid);
        findViewById(R.id.sharing_restore).setEnabled(enabled && !SharingServerSaveGate.isBusy());
    }
    /** One owner of the status line and its tone: icon and a word, never colour alone (Clear banner / Zorro note, Saved card, Problem bubble). */
    private void setStatus(int text) {
        final boolean ok = text == R.string.sharing_saved, problem = text == R.string.sharing_load_failed || text == R.string.sharing_save_failed;
        status.setText(text);
        final View panel = findViewById(R.id.sharing_status_panel);
        final ImageView icon = findViewById(R.id.sharing_status_icon);
        final TextView kicker = findViewById(R.id.sharing_status_kicker);
        kicker.setVisibility(ok || problem ? View.VISIBLE : View.GONE);
        kicker.setText(ok ? R.string.sharing_state_saved : R.string.sharing_state_problem);
        if (zorro) {
            // The local-change notice is already the static note at the top of the form; repeating it as a status adds nothing.
            panel.setVisibility(text == R.string.sharing_local_notice ? View.GONE : View.VISIBLE);
            findViewById(R.id.sharing_status_head).setVisibility(ok || problem ? View.VISIBLE : View.GONE);
            panel.setBackgroundResource(ok ? R.drawable.e_bg_panel : problem ? R.drawable.e_bg_bubble_banner_stop : 0);
            final int pad = ok || problem ? dp(14) : dp(2);
            panel.setPadding(pad, ok || problem ? dp(10) : 0, pad, ok || problem ? dp(10) : 0);
            icon.setVisibility(ok || problem ? View.VISIBLE : View.GONE);
            icon.setImageResource(ok ? R.drawable.e_ic_check : R.drawable.e_ic_warning);
            final int tone = getColor(ok ? R.color.e_kept_text : R.color.e_label_stop);
            icon.setImageTintList(ColorStateList.valueOf(tone)); kicker.setTextColor(tone);
            status.setTextColor(getColor(ok || problem ? R.color.e_ink : R.color.e_ink_soft));
        } else {
            panel.setBackgroundTintList(ColorStateList.valueOf(getColor(ok ? R.color.b_ok_container : problem ? R.color.b_error_container : R.color.b_primary_soft)));
            icon.setImageResource(ok ? R.drawable.b_ic_check_circle_s : problem ? R.drawable.b_ic_error_s : R.drawable.b_ic_info_s);
        }
    }
    private void showFieldError(int index, @Nullable String text) {
        if (boxes[index] != null) boxes[index].setError(text);
        if (errorRows[index] == null) return;
        errorRows[index].setVisibility(text == null ? View.GONE : View.VISIBLE);
        if (text != null) errorTexts[index].setText(getString(R.string.sharing_field_error, text));
        final EditText field = fields[index];
        final int start = field.getPaddingStart(), top = field.getPaddingTop(), end = field.getPaddingEnd(), bottom = field.getPaddingBottom();
        field.setBackgroundResource(text == null ? R.drawable.e_bg_field : R.drawable.e_bg_field_error);
        field.setPaddingRelative(start, top, end, bottom);
        fieldLabels[index].setTextColor(getColor(text == null ? R.color.e_ink : R.color.e_cut_text));
    }
    /** Clear's choice row: bold title, then the lines in the secondary tone at 14sp (relative, so it scales with the font setting). */
    private CharSequence choiceText(int title, String lines) {
        final var text = new SpannableStringBuilder(getString(title)).append('\n');
        final int from = text.length();
        text.append(lines);
        text.setSpan(new TypefaceSpan("sans-serif"), from, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new RelativeSizeSpan(0.875f), from, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(getColor(R.color.b_on_surface_variant)), from, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }
    /** Bold "Mailbox:" style labels in the unchanged effective-address text (copied text stays exactly the same). */
    private static SpannableStringBuilder labelled(String pair) {
        final var text = new SpannableStringBuilder(pair);
        int line = 0;
        while (line < pair.length()) {
            int end = pair.indexOf('\n', line); if (end < 0) end = pair.length();
            final int colon = pair.indexOf(": ", line);
            if (colon >= 0 && colon < end) {
                text.setSpan(new StyleSpan(Typeface.BOLD), line, colon + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                text.setSpan(new TypefaceSpan("sans-serif"), line, colon + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            line = end + 1;
        }
        return text;
    }
    /**
     * Clear's two radios do not share a RadioGroup parent, so the grouped single-choice facts a RadioGroup reports are supplied here:
     * the container is a 2x1 single-selection collection and each radio is its row, selected when checked (the same values the framework
     * gives Zorro's real RadioGroup). Nothing else about arrow or focus behaviour is added.
     */
    private void installModeGroupSemantics() {
        ViewCompat.setAccessibilityDelegate(findViewById(R.id.sharing_mode_group), new AccessibilityDelegateCompat() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(RadioGroup.class.getName());
                info.setCollectionInfo(AccessibilityNodeInfoCompat.CollectionInfoCompat.obtain(2, 1, false,
                        AccessibilityNodeInfoCompat.CollectionInfoCompat.SELECTION_MODE_SINGLE));
            }
        });
        final CompoundButton[] rows = {official, custom};
        for (int i = 0; i < rows.length; i++) {
            final int index = i;
            ViewCompat.setAccessibilityDelegate(rows[i], new AccessibilityDelegateCompat() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfoCompat info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setCollectionItemInfo(AccessibilityNodeInfoCompat.CollectionItemInfoCompat.obtain(index, 1, 0, 1, false, rows[index].isChecked()));
                }
            });
        }
    }
    /**
     * Clear pins Save in a bar below the scroll area. On a short screen or at very large text that bar would take a large part of
     * the window, so the same Save button and reason move to the end of the scrolled content (nothing is lost; it is reached by scrolling).
     */
    private void placeSaveBar() {
        final View body = findViewById(R.id.sharing_bar_body), bar = findViewById(R.id.sharing_bar);
        final ViewGroup content = findViewById(R.id.sharing_content);
        if (body == null || bar == null || content == null) return;
        final var configuration = getResources().getConfiguration();
        if (configuration.screenHeightDp >= 500 && !(configuration.fontScale >= 1.5f && configuration.screenHeightDp < 700)) return;
        ((ViewGroup) body.getParent()).removeView(body);
        body.setPadding(0, dp(16), 0, 0);
        content.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bar.setVisibility(View.GONE);
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void showError(SharingServerConfig.Invalid invalid) {
        final int index = invalid.field() == SharingServerConfig.Field.MAILBOX ? 0
                : invalid.field() == SharingServerConfig.Field.FILE_HOST ? 1 : 2;
        final int text;
        if (invalid.problem() == SharingServerConfig.Problem.I2P_UNAVAILABLE) text = R.string.sharing_i2p_unavailable;
        else if (invalid.problem() == SharingServerConfig.Problem.TOO_LONG) text = invalid.field() == SharingServerConfig.Field.MAILBOX
                ? R.string.sharing_mailbox_too_long : invalid.field() == SharingServerConfig.Field.FILE_HOST
                ? R.string.sharing_host_too_long : R.string.sharing_port_invalid;
        else text = invalid.field() == SharingServerConfig.Field.MAILBOX ? R.string.sharing_mailbox_invalid
                : invalid.field() == SharingServerConfig.Field.FILE_HOST ? R.string.sharing_host_invalid : R.string.sharing_port_invalid;
        showFieldError(index, getString(text));
    }
    private void save(boolean restore) {
        if (loading || saving) return;
        if (!restore) { updateDraft(); if (candidate == null) return; }
        final var captured = restore ? SharingServerConfig.official() : candidate;
        final Context application = getApplicationContext();
        final var lease = SharingServerSaveGate.tryAcquire();
        if (lease == null) { controls(); pendingFeedback = true; setStatus(R.string.sharing_save_pending); return; }
        try {
            saving = true; pendingFeedback = false;
            showSaved(false); // Saving, and any failure, is shown in the form; the saved composition only follows a confirmed install
            if (restore) setDraft(captured);
            controls(); setStatus(R.string.sharing_saving);
            files.execute(() -> {
                try {
                    boolean accepted = false;
                    try { accepted = SharedPreferencesUtils.setSharingServerConfig(application, captured); }
                    catch (RuntimeException failure) { /* Keep the previous atomic authority and show failure. */ }
                    final boolean result = accepted;
                    runOnUiThread(() -> {
                        if (!isSafeContext(this)) return;
                        saving = false;
                        if (result) { loadFailed = false; setDraft(captured); showSaved(true); } else controls();
                        pendingFeedback = false;
                        setStatus(result ? R.string.sharing_saved : R.string.sharing_save_failed);
                    });
                } finally { lease.close(); }
            });
        } catch (RuntimeException refused) {
            lease.close(); saving = false; controls(); setStatus(R.string.sharing_save_failed);
        }
    }
}
