package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.SharingServerConfig;
import crypto.crab.app.purl.utils.SharingServerSaveGate;

/** Local configuration draft only: opening/editing/saving/restoring never starts a sharing operation. */
public final class SharingServersActivity extends AppCompatActivity {
    private static final String DRAFT = "sharing_draft", CUSTOM = "sharing_custom", MAILBOX = "sharing_mailbox",
            HOST = "sharing_host", PORT = "sharing_port";
    private final ExecutorService files = Executors.newSingleThreadExecutor(runnable -> {
        final var thread = new Thread(runnable, "purl-sharing-settings"); thread.setDaemon(true); return thread;
    });
    private RadioGroup mode;
    private EditText mailbox, host, port;
    private TextView effective, status;
    private boolean rendering, loading = true, saving, draftReady, loadFailed;
    private SharingServerConfig candidate;
    private SharingServerSaveGate.Watch saveWatch;
    private boolean pendingFeedback;
    private final Runnable saveStateChanged = () -> runOnUiThread(() -> {
        if (saveWatch == null || !isSafeContext(this)) return;
        controls();
        if (!loading && !saving) {
            if (SharingServerSaveGate.isBusy()) { pendingFeedback = true; status.setText(R.string.sharing_save_pending); }
            else if (pendingFeedback) {
                pendingFeedback = false;
                status.setText(loadFailed ? R.string.sharing_load_failed : R.string.sharing_draft_notice);
            }
        }
    });

    @Override public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState); ScreenCapturePolicy.attachActivity(this);
        setContentView(R.layout.sharing_servers_activity);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.sharing_main), (view, insets) -> {
            final Insets space = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(space.left, space.top, space.right, space.bottom); return insets;
        });
        findViewById(R.id.sharing_back).setOnClickListener(view -> finish());
        mode = findViewById(R.id.sharing_mode); mailbox = findViewById(R.id.sharing_mailbox);
        host = findViewById(R.id.sharing_host); port = findViewById(R.id.sharing_port);
        // Numeric IME hint only; pasted invalid characters must reach validation unchanged.
        port.setRawInputType(InputType.TYPE_CLASS_NUMBER);
        effective = findViewById(R.id.sharing_effective); status = findViewById(R.id.sharing_status);
        final TextView official = findViewById(R.id.sharing_official_addresses);
        official.setText(getString(R.string.sharing_effective_pair, SharingServerConfig.OFFICIAL_MAILBOX,
                SharingServerConfig.official().mailbox().authority(), SharingServerConfig.official().fileRelay().authority()));
        mode.setOnCheckedChangeListener((group, selected) -> {
            if (rendering) return;
            if (selected == R.id.sharing_official) setDraft(SharingServerConfig.official());
            else updateDraft();
        });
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
            mode.check(savedInstanceState.getBoolean(CUSTOM) ? R.id.sharing_custom : R.id.sharing_official);
            mailbox.setText(savedInstanceState.getString(MAILBOX, "")); host.setText(savedInstanceState.getString(HOST, ""));
            port.setText(savedInstanceState.getString(PORT, "")); rendering = false; draftReady = true;
        }
        controls(); status.setText(R.string.sharing_loading);
        final Context application = getApplicationContext();
        try { files.execute(() -> {
            SharingServerConfig loaded = null;
            try { loaded = SharedPreferencesUtils.getSharingServerConfig(application); }
            catch (IOException | RuntimeException failure) { /* Corruption remains untouched; localized fixed feedback. */ }
            final var result = loaded;
            runOnUiThread(() -> {
                if (!isSafeContext(this)) return;
                loading = false; loadFailed = result == null;
                if (!restored) {
                    if (result != null) setDraft(result);
                    else { rendering = true; mode.check(R.id.sharing_custom); rendering = false; draftReady = true; }
                }
                updateDraft(); pendingFeedback = SharingServerSaveGate.isBusy();
                status.setText(pendingFeedback ? R.string.sharing_save_pending
                        : result == null ? R.string.sharing_load_failed : R.string.sharing_local_notice);
            });
        }); } catch (RuntimeException refused) {
            loading = false; draftReady = true; loadFailed = true; status.setText(R.string.sharing_load_failed); updateDraft();
        }
    }
    @Override protected void attachBaseContext(Context context) { super.attachBaseContext(updateBaseContextLocale(context)); }
    @Override protected void onSaveInstanceState(Bundle state) {
        if (draftReady) {
            state.putBoolean(DRAFT, true); state.putBoolean(CUSTOM, mode.getCheckedRadioButtonId() == R.id.sharing_custom);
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
    private void setDraft(SharingServerConfig config) {
        rendering = true;
        try {
            mode.check(config.mode() == SharingServerConfig.Mode.OFFICIAL ? R.id.sharing_official : R.id.sharing_custom);
            mailbox.setText(config.mailboxUrl()); host.setText(config.fileRelay().host()); port.setText(Integer.toString(config.fileRelay().port()));
            draftReady = true;
        } finally { rendering = false; }
        updateDraft();
    }
    private void updateDraft() {
        mailbox.setError(null); host.setError(null); port.setError(null); candidate = null;
        try {
            if (mode.getCheckedRadioButtonId() == R.id.sharing_official) candidate = SharingServerConfig.official();
            else candidate = SharingServerConfig.custom(mailbox.getText().toString(), host.getText().toString(), port.getText().toString());
            effective.setText(getString(R.string.sharing_effective_pair, candidate.mailboxUrl(), candidate.mailbox().authority(), candidate.fileRelay().authority()));
        } catch (SharingServerConfig.Invalid invalid) {
            effective.setText(R.string.sharing_invalid_pair); showError(invalid);
        }
        controls();
        if (!loading && !saving && !loadFailed) {
            pendingFeedback = SharingServerSaveGate.isBusy();
            status.setText(pendingFeedback ? R.string.sharing_save_pending : R.string.sharing_draft_notice);
        }
    }
    private void controls() {
        final boolean enabled = !loading && !saving;
        findViewById(R.id.sharing_official).setEnabled(enabled); findViewById(R.id.sharing_custom).setEnabled(enabled);
        final boolean custom = mode.getCheckedRadioButtonId() == R.id.sharing_custom;
        mailbox.setEnabled(enabled && custom); host.setEnabled(enabled && custom); port.setEnabled(enabled && custom);
        findViewById(R.id.sharing_save).setEnabled(enabled && !SharingServerSaveGate.isBusy() && candidate != null);
        findViewById(R.id.sharing_restore).setEnabled(enabled && !SharingServerSaveGate.isBusy());
    }
    private void showError(SharingServerConfig.Invalid invalid) {
        final EditText field = invalid.field() == SharingServerConfig.Field.MAILBOX ? mailbox
                : invalid.field() == SharingServerConfig.Field.FILE_HOST ? host : port;
        final int text;
        if (invalid.problem() == SharingServerConfig.Problem.I2P_UNAVAILABLE) text = R.string.sharing_i2p_unavailable;
        else if (invalid.problem() == SharingServerConfig.Problem.TOO_LONG) text = invalid.field() == SharingServerConfig.Field.MAILBOX
                ? R.string.sharing_mailbox_too_long : invalid.field() == SharingServerConfig.Field.FILE_HOST
                ? R.string.sharing_host_too_long : R.string.sharing_port_invalid;
        else text = invalid.field() == SharingServerConfig.Field.MAILBOX ? R.string.sharing_mailbox_invalid
                : invalid.field() == SharingServerConfig.Field.FILE_HOST ? R.string.sharing_host_invalid : R.string.sharing_port_invalid;
        field.setError(getString(text));
    }
    private void save(boolean restore) {
        if (loading || saving) return;
        if (!restore) { updateDraft(); if (candidate == null) return; }
        final var captured = restore ? SharingServerConfig.official() : candidate;
        final Context application = getApplicationContext();
        final var lease = SharingServerSaveGate.tryAcquire();
        if (lease == null) { controls(); pendingFeedback = true; status.setText(R.string.sharing_save_pending); return; }
        try {
            saving = true; pendingFeedback = false;
            if (restore) setDraft(captured);
            controls(); status.setText(R.string.sharing_saving);
            files.execute(() -> {
                try {
                    boolean accepted = false;
                    try { accepted = SharedPreferencesUtils.setSharingServerConfig(application, captured); }
                    catch (RuntimeException failure) { /* Keep the previous atomic authority and show failure. */ }
                    final boolean result = accepted;
                    runOnUiThread(() -> {
                        if (!isSafeContext(this)) return;
                        saving = false;
                        if (result) { loadFailed = false; setDraft(captured); } else controls();
                        pendingFeedback = false;
                        status.setText(result ? R.string.sharing_saved : R.string.sharing_save_failed);
                    });
                } finally { lease.close(); }
            });
        } catch (RuntimeException refused) {
            lease.close(); saving = false; controls(); status.setText(R.string.sharing_save_failed);
        }
    }
}
