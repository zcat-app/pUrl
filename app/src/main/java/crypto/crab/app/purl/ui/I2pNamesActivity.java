package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import java.util.ArrayList;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.AndroidI2pNamingSession;
import crypto.crab.app.purl.i2p.I2pNamingCodec;
import crypto.crab.app.purl.i2p.I2pNamingSession;
import crypto.crab.app.purl.i2p.I2pNamingStore;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

/** Local trust management only. No controller, router, Visit, import, reset or network action. */
public final class I2pNamesActivity extends AppCompatActivity {
    private I2pNamingSession session;
    private I2pNamingSession.Editor editor;
    private I2pNamingSession.Watch watch;
    private EditText name, destination, provenance;
    private TextView status, selected, confirmation;
    private ListView entries;
    private I2pNamingCodec.Snapshot listed;
    private String selectedName;
    private boolean rendering, refreshRequested, emptyCommit;
    private long draftVersion, previewVersion = -1, commitVersion = -1;
    private final Runnable changed = () -> runOnUiThread(() -> {
        if (watch != null && isSafeContext(this)) render();
    });
    @Override protected void attachBaseContext(Context context) { super.attachBaseContext(updateBaseContextLocale(context)); }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved); ScreenCapturePolicy.attachActivity(this);
        if (Build.VERSION.SDK_INT < 30) WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.i2p_names_activity);
        final View root = findViewById(R.id.i2p_names_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            final var edges = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(edges.left, edges.top, edges.right, edges.bottom); return insets;
        });
        if (Build.VERSION.SDK_INT < 30) ViewCompat.requestApplyInsets(root);
        name = findViewById(R.id.i2p_names_name); destination = findViewById(R.id.i2p_names_destination);
        provenance = findViewById(R.id.i2p_names_provenance); status = findViewById(R.id.i2p_names_status);
        selected = findViewById(R.id.i2p_names_selected); confirmation = findViewById(R.id.i2p_names_confirmation);
        entries = findViewById(R.id.i2p_names_entries);
        session = AndroidI2pNamingSession.get(this);
        final var retained = getLastCustomNonConfigurationInstance();
        if (retained instanceof Retained) {
            final var value = (Retained) retained; editor = value.editor;
            draftVersion = value.draftVersion; previewVersion = value.previewVersion; commitVersion = value.commitVersion; emptyCommit = value.emptyCommit;
        } else editor = session.tryOpen();
        rendering = true;
        if (saved != null) {
            name.setText(saved.getString("names.name", "")); destination.setText(saved.getString("names.destination", ""));
            provenance.setText(saved.getString("names.provenance", "")); selectedName = saved.getString("names.selected");
        }
        rendering = false;
        final var edits = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!rendering) { draftVersion++; if (editor != null) editor.cancelPreview(); render(); }
            }
            @Override public void afterTextChanged(Editable s) { }
        };
        name.addTextChangedListener(edits); destination.addTextChangedListener(edits); provenance.addTextChangedListener(edits);
        entries.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        entries.setOnItemClickListener((parent, view, position, id) -> {
            if (listed == null || position >= listed.entries.size()) return;
            final var value = listed.entries.get(position).name;
            if (!value.equals(selectedName)) {
                selectedName = value; draftVersion++;
                if (editor != null) editor.cancelPreview();
            }
            showSelected();
        });
        findViewById(R.id.i2p_names_back).setOnClickListener(view -> finish());
        findViewById(R.id.i2p_names_refresh).setOnClickListener(view -> {
            refreshRequested = true;
            if (editor != null) editor.close();
            render();
        });
        findViewById(R.id.i2p_names_edit_selected).setOnClickListener(view -> {
            final var entry = selectedEntry(); if (entry == null) return;
            rendering = true;
            name.setText(entry.name); destination.setText(entry.destination); provenance.setText(entry.provenance);
            rendering = false; draftVersion++; if (editor != null) editor.cancelPreview(); render();
        });
        findViewById(R.id.i2p_names_setup_empty).setOnClickListener(view -> {
            if (editor == null) return;
            previewVersion = draftVersion;
            editor.preview(I2pNamingSession.Action.INITIALIZE_EMPTY, null, "", "", "");
            render();
        });
        findViewById(R.id.i2p_names_add).setOnClickListener(view -> preview(I2pNamingSession.Action.ADD));
        findViewById(R.id.i2p_names_replace).setOnClickListener(view -> preview(I2pNamingSession.Action.REPLACE));
        findViewById(R.id.i2p_names_delete).setOnClickListener(view -> {
            final var entry = selectedEntry(); if (entry == null) return;
            // Delete decision names the selected full record, never unvalidated editor text.
            previewVersion = draftVersion;
            editor.preview(I2pNamingSession.Action.DELETE, entry.name, entry.name, entry.destination, entry.provenance);
            render();
        });
        findViewById(R.id.i2p_names_confirm).setOnClickListener(view -> {
            if (editor != null && previewVersion == draftVersion) {
                final var exact = editor.view().confirmation;
                if (editor.accept(exact)) {
                    commitVersion = draftVersion; emptyCommit = exact.action == I2pNamingSession.Action.INITIALIZE_EMPTY;
                }
            }
            render();
        });
        findViewById(R.id.i2p_names_cancel).setOnClickListener(view -> { if (editor != null) editor.cancelPreview(); render(); });
        render();
    }
    @Override protected void onStart() { super.onStart(); watch = session.observe(changed); render(); }
    @Override protected void onStop() { if (watch != null) { watch.close(); watch = null; } super.onStop(); }
    @Override protected void onDestroy() {
        if (watch != null) watch.close();
        if (!isChangingConfigurations() && editor != null) editor.close();
        super.onDestroy();
    }
    private static final class Retained {
        final I2pNamingSession.Editor editor; final long draftVersion, previewVersion, commitVersion; final boolean emptyCommit;
        Retained(I2pNamesActivity activity) { editor = activity.editor; draftVersion = activity.draftVersion;
            previewVersion = activity.previewVersion; commitVersion = activity.commitVersion; emptyCommit = activity.emptyCommit; }
    }
    @Override public Object onRetainCustomNonConfigurationInstance() { return new Retained(this); }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString("names.name", name.getText().toString()); out.putString("names.destination", destination.getText().toString());
        out.putString("names.provenance", provenance.getText().toString()); out.putString("names.selected", selectedName);
        super.onSaveInstanceState(out);
    }
    @Override protected void onRestoreInstanceState(Bundle saved) {
        rendering = true;
        try { super.onRestoreInstanceState(saved); } finally { rendering = false; }
        render(); // Framework field restoration is not a new user edit or a trust decision.
    }
    private void preview(I2pNamingSession.Action action) {
        if (editor == null) return;
        previewVersion = draftVersion;
        editor.preview(action, selectedName, name.getText().toString(), destination.getText().toString(), provenance.getText().toString());
        render();
    }
    private I2pNamingCodec.Entry selectedEntry() {
        if (listed != null) for (final var entry : listed.entries) if (entry.name.equals(selectedName)) return entry;
        return null;
    }
    private String identity(I2pNamingCodec.Entry entry) {
        return getString(R.string.i2p_names_identity, entry.name, entry.destination, entry.standardB32, entry.provenance);
    }
    private void showSelected() {
        final var entry = selectedEntry(); selected.setText(entry == null ? getString(R.string.i2p_names_none) : identity(entry));
    }
    private void render() {
        if (refreshRequested && !session.isBusy() && !session.isWriterBlocked()) {
            refreshRequested = false; editor = session.tryOpen();
        }
        final var view = editor == null ? null : editor.view();
        final boolean available = view != null && !editor.isWorking()
                && (view.phase == I2pNamingSession.Phase.READY || view.phase == I2pNamingSession.Phase.INVALID)
                && (view.status == I2pNamingStore.Status.PRESENT || view.status == I2pNamingStore.Status.NEVER_INITIALIZED);
        if (view != null && view.snapshot != listed) {
            listed = view.snapshot; final var names = new ArrayList<String>(); int index = 0;
            if (listed != null) for (int i = 0; i < listed.entries.size(); i++) {
                names.add(listed.entries.get(i).name); if (names.get(i).equals(selectedName)) index = i;
            }
            rendering = true;
            entries.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_single_choice, names));
            if (!names.isEmpty()) { selectedName = names.get(index); entries.setItemChecked(index, true); }
            else selectedName = null;
            rendering = false; showSelected();
        }
        if (view != null && view.phase == I2pNamingSession.Phase.CONFIRMING && !editor.isWorking()
                && previewVersion != draftVersion) { editor.cancelPreview(); return; }
        final var exact = view == null ? null : view.confirmation;
        final boolean confirming = exact != null && previewVersion == draftVersion;
        confirmation.setVisibility(confirming ? View.VISIBLE : View.GONE);
        if (confirming && exact.action == I2pNamingSession.Action.INITIALIZE_EMPTY) {
            confirmation.setText(R.string.i2p_names_empty_consent);
        } else if (confirming) {
            final int action = exact.action == I2pNamingSession.Action.ADD ? R.string.i2p_names_add
                    : exact.action == I2pNamingSession.Action.REPLACE ? R.string.i2p_names_replace : R.string.i2p_names_delete;
            final var old = exact.oldEntry == null ? getString(R.string.i2p_names_none) : identity(exact.oldEntry);
            final var next = exact.newEntry == null ? getString(R.string.i2p_names_none) : identity(exact.newEntry);
            confirmation.setText(getString(R.string.i2p_names_confirmation, getString(action), old, next));
        }
        final boolean firstUse = available && view.status == I2pNamingStore.Status.NEVER_INITIALIZED;
        findViewById(R.id.i2p_names_setup_empty).setVisibility(firstUse ? View.VISIBLE : View.GONE);
        findViewById(R.id.i2p_names_setup_empty).setEnabled(firstUse);
        ((TextView) findViewById(R.id.i2p_names_confirm)).setText(confirming
                && exact.action == I2pNamingSession.Action.INITIALIZE_EMPTY
                ? R.string.i2p_names_empty_accept : R.string.i2p_names_confirm);
        findViewById(R.id.i2p_names_add).setEnabled(available);
        findViewById(R.id.i2p_names_replace).setEnabled(available && selectedEntry() != null);
        findViewById(R.id.i2p_names_delete).setEnabled(available && selectedEntry() != null);
        findViewById(R.id.i2p_names_edit_selected).setEnabled(selectedEntry() != null && !confirming);
        findViewById(R.id.i2p_names_confirm).setVisibility(confirming ? View.VISIBLE : View.GONE);
        findViewById(R.id.i2p_names_cancel).setVisibility(confirming ? View.VISIBLE : View.GONE);
        findViewById(R.id.i2p_names_confirm).setEnabled(confirming && !editor.isWorking());
        findViewById(R.id.i2p_names_cancel).setEnabled(confirming && !editor.isWorking());
        findViewById(R.id.i2p_names_refresh).setEnabled(!session.isWriterBlocked()
                && (view == null ? !session.isBusy() : !editor.isWorking() && view.phase != I2pNamingSession.Phase.CONFIRMING));
        // Invalid feedback stays inline in this protected Activity; setError opens a separate framework popup.
        final int message;
        if (session.isWriterBlocked()) message = R.string.i2p_names_close_failed;
        else if (view == null) message = session.isBusy() ? R.string.i2p_names_busy : R.string.i2p_names_refresh_needed;
        else switch (view.phase) {
            case READING: message = R.string.i2p_names_loading; break;
            case PREPARING: message = R.string.i2p_names_loading; break;
            case CONFIRMING: message = exact != null && exact.action == I2pNamingSession.Action.INITIALIZE_EMPTY
                    ? R.string.i2p_names_empty_review : R.string.i2p_names_review; break;
            case COMMITTING: message = R.string.i2p_names_saving; break;
            case COMMITTED: message = commitVersion != draftVersion ? R.string.i2p_names_draft
                    : emptyCommit ? R.string.i2p_names_empty_saved : R.string.i2p_names_saved; break;
            case INVALID: message = R.string.i2p_names_invalid; break;
            case STALE: message = R.string.i2p_names_stale; break;
            case UNCERTAIN: message = R.string.i2p_names_uncertain; break;
            case ROUTE_BLOCKED: message = R.string.i2p_names_route_blocked; break;
            case CLOSE_FAILED: message = R.string.i2p_names_close_failed; break;
            case UNAVAILABLE: message = R.string.i2p_names_unavailable; break;
            case CLOSED: message = R.string.i2p_names_refresh_needed; break;
            default: message = view.status == I2pNamingStore.Status.NEVER_INITIALIZED ? R.string.i2p_names_never
                    : view.status == I2pNamingStore.Status.CORRUPT ? R.string.i2p_names_corrupt
                    : view.status == I2pNamingStore.Status.AMBIGUOUS ? R.string.i2p_names_ambiguous
                    : view.status == I2pNamingStore.Status.UNAVAILABLE ? R.string.i2p_names_unavailable : R.string.i2p_names_local;
        }
        status.setText(getString(message) + (view != null && view.snapshot != null
                ? "\n" + getString(R.string.i2p_names_generation, view.snapshot.generation) : ""));
    }
}
