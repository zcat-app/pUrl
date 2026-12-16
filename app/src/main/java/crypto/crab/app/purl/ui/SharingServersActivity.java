package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.textfield.TextInputLayout;

import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.live.LiveFileSettings;
import crypto.crab.app.purl.utils.AddressTextView;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.SharingServerConfig;
import crypto.crab.app.purl.utils.SharingServerSaveGate;

/** Local configuration draft only: opening/editing/saving/restoring never starts a sharing operation. */
public final class SharingServersActivity extends crypto.crab.app.purl.ui.AppearanceActivity {
    private static final String DRAFT = "sharing_draft", CUSTOM = "sharing_custom", MAILBOX = "sharing_mailbox",
            HOST = "sharing_host", PORT = "sharing_port", SAVED_VIEW = "sharing_saved_view";
    private static final String LIMIT_DRAFT = "sharing_limit_draft";
    // A replacement Activity reads behind any accepted write from its predecessor.
    private static final ExecutorService LIMIT_IO = new ThreadPoolExecutor(0,1,15,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(8),runnable->{
                final var thread=new Thread(runnable,"purl-file-limit-settings");
                thread.setDaemon(true);
                return thread;
            });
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
    private record Fields(boolean custom, String mailbox, String host, String port) { }
    // Retain only the exact submission and its worker result across configuration changes.
    // The replacement can read the old file while the previous executor is still queued.
    public static final class SaveHandoff extends androidx.lifecycle.ViewModel {
        private Submission latest;
    }
    private static final class Submission {
        final Fields submitted;
        final SharingServerConfig target;
        volatile Boolean accepted;
        Submission(Fields submitted, SharingServerConfig target) {
            this.submitted = submitted;
            this.target = target;
        }
    }
    private SaveHandoff handoff;
    private Submission outstanding;
    private Fields baseline;

    private static Fields installedFields(SharingServerConfig config) {
        return new Fields(config.mode() == SharingServerConfig.Mode.CUSTOM, config.mailboxUrl(),
                config.fileRelay().host(), Integer.toString(config.fileRelay().port()));
    }

    private boolean reconcileSubmission() {
        final Submission write = outstanding;
        if (write == null || write.accepted == null || saving || loading) return false;
        outstanding = null;
        if (!write.accepted) {
            setStatus(R.string.sharing_save_failed);
        } else {
            loadFailed = false;
            baseline = installedFields(write.target);
            // Normalize an untouched submission just like the original screen, including
            // Restore and the hidden fields of Default. Never install over successor edits.
            if (write.submitted.equals(draftFields())) {
                setDraft(write.target);
                showSaved(true);
                setStatus(R.string.sharing_saved);
            } else {
                setStatus(R.string.sharing_draft_notice);
            }
        }
        // Normalization can see our own lease before its worker finally releases it.
        pendingFeedback = false;
        return true;
    }

    private boolean changedDraft() {
        final Fields current = draftFields();
        final Submission write = outstanding;
        if (write != null) {
            // Back may precede the initial read or the UI callback. While queued, only
            // edits made after submission are unsaved, including a return to the old pair.
            final Boolean accepted = write.accepted;
            if (accepted == null) return !current.equals(write.submitted);
            if (accepted) return !current.equals(write.submitted) && !current.equals(installedFields(write.target));
        }
        // A refused write leaves the previous baseline in force.
        return baseline != null && !baseline.equals(current);
    }

    private Fields draftFields() {
        return new Fields(customMode, mailbox.getText().toString(), host.getText().toString(), port.getText().toString());
    }
    private boolean zorro, savedView;
    private SharingServersPresentation sections;
    private FileLimitEditor fileLimitEditor;
    private Integer fileLimitMiB;
    private boolean fileLimitLoading=true,fileLimitSaving;
    private long fileLimitRead;
    private Bundle restoredLimitDraft;
    private boolean rendering, loading = true, saving, draftReady, loadFailed;
    private SharingServerConfig candidate;
    private SharingServerSaveGate.Watch saveWatch;
    private boolean pendingFeedback;
    private final Runnable saveStateChanged = () -> runOnUiThread(() -> {
        if (saveWatch == null || !isSafeContext(this)) return;
        controls();
        if (reconcileSubmission()) return;
        if (!loading && !saving) {
            if (SharingServerSaveGate.isBusy()) { pendingFeedback = true; setStatus(R.string.sharing_save_pending); }
            else if (pendingFeedback) {
                pendingFeedback = false;
                setStatus(savedView ? R.string.sharing_saved : loadFailed ? R.string.sharing_load_failed : R.string.sharing_draft_notice);
            }
        }
    });

    @Override public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState); ScreenCapturePolicy.attachActivity(this);
        View legacy = getLayoutInflater().inflate(presentation().skin() == crypto.crab.app.purl.utils.Appearance.Skin.ZORRO
                ? R.layout.e_sharing_servers_activity : R.layout.sharing_servers_activity, null, false);
        sections = new SharingServersPresentation(this, legacy);
        setContentView(sections.ui.withWideRail(sections.root));
        findViewById(R.id.sharing_back).setOnClickListener(view -> getOnBackPressedDispatcher().onBackPressed());
        handoff = new androidx.lifecycle.ViewModelProvider(this).get(SaveHandoff.class);
        new DraftBack(this, this::changedDraft);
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
        restoredLimitDraft=savedInstanceState==null?null:savedInstanceState.getBundle(LIMIT_DRAFT);
        sections.bindFileLimit(()->showFileLimit(null));
        publishFileLimit();
        fields = new EditText[]{mailbox, host, port};
        boxes = new TextInputLayout[]{findViewById(R.id.sharing_mailbox_layout), findViewById(R.id.sharing_host_layout), findViewById(R.id.sharing_port_layout)};
        errorRows = new View[]{findViewById(R.id.sharing_mailbox_error_row), findViewById(R.id.sharing_host_error_row), findViewById(R.id.sharing_port_error_row)};
        errorTexts = new TextView[]{findViewById(R.id.sharing_mailbox_error), findViewById(R.id.sharing_host_error), findViewById(R.id.sharing_port_error)};
        fieldLabels = new TextView[]{findViewById(R.id.sharing_mailbox_label), findViewById(R.id.sharing_host_label), findViewById(R.id.sharing_port_label)};
        // The official pair stays visible and selectable whichever mode is chosen (it is not part of the radio's label, so it can be copied).
        officialAddresses.setAddress(sections.pair(SharingServerConfig.official()));
        official.setOnCheckedChangeListener(this::modeChecked); custom.setOnCheckedChangeListener(this::modeChecked);
        final View edit = findViewById(R.id.sharing_edit);
        if (edit != null) edit.setOnClickListener(view -> { showSaved(false); updateDraft(); });
        final var watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { if (!rendering) updateDraft(); }
            // Registered after the retired Material field container's own watcher (see SharingServersPresentation.keepFieldMinimum).
            @Override public void afterTextChanged(Editable text) { sections.keepFieldMinimum(); }
        };
        mailbox.addTextChangedListener(watcher); host.addTextChangedListener(watcher); port.addTextChangedListener(watcher);
        findViewById(R.id.sharing_save).setOnClickListener(view -> save(false));
        findViewById(R.id.sharing_restore).setOnClickListener(view -> save(true));
        final boolean restored = savedInstanceState != null && savedInstanceState.getBoolean(DRAFT);
        final boolean wasSaving = restored && savedInstanceState.getBoolean("sharing.wasSaving");
        if (wasSaving) outstanding = handoff.latest;
        if (restored && savedInstanceState.containsKey("sharing.base.host")) {
            baseline = new Fields(savedInstanceState.getBoolean("sharing.base.custom"),
                    savedInstanceState.getString("sharing.base.mailbox"), savedInstanceState.getString("sharing.base.host"),
                    savedInstanceState.getString("sharing.base.port"));
        }
        if (restored) {
            rendering = true;
            checkMode(savedInstanceState.getBoolean(CUSTOM));
            mailbox.setText(savedInstanceState.getString(MAILBOX, "")); host.setText(savedInstanceState.getString(HOST, ""));
            port.setText(savedInstanceState.getString(PORT, "")); rendering = false; draftReady = true;
            for (var field : fields) FileLimitEditor.restoreSelection(savedInstanceState, "selection_" + field.getId(), field);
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
                if (baseline == null) baseline = draftFields();
                // After process loss there is no worker to observe or replay.
                if (wasSaving && outstanding == null && result != null) baseline = installedFields(result);
                updateDraft(); pendingFeedback = SharingServerSaveGate.isBusy();
                setStatus(pendingFeedback ? R.string.sharing_save_pending : savedView ? R.string.sharing_saved
                        : result == null ? R.string.sharing_load_failed : R.string.sharing_local_notice);
                reconcileSubmission();
                sections.loadSettled();
            });
        }); } catch (RuntimeException refused) {
            if (baseline == null) baseline = draftFields();
            loading = false; draftReady = true; loadFailed = true; setStatus(R.string.sharing_load_failed); updateDraft();
            reconcileSubmission();
        }
        sections.restore(savedInstanceState);
        // A refused read settles before restoration runs, so a selector restored over it opens now rather than from the read's completion.
        if (!loading) sections.loadSettled();
    }
    @Override protected void attachBaseContext(Context context) { super.attachBaseContext(updateBaseContextLocale(context)); }
    @Override protected void onSaveInstanceState(Bundle state) {
        if (draftReady) {
            state.putBoolean("sharing.wasSaving", outstanding != null);
            if (baseline != null) {
                state.putBoolean("sharing.base.custom", baseline.custom());
                state.putString("sharing.base.mailbox", baseline.mailbox());
                state.putString("sharing.base.host", baseline.host());
                state.putString("sharing.base.port", baseline.port());
            }
            state.putBoolean(DRAFT, true); state.putBoolean(CUSTOM, customMode); state.putBoolean(SAVED_VIEW, savedView);
            state.putString(MAILBOX, mailbox.getText().toString()); state.putString(HOST, host.getText().toString());
            state.putString(PORT, port.getText().toString());
            for (var field : fields) FileLimitEditor.saveSelection(state, "selection_" + field.getId(), field);
        }
        if(fileLimitEditor!=null && fileLimitEditor.dialog().isShowing() && !fileLimitSaving)
            state.putBundle(LIMIT_DRAFT,fileLimitEditor.snapshot());
        else if(restoredLimitDraft!=null)state.putBundle(LIMIT_DRAFT,restoredLimitDraft);
        sections.save(state);
        super.onSaveInstanceState(state);
    }
    @Override protected void onStart() {
        super.onStart(); saveWatch = SharingServerSaveGate.observe(saveStateChanged); saveStateChanged.run();
        if(!fileLimitSaving)loadFileLimit();
    }
    @Override protected void onStop() {
        if (saveWatch != null) { saveWatch.close(); saveWatch = null; }
        super.onStop();
    }
    @Override protected void onDestroy() {
        if (saveWatch != null) saveWatch.close();
        if(fileLimitEditor!=null)fileLimitEditor.dialog().dismiss();
        if (sections != null) sections.close();
        files.shutdown(); super.onDestroy();
    }
    private void publishFileLimit(){
        final CharSequence value=fileLimitLoading?getText(R.string.live_limit_loading)
                :fileLimitMiB==null?getText(R.string.live_limit_unavailable)
                :getString(R.string.live_limit_value_text,fileLimitMiB);
        sections.fileLimit(value,!fileLimitLoading && !fileLimitSaving);
    }

    private static Integer installedFileLimit(Context context){
        try{return LiveFileSettings.read(context);}
        catch(IOException|RuntimeException failure){return null;}
    }

    private void loadFileLimit(){
        fileLimitLoading=true;
        final long request=++fileLimitRead;
        publishFileLimit();
        final Context application=getApplicationContext();
        try{
            LIMIT_IO.execute(()->{
                final Integer installed=installedFileLimit(application);
                runOnUiThread(()->{
                    if(!isSafeContext(this) || request!=fileLimitRead)return;
                    fileLimitMiB=installed;
                    fileLimitLoading=false;
                    publishFileLimit();
                    final Bundle draft=restoredLimitDraft;
                    restoredLimitDraft=null;
                    if(draft!=null && fileLimitEditor==null)showFileLimit(draft);
                });
            });
        }catch(java.util.concurrent.RejectedExecutionException refusal){
            fileLimitLoading=false;
            fileLimitMiB=null;
            publishFileLimit();
        }
    }

    private void showFileLimit(@Nullable Bundle draft){
        if(!isSafeContext(this) || fileLimitLoading || fileLimitSaving || fileLimitEditor!=null)return;
        final var help=sections.ui.paragraph(getText(R.string.live_limit_help),true);
        help.setTextColor(sections.ui.muted);
        final var builder=new AlertDialog.Builder(this,zorro?R.style.E_Dialog_Pinned:R.style.B_Dialog_Pinned);
        final String text=fileLimitMiB==null?"":fileLimitMiB.toString();
        final var editor=new FileLimitEditor(this,builder,text,help,false);
        final var dialog=editor.dialog();
        fileLimitEditor=editor;
        dialog.setOnDismissListener(ignored->{if(fileLimitEditor==editor)fileLimitEditor=null;});
        ScreenCapturePolicy.showDialog(dialog,this);
        if(draft!=null)editor.restore(draft);
        if(fileLimitMiB==null)editor.feedback(getText(R.string.live_limit_read_error));
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->saveFileLimit(editor));
    }

    private void saveFileLimit(FileLimitEditor editor){
        if(!isSafeContext(this) || editor!=fileLimitEditor || !editor.dialog().isShowing() || fileLimitSaving)return;
        final Integer wanted=editor.requestedLimit();
        if(wanted==null)return;
        final Integer before=fileLimitMiB;
        final Context application=getApplicationContext();
        fileLimitSaving=true;
        editor.feedback(getText(R.string.live_limit_saving));
        editor.busy(true);
        publishFileLimit();
        try{
            LIMIT_IO.execute(()->{
                boolean saved=false;
                Integer installed;
                try{
                    LiveFileSettings.save(application,wanted);
                    installed=wanted;
                    saved=true;
                }catch(IOException|RuntimeException failure){
                    installed=installedFileLimit(application);
                }
                final boolean accepted=saved;
                final Integer confirmed=installed;
                runOnUiThread(()->finishFileLimit(editor,before,confirmed,accepted));
            });
        }catch(java.util.concurrent.RejectedExecutionException refusal){
            finishFileLimit(editor,before,before,false);
        }
    }

    private void finishFileLimit(FileLimitEditor editor,Integer before,Integer installed,boolean accepted){
        if(!isSafeContext(this))return;
        fileLimitSaving=false;
        fileLimitMiB=installed;
        publishFileLimit();
        if(fileLimitEditor!=editor || !editor.dialog().isShowing())return;
        if(accepted){editor.dialog().dismiss();return;}
        editor.busy(false);
        if(installed==null)editor.feedback(getText(R.string.live_limit_read_error));
        else if(Objects.equals(installed,before))editor.feedback(getString(R.string.live_limit_save_failed_old,
                getString(R.string.live_limit_value_text,installed)));
        else editor.feedback(getText(R.string.live_limit_save_failed));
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
        else effective.setAddress(sections.pair(candidate));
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
        if (sections != null) sections.renderMode(customMode);
    }
    /** Mutual exclusion and the draft reaction for both skins (Zorro's RadioGroup excludes after this listener; Clear has no group). */
    private void modeChecked(CompoundButton button, boolean checked) {
        if (!checked) return;
        customMode = button == custom; // the radio that was just chosen, not the other radio's state, which may not have been cleared yet
        final CompoundButton other = button == official ? custom : official;
        if (other.isChecked() && !(button.getParent() instanceof RadioGroup)) other.setChecked(false);
        syncCards();
        if (rendering) return;
        // The hidden Custom fields own the draft. Official derives its pair independently.
        updateDraft();
    }
    /**
     * Zorro's saved composition (Saved card, labelled effective addresses, Edit, Restore) replaces the form after a confirmed install.
     * Presentation only: the same views, status owner and Restore command move; Edit returns to the unchanged form and draft.
     */
    private void showSaved(boolean saved) {
        savedView = saved && zorro;
        sections.showSaved(savedView);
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
        sections.renderMode(customMode);
    }
    /** One owner of the status line and its tone: icon and a word, never colour alone (Clear banner / Zorro note, Saved card, Problem bubble). */
    private void setStatus(int text) {
        sections.status(text);
    }
    private void showFieldError(int index, @Nullable String text) {
        if (boxes[index] != null) boxes[index].setError(text);
        if (errorRows[index] == null) return;
        errorRows[index].setVisibility(text == null ? View.GONE : View.VISIBLE);
        if (text != null) errorTexts[index].setText(getString(R.string.sharing_field_error, text));
        sections.fieldError(fields[index], fieldLabels[index], text != null);
    }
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
        reconcileSubmission();
        if (!restore) { updateDraft(); if (candidate == null) return; }
        final var captured = restore ? SharingServerConfig.official() : candidate;
        final Context application = getApplicationContext();
        final var lease = SharingServerSaveGate.tryAcquire();
        if (lease == null) { controls(); pendingFeedback = true; setStatus(R.string.sharing_save_pending); return; }
        try {
            final var write = new Submission(draftFields(), captured);
            handoff.latest = outstanding = write;
            saving = true; pendingFeedback = false;
            showSaved(false); // Saving, and any failure, is shown in the form; the saved composition only follows a confirmed install
            controls(); setStatus(R.string.sharing_saving);
            files.execute(() -> {
                try {
                    boolean accepted = false;
                    try { accepted = SharedPreferencesUtils.setSharingServerConfig(application, captured); }
                    catch (RuntimeException failure) { /* Keep the previous atomic authority and show failure. */ }
                    write.accepted = accepted;
                    runOnUiThread(() -> {
                        if (!isSafeContext(this)) return;
                        saving = false;
                        reconcileSubmission();
                        controls();
                    });
                } finally { lease.close(); }
            });
        } catch (RuntimeException refused) {
            if (outstanding != null) outstanding.accepted = false;
            outstanding = null;
            lease.close(); saving = false; controls(); setStatus(R.string.sharing_save_failed);
        }
    }
}
