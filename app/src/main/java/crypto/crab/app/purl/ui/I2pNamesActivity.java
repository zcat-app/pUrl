package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ContentInfoCompat;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import java.util.List;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.AndroidI2pNamingSession;
import crypto.crab.app.purl.i2p.I2pNamingCodec;
import crypto.crab.app.purl.i2p.I2pNamingSession;
import crypto.crab.app.purl.i2p.I2pNamingStore;
import crypto.crab.app.purl.ui.web.I2pRoutePolicy;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

// Presentation (rows, review wells, reading gate, dock, counters, scrolling, disabled looks) only: acceptance remains the existing Editor's
// exact-candidate check; no placement or readability state here can grant, widen or replay naming authority.

/** Local trust management only. No controller, router, Visit, import, reset or network action. */
public final class I2pNamesActivity extends crypto.crab.app.purl.ui.AppearanceActivity {
    private I2pNamingSession session;
    private I2pNamingSession.Editor editor;
    private I2pNamingSession.Watch watch;
    private EditText name, destination, provenance;
    private TextView status, confirmation, generation;
    private TextView selected;
    private ListView entries;
    private ScrollView scroll;
    private View reviewFrame, dock, selectionBlock;
    private ViewGroup dockSlot, dockInline, oldContainer, newContainer;
    private TextView dockHint, reviewTitle, reviewKicker, destinationCount, derived, selectedLabel;
    private Drawable dockBackground;
    private int dockPadStart, dockPadEnd;
    private Boolean dockIsInline;
    private int confirmKey = -1;
    /** The exact immutable candidate whose wells are on screen; accept is only ever offered for this object. */
    private I2pNamingSession.Confirmation shown;
    private boolean zorro, gated, reviewRead, pasteInFlight, reviewPositionPending;
    private long navigationEpoch;
    private OneShotPreDrawListener reviewPosition;
    /** Where the Destination field's text came from: only an insertion that supplied the whole field is PURE; text pasted into other text is PARTIAL. */
    private static final int PASTE_NONE = 0, PASTE_PURE = 1, PASTE_PARTIAL = 2;
    private int destinationPaste = PASTE_NONE;
    private int fittedWidth = -1;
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
        for (final EditText field : new EditText[]{name, destination, provenance}) enableDraftViewportScrolling(field);
        selected = findViewById(R.id.i2p_names_selected); selectionBlock = findViewById(R.id.i2p_names_selection_block); confirmation = findViewById(R.id.i2p_names_confirmation);
        entries = findViewById(R.id.i2p_names_entries); generation = findViewById(R.id.i2p_names_generation);
        scroll = findViewById(R.id.i2p_names_scroll); reviewFrame = findViewById(R.id.i2p_names_review_frame);
        zorro = AppearanceActivity.isZorro(this);
        dock = findViewById(R.id.i2p_names_dock); dockSlot = findViewById(R.id.i2p_names_dock_slot); dockInline = findViewById(R.id.i2p_names_dock_inline);
        dockHint = findViewById(R.id.i2p_names_dock_hint); dockBackground = dock.getBackground(); dockPadStart = dock.getPaddingLeft(); dockPadEnd = dock.getPaddingRight();
        oldContainer = findViewById(R.id.i2p_names_old_container); newContainer = findViewById(R.id.i2p_names_new_container);
        reviewTitle = findViewById(R.id.i2p_names_review_title); reviewKicker = findViewById(R.id.i2p_names_review_kicker);
        destinationCount = findViewById(R.id.i2p_names_destination_count); derived = findViewById(R.id.i2p_names_derived);
        selectedLabel = findViewById(R.id.i2p_names_selected_name);
        for (int id : new int[] {R.id.i2p_names_setup_empty, R.id.i2p_names_add_entry, R.id.i2p_names_edit_selected,
                R.id.i2p_names_delete, R.id.i2p_names_add, R.id.i2p_names_replace, R.id.i2p_names_confirm, R.id.i2p_names_cancel}) I2pNamesButtons.remember(findViewById(id));
        markVisitRail();
        // The reading gate and the dock position only ever follow layout/scroll; they decide what is OFFERED, never what the Editor accepts.
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> updateGate());
        scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b <= t) return;
            for (final EditText field : new EditText[]{name, destination, provenance}) {
                final int usable = (b - t) * 45 / 100 - field.getCompoundPaddingTop() - field.getCompoundPaddingBottom();
                final int lines = Math.max(2, Math.min(field == name ? 3 : 5, usable / Math.max(1, field.getLineHeight())));
                if (field.getMaxLines() != lines) field.setMaxLines(lines);
            }
        });
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { // only a real size change re-places the dock; the gate only reads positions
            if (r - l != or - ol || b - t != ob - ot) v.post(this::placeDock);
            v.post(this::updateGate);
        });
        // A paste is only recorded when the framework reports the clipboard as the source of the inserted text.
        ViewCompat.setOnReceiveContentListener(destination, new String[] {"text/*"}, (view, payload) -> {
            if (payload.getSource() == ContentInfoCompat.SOURCE_CLIPBOARD) { pasteInFlight = true; view.post(() -> pasteInFlight = false); }
            return payload;
        });
        entries.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> { if (r - l != fittedWidth || wantedListHeight() != b - t) view.post(this::fitEntries); }); // never resize from inside the layout pass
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
            destinationPaste = destination.length() > 0 ? saved.getInt("names.paste", PASTE_NONE) : PASTE_NONE;
        }
        rendering = false;
        final var edits = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!rendering) {
                    // Attributed to the clipboard only while the framework's own paste call is inserting (same message); any later edit is not a paste.
                    // The whole field is "pasted" only when that insertion covers all of it; pasting into other text is reported as partial.
                    if (s == destination.getText()) destinationPaste = !pasteInFlight || s.length() == 0 ? PASTE_NONE
                            : start == 0 && count == s.length() ? PASTE_PURE : PASTE_PARTIAL;
                    draftVersion++; if (editor != null) editor.cancelPreview(); render();
                }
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
            refreshRows(); showSelected(); entries.post(this::fitEntries);
        });
        findViewById(R.id.i2p_names_back).setOnClickListener(view -> finish());
        findViewById(R.id.i2p_names_refresh).setOnClickListener(view -> {
            refreshRequested = true;
            if (editor != null) editor.close();
            render();
        });
        findViewById(R.id.i2p_names_edit_selected).setOnClickListener(view -> {
            if (copySelectedToDraft()) { destination.requestFocus(); revealDraft(); }
        });
        final var addEntry = findViewById(R.id.i2p_names_add_entry);
        if (addEntry != null) addEntry.setOnClickListener(view -> { name.requestFocus(); revealDraft(); });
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
            // Only the candidate whose wells are displayed, and only the Editor's own exact-candidate check, can accept.
            if (editor != null && previewVersion == draftVersion && shown != null && editor.view().confirmation == shown && (!gated || reviewRead)) {
                final var exact = shown;
                if (editor.accept(exact)) {
                    commitVersion = draftVersion; emptyCommit = exact.action == I2pNamingSession.Action.INITIALIZE_EMPTY;
                }
            }
            render();
        });
        findViewById(R.id.i2p_names_cancel).setOnClickListener(view -> { if (editor != null) editor.cancelPreview(); render(); });
        render();
    }
    @Override protected void onStart() { super.onStart(); watch = session.observe(changed); render(); if (reviewPositionPending) revealReview(); }
    @Override protected void onStop() { if (watch != null) { watch.close(); watch = null; } super.onStop(); }
    @Override protected void onDestroy() {
        invalidateNavigation();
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
        out.putString("names.provenance", provenance.getText().toString()); out.putString("names.selected", selectedName); out.putInt("names.paste", destinationPaste);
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
    private void showSelected() {
        final var entry = selectedEntry();
        // The record is exactly the canonical identity text; the name and b32 only carry break opportunities (spans over characters that already exist).
        if (entry == null) selected.setText(R.string.i2p_names_none);
        else selected.setText(I2pNameBreaks.format(this, R.string.i2p_names_identity, I2pNameBreaks.value(entry.name), entry.destination,
                I2pNameBreaks.value(entry.standardB32), entry.provenance), TextView.BufferType.SPANNABLE);
        selectedLabel.setVisibility(entry == null ? View.GONE : View.VISIBLE);
        if (entry != null) selectedLabel.setText(I2pNameBreaks.format(this, R.string.i2p_names_selected_name, I2pNameBreaks.value(entry.name)));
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
            listed = view.snapshot; final List<I2pNamingCodec.Entry> rows = listed == null ? List.of() : listed.entries; int index = 0;
            for (int i = 0; i < rows.size(); i++) if (rows.get(i).name.equals(selectedName)) index = i;
            rendering = true;
            fittedWidth = -1;
            entries.setAdapter(new Rows(rows));
            if (!rows.isEmpty()) { selectedName = rows.get(index).name; entries.setItemChecked(index, true); }
            else selectedName = null;
            // No accepted mapping: the bordered/carded container would be a blank bar above "None", so it is drawn only while it has rows.
            findViewById(R.id.i2p_names_entries_frame).setVisibility(rows.isEmpty() ? View.GONE : View.VISIBLE);
            selectionBlock.setVisibility(rows.isEmpty() ? View.GONE : View.VISIBLE); // no rows: no selected record and no selection commands to offer
            rendering = false; showSelected(); entries.post(this::fitEntries);
        }
        if (view != null && view.phase == I2pNamingSession.Phase.CONFIRMING && !editor.isWorking()
                && previewVersion != draftVersion) { editor.cancelPreview(); return; }
        final var exact = view == null ? null : view.confirmation;
        final boolean confirming = exact != null && previewVersion == draftVersion;
        confirmation.setVisibility(confirming ? View.VISIBLE : View.GONE);
        reviewFrame.setVisibility(confirming ? View.VISIBLE : View.GONE);
        dock.setVisibility(confirming ? View.VISIBLE : View.GONE);
        if (zorro) { // Zorro's review replaces the page (its original shows the notice and the review only); Cancel brings everything back
            findViewById(R.id.i2p_names_section).setVisibility(confirming ? View.GONE : View.VISIBLE);
            findViewById(R.id.i2p_names_draft_panel).setVisibility(confirming ? View.GONE : View.VISIBLE);
        }
        if (confirming && exact != shown) bindReview(exact);
        if (!confirming && shown != null) { invalidateNavigation(); shown = null; gated = false; }
        final boolean firstUse = available && view.status == I2pNamingStore.Status.NEVER_INITIALIZED;
        findViewById(R.id.i2p_names_setup_empty).setVisibility(firstUse ? View.VISIBLE : View.GONE);
        findViewById(R.id.i2p_names_setup_empty).setEnabled(firstUse);
        final var acceptText = getString(!confirming ? R.string.i2p_names_confirm : exact.action == I2pNamingSession.Action.INITIALIZE_EMPTY ? R.string.i2p_names_empty_accept
                : exact.action == I2pNamingSession.Action.DELETE ? R.string.i2p_names_delete_accept : R.string.i2p_names_confirm);
        final var acceptView = (TextView) findViewById(R.id.i2p_names_confirm);
        if (!acceptText.contentEquals(acceptView.getText())) acceptView.setText(acceptText);
        final boolean chosen = selectedEntry() != null;
        // One truthful reason per unavailable command: hourglass = turns on later, lock = not available in this storage/owner state.
        final var blocked = why(view, confirming);
        enable(R.id.i2p_names_add_entry, available, blocked);
        updateDraftFacts();
        final var mascot = findViewById(R.id.i2p_names_mascot);
        if (mascot != null) mascot.setVisibility(firstUse || confirming && exact.action == I2pNamingSession.Action.INITIALIZE_EMPTY ? View.VISIBLE : View.GONE);
        enable(R.id.i2p_names_add, available, blocked);
        enable(R.id.i2p_names_replace, available && chosen, available ? DisabledActionStyle.Kind.LATER : blocked);
        enable(R.id.i2p_names_delete, available && chosen, available ? DisabledActionStyle.Kind.LATER : blocked);
        enable(R.id.i2p_names_edit_selected, chosen && !confirming, chosen || available ? DisabledActionStyle.Kind.LATER : blocked);
        findViewById(R.id.i2p_names_confirm).setVisibility(confirming ? View.VISIBLE : View.GONE);
        findViewById(R.id.i2p_names_cancel).setVisibility(confirming ? View.VISIBLE : View.GONE);
        applyConfirmState(confirming && !editor.isWorking(), confirming && exact.action == I2pNamingSession.Action.DELETE);
        findViewById(R.id.i2p_names_cancel).setEnabled(confirming && !editor.isWorking()); // Cancel never waits on reading
        final boolean canRefresh = !session.isWriterBlocked()
                && (view == null ? !session.isBusy() : !editor.isWorking() && view.phase != I2pNamingSession.Phase.CONFIRMING);
        findViewById(R.id.i2p_names_refresh).setEnabled(canRefresh);
        findViewById(R.id.i2p_names_refresh).setAlpha(canRefresh ? 1f : 0.45f); // The reason is the live status line below.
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
            case INVALID: message = view.invalidReason == I2pNamingSession.InvalidReason.UNCHANGED
                    ? R.string.i2p_names_unchanged : R.string.i2p_names_invalid; break;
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
        status.setText(message);
        generation.setVisibility(view != null && view.snapshot != null ? View.VISIBLE : View.GONE);
        if (view != null && view.snapshot != null) generation.setText(getString(R.string.i2p_names_generation, view.snapshot.generation));
    }
    private void enable(int id, boolean enabled, DisabledActionStyle.Kind reason) {
        final var button = findViewById(id); if (button == null) return;
        button.setEnabled(enabled);
        I2pNamesButtons.state(button, zorro, enabled, reason);
    }
    /** Why commands are off when the owner state (not a missing selection) is the cause: storage trouble is a lock, working/pending is "later". */
    private DisabledActionStyle.Kind why(I2pNamingSession.View view, boolean confirming) {
        if (session.isWriterBlocked()) return DisabledActionStyle.Kind.UNAVAILABLE;
        if (view == null) return session.isBusy() ? DisabledActionStyle.Kind.LATER : DisabledActionStyle.Kind.UNAVAILABLE;
        if (confirming || editor.isWorking()) return DisabledActionStyle.Kind.LATER;
        switch (view.phase) {
            case READING: case PREPARING: case COMMITTING: case CONFIRMING: case COMMITTED: return DisabledActionStyle.Kind.LATER;
            case READY: case INVALID: return view.status == I2pNamingStore.Status.PRESENT || view.status == I2pNamingStore.Status.NEVER_INITIALIZED
                    ? DisabledActionStyle.Kind.LATER : DisabledActionStyle.Kind.UNAVAILABLE;
            default: return DisabledActionStyle.Kind.UNAVAILABLE;
        }
    }
    // The same touch ownership as the cleaning editor: default TextView still owns
    // clicks, editing and selection; only interception by the surrounding page changes.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void enableDraftViewportScrolling(final TextView field) {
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

    /** Navigation belongs to one draft/review presentation, never a later confirmation. */
    private void invalidateNavigation() {
        navigationEpoch++;
        reviewPositionPending = false;
        if (reviewPosition != null) { reviewPosition.removeListener(); reviewPosition = null; }
    }
    /** Position the newly laid-out review before its scroll events can count as reading. */
    private void revealReview() {
        if (shown == null || !reviewPositionPending) return;
        if (reviewPosition != null) reviewPosition.removeListener();
        final long epoch = navigationEpoch;
        final var exact = shown;
        reviewPosition = OneShotPreDrawListener.add(scroll, () -> {
            if (epoch != navigationEpoch || shown != exact || !isSafeContext(this)) return;
            reviewPosition = null;
            placeDock();
            final var area = new Rect(0, 0, reviewFrame.getWidth(), reviewFrame.getHeight());
            scroll.offsetDescendantRectToMyCoords(reviewFrame, area);
            scroll.scrollTo(0, Math.max(0, area.top - Math.round(8 * getResources().getDisplayMetrics().density)));
            if (findViewById(R.id.i2p_names_root).isLayoutRequested()
                    || scroll.isLayoutRequested() || reviewFrame.isLayoutRequested()) {
                revealReview(); // Dock placement may require another layout; no time-based gate.
                return;
            }
            // The review is inserted above Clear's draft. A screen reader otherwise keeps
            // its focus on the now-disabled Replace button and can scroll back to it.
            final var accessibility = (android.view.accessibility.AccessibilityManager)
                    getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (accessibility != null && accessibility.isEnabled() && accessibility.isTouchExplorationEnabled())
                reviewTitle.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
            reviewPositionPending = false;
            updateGate();
        });
    }
    private boolean copySelectedToDraft() {
        final var entry = selectedEntry(); if (entry == null) return false;
        rendering = true;
        name.setText(entry.name); destination.setText(entry.destination); provenance.setText(entry.provenance);
        destinationPaste = PASTE_NONE; // copied from the accepted record, never a paste
        rendering = false; draftVersion++; if (editor != null) editor.cancelPreview(); render();
        return true;
    }
    private void revealDraft() {
        final long epoch = ++navigationEpoch;
        final var panel = findViewById(R.id.i2p_names_draft_panel);
        scroll.post(() -> {
            if (epoch != navigationEpoch || shown != null || !isSafeContext(this)) return;
            final var area = new Rect(0, 0, panel.getWidth(), panel.getHeight());
            scroll.offsetDescendantRectToMyCoords(panel, area);
            scroll.scrollTo(0, Math.max(0, area.top - Math.round(8 * getResources().getDisplayMetrics().density)));
        });
    }
    /** Clear's rail marks the Visit section (I2P names belong under Visit); the shared binder only knows the four root screens. */
    private void markVisitRail() {
        final var visit = findViewById(R.id.nav_browse);
        if (visit == null) return;
        visit.setSelected(true);
        if (visit instanceof android.widget.CompoundButton radio) radio.setChecked(true);
        visit.setStateDescription(getString(R.string.appearance_selected));
    }
    /** Facts derived from the actual draft only: its length, and the standard b32 the production decoder derives from it. */
    private void updateDraftFacts() {
        final String text = destination.getText().toString();
        destinationCount.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        destinationCount.setText(getString(destinationPaste == PASTE_PURE ? R.string.i2p_names_count_pasted : destinationPaste == PASTE_PARTIAL ? R.string.i2p_names_count_partial
                : R.string.i2p_names_count, text.length()));
        String b32 = null;
        if (!text.isEmpty() && text.length() <= 8194) {
            try { b32 = I2pRoutePolicy.validateMapping("x.i2p", text); } catch (java.io.IOException | RuntimeException invalid) { b32 = null; }
        }
        if (b32 == null) { derived.setText(R.string.i2p_names_derived_none); derived.setContentDescription(null); return; }
        // Prose in the prose font; only the b32 value is monospace. The text is the exact sentence; the b32 only carries break opportunities.
        final var sentence = I2pNameBreaks.format(this, R.string.i2p_names_derived, I2pNameBreaks.value(b32));
        final int at = sentence.toString().lastIndexOf(b32);
        if (at >= 0) sentence.setSpan(new android.text.style.TypefaceSpan("monospace"), at, at + b32.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        derived.setText(sentence);
    }
    private void addNone(ViewGroup container, int text) {
        final var none = new TextView(this);
        none.setText(text); none.setTextSize(16);
        none.setTextColor(AppearanceResources.color(this, R.attr.purlText));
        if (zorro) { none.setBackgroundResource(R.drawable.e_bg_well); final int pad = Math.round(12 * getResources().getDisplayMetrics().density); none.setPadding(pad, pad, pad, pad); }
        container.addView(none, new ViewGroup.LayoutParams(-1, -2));
    }
    private void addEntryWell(ViewGroup container, I2pNamingCodec.Entry entry) {
        final var well = getLayoutInflater().inflate(AppearanceActivity.skinLayout(this, R.layout.i2p_names_review_entry), container, false);
        // Selectable identity views hold exactly the canonical value (no label prefix, no added character): every framework path reads the value itself.
        ((TextView) well.findViewById(R.id.i2p_names_entry_name_label)).setText(R.string.i2p_names_r_name);
        ((TextView) well.findViewById(R.id.i2p_names_entry_name)).setText(I2pNameBreaks.text(entry.name), TextView.BufferType.SPANNABLE);
        ((TextView) well.findViewById(R.id.i2p_names_entry_dest_label)).setText(getString(R.string.i2p_names_r_dest, entry.destination.length()));
        ((TextView) well.findViewById(R.id.i2p_names_entry_dest)).setText(entry.destination);
        ((TextView) well.findViewById(R.id.i2p_names_entry_b32_label)).setText(R.string.i2p_names_r_b32);
        ((TextView) well.findViewById(R.id.i2p_names_entry_b32)).setText(I2pNameBreaks.text(entry.standardB32), TextView.BufferType.SPANNABLE);
        ((TextView) well.findViewById(R.id.i2p_names_entry_prov_label)).setText(R.string.i2p_names_r_prov);
        // An empty provenance stays an empty selectable value; the separate non-selectable marker says so (a literal "None" provenance is different data).
        final var prov = (TextView) well.findViewById(R.id.i2p_names_entry_prov);
        prov.setText(entry.provenance); prov.setVisibility(entry.provenance.isEmpty() ? View.GONE : View.VISIBLE);
        well.findViewById(R.id.i2p_names_entry_prov_none).setVisibility(entry.provenance.isEmpty() ? View.VISIBLE : View.GONE);
        container.addView(well);
    }
    /** Shows the exact candidate: separate Old/New wells (full Destination, standard b32, provenance) and the trust text for this action. */
    private void bindReview(I2pNamingSession.Confirmation exact) {
        invalidateNavigation();
        shown = exact; reviewRead = false; reviewPositionPending = true;
        // The old editor's bottom offset must not become a read event in the new review.
        if (zorro) scroll.scrollTo(0, 0);
        oldContainer.removeAllViews(); newContainer.removeAllViews();
        final boolean first = exact.action == I2pNamingSession.Action.INITIALIZE_EMPTY;
        final int visibility = first ? View.GONE : View.VISIBLE;
        for (int id : new int[] {R.id.i2p_names_old_label, R.id.i2p_names_new_label}) findViewById(id).setVisibility(visibility);
        oldContainer.setVisibility(visibility); newContainer.setVisibility(visibility);
        if (first) {
            reviewTitle.setText(R.string.i2p_names_setup_title); reviewTitle.setContentDescription(null);
            reviewKicker.setText(R.string.i2p_names_first_use); reviewKicker.setVisibility(zorro ? View.VISIBLE : View.GONE);
            confirmation.setText(R.string.i2p_names_empty_consent);
            gated = false;
        } else {
            final var subject = exact.newEntry != null ? exact.newEntry.name : exact.oldEntry.name;
            final boolean add = exact.action == I2pNamingSession.Action.ADD, delete = exact.action == I2pNamingSession.Action.DELETE;
            final int titleRes = add ? R.string.i2p_names_title_add : delete ? R.string.i2p_names_title_delete : R.string.i2p_names_title_replace;
            reviewTitle.setText(I2pNameBreaks.format(this, titleRes, I2pNameBreaks.value(subject))); // exact title text; the name only carries break opportunities
            reviewKicker.setText(getString(R.string.i2p_names_kicker, getString(add ? R.string.i2p_names_add : delete ? R.string.i2p_names_delete : R.string.i2p_names_replace)));
            reviewKicker.setVisibility(zorro ? View.VISIBLE : View.GONE);
            if (exact.oldEntry == null) addNone(oldContainer, R.string.i2p_names_none); else addEntryWell(oldContainer, exact.oldEntry);
            if (exact.newEntry == null) addNone(newContainer, R.string.i2p_names_removed); else addEntryWell(newContainer, exact.newEntry);
            confirmation.setText(delete ? R.string.i2p_names_warn_delete : R.string.i2p_names_warn);
            // Zorro offers Accept only after each shown mapping has been scrolled through (presentation only; Cancel is never gated).
            gated = zorro;
            final int mappings = (exact.oldEntry != null ? 1 : 0) + (exact.newEntry != null ? 1 : 0);
            if (dockHint != null) dockHint.setText(mappings == 2 ? R.string.i2p_names_gate_both : R.string.i2p_names_gate_one);
        }
        final var icon = findViewById(R.id.i2p_names_review_icon);
        if (icon != null) icon.setVisibility(exact.action == I2pNamingSession.Action.DELETE ? View.VISIBLE : View.GONE);
        if (!zorro && reviewFrame instanceof MaterialCardView card) {
            final boolean delete = exact.action == I2pNamingSession.Action.DELETE;
            card.setCardBackgroundColor(getColor(delete ? R.color.b_error_container : R.color.b_primary_soft));
            card.setStrokeColor(getColor(delete ? R.color.b_error : R.color.b_primary));
            final int ink = getColor(delete ? R.color.b_on_error_container : R.color.b_on_bg);
            reviewTitle.setTextColor(ink); confirmation.setTextColor(ink);
        }
        // End editing before positioning the review: retained input/IME focus must not
        // pull the viewport back to a long field after the new card has been laid out.
        reviewTitle.setFocusableInTouchMode(true);
        reviewTitle.requestFocus();
        WindowCompat.getInsetsController(getWindow(), reviewTitle).hide(WindowInsetsCompat.Type.ime());
        revealReview();
    }
    /** Accept is offered when the exact candidate is shown and (Zorro) has been read; the Editor still decides whether it is acceptable. */
    private void applyConfirmState(boolean base, boolean delete) {
        final var accept = (MaterialButton) findViewById(R.id.i2p_names_confirm);
        final boolean enabled = base && (!gated || reviewRead);
        final int key = (enabled ? 1 : 0) | (delete ? 2 : 0) | (zorro ? 4 : 0) | (base && gated && !reviewRead ? 8 : 0);
        if (key == confirmKey) return; // unchanged presentation: no icon/enable churn (and no relayout request)
        confirmKey = key;
        accept.setEnabled(enabled); // Waiting to be read or for the owner is "turns on later"; the enabled look is the action's own (error for Delete).
        I2pNamesButtons.accept(accept, zorro, enabled, delete, DisabledActionStyle.Kind.LATER);
        if (dockHint != null) dockHint.setVisibility(base && gated && !reviewRead ? View.VISIBLE : View.GONE);
    }
    /** A mapping counts as read once the viewport has reached its end (a well taller than the window is scrolled through). */
    private void updateGate() {
        if (!gated || reviewRead || shown == null || reviewPositionPending) return;
        final int bottom = scroll.getScrollY() + scroll.getHeight() - scroll.getPaddingBottom();
        for (final ViewGroup container : new ViewGroup[] {oldContainer, newContainer}) {
            if (container.getChildCount() == 0 || container.getHeight() == 0) { if (container.getChildCount() > 0) return; continue; }
            final View mapping = container.getChildAt(0);
            if (mapping instanceof android.widget.TextView) continue; // "None": nothing to read
            if (mapping.getHeight() <= 0) return;
            // The last value (including an explicit empty-source marker) must be
            // visible. Decorative well padding is not another part of the mapping.
            final var area = new Rect(0, 0, mapping.getWidth(), mapping.getHeight() - mapping.getPaddingBottom());
            scroll.offsetDescendantRectToMyCoords(mapping, area);
            if (area.bottom > bottom + 1) return;
        }
        reviewRead = true;
        render();
    }
    /** Zorro's dock is a bottom bar; when it would take over a short window it sits at the end of the review instead (Cancel stays reachable). */
    private void placeDock() {
        if (dockSlot == null || dockInline == null || shown == null) return;
        final var root = findViewById(R.id.i2p_names_root);
        if (root.getHeight() <= 0 || root.getWidth() <= 0) return;
        dock.measure(View.MeasureSpec.makeMeasureSpec(root.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        final boolean inline = dock.getMeasuredHeight() > root.getHeight() * 0.4f;
        final ViewGroup target = inline ? dockInline : dockSlot;
        if (dockIsInline != null && dockIsInline == inline && dock.getParent() == target) return; // idempotent: no relayout request
        dockIsInline = inline;
        if (dock.getParent() != target) {
            ((ViewGroup) dock.getParent()).removeView(dock); target.addView(dock);
        }
        dock.setBackground(inline ? null : dockBackground);
        dock.setPadding(inline ? 0 : dockPadStart, dock.getPaddingTop(), inline ? 0 : dockPadEnd, dock.getPaddingBottom());
    }
    /** Height of the list when every row is laid out (rows + dividers + padding), or -1 while some row is not. */
    private int wantedListHeight() {
        final var adapter = entries.getAdapter();
        if (adapter == null || adapter.getCount() == 0 || entries.getChildCount() != adapter.getCount()) return -1;
        int total = entries.getPaddingTop() + entries.getPaddingBottom() + entries.getDividerHeight() * (adapter.getCount() - 1);
        for (int i = 0; i < entries.getChildCount(); i++) total += entries.getChildAt(i).getHeight();
        return total;
    }
    /**
     * Complete-list height: a ListView measured inside a ScrollView shows one row, and every accepted mapping must stay reachable.
     * Sized from a measurement of every row first, then corrected from the rows the list really laid out (a chosen row is taller).
     */
    private void fitEntries() {
        final var adapter = entries.getAdapter();
        if (adapter == null || adapter.getCount() == 0 || entries.getWidth() <= 0) return;
        fittedWidth = entries.getWidth();
        final int wanted = wantedListHeight();
        int total = wanted;
        if (total < 0) {
            final int width = entries.getWidth() - entries.getPaddingLeft() - entries.getPaddingRight();
            total = entries.getPaddingTop() + entries.getPaddingBottom() + entries.getDividerHeight() * (adapter.getCount() - 1);
            for (int i = 0; i < adapter.getCount(); i++) {
                final var row = adapter.getView(i, null, entries);
                row.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                total += row.getMeasuredHeight();
            }
            if (total <= entries.getHeight()) total = entries.getHeight() + 1; // still short: grow until every row is laid out
        }
        final var params = entries.getLayoutParams();
        if (params.height != total) { params.height = total; entries.setLayoutParams(params); }
    }
    private void refreshRows() {
        for (int i = 0; i < entries.getChildCount(); i++) ((Rows) entries.getAdapter()).bind(entries.getChildAt(i), entries.getFirstVisiblePosition() + i);
    }
    /** One row per accepted mapping. Selection is the ListView's own single choice; the row only draws it (state text for TalkBack too). */
    private final class Rows extends BaseAdapter {
        private final List<I2pNamingCodec.Entry> rows;
        Rows(List<I2pNamingCodec.Entry> rows) { this.rows = rows; }
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int position) { return rows.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public View getView(int position, View reuse, ViewGroup parent) {
            final var row = reuse != null ? reuse
                    : getLayoutInflater().inflate(AppearanceActivity.skinLayout(I2pNamesActivity.this, R.layout.i2p_names_entry_row), parent, false);
            bind(row, position); return row;
        }
        void bind(View row, int position) {
            if (position < 0 || position >= rows.size()) return;
            final var entry = rows.get(position); final boolean checked = entries.isItemChecked(position);
            final var title = (TextView) row.findViewById(R.id.i2p_names_row_name);
            title.setText(I2pNameBreaks.text(entry.name));
            final var detail = (TextView) row.findViewById(R.id.i2p_names_row_detail);
            final String text = zorro ? entry.provenance : entry.standardB32;
            detail.setText(zorro ? text : I2pNameBreaks.text(text));
            detail.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
            final var radio = row.findViewById(R.id.i2p_names_row_radio);
            if (radio != null) ((RadioButton) radio).setChecked(checked);
            // Selection is already announced on the row; a decorative check keeps the visible indicator compact.
            final var check = row.findViewById(R.id.i2p_names_row_pill);
            if (check != null) check.setVisibility(checked ? View.VISIBLE : View.GONE);
            final var chevron = row.findViewById(R.id.i2p_names_row_chevron);
            if (chevron != null) chevron.setVisibility(checked ? View.GONE : View.VISIBLE);
            row.setActivated(checked);
            row.setStateDescription(checked ? getString(R.string.appearance_selected) : null);
        }
    }
}
