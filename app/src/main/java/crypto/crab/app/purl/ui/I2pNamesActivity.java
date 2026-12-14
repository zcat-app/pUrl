package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.core.view.ContentInfoCompat;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.AndroidI2pNamingSession;
import crypto.crab.app.purl.i2p.I2pNamingCodec;
import crypto.crab.app.purl.i2p.I2pNamingSession;
import crypto.crab.app.purl.i2p.I2pNamingStore;
import crypto.crab.app.purl.ui.web.I2pRoutePolicy;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

/** Local address management. The immutable candidate and writes remain owned by the naming Editor. */
public final class I2pNamesActivity extends AppearanceActivity {
    /** Reuses an existing same-task editor instance so reopening never spawns a duplicate Busy screen. */
    public static android.content.Intent openIntent(android.content.Context context) {
        return new android.content.Intent(context, I2pNamesActivity.class)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
    }

    public static void open(android.app.Activity caller) {
        caller.startActivity(openIntent(caller));
    }

    private static final String ADD_HOST = "crypto.crab.app.purl.i2p.ADD_HOST";
    private String pendingHost;

    public static void addAddress(android.app.Activity caller, crypto.crab.app.purl.i2p.I2pVisitDestination target) {
        if (target.kind == crypto.crab.app.purl.i2p.I2pVisitDestination.Kind.READABLE)
            caller.startActivity(openIntent(caller).putExtra(ADD_HOST, target.host));
    }

    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        requestAddress(intent);
        render();
    }

    private void requestAddress(android.content.Intent intent) {
        final String host = intent.getStringExtra(ADD_HOST);
        if (host == null || hasDraft || scene != Scene.OVERVIEW || acceptedReview != null) return;
        final var parsed = crypto.crab.app.purl.i2p.I2pVisitDestination.parse("http://" + host + "/");
        if (parsed != null && parsed.kind == crypto.crab.app.purl.i2p.I2pVisitDestination.Kind.READABLE
                && parsed.host.equals(host)) pendingHost = host;
    }

    private enum Scene { OVERVIEW, DETAILS, EDITOR, REVIEW }

    /** Records the original edit target's exact fields, never a reconstructed confirmation. */
    private record DraftTarget(String name, String destination, String provenance) {
        DraftTarget(I2pNamingCodec.Entry entry) { this(entry.name, entry.destination, entry.provenance); }
        boolean matches(I2pNamingCodec.Entry entry) {
            return entry != null && name.equals(entry.name) && destination.equals(entry.destination)
                    && provenance.equals(entry.provenance);
        }
    }

    private I2pNamingSession session;
    private I2pNamingSession.Editor editor;
    private I2pNamingSession.Watch watch;
    private EditText name, destination, provenance;
    private TextView confirmation, editorMessage, reviewMessage, savingStatus, detailMessage;
    private MaterialButton modalRefresh;
    private TextView heading, dockHint, reviewTitle, reviewKicker, destinationCount, derived;
    private View menu, draftPanel, reviewFrame, dock, root;
    private I2pNamesViews.ZorroMessage zorroEditorFeedback;
    private ViewGroup dockSlot, dockInline, oldContainer, newContainer;
    private ScrollView scroll, detailScroll;
    private LinearLayout overviewPane, details;
    private I2pNamesOverview overview;
    private I2pNamingCodec.Entry boundDetail;
    private MaterialButton edit, delete;
    private Drawable dockBackground;
    private int dockPadStart, dockPadEnd;
    private Boolean dockIsInline;
    private int confirmKey = -1;
    private I2pNamingSession.Confirmation shown, acceptedReview;
    private boolean zorro, wide, gated, reviewRead, pasteInFlight, reviewPositionPending;
    private long navigationEpoch;
    private OneShotPreDrawListener reviewPosition;
    private static final int PASTE_NONE = 0, PASTE_PURE = 1, PASTE_PARTIAL = 2;
    private int destinationPaste = PASTE_NONE;
    private I2pNamingCodec.Snapshot listed, lastSavedSnapshot;
    private String selectedName;
    private DraftTarget draftTarget;
    private Scene scene = Scene.OVERVIEW, editorOrigin = Scene.OVERVIEW, reviewOrigin = Scene.OVERVIEW;
    private boolean rendering, refreshRequested, readingRefresh, hasDraft, restoringDetails, reopenOnStart;
    private int savedMessage, editorPosition;
    private long draftVersion, previewVersion = -1;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable ownerUpdated = () -> {
        if (watch != null && isSafeContext(this)) render();
    };
    private final Runnable changed = () -> {
        ui.removeCallbacks(ownerUpdated);
        ui.post(ownerUpdated);
    };

    @Override protected void attachBaseContext(Context context) { super.attachBaseContext(updateBaseContextLocale(context)); }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScreenCapturePolicy.attachActivity(this);
        setContentView(R.layout.i2p_names_activity);
        root = findViewById(R.id.i2p_names_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            final var edges = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(edges.left, edges.top, edges.right, edges.bottom);
            return insets;
        });
        name = findViewById(R.id.i2p_names_name);
        destination = findViewById(R.id.i2p_names_destination);
        provenance = findViewById(R.id.i2p_names_provenance);
        for (final EditText field : new EditText[]{name, destination, provenance}) {
            field.setSaveEnabled(false);
            enableDraftViewportScrolling(field);
        }
        confirmation = findViewById(R.id.i2p_names_confirmation);
        scroll = findViewById(R.id.i2p_names_scroll);
        scroll.setSaveEnabled(false);
        draftPanel = findViewById(R.id.i2p_names_draft_panel);
        reviewFrame = findViewById(R.id.i2p_names_review_frame);
        heading = findViewById(R.id.i2p_names_heading);
        heading.setFocusableInTouchMode(true);
        menu = findViewById(R.id.i2p_names_menu);
        zorro = AppearanceActivity.isZorro(this);
        wide = getResources().getConfiguration().screenWidthDp >= 600;
        dock = findViewById(R.id.i2p_names_dock);
        dockSlot = findViewById(R.id.i2p_names_dock_slot);
        dockInline = findViewById(R.id.i2p_names_dock_inline);
        dockHint = findViewById(R.id.i2p_names_dock_hint);
        dockBackground = dock.getBackground();
        dockPadStart = dock.getPaddingStart();
        dockPadEnd = dock.getPaddingEnd();
        oldContainer = findViewById(R.id.i2p_names_old_container);
        newContainer = findViewById(R.id.i2p_names_new_container);
        reviewTitle = findViewById(R.id.i2p_names_review_title);
        reviewKicker = findViewById(R.id.i2p_names_review_kicker);
        destinationCount = findViewById(R.id.i2p_names_destination_count);
        derived = findViewById(R.id.i2p_names_derived);
        if (zorro) {
            zorroEditorFeedback = new I2pNamesViews.ZorroMessage(this);
            editorMessage = zorroEditorFeedback.body;
            editorMessage.setId(R.id.i2p_names_editor_message);
            editorMessage.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            ((ViewGroup) findViewById(R.id.i2p_names_editor_feedback)).addView(zorroEditorFeedback.row);
        } else {
            editorMessage = findViewById(R.id.i2p_names_editor_message);
        }
        configureEditorActions();
        reviewMessage = findViewById(R.id.i2p_names_review_message);
        savingStatus = findViewById(R.id.i2p_names_saving_status);
        for (int id : new int[] {R.id.i2p_names_add, R.id.i2p_names_replace, R.id.i2p_names_confirm, R.id.i2p_names_cancel})
            I2pNamesButtons.remember(findViewById(id));
        markVisitRail();
        createOverviewAndDetails();
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> updateGate());
        scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> sizeDraftFields(b - t));
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) v.post(this::placeDock);
            v.post(this::updateGate);
        });
        ViewCompat.setOnReceiveContentListener(destination, new String[] {"text/*"}, (view, payload) -> {
            if (payload.getSource() == ContentInfoCompat.SOURCE_CLIPBOARD) {
                pasteInFlight = true;
                view.post(() -> pasteInFlight = false);
            }
            return payload;
        });

        session = AndroidI2pNamingSession.get(this);
        final var retained = getLastCustomNonConfigurationInstance();
        if (retained instanceof Retained value) {
            editor = value.editor;
            draftVersion = value.draftVersion;
            previewVersion = value.previewVersion;
            acceptedReview = value.acceptedReview;
            savedMessage = value.savedMessage;
            lastSavedSnapshot = value.lastSavedSnapshot;
            refreshRequested = value.refreshRequested;
            readingRefresh = value.readingRefresh;
        } else {
            editor = session.tryOpen();
        }
        if (saved != null) {
            restorePresentation(saved, retained instanceof Retained);
            pendingHost = saved.getString(ADD_HOST);
        } else requestAddress(getIntent());
        final var edits = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (rendering) return;
                if (s == destination.getText()) destinationPaste = !pasteInFlight || s.length() == 0 ? PASTE_NONE
                        : start == 0 && count == s.length() ? PASTE_PURE : PASTE_PARTIAL;
                draftVersion++;
                hasDraft = true;
                if (editor != null) editor.cancelPreview();
                render();
            }
            @Override public void afterTextChanged(Editable s) { }
        };
        name.addTextChangedListener(edits);
        destination.addTextChangedListener(edits);
        provenance.addTextChangedListener(edits);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { back(); }
        });
        findViewById(R.id.i2p_names_back).setOnClickListener(v -> back());
        menu.setOnClickListener(v -> showMenu());
        findViewById(R.id.i2p_names_add).setOnClickListener(v -> previewDraft(I2pNamingSession.Action.ADD));
        findViewById(R.id.i2p_names_replace).setOnClickListener(v -> previewDraft(I2pNamingSession.Action.REPLACE));
        findViewById(R.id.i2p_names_editor_cancel).setOnClickListener(v -> back());
        findViewById(R.id.i2p_names_confirm).setOnClickListener(v -> accept());
        findViewById(R.id.i2p_names_cancel).setOnClickListener(v -> back());
        render();
    }

    @Override protected void onStart() {
        super.onStart();
        if (reopenOnStart) {
            reopenOnStart = false;
            if (editor == null) refreshRequested = true;
        }
        watch = session.observe(changed);
        render();
        if (reviewPositionPending) revealReview();
    }

    @Override protected void onStop() {
        if (watch != null) {
            watch.close();
            watch = null;
        }
        ui.removeCallbacks(ownerUpdated);
        if (!isChangingConfigurations() && editor != null && scene == Scene.OVERVIEW
                && !hasDraft && acceptedReview == null) {
            editor.close();
            editor = null;
            reopenOnStart = true;
        }
        super.onStop();
    }

    @Override protected void onDestroy() {
        invalidateNavigation();
        if (watch != null) watch.close();
        if (!isChangingConfigurations() && editor != null) editor.close();
        super.onDestroy();
    }

    private record Retained(I2pNamingSession.Editor editor, long draftVersion, long previewVersion,
                            I2pNamingSession.Confirmation acceptedReview, int savedMessage, I2pNamingCodec.Snapshot lastSavedSnapshot,
                            boolean refreshRequested, boolean readingRefresh) { }

    @Override public Object onRetainCustomNonConfigurationInstance() {
        return new Retained(editor, draftVersion, previewVersion, acceptedReview, savedMessage, lastSavedSnapshot, refreshRequested, readingRefresh);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString(ADD_HOST, pendingHost);
        out.putString("names.name", name.getText().toString());
        out.putString("names.destination", destination.getText().toString());
        out.putString("names.provenance", provenance.getText().toString());
        out.putInt("names.nameCursor", name.getSelectionEnd());
        out.putInt("names.destinationCursor", destination.getSelectionEnd());
        out.putInt("names.provenanceCursor", provenance.getSelectionEnd());
        out.putString("names.selected", selectedName);
        out.putInt("names.paste", destinationPaste);
        out.putBoolean("names.hasDraft", hasDraft);
        if (draftTarget != null) {
            out.putString("names.target", draftTarget.name);
            out.putString("names.targetDestination", draftTarget.destination);
            out.putString("names.targetProvenance", draftTarget.provenance);
        }
        out.putString("names.scene", scene.name());
        out.putString("names.editorOrigin", editorOrigin.name());
        out.putString("names.reviewOrigin", reviewOrigin.name());
        out.putInt("names.editorPosition", scene == Scene.EDITOR ? scroll.getScrollY() : editorPosition);
        out.putString("names.query", overview.query());
        out.putBoolean("names.trust", overview.trustExpanded());
        out.putParcelable("names.listPosition", overview.listPosition());
        super.onSaveInstanceState(out);
    }

    @SuppressWarnings("deprecation") // The original LayoutManager state is already saved in our own Bundle.
    private void restorePresentation(Bundle saved, boolean liveEditor) {
        rendering = true;
        setField(name, saved, "name");
        setField(destination, saved, "destination");
        setField(provenance, saved, "provenance");
        selectedName = saved.getString("names.selected");
        destinationPaste = destination.length() > 0 ? saved.getInt("names.paste", PASTE_NONE) : PASTE_NONE;
        hasDraft = saved.getBoolean("names.hasDraft");
        String original = saved.getString("names.target");
        if (original != null) draftTarget = new DraftTarget(original, saved.getString("names.targetDestination", ""),
                saved.getString("names.targetProvenance", ""));
        scene = readScene(saved, "names.scene");
        editorOrigin = readScene(saved, "names.editorOrigin");
        reviewOrigin = readScene(saved, "names.reviewOrigin");
        scene = visibleScene(scene == Scene.REVIEW && !liveEditor ? reviewOrigin : scene);
        restoringDetails = scene == Scene.DETAILS;
        editorPosition = saved.getInt("names.editorPosition");
        overview.restore(saved.getString("names.query", ""), saved.getBoolean("names.trust"),
                saved.getParcelable("names.listPosition"));
        rendering = false;
        if (scene == Scene.EDITOR) restoreEditorPosition();
    }

    private static void setField(EditText field, Bundle saved, String key) {
        field.setText(saved.getString("names." + key, ""));
        if (saved.containsKey("names." + key + "Cursor"))
            field.setSelection(Math.max(0, Math.min(field.length(), saved.getInt("names." + key + "Cursor"))));
    }

    private static Scene readScene(Bundle saved, String key) {
        return Scene.valueOf(saved.getString(key, Scene.OVERVIEW.name()));
    }

    private void createOverviewAndDetails() {
        overviewPane = findViewById(R.id.i2p_names_overview_pane);
        overview = new I2pNamesOverview(this, zorro, wide, this::refresh, button -> startDraft(null, button),
                this::previewSetup, this::resumeDraft, this::openDetail, this::filterChanged);
        overviewPane.addView(overview, new LinearLayout.LayoutParams(wide ? 0 : -1, -1, wide ? 1 : 0));

        detailScroll = findViewById(R.id.i2p_names_detail_scroll);
        details = findViewById(R.id.i2p_names_selection_block);
        detailMessage = I2pNamesViews.text(this, zorro, 0, false);
        detailMessage.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        edit = I2pNamesViews.button(this, zorro, R.string.i2p_names_edit_selected, I2pNamesViews.Action.OUTLINE);
        edit.setId(R.id.i2p_names_edit_selected);
        edit.setIconResource(zorro ? R.drawable.e_ic_edit : R.drawable.b_ic_edit);
        edit.setOnClickListener(v -> {
            var entry = selectedEntry();
            if (entry != null && canChange(ownerView())) startDraft(entry, v);
        });
        delete = I2pNamesViews.button(this, zorro, R.string.i2p_names_delete,
                I2pNamesViews.Action.DANGER);
        delete.setId(R.id.i2p_names_delete);
        delete.setIconResource(zorro ? R.drawable.e_ic_delete : R.drawable.b_ic_delete);
        delete.setOnClickListener(v -> previewDelete());
        I2pNamesButtons.remember(edit);
        I2pNamesButtons.remember(delete);
        if (wide) {
            ViewGroup parent = (ViewGroup) detailScroll.getParent();
            parent.removeView(detailScroll);
            var paneParams = new LinearLayout.LayoutParams(0, -1, 1);
            paneParams.topMargin = dp(62);
            overviewPane.addView(detailScroll, paneParams);
        }
    }

    private I2pNamingSession.View ownerView() { return editor == null ? null : editor.view(); }

    private boolean canChange(I2pNamingSession.View view) {
        return !refreshRequested && !session.isWriterBlocked() && view != null && !editor.isWorking()
                && (view.phase == I2pNamingSession.Phase.READY || view.phase == I2pNamingSession.Phase.INVALID)
                && (view.status == I2pNamingStore.Status.PRESENT || view.status == I2pNamingStore.Status.NEVER_INITIALIZED);
    }

    private boolean canRefresh() {
        var view = ownerView();
        return scene == Scene.OVERVIEW && !refreshRequested && !session.isWriterBlocked()
                && (view == null ? !session.isBusy() : !editor.isWorking() && view.phase != I2pNamingSession.Phase.CONFIRMING);
    }

    private void refresh() {
        if (!canRefresh()) { render(); return; }
        savedMessage = 0;
        lastSavedSnapshot = null;
        listed = null;
        refreshRequested = true;
        readingRefresh = true;
        if (editor != null) editor.close();
        render();
    }

    private void showMenu() {
        if (scene != Scene.OVERVIEW) return;
        hideKeyboard();
        var sheet = new I2pNamesViews.Sheet(this, zorro, R.string.i2p_names_menu);
        var refresh = sheet.action(R.string.i2p_names_refresh, I2pNamesViews.Action.OUTLINE, this::refresh);
        refresh.setId(R.id.i2p_names_refresh);
        refresh.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        refresh.setIconResource(zorro ? R.drawable.e_i2p_portrait_menu : R.drawable.b_ic_refresh);
        refresh.setIconGravity(MaterialButton.ICON_GRAVITY_START);
        I2pNamesButtons.remember(refresh);
        modalRefresh = refresh;
        bindRefresh();
        if (canClearAll(ownerView())) {
            var clearAll = sheet.action(R.string.i2p_names_clear_all, I2pNamesViews.Action.DANGER, this::previewClearAll);
            clearAll.setId(R.id.i2p_names_clear_all);
            clearAll.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        }
        sheet.action(R.string.close, I2pNamesViews.Action.PRIMARY, null);
        sheet.show(menu, () -> { if (modalRefresh == refresh) modalRefresh = null; });
    }

    private void bindRefresh() {
        if (modalRefresh == null) return;
        boolean enabled = canRefresh();
        var reason = why(ownerView(), false);
        modalRefresh.setEnabled(enabled);
        I2pNamesButtons.state(modalRefresh, zorro, enabled, reason);
        final boolean lockedPortrait = zorro && !enabled && reason == DisabledActionStyle.Kind.UNAVAILABLE;
        final boolean portrait = zorro && (enabled || lockedPortrait);
        if (lockedPortrait) modalRefresh.setIconResource(R.drawable.e_i2p_portrait_locked);
        modalRefresh.setIconSize(dp(portrait ? (enabled ? 48 : 44) : 18));
        if (zorro) {
            modalRefresh.setMinHeight(dp(enabled ? 72 : lockedPortrait ? 66 : 52));
            modalRefresh.setIconPadding(dp(portrait ? 14 : 8));
            if (portrait) modalRefresh.setIconTint(null);
        }
    }

    private void openDetail(I2pNamingCodec.Entry entry) {
        if (scene != Scene.OVERVIEW || overview.visibleEntry(entry.name) != entry) return;
        selectedName = entry.name;
        hideKeyboard();
        if (!wide) changeScene(Scene.DETAILS); else render();
        detailScroll.scrollTo(0, 0);
        focusDetails();
    }

    private I2pNamingCodec.Entry selectedEntry() { return overview.visibleEntry(selectedName); }

    private void filterChanged() {
        if (rendering) return;
        if (selectedEntry() == null) selectedName = null;
        render();
    }

    private void focusDetails() {
        details.post(() -> {
            if (!detailScroll.isShown() || selectedEntry() == null) return;
            var title = details.findViewById(wide && !zorro ? R.id.i2p_names_detail_name : R.id.i2p_names_selected_name);
            if (title != null) {
                title.requestFocus();
                I2pNamesViews.focusAccessibility(title);
            }
        });
    }

    private void startDraft(I2pNamingCodec.Entry entry, View invoker) {
        if (!canChange(ownerView())) return;
        final var target = entry == null ? null : new DraftTarget(entry);
        final var origin = entry == null ? Scene.OVERVIEW : Scene.DETAILS;
        if (hasDraft) {
            if (java.util.Objects.equals(draftTarget, target)) { resumeDraft(origin); return; }
            var sheet = new I2pNamesViews.Sheet(this, zorro, R.string.i2p_names_draft_conflict);
            sheet.message(R.string.i2p_names_draft_conflict_message);
            sheet.action(R.string.i2p_names_resume_draft, I2pNamesViews.Action.PRIMARY, () -> resumeDraft(origin));
            sheet.action(R.string.i2p_names_discard_draft, I2pNamesViews.Action.OUTLINE, () -> {
                if (canChange(ownerView()) && (target == null || target.matches(selectedEntry()))) openDraft(entry, origin);
            });
            sheet.action(R.string.i2p_names_cancel, I2pNamesViews.Action.TEXT, null);
            sheet.show(invoker);
            return;
        }
        openDraft(entry, origin);
    }

    private void openDraft(I2pNamingCodec.Entry entry, Scene origin) {
        openDraft(entry, origin, "");
    }

    private void openDraft(I2pNamingCodec.Entry entry, Scene origin, String prefilledHost) {
        editorOrigin = origin;
        draftTarget = entry == null ? null : new DraftTarget(entry);
        hasDraft = true;
        rendering = true;
        name.setText(entry == null ? prefilledHost : entry.name);
        destination.setText(entry == null ? "" : entry.destination);
        provenance.setText(entry == null ? "" : entry.provenance);
        rendering = false;
        destinationPaste = PASTE_NONE;
        draftVersion++;
        editorPosition = 0;
        savedMessage = 0;
        changeScene(Scene.EDITOR);
    }

    private void resumeDraft() {
        resumeDraft(Scene.OVERVIEW);
    }

    private void resumeDraft(Scene origin) {
        if (!hasDraft || scene == Scene.REVIEW) return;
        editorOrigin = origin;
        changeScene(Scene.EDITOR);
    }

    private void previewDraft(I2pNamingSession.Action action) {
        var state = ownerView();
        if (scene != Scene.EDITOR || !canChange(state)) return;
        if (action == I2pNamingSession.Action.REPLACE && !currentTarget(state)) return;
        editorPosition = scroll.getScrollY();
        startReview(action, action == I2pNamingSession.Action.REPLACE ? draftTarget.name : null, name.getText().toString(),
                destination.getText().toString(), provenance.getText().toString());
    }

    private boolean currentTarget(I2pNamingSession.View state) {
        return draftTarget != null && draftTarget.matches(ownerEntry(state, draftTarget.name));
    }

    private static I2pNamingCodec.Entry ownerEntry(I2pNamingSession.View state, String name) {
        if (state != null && state.snapshot != null) {
            for (var entry : state.snapshot.entries) if (entry.name.equals(name)) return entry;
        }
        return null;
    }

    private boolean canClearAll(I2pNamingSession.View state) {
        return canChange(state) && state.status == I2pNamingStore.Status.PRESENT
                && state.snapshot != null && !state.snapshot.entries.isEmpty();
    }

    private void previewClearAll() {
        var view = ownerView();
        if (scene == Scene.OVERVIEW && canClearAll(view))
            startReview(I2pNamingSession.Action.CLEAR_ALL, null, "", "", "");
    }

    private void previewSetup() {
        var view = ownerView();
        if (scene == Scene.OVERVIEW && canChange(view) && view.status == I2pNamingStore.Status.NEVER_INITIALIZED)
            startReview(I2pNamingSession.Action.INITIALIZE_EMPTY, null, "", "", "");
    }

    private void previewDelete() {
        var entry = selectedEntry();
        var state = ownerView();
        if (entry != null && canChange(state) && entry == ownerEntry(state, entry.name))
            startReview(I2pNamingSession.Action.DELETE, entry.name, entry.name, entry.destination, entry.provenance);
    }

    private void startReview(I2pNamingSession.Action action, String original, String name, String destination, String source) {
        reviewOrigin = action == I2pNamingSession.Action.DELETE ? Scene.DETAILS : scene;
        previewVersion = draftVersion;
        if (editor.preview(action, original, name, destination, source)) changeScene(Scene.REVIEW);
        else render();
    }

    private void accept() {
        if (scene != Scene.REVIEW || editor == null || previewVersion != draftVersion || shown == null
                || editor.view().confirmation != shown || (gated && !reviewRead)) return;
        final var exact = shown;
        if (editor.accept(exact)) acceptedReview = exact;
        render();
    }

    private void back() {
        switch (scene) {
            case OVERVIEW -> {
                if (editor != null) { editor.close(); editor = null; }
                finish();
            }
            case DETAILS -> {
                changeScene(Scene.OVERVIEW);
                overview.restoreFocus(selectedName);
            }
            case EDITOR -> {
                editorPosition = scroll.getScrollY();
                returnTo(editorOrigin);
                if (editorOrigin == Scene.OVERVIEW && selectedName != null) overview.restoreFocus(selectedName);
            }
            case REVIEW -> {
                if (acceptedReview != null) {
                    if (editor != null) { editor.close(); editor = null; }
                    finish(); return;
                }
                previewVersion = -1;
                if (editor != null) editor.cancelPreview();
                returnTo(reviewOrigin);
            }
        }
    }

    private Scene visibleScene(Scene origin) {
        return wide && origin == Scene.DETAILS ? Scene.OVERVIEW : origin;
    }

    private void returnTo(Scene origin) {
        changeScene(visibleScene(origin));
        if (origin == Scene.DETAILS) focusDetails();
    }

    private void changeScene(Scene next) {
        if (scene == next) return;
        scene = next;
        invalidateNavigation();
        hideKeyboard();
        scroll.scrollTo(0, 0);
        render();
        if (next == Scene.EDITOR) restoreEditorPosition();
        else if (next == Scene.OVERVIEW) heading.requestFocus();
    }

    private void restoreEditorPosition() {
        final int offset = editorPosition;
        OneShotPreDrawListener.add(scroll, () -> {
            if (scene == Scene.EDITOR) scroll.scrollTo(0, offset);
        });
    }

    private void hideKeyboard() {
        var focused = getCurrentFocus();
        if (focused != null) focused.clearFocus();
        WindowCompat.getInsetsController(getWindow(), root).hide(WindowInsetsCompat.Type.ime());
    }

    private void sizeDraftFields(int height) {
        if (height <= 0) return;
        final boolean keyboard = ViewCompat.getRootWindowInsets(root) != null
                && ViewCompat.getRootWindowInsets(root).isVisible(WindowInsetsCompat.Type.ime());
        for (final EditText field : new EditText[]{name, destination, provenance}) {
            final int desired = field == destination ? addressLines() : field == name ? 3 : 5;
            final int usable = height * 45 / 100 - field.getCompoundPaddingTop() - field.getCompoundPaddingBottom();
            final int lines = keyboard ? Math.max(2, Math.min(desired, usable / Math.max(1, field.getLineHeight()))) : desired;
            if (field.getMaxLines() != lines) field.setMaxLines(lines);
        }
    }

    private int addressLines() { return getResources().getConfiguration().fontScale >= 1.8f ? 7 : 9; }

    private void render() {
        if (rendering) return;
        var state = ownerView();
        if (state != null && state.phase == I2pNamingSession.Phase.COMMITTED && acceptedReview != null) {
            lastSavedSnapshot = state.snapshot;
            savedMessage = acceptedReview.action == I2pNamingSession.Action.INITIALIZE_EMPTY
                    ? R.string.i2p_names_empty_saved
                    : acceptedReview.action == I2pNamingSession.Action.CLEAR_ALL
                    ? R.string.i2p_names_clear_all_saved : R.string.i2p_names_saved;
            if (reviewOrigin == Scene.EDITOR) {
                hasDraft = false;
                draftTarget = null;
            }
            acceptedReview = null;
            scene = Scene.OVERVIEW;
            overview.returnToStart();
        }
        if (!session.isBusy() && !session.isWriterBlocked()
                && (refreshRequested || state != null && state.phase == I2pNamingSession.Phase.COMMITTED)) {
            refreshRequested = false;
            editor = session.tryOpen();
            state = ownerView();
        }
        if (readingRefresh && !refreshRequested && (state == null || state.phase != I2pNamingSession.Phase.READING))
            readingRefresh = false;
        if (state != null && state.confirmation != null && (scene != Scene.REVIEW || previewVersion != draftVersion)) {
            editor.cancelPreview();
            state = ownerView();
        }
        if (scene == Scene.REVIEW && state != null) {
            if (acceptedReview != null && state.phase != I2pNamingSession.Phase.COMMITTING) {
                acceptedReview = null;
                scene = Scene.OVERVIEW;
                overview.returnToStart();
            } else if (acceptedReview == null && state.confirmation == null
                    && state.phase != I2pNamingSession.Phase.PREPARING) {
                scene = visibleScene(reviewOrigin);
                if (reviewOrigin == Scene.DETAILS) focusDetails();
            }
        }
        listed = session.isWriterBlocked() || refreshRequested || state == null ? null : state.snapshot;
        if (state != null && state.phase == I2pNamingSession.Phase.READING && savedMessage != 0 && !session.isWriterBlocked())
            listed = lastSavedSnapshot; // Display-only until the freshly opened Editor settles.
        if (state == null || state.phase != I2pNamingSession.Phase.READING && state.phase != I2pNamingSession.Phase.COMMITTED)
            lastSavedSnapshot = null;
        final boolean available = canChange(state);
        if (pendingHost != null && available) {
            final String host = pendingHost;
            pendingHost = null;
            if (scene == Scene.OVERVIEW && !hasDraft && ownerEntry(state, host) == null) {
                // Clear every old field even when a reordered editor just saved another mapping.
                openDraft(null, Scene.OVERVIEW, host);
                return;
            }
        }
        final boolean firstUse = available && state.status == I2pNamingStore.Status.NEVER_INITIALIZED;
        final var exact = scene == Scene.REVIEW && state != null && previewVersion == draftVersion ? state.confirmation : null;
        final var displayed = exact == null ? acceptedReview : exact;
        final var reason = why(state, displayed != null);
        final int message = message(state);

        overview.show(listed, selectedName, scene == Scene.OVERVIEW ? message : 0, available, firstUse,
                hasDraft, canRefresh(), readingRefresh, reason);
        var selection = selectedEntry();
        if (scene == Scene.DETAILS && selection == null && (!restoringDetails || state == null || state.phase != I2pNamingSession.Phase.READING)) {
            scene = Scene.OVERVIEW;
            overview.show(listed, selectedName, message, available, firstUse, hasDraft, canRefresh(), readingRefresh, reason);
        }
        if (selection != null) restoringDetails = false;
        bindDetails(selection);
        enable(edit, available && selection != null, reason);
        enable(delete, available && selection != null, reason);
        updateMessage(detailMessage, scene == Scene.DETAILS ? message : 0);
        overviewPane.setVisibility(scene == Scene.OVERVIEW ? View.VISIBLE : View.GONE);
        if (wide && scene == Scene.OVERVIEW) detailScroll.setVisibility(selection == null ? View.INVISIBLE : View.VISIBLE);
        else detailScroll.setVisibility(scene == Scene.DETAILS ? View.VISIBLE : View.GONE);
        menu.setVisibility(scene == Scene.OVERVIEW ? View.VISIBLE : View.INVISIBLE);
        bindRefresh();
        final boolean editing = scene == Scene.EDITOR;
        final boolean reviewing = scene == Scene.REVIEW;
        updateMessage(heading, switch (scene) {
            case OVERVIEW -> R.string.i2p_names_title;
            case DETAILS -> R.string.i2p_names_detail_title;
            case EDITOR -> draftTarget == null ? R.string.i2p_names_editor_add : R.string.i2p_names_editor_edit;
            case REVIEW -> R.string.i2p_names_review_heading;
        });
        scroll.setVisibility(editing || reviewing ? View.VISIBLE : View.GONE);
        draftPanel.setVisibility(editing ? View.VISIBLE : View.GONE);
        reviewFrame.setVisibility(reviewing && displayed != null ? View.VISIBLE : View.GONE);
        dock.setVisibility(reviewing && displayed != null ? View.VISIBLE : View.GONE);

        int editorFeedback = editing ? message : 0;
        if (editing && editorFeedback == 0 && available && draftTarget != null && !currentTarget(state))
            editorFeedback = R.string.i2p_names_target_changed;
        showEditorFeedback(editorFeedback);
        boolean saving = reviewing && message == R.string.i2p_names_saving;
        boolean savingStatusChanged = saving != (savingStatus.getVisibility() == View.VISIBLE);
        updateMessage(reviewMessage, reviewing && !saving ? message : 0);
        updateMessage(savingStatus, saving ? message : 0);
        if (savingStatusChanged && zorro) root.post(this::placeDock);
        enable(findViewById(R.id.i2p_names_add), available, reason);
        enable(findViewById(R.id.i2p_names_replace), available && currentTarget(state),
                available && draftTarget != null ? DisabledActionStyle.Kind.UNAVAILABLE : reason);
        if (editing) updateDraftFacts();

        if (displayed != null && displayed != shown) bindReview(displayed);
        if (displayed == null && shown != null) {
            invalidateNavigation();
            shown = null;
            gated = false;
        }
        final var accept = (TextView) findViewById(R.id.i2p_names_confirm);
        if (displayed != null) {
            final int label = switch (displayed.action) {
                case INITIALIZE_EMPTY -> R.string.i2p_names_empty_accept;
                case CLEAR_ALL -> R.string.i2p_names_clear_all_accept;
                case DELETE -> R.string.i2p_names_delete_accept;
                default -> R.string.i2p_names_confirm;
            };
            if (!getString(label).contentEquals(accept.getText())) accept.setText(label);
        }
        applyConfirmState(exact != null && !editor.isWorking(),
                displayed != null && (displayed.action == I2pNamingSession.Action.DELETE
                        || displayed.action == I2pNamingSession.Action.CLEAR_ALL));
        findViewById(R.id.i2p_names_cancel).setEnabled(exact != null && !editor.isWorking());
    }

    private void configureEditorActions() {
        if (zorro) return;
        var actions = (LinearLayout) findViewById(R.id.i2p_names_editor_actions);
        boolean stack = getResources().getConfiguration().fontScale >= 1.5f;
        if (stack) actions.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < actions.getChildCount(); i++) {
            var params = new LinearLayout.LayoutParams(stack ? -1 : 0, -2, stack ? 0 : 1);
            if (i == 1) {
                if (stack) params.topMargin = dp(8);
                else params.setMarginStart(dp(8));
            }
            actions.getChildAt(i).setLayoutParams(params);
        }
    }

    private void showEditorFeedback(int message) {
        boolean showing = message != 0;
        boolean newFeedback = showing && (editorMessage.getVisibility() != View.VISIBLE
                || !getString(message).contentEquals(editorMessage.getText()));
        updateMessage(editorMessage, message);
        if (zorroEditorFeedback != null) {
            ((View) zorroEditorFeedback.row.getParent()).setVisibility(showing ? View.VISIBLE : View.GONE);
            if (newFeedback) zorroEditorFeedback.setRole(message == R.string.i2p_names_invalid
                    ? I2pNamesViews.ZorroRole.ERROR : I2pNamesViews.ZorroRole.LIMIT);
        } else if (newFeedback) {
            editorMessage.setBackground(I2pNamesViews.rounded(this, R.color.b_error_container, 12));
            editorMessage.setTextColor(getColor(R.color.b_on_error_container));
            editorMessage.setPaddingRelative(dp(12), dp(12), dp(12), dp(12));
        }
        if (newFeedback) scroll.post(() -> {
            if (scene == Scene.EDITOR && editorMessage.isShown()) scroll.scrollTo(0, 0);
        });
    }

    private void bindDetails(I2pNamingCodec.Entry entry) {
        if (entry == boundDetail) return;
        boundDetail = entry;
        details.removeAllViews();
        if (entry == null) return;
        var title = I2pNamesViews.text(this, zorro, R.string.i2p_names_selected_heading, true);
        title.setVisibility(wide && !zorro ? View.GONE : View.VISIBLE);
        title.setId(R.id.i2p_names_selected_name);
        title.setAccessibilityHeading(true);
        title.setFocusableInTouchMode(true);
        details.addView(title, new LinearLayout.LayoutParams(-1, -2));
        details.addView(detailMessage, new LinearLayout.LayoutParams(-1, -2));
        var well = entryWell(details, entry);
        var entryNameLabel = well.findViewById(R.id.i2p_names_entry_name_label);
        entryNameLabel.setVisibility(View.GONE);
        well.findViewById(R.id.i2p_names_entry_name).setId(R.id.i2p_names_detail_name);
        well.findViewById(R.id.i2p_names_entry_b32).setId(R.id.i2p_names_detail_b32);
        well.findViewById(R.id.i2p_names_entry_prov).setId(R.id.i2p_names_detail_provenance);
        well.findViewById(R.id.i2p_names_entry_prov_none).setId(R.id.i2p_names_detail_provenance_none);
        var fullAddress = (TextView) well.findViewById(R.id.i2p_names_entry_dest);
        fullAddress.setId(R.id.i2p_names_selected);
        well.findViewById(R.id.i2p_names_entry_dest_label).setLabelFor(R.id.i2p_names_selected);
        fullAddress.setMaxLines(wide ? (addressLines() == 9 ? 3 : 4) : addressLines());
        if (zorro) {
            well.setBackground(null);
            well.setPadding(0, 0, 0, 0);
            fullAddress.setBackgroundResource(R.drawable.e_bg_well);
            fullAddress.setPadding(dp(10), dp(10), dp(10), dp(10));
        }
        fullAddress.setVerticalScrollBarEnabled(true);
        fullAddress.setScrollbarFadingEnabled(false);
        enableDraftViewportScrolling(fullAddress);
        if (!wide) addAddressHelp(well);
        details.addView(well);
        var actions = new LinearLayout(this);
        actions.setOrientation(zorro ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        var params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(12);
        details.addView(actions, params);
        if (edit.getParent() instanceof ViewGroup parent) parent.removeView(edit);
        if (delete.getParent() instanceof ViewGroup parent) parent.removeView(delete);
        actions.addView(edit, zorro ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1));
        var second = zorro ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1);
        if (zorro) second.topMargin = dp(4); else second.setMarginStart(dp(8));
        actions.addView(delete, second);
    }

    private void addAddressHelp(View well) {
        var label = well.findViewById(R.id.i2p_names_entry_dest_label);
        var parent = (LinearLayout) label.getParent();
        int position = parent.indexOfChild(label);
        var params = label.getLayoutParams();
        parent.removeView(label);
        var row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        var help = I2pNamesViews.addressHelp(this, zorro, R.string.i2p_names_address_help);
        help.setId(R.id.i2p_names_address_help);
        help.setOnClickListener(v -> {
            var sheet = new I2pNamesViews.Sheet(this, zorro, R.string.i2p_names_address_help);
            if (zorro) sheet.zorroInfo(R.string.i2p_names_address_help_body);
            else sheet.message(R.string.i2p_names_address_help_body);
            sheet.action(R.string.close, I2pNamesViews.Action.PRIMARY, null);
            sheet.show(v);
        });
        var button = new LinearLayout.LayoutParams(dp(48), dp(48));
        button.setMarginStart(dp(8));
        row.addView(help, button);
        parent.addView(row, position, params);
        ((LinearLayout.LayoutParams) well.findViewById(R.id.i2p_names_selected).getLayoutParams()).topMargin = dp(4);
    }

    private static void updateMessage(TextView text, int message) {
        text.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0 && !text.getContext().getString(message).contentEquals(text.getText())) text.setText(message);
    }

    private int message(I2pNamingSession.View view) {
        if (session.isWriterBlocked()) return R.string.i2p_names_close_failed;
        if (readingRefresh || refreshRequested) return R.string.i2p_names_loading;
        if (view == null) return session.isBusy() ? R.string.i2p_names_busy : R.string.i2p_names_refresh_needed;
        return switch (view.phase) {
            case READING -> savedMessage != 0 ? savedMessage : R.string.i2p_names_loading;
            case PREPARING -> R.string.i2p_names_loading;
            case CONFIRMING -> 0;
            case COMMITTING -> R.string.i2p_names_saving;
            case COMMITTED -> savedMessage;
            case INVALID -> {
                if (scene != Scene.EDITOR || previewVersion != draftVersion) yield 0;
                yield view.invalidReason == I2pNamingSession.InvalidReason.UNCHANGED
                        ? R.string.i2p_names_unchanged : R.string.i2p_names_invalid;
            }
            case STALE -> R.string.i2p_names_stale;
            case UNCERTAIN -> R.string.i2p_names_uncertain;
            case ROUTE_BLOCKED -> R.string.i2p_names_route_blocked;
            case CLOSE_FAILED -> R.string.i2p_names_close_failed;
            case FIRST_USE_BLOCKED -> R.string.i2p_first_use_blocked;
            case UNAVAILABLE -> R.string.i2p_names_unavailable;
            case CLOSED -> R.string.i2p_names_refresh_needed;
            case READY -> switch (view.status) {
                case NEVER_INITIALIZED -> scene == Scene.OVERVIEW ? R.string.i2p_names_never : 0;
                case CORRUPT -> R.string.i2p_names_corrupt;
                case AMBIGUOUS -> R.string.i2p_names_ambiguous;
                case UNAVAILABLE -> R.string.i2p_names_unavailable;
                case PRESENT -> scene == Scene.OVERVIEW ? savedMessage : 0;
            };
        };
    }

    private void enable(View button, boolean enabled, DisabledActionStyle.Kind reason) {
        button.setEnabled(enabled);
        I2pNamesButtons.state(button, zorro, enabled, reason);
    }

    private DisabledActionStyle.Kind why(I2pNamingSession.View view, boolean confirming) {
        if (session.isWriterBlocked()) return DisabledActionStyle.Kind.UNAVAILABLE;
        if (refreshRequested) return DisabledActionStyle.Kind.LATER;
        if (view == null) return session.isBusy() ? DisabledActionStyle.Kind.LATER : DisabledActionStyle.Kind.UNAVAILABLE;
        if (confirming || editor.isWorking()) return DisabledActionStyle.Kind.LATER;
        return switch (view.phase) {
            case READING, PREPARING, COMMITTING, CONFIRMING, COMMITTED -> DisabledActionStyle.Kind.LATER;
            case READY, INVALID -> view.status == I2pNamingStore.Status.PRESENT || view.status == I2pNamingStore.Status.NEVER_INITIALIZED
                    ? DisabledActionStyle.Kind.LATER : DisabledActionStyle.Kind.UNAVAILABLE;
            default -> DisabledActionStyle.Kind.UNAVAILABLE;
        };
    }

    private int dp(int size) { return I2pNamesViews.dp(this, size); }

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
    private View entryWell(ViewGroup container, I2pNamingCodec.Entry entry) {
        final var well = getLayoutInflater().inflate(AppearanceActivity.skinLayout(this, R.layout.i2p_names_review_entry), container, false);
        // Selectable identity views hold exactly the canonical value (no label prefix, no added character): every framework path reads the value itself.
        ((TextView) well.findViewById(R.id.i2p_names_entry_name_label)).setText(R.string.i2p_names_r_name);
        ((TextView) well.findViewById(R.id.i2p_names_entry_name)).setText(I2pNameBreaks.text(entry.name), TextView.BufferType.SPANNABLE);
        ((TextView) well.findViewById(R.id.i2p_names_entry_dest_label)).setText(getString(R.string.i2p_names_r_dest, entry.destination.length()));
        var fullAddress = (TextView) well.findViewById(R.id.i2p_names_entry_dest);
        fullAddress.setText(entry.destination);
        fullAddress.setVerticalScrollBarEnabled(false);
        ((TextView) well.findViewById(R.id.i2p_names_entry_b32_label)).setText(R.string.i2p_names_r_b32);
        ((TextView) well.findViewById(R.id.i2p_names_entry_b32)).setText(I2pNameBreaks.text(entry.standardB32), TextView.BufferType.SPANNABLE);
        ((TextView) well.findViewById(R.id.i2p_names_entry_prov_label)).setText(R.string.i2p_names_r_prov);
        // An empty provenance stays an empty selectable value; the separate non-selectable marker says so (a literal "None" provenance is different data).
        final var prov = (TextView) well.findViewById(R.id.i2p_names_entry_prov);
        prov.setText(entry.provenance); prov.setVisibility(entry.provenance.isEmpty() ? View.GONE : View.VISIBLE);
        well.findViewById(R.id.i2p_names_entry_prov_none).setVisibility(entry.provenance.isEmpty() ? View.VISIBLE : View.GONE);
        return well;
    }
    /** Shows the exact candidate: separate Old/New wells (full Destination, standard b32, provenance) and the trust text for this action. */
    private void bindReview(I2pNamingSession.Confirmation exact) {
        invalidateNavigation();
        shown = exact; reviewRead = false; reviewPositionPending = true;
        // The old editor's bottom offset must not become a read event in the new review.
        if (zorro) scroll.scrollTo(0, 0);
        oldContainer.removeAllViews(); newContainer.removeAllViews();
        final boolean first = exact.action == I2pNamingSession.Action.INITIALIZE_EMPTY;
        final boolean clearAll = exact.action == I2pNamingSession.Action.CLEAR_ALL;
        final boolean destructive = exact.action == I2pNamingSession.Action.DELETE || clearAll;
        final int visibility = (first || clearAll) ? View.GONE : View.VISIBLE;
        for (int id : new int[] {R.id.i2p_names_old_label, R.id.i2p_names_new_label}) findViewById(id).setVisibility(visibility);
        oldContainer.setVisibility(visibility); newContainer.setVisibility(visibility);
        if (first) {
            reviewTitle.setText(R.string.i2p_names_setup_title); reviewTitle.setContentDescription(null);
            reviewKicker.setText(R.string.i2p_names_first_use); reviewKicker.setVisibility(zorro ? View.VISIBLE : View.GONE);
            confirmation.setText(R.string.i2p_names_empty_consent);
            gated = false;
        } else if (clearAll) {
            reviewTitle.setText(R.string.i2p_names_clear_all_title); reviewTitle.setContentDescription(null);
            reviewKicker.setText(getString(R.string.i2p_names_kicker, getString(R.string.i2p_names_clear_all)));
            reviewKicker.setVisibility(zorro ? View.VISIBLE : View.GONE);
            confirmation.setText(R.string.i2p_names_clear_all_consent);
            gated = false;
        } else {
            final var subject = exact.newEntry != null ? exact.newEntry.name : exact.oldEntry.name;
            final boolean add = exact.action == I2pNamingSession.Action.ADD, delete = exact.action == I2pNamingSession.Action.DELETE;
            final int titleRes = add ? R.string.i2p_names_title_add : delete ? R.string.i2p_names_title_delete : R.string.i2p_names_title_replace;
            reviewTitle.setText(I2pNameBreaks.format(this, titleRes, I2pNameBreaks.value(subject))); // exact title text; the name only carries break opportunities
            reviewKicker.setText(getString(R.string.i2p_names_kicker, getString(add ? R.string.i2p_names_add : delete ? R.string.i2p_names_delete : R.string.i2p_names_replace)));
            reviewKicker.setVisibility(zorro ? View.VISIBLE : View.GONE);
            if (exact.oldEntry == null) addNone(oldContainer, R.string.i2p_names_none); else oldContainer.addView(entryWell(oldContainer, exact.oldEntry));
            if (exact.newEntry == null) addNone(newContainer, R.string.i2p_names_removed); else newContainer.addView(entryWell(newContainer, exact.newEntry));
            confirmation.setText(delete ? R.string.i2p_names_warn_delete : R.string.i2p_names_warn);
            // Zorro offers Accept only after each shown mapping has been scrolled through (presentation only; Cancel is never gated).
            gated = zorro;
            final int mappings = (exact.oldEntry != null ? 1 : 0) + (exact.newEntry != null ? 1 : 0);
            if (dockHint != null) dockHint.setText(mappings == 2 ? R.string.i2p_names_gate_both : R.string.i2p_names_gate_one);
        }
        final var icon = findViewById(R.id.i2p_names_review_icon);
        if (icon != null) icon.setVisibility(destructive ? View.VISIBLE : View.GONE);
        if (!zorro && reviewFrame instanceof MaterialCardView card) {
            card.setCardBackgroundColor(getColor(destructive ? R.color.b_error_container : R.color.b_primary_soft));
            card.setStrokeColor(getColor(destructive ? R.color.b_error : R.color.b_primary));
            final int ink = getColor(destructive ? R.color.b_on_error_container : R.color.b_on_bg);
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
        dock.setPaddingRelative(inline ? 0 : dockPadStart, dock.getPaddingTop(), inline ? 0 : dockPadEnd, dock.getPaddingBottom());
    }
}
