package crypto.crab.app.purl.i2p;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;
import static crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.ui.web.ViewerNetworkDisplay;
import crypto.crab.app.purl.ui.web.NativeRouteIdentity;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.ArchiveOnlineActivity;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.content.Intent;
import androidx.core.graphics.Insets;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import java.io.IOException;
import java.util.function.Consumer;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

/** Fixed-I2P specialization of the shared production viewer. Controls use its one authoritative
 * Controller, per-renderer native lease and request client; RUN exposure remains separately gated.
 */
public final class I2pVisitActivity extends WebActivity {
    private I2pController controller;
    private I2pController.Preparation preparation;
    private I2pPreparationAdmission.Owner ownership;
    private boolean archiveEntryRequired;
    private ArchiveOnlineActivity.PrivateEntry archiveEntry;
    private static final class RetainedOwner {
        final I2pController.Preparation preparation;
        final I2pPreparationAdmission.Owner owner;
        final Object archive;
        final ArchiveOnlineActivity.PrivateEntry entry;
        RetainedOwner(I2pController.Preparation preparation, I2pPreparationAdmission.Owner owner, Object archive,
                      ArchiveOnlineActivity.PrivateEntry entry) {
            this.preparation = preparation; this.owner = owner; this.archive = archive; this.entry = entry;
        }
    }
    private I2pVisitDestination destination;
    private TextView status;
    private boolean visible, readingNaming, runSubmitted, displayOnly;
    private final android.os.Handler retirementDisplayHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable retirementDisplay = new Runnable() {
        @Override public void run() {
            if (!visible || !displayOnly || !isSafeContext(I2pVisitActivity.this)) return;
            final var snapshot = controller.preparationSnapshot(preparation);
            render(snapshot);
            if (snapshot != null && snapshot.retirement != I2pGenerationOwner.Retirement.COMPLETE)
                retirementDisplayHandler.postDelayed(this, 250);
        }
    };
    private int localRefusal;
    private static final long NAMING_WAIT_MS = 3000;
    private boolean freshEntry, returningFromNames;
    private long checkedRevision = -1;
    private NamingCheck namingCheck;
    private I2pController.Preparation deferredNames;

    /** One explicit Start on a recreated viewer. Never retained or used to join another generation. */
    private final class RecoveryStart {
        final I2pController.Preparation retired = preparation;
        final I2pPreparationAdmission.Owner actor = ownership;
        final Intent visit = getIntent();
        final I2pVisitDestination target = destination;
        final I2pNamingSession session = AndroidI2pNamingSession.get(I2pVisitActivity.this);
        final long revision = session.revision();
        final long serial = ++startSerial;

        boolean current() {
            if (serial != startSerial || !visible || !preparationResumed || !resumedForInitialOpen()
                    || !isSafeContext(I2pVisitActivity.this) || isFinishing() || isDestroyed()
                    || displayOnly || mayOfferInitialOpen || !viewerProviderAvailable()
                    || visit != getIntent() || target != destination || !initialEntryAllowed()
                    || !target.exactUrl.equals(visit.getStringExtra(URL_TO_LOAD_IN_WEBVIEW))
                    || retired != preparation || actor != ownership || !retired.admission.attached(actor, I2pVisitActivity.this)
                    || session != AndroidI2pNamingSession.get(I2pVisitActivity.this)
                    || session.revision() != revision) return false;
            final var state = controller.preparationSnapshot(retired);
            return state != null && state.retirement == I2pGenerationOwner.Retirement.COMPLETE
                    && retired.namingReleased && retired.renderers.isEmpty()
                    && (!retired.runRequested || retired.retiredWriter != null);
        }

        int refusal(boolean needsObservation) {
            if (!current() || needsObservation && !canConfirm()) return R.string.i2p_addresses_refresh;
            final var denied = controller.startRefusal(I2pVisitActivity.this, target);
            if (denied != I2pController.StartRefusal.NONE) return startReason(denied);
            return controller.hasActivePreparation() ? R.string.i2p_visit_conflict : 0;
        }

        boolean canConfirm() {
            return checkedRevision == revision && session.stillObserved(checkedRevision)
                    && confirmation == null && namingCheck == null && hasWindowFocus();
        }
    }

    /** Only UI-thread callbacks advance this visit. A delayed or cancelled callback cannot
     * accept a candidate. The naming worker keeps an admitted save through actual close. */
    private final class NamingCheck {
        final I2pNamingSession session = AndroidI2pNamingSession.get(I2pVisitActivity.this);
        final Runnable changed = () -> preparationHandler.post(this::advance);
        final I2pNamingSession.Watch watch = session.observe(changed);
        final long deadline = android.os.SystemClock.elapsedRealtime() + NAMING_WAIT_MS;
        final Runnable timeout = () -> finishCheck(R.string.i2p_addresses_busy);
        final boolean initialize;
        final RecoveryStart recovery;
        I2pNamingSession.Editor editor;

        NamingCheck(boolean initialize, RecoveryStart recovery) {
            this.initialize = initialize;
            this.recovery = recovery;
        }

        void advance() {
            if (namingCheck != this) return;
            if (!preparationResumed || !visible || isFinishing() || !isSafeContext(I2pVisitActivity.this)
                    || !initialEntryAllowed() || !destination.exactUrl.equals(getIntent().getStringExtra(URL_TO_LOAD_IN_WEBVIEW))) {
                finishCheck(R.string.i2p_addresses_refresh); return;
            }
            if (android.os.SystemClock.elapsedRealtime() >= deadline) { timeout.run(); return; }
            if (session.isWriterBlocked()) { finishCheck(R.string.i2p_names_close_failed); return; }
            if (editor == null) {
                editor = session.tryOpen();
                if (editor == null) {
                    // A busy reader must never queue a later confirmation.
                    if (recovery != null) finishCheck(R.string.i2p_addresses_busy);
                    return; // Ordinary checks retain their bounded release watch.
                }
            }
            if (editor.isWorking()) return;
            final var view = editor.view();
            switch (view.phase) {
                case READY -> {
                    if (initialize && view.status == I2pNamingStore.Status.NEVER_INITIALIZED) {
                        if (!editor.preview(I2pNamingSession.Action.INITIALIZE_EMPTY, null, "", "", ""))
                            finishCheck(R.string.i2p_visit_naming_unavailable);
                    } else editor.close();
                }
                case CONFIRMING -> {
                    // An in-viewer script choice can take window focus without replacing the
                    // resumed owner. Pause, finish and entry replacement are checked above.
                    if (!initialize || controller.hasActivePreparation() || !editor.acceptFirstVisit(destination))
                        finishCheck(R.string.i2p_addresses_refresh);
                }
                case CLOSED, COMMITTED -> {
                    if (view.status == I2pNamingStore.Status.PRESENT) {
                        checkedRevision = session.observedRevision(view.snapshot);
                        if (checkedRevision < 0) { finishCheck(R.string.i2p_addresses_refresh); return; }
                        // This immutable snapshot was validated on the naming worker. Do not
                        // decode all Destinations again on the UI thread for a display decision.
                        final boolean mapped = destination.kind == I2pVisitDestination.Kind.STANDARD_B32
                                || view.snapshot.entries.stream().anyMatch(entry -> destination.host.equals(entry.name));
                        finishCheck(mapped ? 0 : R.string.i2p_address_missing);
                    } else finishCheck(switch (view.status) {
                        case NEVER_INITIALIZED -> destination.kind == I2pVisitDestination.Kind.READABLE
                                ? R.string.i2p_address_missing : R.string.i2p_visit_naming_setup_required;
                        case CORRUPT -> R.string.i2p_names_corrupt;
                        case AMBIGUOUS -> R.string.i2p_names_ambiguous;
                        default -> R.string.i2p_visit_naming_unavailable;
                    });
                }
                case FIRST_USE_BLOCKED -> finishCheck(R.string.i2p_first_use_blocked);
                case STALE, UNCERTAIN -> finishCheck(R.string.i2p_addresses_refresh);
                default -> finishCheck(R.string.i2p_visit_naming_unavailable);
            }
        }

        void finishCheck(int reason) {
            if (namingCheck != this) return;
            namingCheck = null;
            watch.close();
            preparationHandler.removeCallbacks(timeout);
            if (editor != null) editor.close();
            localRefusal = reason;
            // Only a mapped PRESENT snapshot can finish without a reason. The recovery
            // editor is read-only and its exact observation must survive both callbacks.
            if (recovery != null && reason == 0) {
                localRefusal = recovery.refusal(true);
                if (localRefusal == 0) {
                    observeStartIdentity(recovery);
                    return;
                }
            }
            if (visible && preparationResumed && isSafeContext(I2pVisitActivity.this))
                render(controller.preparationSnapshot(preparation));
        }
    }

    private void checkNames(boolean initialize) {
        checkNames(initialize, null);
    }

    private void checkNames(boolean initialize, RecoveryStart recovery) {
        if (namingCheck != null || readingNaming || !initialEntryAllowed() || destination == null
                || !I2pBrowsingCapabilities.supportsPort(destination.port)) return;
        checkedRevision = -1;
        localRefusal = 0;
        deferredNames = null;
        final var check = new NamingCheck(recovery == null && initialize
                && destination.kind == I2pVisitDestination.Kind.STANDARD_B32, recovery);
        namingCheck = check;
        preparationHandler.postDelayed(check.timeout, NAMING_WAIT_MS);
        check.advance();
        render(controller.preparationSnapshot(preparation));
    }
    // No router or lease exists during this read. Keep its confirmation separate
    // from the physical reader, which must still close normally after revocation.
    private PendingStart pendingStart;
    boolean checkingStartAuthority() { return pendingStart != null; }
    private final class PendingStart implements Runnable {
        final Intent visit = getIntent();
        final long acceptedAt;
        final I2pParentAdmissionFacts.Snapshot facts;
        final I2pGenerationDeadlines deadlines;

        PendingStart(long acceptedAt, I2pParentAdmissionFacts.Snapshot facts) {
            this.acceptedAt = acceptedAt;
            this.facts = facts;
            deadlines = new I2pGenerationDeadlines(acceptedAt, android.os.SystemClock::elapsedRealtime);
        }

        int refusal() {
            if (deadlines.observe().reason != I2pGenerationDeadlines.Reason.ACTIVE)
                return R.string.i2p_check_timeout;
            if (facts.fence == null || !facts.fence.isCurrent()) {
                final var loss = facts.fence == null ? facts.refusal : facts.fence.revokedBecause();
                final var denied = I2pController.parentRefusal(loss);
                return denied == I2pController.StartRefusal.NETWORK
                        ? R.string.i2p_check_network_changed : startReason(denied);
            }
            if (!preparationResumed || !visible || !isSafeContext(I2pVisitActivity.this)
                    || isFinishing() || !viewerProviderAvailable() || visit != getIntent()
                    || !initialEntryAllowed() || !destination.exactUrl.equals(visit.getStringExtra(URL_TO_LOAD_IN_WEBVIEW)))
                return R.string.i2p_visit_start_refused;
            return 0;
        }

        @Override public void run() {
            if (pendingStart != this) return;
            final int reason = refusal();
            if (reason != 0) endPendingStart(reason);
            else {
                if (deadlines.observe().discardPendingVisit) initialOpenAcceptedAt = -1;
                preparationHandler.postDelayed(this, 250);
            }
            if (visible && isSafeContext(I2pVisitActivity.this)) render(controller.preparationSnapshot(preparation));
        }
    }

    private void endPendingStart(int reason) {
        if (pendingStart == null) return;
        preparationHandler.removeCallbacks(pendingStart);
        pendingStart = null;
        initialOpenAcceptedAt = displayOpenUntil = -1;
        localRefusal = reason;
    }

    private static final long INITIAL_OPEN_MS = 120_000;
    private boolean mayOfferInitialOpen;
    private long initialOpenAcceptedAt = -1;
    private record InitialOpen(I2pController.Preparation preparation, String url, long acceptedAt) {
        boolean current() {
            return android.os.SystemClock.elapsedRealtime() - acceptedAt < INITIAL_OPEN_MS;
        }
    }
    private InitialOpen initialOpen;
    // Display deadline only. The original acquisition closure owns the one-use decision.
    private long displayOpenUntil = -1;

    @Override protected boolean pendingVisitOpen() {
        return displayOpenUntil >= 0;
    }

    @Override protected long visitOpenRemainingMs() {
        if (displayOpenUntil < 0) return Long.MAX_VALUE;
        return pendingStart == null ? displayOpenUntil - android.os.SystemClock.elapsedRealtime()
                : INITIAL_OPEN_MS - pendingStart.deadlines.observe().elapsedSinceStartMs;
    }

    @Override protected void cancelVisitPreparation() {
        final View cancel = findViewById(R.id.i2p_visit_cancel);
        if (cancel.isEnabled()) cancel.performClick();
    }
    private long startSerial;
    private boolean observingIdentity;
    private AlertDialog confirmation;
    private I2pVisitSheets sheets;
    private final Handler preparationHandler = new Handler(Looper.getMainLooper());
    private long preparationFrameEpoch;
    private boolean preparationResumed;
    private OneShotPreDrawListener preparationPreDraw;
    private ViewTreeObserver preparationFrameObserver;
    private Runnable preparationFrameCommit;
    static volatile Consumer<I2pVisitActivity> beforePreparationMountForTests;
    private volatile I2pController.RendererRoute i2pRenderer;
    private I2pController.ReadyRoute preparedRoute;
    private final Consumer<I2pGenerationOwner.Snapshot> changed = snapshot -> {
        if (snapshot != null && snapshot.cause != null) initialOpen = null;
        if (visible && isSafeContext(this)) render(snapshot);
    };

    @Override public void onCreate(Bundle savedInstanceState) {
        archiveEntryRequired = ArchiveOnlineActivity.isArchiveEntry(getIntent());
        final var retained = getLastCustomNonConfigurationInstance();
        freshEntry = savedInstanceState == null && retained == null
                && (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0;
        mayOfferInitialOpen = freshEntry && !archiveEntryRequired;
        if (archiveEntryRequired) {
            if (retained instanceof RetainedOwner value) archiveEntry = value.entry;
            else if (savedInstanceState == null) archiveEntry = ArchiveOnlineActivity.consumeI2pEntry(getIntent());
            if (archiveEntry != null && !archiveEntry.matches(getIntent())) archiveEntry = null;
        }
        super.onCreate(savedInstanceState);
        setViewerDockRequested(false);
        findViewById(R.id.tor_javascript_panel).setVisibility(View.GONE);
        status = findViewById(R.id.viewer_route_summary);
        // The viewer's overline names what this destination is, instead of the ordinary viewer's "Preview".
        if (findViewById(R.id.label) instanceof TextView overline) overline.setText(R.string.destination_eepsite);
        final var exactUrl = getIntent().getStringExtra(URL_TO_LOAD_IN_WEBVIEW);
        destination = I2pVisitDestination.parse(exactUrl);
        controller = I2pController.get();
        if (retained instanceof RetainedOwner value) { preparation = value.preparation; ownership = value.owner; }
        if (savedInstanceState != null) {
            localRefusal = savedInstanceState.getInt("i2p.localRefusal");
            returningFromNames = savedInstanceState.getBoolean("i2p.returningFromNames");
        }
        if (destination == null || !I2pBrowsingCapabilities.supportsPort(destination.port))
            localRefusal = R.string.i2p_visit_destination_refused;
        if (archiveEntryRequired && archiveEntry == null) finish();
    }

    @Override public void onResume() {
        super.onResume();
        preparationResumed = true;
        watchPreparationShell();
        if (returningFromNames && sheets != null && (preparation == null || !controller.hasActivePreparation())) {
            returningFromNames = false;
            checkNames(false);
        } else if (sheets != null && (localRefusal == R.string.i2p_addresses_refresh
                || localRefusal == R.string.i2p_visit_start_refused)) {
            // A pause without Stop must retire the old checking UI too.
            render(controller.preparationSnapshot(preparation));
        }
    }

    @Override protected void onPause() {
        preparationResumed = false;
        if (observingIdentity) startSerial++;
        endPendingStart(R.string.i2p_visit_start_refused);
        freshEntry = false;
        if (namingCheck != null) namingCheck.finishCheck(R.string.i2p_addresses_refresh);
        if (confirmation != null) { confirmation.dismiss(); confirmation = null; }
        stopWatchingPreparationShell();
        discardInitialOpen();
        super.onPause();
    }

    private boolean preparingShell() {
        return sheets == null && preparationResumed && !isFinishing() && !isDestroyed();
    }

    private boolean preparingFocusedShell() {
        return preparingShell() && findViewById(R.id.main).hasWindowFocus();
    }

    private void watchPreparationShell() {
        if (!preparingShell() || preparationPreDraw != null || preparationFrameCommit != null) return;
        final View root = findViewById(R.id.main);
        final long epoch = ++preparationFrameEpoch;
        // A recreated Activity can retain the window's focus without receiving a new focus callback.
        // Confirm focus on the actual first drawn frame before inflating its preparation controls.
        preparationPreDraw = OneShotPreDrawListener.add(root, () -> {
            preparationPreDraw = null;
            if (!preparingFocusedShell()) return;
            preparationFrameCommit = () -> preparationHandler.post(() -> mountPreparationControls(epoch));
            if (root.isHardwareAccelerated()) {
                preparationFrameObserver = root.getViewTreeObserver();
                preparationFrameObserver.registerFrameCommitCallback(preparationFrameCommit);
            } else {
                // Software traversal has no frame-commit callback. Post beyond the current draw.
                preparationFrameCommit.run();
            }
        });
        root.invalidate();
    }

    private void stopWatchingPreparationShell() {
        preparationFrameEpoch++;
        preparationHandler.removeCallbacksAndMessages(null);
        if (preparationPreDraw != null) preparationPreDraw.removeListener();
        if (preparationFrameObserver != null && preparationFrameObserver.isAlive())
            preparationFrameObserver.unregisterFrameCommitCallback(preparationFrameCommit);
        preparationPreDraw = null;
        preparationFrameObserver = null;
        preparationFrameCommit = null;
    }

    private void mountPreparationControls(long epoch) {
        if (epoch != preparationFrameEpoch || !preparingFocusedShell()) return;
        stopWatchingPreparationShell();
        final var observation = beforePreparationMountForTests;
        if (observation != null) observation.accept(this);
        final LinearLayout controls = findViewById(R.id.i2p_controls_container);
        getLayoutInflater().inflate(crypto.crab.app.purl.ui.AppearanceActivity.skinLayout(this, R.layout.i2p_visit_activity), controls, true);
        controls.setVisibility(View.VISIBLE);
        ((TextView) findViewById(R.id.i2p_visit_destination)).setText(getIntent().getStringExtra(URL_TO_LOAD_IN_WEBVIEW));
        findViewById(R.id.i2p_visit_start).setOnClickListener(view -> confirmStart());
        findViewById(R.id.i2p_visit_cancel).setOnClickListener(view -> {
            if (namingCheck != null) { namingCheck.finishCheck(R.string.i2p_addresses_refresh); return; }
            if (preparation == null && !readingNaming) { finish(); return; }
            discardInitialOpen();
            startSerial++;
            if (readingNaming) {
                endPendingStart(R.string.i2p_not_connected);
                localRefusal = R.string.i2p_not_connected;
                render(controller.preparationSnapshot(preparation));
                return;
            }
            if (preparation != null) {
                localRefusal = R.string.i2p_visit_cancelled_owner;
                controller.cancelOwner(preparation, ownership, this);
                render(controller.preparationSnapshot(preparation));
            }
            else { localRefusal = R.string.i2p_not_connected; render(null); }
        });
        findViewById(R.id.i2p_visit_check_stop).setOnClickListener(view -> {
            if (preparation != null) controller.checkRetirement(preparation);
        });
        findViewById(R.id.i2p_visit_load).setOnClickListener(view -> loadPageExplicitly());
        sheets = new I2pVisitSheets(this);
        crypto.crab.app.purl.ui.web.ViewerPresentation.pinI2pActions(findViewById(R.id.main), true);
        status.setOnClickListener(sheets::optionsStatus);
        status.setFocusable(true);
        bindI2pStatusDetails(sheets::optionsStatus);
        findViewById(R.id.viewer_network_details_toggle).setOnClickListener(sheets::optionsStatus);
        findViewById(R.id.i2p_visit_load).setEnabled(false);
        render(controller.preparationSnapshot(preparation));
        final boolean initialize = freshEntry;
        if (returningFromNames && preparation == null && destination != null) {
            returningFromNames = false;
            localRefusal = 0;
        }
        freshEntry = false;
        // Even when another viewer owns a live generation, a new viewer has no
        // preparation of its own. Finish its local check before enabling Start.
        if (localRefusal == 0 && (preparation == null || !controller.hasActivePreparation()))
            checkNames(initialize && preparation == null);
        else if (localRefusal == 0 && !initialize && !displayOnly)
            deferredNames = preparation;
        resumeViewerShell();
    }

    @Override protected boolean viewerShellReady() { return sheets != null; }

    @Override protected void onRestart() {
        super.onRestart();
        if (preparation == null && isRecoverableLocalRefusal(localRefusal)) localRefusal = 0;
    }

    private static boolean isRecoverableLocalRefusal(int reason) {
        return reason == R.string.i2p_visit_identity_consent_required
                || reason == R.string.i2p_visit_start_refused
                || reason == R.string.i2p_visit_conflict
                || reason == R.string.i2p_visit_stopped
                || reason == R.string.i2p_visit_cancelled_owner
                || reason == R.string.i2p_visit_owner_lost;
    }

    @Override protected void onStart() {
        super.onStart(); visible = true;
        if (preparation != null) {
            final var receipt = controller.configurationReceipt(preparation, ownership);
            if (receipt != null && !controller.reattach(preparation, ownership, receipt, this))
                localRefusal = R.string.i2p_visit_owner_lost;
            if (!controller.observePreparation(preparation, ownership, this, changed)) {
                final var snapshot = controller.preparationSnapshot(preparation);
                preparedRoute = null;
                if (snapshot != null && snapshot.cause != null) {
                    // The routing owner stays closed. Retain only the original
                    // generation's terminal display; returning grants no work.
                    displayOnly = true; localRefusal = 0; retirementDisplay.run();
                } else {
                    // Another owner can still keep this generation active. Preserve
                    // a fresh explicit Start/join, with no old renderer authority.
                    displayOnly = false; preparation = null; ownership = null;
                    localRefusal = R.string.i2p_visit_owner_lost; render(null);
                }
            }
        } else render(null);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (sheets == null) {
            if (hasFocus) watchPreparationShell();
            else stopWatchingPreparationShell();
        } else if (hasFocus && visible) sheets.restoreOpenerFocus();
    }

    @Override protected void onStop() {
        visible = false; startSerial++;
        retirementDisplayHandler.removeCallbacks(retirementDisplay);
        if (sheets != null) sheets.dismiss();
        if (confirmation != null) { confirmation.dismiss(); confirmation = null; }
        if (preparation != null) controller.removePreparationObserver(preparation, ownership, this, changed);
        super.onStop();
    }
    @Override protected void onDestroy() {
        stopWatchingPreparationShell();
        super.onDestroy(); // Shared viewer invalidates work and destroys its actual renderer first.
        if (preparation != null && !isChangingConfigurations()) controller.closeOwner(preparation, ownership, this);
    }
    @Override public Object onRetainCustomNonConfigurationInstance() {
        final var archive = super.onRetainCustomNonConfigurationInstance();
        return preparation == null && archive == null && archiveEntry == null ? null
                : new RetainedOwner(preparation, ownership, archive, archiveEntry);
    }
    @Override protected Object archiveRetentionPayload(Object retained) {
        return retained instanceof RetainedOwner value ? value.archive : null;
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("i2p.returningFromNames", returningFromNames);
        state.putInt("i2p.localRefusal", localRefusal); super.onSaveInstanceState(state);
    }

    @Override protected void onViewerProviderCompleted() {
        if (viewerProviderFailed() && localRefusal == 0) localRefusal = R.string.viewer_provider_start_failed;
        if (controller != null) render(controller.preparationSnapshot(preparation));
    }

    private void confirmStart() {
        if (!viewerProviderAvailable() || !visible || !isSafeContext(this) || !initialEntryAllowed() || destination == null || readingNaming || confirmation != null) return;
        final var observed = controller.preparationSnapshot(preparation);
        if (observed != null && observed.retirement != I2pGenerationOwner.Retirement.COMPLETE) return;
        if (!preparationResumed || namingCheck != null || isFinishing()
                || !destination.exactUrl.equals(getIntent().getStringExtra(URL_TO_LOAD_IN_WEBVIEW))) return;
        if (observed != null && deferredNames == preparation && checkedRevision < 0) {
            final var recovery = new RecoveryStart();
            localRefusal = hasWindowFocus() ? recovery.refusal(false) : R.string.i2p_addresses_refresh;
            if (localRefusal != 0) {
                if (localRefusal == R.string.i2p_addresses_refresh) deferredNames = null;
                render(observed);
                return;
            }
            checkNames(false, recovery);
            return;
        }
        if (localRefusal == R.string.i2p_address_missing) {
            returningFromNames = true;
            crypto.crab.app.purl.ui.I2pNamesActivity.addAddress(this, destination);
            return;
        }
        if (localRefusal == R.string.i2p_visit_naming_setup_required) { openI2pNames(); return; }
        if (localRefusal == R.string.i2p_addresses_busy || localRefusal == R.string.i2p_addresses_refresh
                || localRefusal == R.string.i2p_visit_naming_unavailable
                || !AndroidI2pNamingSession.get(this).stillObserved(checkedRevision)) {
            checkNames(false);
            return;
        }
        // Joining a live generation never creates an identity and must not inspect
        // a writer mid-enrollment. A later fresh attempt still needs admission.
        if (controller.hasActivePreparation()) {
            showStart(false, false);
            return;
        }
        observeStartIdentity(null);
    }

    private void observeStartIdentity(RecoveryStart recovery) {
        final long serial = recovery == null ? ++startSerial : recovery.serial;
        observingIdentity = readingNaming = true;
        render(controller.preparationSnapshot(preparation));
        controller.observeIdentity(result -> {
            observingIdentity = readingNaming = false;
            if (!visible || !isSafeContext(this) || isFinishing()) return;
            final var current = controller.preparationSnapshot(preparation);
            render(current);
            if (serial != startSerial || !preparationResumed || !initialEntryAllowed()
                    || !viewerProviderAvailable() || confirmation != null || namingCheck != null
                    || !destination.exactUrl.equals(getIntent().getStringExtra(URL_TO_LOAD_IN_WEBVIEW))) return;
            localRefusal = recovery != null ? recovery.refusal(true)
                    : AndroidI2pNamingSession.get(this).stillObserved(checkedRevision) ? 0 : R.string.i2p_addresses_refresh;
            if (localRefusal != 0) { render(current); return; }
            if (controller.hasActivePreparation()) {
                localRefusal = R.string.i2p_visit_conflict;
            } else if (result == I2pWriterOwnership.IdentityAdmission.UNAVAILABLE) {
                localRefusal = R.string.i2p_visit_saved_state_unavailable;
            } else {
                showStart(recovery == null && mayOfferInitialOpen,
                        result == I2pWriterOwnership.IdentityAdmission.CONSENT_REQUIRED, recovery);
                return;
            }
            render(current);
        });
    }

    private void showStart(boolean offer, boolean needsIdentity) {
        showStart(offer, needsIdentity, null);
    }

    private void showStart(boolean offer, boolean needsIdentity, RecoveryStart recovery) {
        final var start = I2pVisitDialogs.start(this, destination.exactUrl, offer, needsIdentity,
                (dialog, checked) -> acceptStart(dialog, checked, false, recovery));
        final var dialog = start.dialog();
        confirmation = dialog;
        dialog.setOnDismissListener(owner -> { if (confirmation == owner) confirmation = null; });
        ScreenCapturePolicy.showDialog(dialog, this);
        I2pVisitDialogs.decorateStart(start, this,
                offer ? () -> acceptStart(dialog, start.consent(), true, null) : null);
    }

    private void acceptStart(android.content.DialogInterface dialog, boolean explicitFirstIdentity, boolean open,
                             RecoveryStart recovery) {
        if (!viewerProviderAvailable() || confirmation != dialog || !preparationResumed || isFinishing() || !visible || !isSafeContext(this)
                || !initialEntryAllowed() || destination == null
                || !destination.exactUrl.equals(getIntent().getStringExtra(URL_TO_LOAD_IN_WEBVIEW))) return;
        if (open && (!mayOfferInitialOpen || !resumedForInitialOpen())) return;
        final long acceptedAt = android.os.SystemClock.elapsedRealtime();
        final var facts = controller.confirmationFacts();
        mayOfferInitialOpen = false;
        if (recovery != null) {
            localRefusal = recovery.refusal(false);
            if (localRefusal != 0) { render(controller.preparationSnapshot(preparation)); return; }
        }
        if (!AndroidI2pNamingSession.get(this).stillObserved(checkedRevision)) {
            localRefusal = R.string.i2p_addresses_refresh;
            checkedRevision = -1;
            render(controller.preparationSnapshot(preparation));
            return;
        }
        if (open && controller.hasActivePreparation()) {
            localRefusal = R.string.i2p_visit_conflict;
            render(controller.preparationSnapshot(preparation));
            return;
        }
        final var refusal = recovery != null ? I2pController.StartRefusal.NONE : controller.startRefusal(this, destination);
        if (refusal != I2pController.StartRefusal.NONE) {
            localRefusal = startReason(refusal); render(controller.preparationSnapshot(preparation)); return;
        }
        // Platform admission still precedes Start authority, identity and the PREPARE process.
        // It cannot be relaxed by an Activity, URL, preference, boolean or fixture-ready observation.
        try { I2pRunAdmission.requireAvailable(); }
        catch (IOException unavailable) {
            localRefusal = R.string.i2p_visit_backend_unavailable; render(controller.preparationSnapshot(preparation)); return;
        }
        try {
            final var shared = open ? null : controller.joinPreparation(this, destination, changed);
            if (shared != null) {
                displayOnly = false; retirementDisplayHandler.removeCallbacks(retirementDisplay);
                displayOpenUntil = -1;
                preparation = shared; ownership = controller.ownerFor(shared, this); runSubmitted = false;
                localRefusal = 0;
                controller.observePreparation(preparation, ownership, this, changed); return;
            }
        } catch (IllegalStateException refused) {
            localRefusal = R.string.i2p_visit_conflict; render(controller.preparationSnapshot(preparation)); return;
        }
        final var attempt = new PendingStart(acceptedAt, facts);
        localRefusal = attempt.refusal();
        if (localRefusal != 0) { render(controller.preparationSnapshot(preparation)); return; }
        initialOpenAcceptedAt = open ? acceptedAt : -1;
        displayOpenUntil = open ? acceptedAt + INITIAL_OPEN_MS : -1;
        pendingStart = attempt;
        readingNaming = true;
        render(controller.preparationSnapshot(preparation));
        preparationHandler.postDelayed(attempt, 250);
        try {
            controller.readStartAuthority(explicitFirstIdentity,
                    () -> pendingStart == attempt && attempt.refusal() == 0, result -> {
                readingNaming = false;
                // Only this confirmed, still-visible attempt can consume the local observation.
                if (pendingStart != attempt) {
                    if (visible && isSafeContext(this)) render(controller.preparationSnapshot(preparation));
                    return;
                }
                final long authorizedAt = initialOpenAcceptedAt;
                final long openUntil = displayOpenUntil;
                endPendingStart(attempt.refusal());
                if (localRefusal != 0) {
                    if (visible && isSafeContext(this)) render(controller.preparationSnapshot(preparation));
                    return;
                }
                if (result.identity() != I2pWriterOwnership.IdentityAdmission.ADMITTED) {
                    localRefusal = result.identity() == I2pWriterOwnership.IdentityAdmission.CONSENT_REQUIRED
                            ? R.string.i2p_visit_identity_consent_required : R.string.i2p_visit_saved_state_unavailable;
                    render(controller.preparationSnapshot(preparation)); return;
                }
                if (result.naming() != I2pNamingStore.Status.PRESENT || !controller.admitsNaming(destination)) {
                    localRefusal = switch (result.naming()) {
                        case NEVER_INITIALIZED -> R.string.i2p_visit_naming_setup_required;
                        case PRESENT -> R.string.i2p_address_missing;
                        default -> R.string.i2p_visit_naming_unavailable;
                    };
                    render(controller.preparationSnapshot(preparation)); return;
                }
                if (!AndroidI2pNamingSession.get(this).stillObserved(checkedRevision)) {
                    localRefusal = R.string.i2p_addresses_refresh;
                    render(controller.preparationSnapshot(preparation));
                    return;
                }
                try {
                    runSubmitted = false;
                    preparation = controller.beginPreparation(this, changed, attempt.acceptedAt, attempt.facts);
                    displayOnly = false; retirementDisplayHandler.removeCallbacks(retirementDisplay);
                    ownership = controller.ownerFor(preparation, this);
                    displayOpenUntil = openUntil;
                    if (authorizedAt >= 0 && resumedForInitialOpen()) {
                        final var pending = new InitialOpen(preparation, destination.exactUrl, authorizedAt);
                        if (pending.current()) initialOpen = pending;
                    }
                    preparation.explicitFirstIdentity = explicitFirstIdentity;
                    controller.observePreparation(preparation, ownership, this, changed);
                } catch (IllegalStateException refused) {
                    localRefusal = attempt.refusal();
                    if (localRefusal == 0) localRefusal = R.string.i2p_visit_start_refused;
                    render(controller.preparationSnapshot(preparation));
                }
            });
        } catch (IllegalStateException refused) {
            endPendingStart(R.string.i2p_visit_conflict);
            readingNaming = false;
            render(controller.preparationSnapshot(preparation));
        }
    }

    int namedAddressCount() { return controller.cachedTrustedNameCount(); }

    void openI2pNames() {
        returningFromNames = true;
        crypto.crab.app.purl.ui.I2pNamesActivity.open(this);
    }

    void openInspectFromOptions(View opener) {
        openViewerInspector(opener);
    }

    void stopI2pFromSheet() {
        if (visible && isSafeContext(this) && preparation != null && confirmation == null) {
            discardInitialOpen();
            controller.stop(preparation, ownership, this);
        }
    }

    CharSequence connectionFacts(I2pVisitPresentation.Panel panel) {
        final TextView vpn = findViewById(R.id.viewer_vpn_details);
        final TextView page = findViewById(R.id.viewer_page_summary);
        final CharSequence inspection = viewerInspectionNotice();
        final var snapshot = controller == null ? null : controller.preparationSnapshot(preparation);
        final var counters = pendingStart != null || snapshot == null ? null : snapshot.wire;
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(this);
        final int headingColor = getColor(zorro ? R.color.e_primary : R.color.b_primary);
        final var out = new android.text.SpannableStringBuilder();

        appendFactHeading(out, getString(R.string.i2p_facts_section_session), headingColor, false);
        out.append(page.getText());
        out.append('\n').append(getString(R.string.i2p_visit_observed_phase, phaseText(snapshot)));
        out.append('\n').append(counters == null
                ? getString(R.string.i2p_wire_unknown)
                : getString(R.string.i2p_wire_last_observed, counters.received, counters.sent,
                    counters.total, counters.peers, counters.peerLimit, counters.reseeds,
                    Math.max(0, (android.os.SystemClock.elapsedRealtime() - counters.at) / 1000)));
        if (!panel.elapsed().isEmpty()) out.append('\n').append(panel.elapsed());
        if (!panel.limit().isEmpty()) out.append('\n').append(panel.limit());

        appendFactHeading(out, getString(R.string.i2p_facts_section_vpn), headingColor, true);
        out.append(vpn.getText());
        out.append('\n').append(getString(R.string.viewer_vpn_scope));
        out.append('\n').append(getString(R.string.viewer_vpn_limits));
        out.append("\n\n").append(getString(R.string.viewer_active_tests_unavailable));

        appendFactHeading(out, getString(R.string.i2p_facts_section_limits), headingColor, true);
        out.append(super.i2pDetailsText());
        out.append("\n\n").append(getString(R.string.i2p_visit_resource_notice));

        if (inspection.length() > 0) {
            appendFactHeading(out, getString(R.string.i2p_facts_section_inspection), headingColor, true);
            out.append(inspection);
        }
        return out;
    }

    private static void appendFactHeading(android.text.SpannableStringBuilder out, String heading,
                                          int color, boolean separate) {
        if (separate) out.append("\n\n");
        final int start = out.length();
        out.append(heading);
        final int end = out.length();
        out.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new android.text.style.ForegroundColorSpan(color),
                start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.append('\n');
    }

    @Override protected void onI2pPrivacyDetailsRequested(View anchor) {
        if (sheets != null) sheets.privacyDetails(anchor);
    }

    int formsActionLabel() { return displayedNativeFormsAction(); }

    boolean formsActionEnabled() { return canActivateDisplayedNativeFormsAction(); }

    void activateFormsAction(int label, Runnable dismiss) {
        activateDisplayedNativeFormsAction(label, dismiss);
    }

    CharSequence formsLimitation() { return i2pNativeFormsLimitation(); }

    boolean showsForms() { return displaysI2pForms(); }

    int scriptActionLabel() { return displayedI2pJavaScriptAction(); }

    void activateScriptAction(int label, Runnable dismiss) { activateI2pJavaScriptAction(label, dismiss); }

    String scriptStatus() { return displayedScriptsStatus(); }

    @Override protected void onI2pScriptControlsChanged() {
        if (sheets != null) sheets.refreshScriptControls();
    }

    @Override protected void onI2pScriptDetailsRequested(View anchor) {
        if (sheets != null) sheets.scriptDetails(anchor);
    }

    private boolean showingPageWait;

    @Override protected void onI2pPageDisplay(boolean navigationStarted) {
        if (sheets == null) return;
        final int visibility = navigationStarted ? View.VISIBLE : View.GONE;
        // Options provides Inspect before the first Load. Bring back the viewer dock on navigation.
        setViewerDockRequested(navigationStarted);
        for (int id : new int[]{R.id.action_reload, R.id.add_address}) {
            final View view = findViewById(id);
            if (view != null && view.getVisibility() != visibility) view.setVisibility(visibility);
        }
        sheets.setNavigationStarted(navigationStarted);
        sheets.refreshConnectionFacts();
        if (showingPageWait != viewerPageLoading()) render(controller.preparationSnapshot(preparation));
    }

    private void render(I2pGenerationOwner.Snapshot snapshot) {
        if (sheets == null) return;
        showingPageWait = viewerPageLoading();
        final var stage = I2pVisitDisplay.state(snapshot, preparation == null ? null : preparation.observedStage);
        final boolean withdrawn = displayOnly || (controller != null && controller.ownerWithdrawn(preparation, ownership, this));
        final boolean fullReady = !withdrawn && i2pRenderer != null && i2pRenderer.isCurrent();
        final var local = pendingStart == null ? null : pendingStart.deadlines.observe();
        final var networkStage = local != null ? ViewerNetworkDisplay.Stage.PREPARING : ViewerNetworkDisplay.i2pStage(stage, fullReady,
                withdrawn || localRefusal != 0 && localRefusal != R.string.i2p_address_missing);
        final String stageText = statusText(snapshot, networkStage);
        final boolean active = snapshot != null && snapshot.retirement == I2pGenerationOwner.Retirement.ACTIVE
                && snapshot.cause == null;
        final boolean retired = snapshot == null || snapshot.retirement == I2pGenerationOwner.Retirement.COMPLETE;
        final int explanation = local != null ? R.string.i2p_check_local : namingCheck != null ? R.string.i2p_names_loading : localRefusal != 0 ? localRefusal
                : fullReady && showingPageWait ? R.string.viewer_opening
                : fullReady ? R.string.i2p_visit_ready_load : snapshot == null || snapshot.cause == null
                ? R.string.i2p_visit_load_unavailable : causeReason(snapshot);
        final CharSequence explanationText = explanation == R.string.i2p_visit_naming_setup_required
                ? getString(explanation, getString(R.string.i2p_connection_options), getString(R.string.i2p_names_title),
                        getString(R.string.i2p_names_setup))
                : getText(explanation);
        final TextView reason = findViewById(R.id.viewer_route_reason);
        if (!android.text.TextUtils.equals(reason.getText(), explanationText)) reason.setText(explanationText);
        String elapsedText = "", limitText = "", trafficText = "";
        if (local != null || snapshot != null) {
            final var timing = local != null ? local : snapshot.deadlines;
            // The design's inline "Limits and traffic" line restates only the owner's last real wire observation (no clock of its
            // own, so no "seconds ago" that could go stale between renders); without one the static details hint stands alone.
            final var wire = local != null ? null : snapshot.wire;
            if (wire != null) {
                final var number = java.text.NumberFormat.getIntegerInstance(getResources().getConfiguration().getLocales().get(0));
                trafficText = getString(R.string.i2p_visit_traffic_inline, number.format(wire.received), number.format(wire.sent),
                        wire.peers, wire.peerLimit);
            }
            // Counter is not a live region. Stage/reason changes alone are announced.
            elapsedText = getString(R.string.i2p_visit_elapsed, timing.elapsedSinceStartMs / 1000,
                    Math.max(0, timing.remainingMs / 1000));
            final int warning = switch (timing.notice) {
                case STILL_CONNECTING -> local == null ? R.string.i2p_visit_still_connecting : R.string.i2p_check_running;
                case LOAD_REQUIRED -> local == null ? R.string.i2p_visit_load_required
                        : displayOpenUntil >= 0 ? R.string.i2p_check_expired : R.string.i2p_check_long;
                case FIVE_MINUTES -> R.string.i2p_visit_five_minutes;
                case ONE_MINUTE -> R.string.i2p_visit_one_minute;
                default -> 0;
            };
            limitText = warning == 0 ? "" : getString(warning);
            if (local != null && timing.notice == I2pGenerationDeadlines.Notice.LOAD_REQUIRED)
                limitText += " " + getString(R.string.vp_manual, getString(R.string.i2p_connection_load));
        }
        // Read-only restatement of the observed engine step.
        final var checks = snapshot != null && snapshot.cause == null
                ? crypto.crab.app.purl.ui.web.ViewerChecklist.i2p(
                        I2pVisitDisplay.step(snapshot, preparation == null ? null : preparation.observedStage))
                : I2pVisitDisplay.stopRows(snapshot);
        final boolean specificReason = explanation != R.string.i2p_visit_load_unavailable
                && explanation != R.string.i2p_visit_ready_load && explanation != R.string.viewer_opening;
        final var panel = new I2pVisitPresentation.Panel(stageText, explanationText.toString(),
                elapsedText, limitText, !(active && !withdrawn),
                viewerProviderAvailable() && destination != null && I2pBrowsingCapabilities.supportsPort(destination.port)
                        && retired && !readingNaming && namingCheck == null,
                namingCheck != null || local != null || observingIdentity || (!withdrawn && active && !fullReady),
                networkStage == ViewerNetworkDisplay.Stage.READY && visible && !showingPageWait,
                active && !withdrawn,
                snapshot != null && snapshot.retirement == I2pGenerationOwner.Retirement.BLOCKED,
                namingCheck != null || local != null || active && !withdrawn && !fullReady, trafficText,
                // Start is disabled for the pending retirement exactly when a stop (a recorded cause) is not yet COMPLETE.
                snapshot != null && snapshot.cause != null && !retired ? getString(R.string.i2p_visit_start_after_retirement) : "",
                snapshot != null && snapshot.retirement == I2pGenerationOwner.Retirement.BLOCKED,
                snapshot != null && snapshot.cause != null && snapshot.retirement != I2pGenerationOwner.Retirement.COMPLETE,
                switch (networkStage) {
                    case READY -> I2pVisitPresentation.Tone.READY;
                    case OFF -> I2pVisitPresentation.Tone.OFF;
                    case NOT_STARTED -> I2pVisitPresentation.Tone.NEUTRAL;
                    default -> I2pVisitPresentation.Tone.PENDING; // connecting, preparing, stopping and every blocked/recovery warning are amber (B-12)
                });
        final View root = findViewById(R.id.main);
        I2pVisitPresentation.apply(root, panel, specificReason);
        setI2pWait(local != null ? local.elapsedSinceStartMs : active && !withdrawn && !fullReady ? snapshot.deadlines.elapsedSinceStartMs : -1,
                local != null ? R.string.i2p_check_local : I2pVisitDisplay.waitStep(snapshot, preparation == null ? null : preparation.observedStage),
                trafficText.isEmpty() ? elapsedText : elapsedText + "\n" + trafficText,
                fullReady && !limitText.isEmpty());
        sheets.update(panel, checks, specificReason);
        sheets.namingAction(namingCheck != null, localRefusal);
        if (showingPageWait) {
            findViewById(R.id.i2p_visit_load).setVisibility(View.GONE);
            if (explanation == R.string.viewer_opening)
                findViewById(R.id.i2p_visit_load_reason).setVisibility(View.GONE);
        }
        crypto.crab.app.purl.ui.web.ViewerPresentation.arrangeStateBar(root);
        final var route = displayOnly || preparation == null ? null : controller.readyRoute(preparation, ownership, this);
        if (visible && route != null && route != preparedRoute) {
            preparedRoute = route; refreshI2pRoute(); // Prepare this empty viewer; never Load.
        }
        refreshI2pStatus();
        // A PREPARED transition may continue only this explicitly confirmed attempt, never Load.
        if (visible && !withdrawn && active && preparation != null && preparation.prepared && !preparation.runRequested && !runSubmitted) {
            runSubmitted = true; controller.run(preparation, preparation.explicitFirstIdentity);
        }
    }
    @Override protected boolean isI2pViewer() { return true; }
    @Override protected boolean initialTorSelection() { return false; }
    @Override protected boolean initialEntryAllowed() {
        return (!archiveEntryRequired || archiveEntry != null && archiveEntry.matches(getIntent()))
                && I2pVisitDestination.parse(getIntent().getStringExtra(URL_TO_LOAD_IN_WEBVIEW)) != null;
    }
    @Override protected int initialEntryRefusalMessage() {
        return archiveEntryRequired ? R.string.archive_child_cancelled : super.initialEntryRefusalMessage();
    }
    @Override protected boolean initialNavigationAllowed() { return false; }
    @Override protected NativeRouteIdentity i2pReadyIdentity() throws IOException {
        if (displayOnly || controller == null || preparation == null) throw new IOException("I2P owner unavailable");
        return controller.readyIdentity(preparation, ownership, this);
    }
    @Override protected I2pController.RendererRoute i2pRendererRoute(WebView view) {
        final var route = i2pRenderer;
        return route != null && route.owns(view) ? route : null;
    }
    @Override protected void acquireI2pRenderer(WebView view, NativeFormProxyCoordinator.RouteCallback callback) {
        if (displayOnly || controller == null || preparation == null) { callback.failed(NativeFormProxyCoordinator.Failure.STALE); return; }
        final var pending = initialOpen;
        initialOpen = null; // Only the first acquisition of this original preparation can receive the grant.
        final boolean combine = pending != null && pending.preparation() == preparation && pending.current();
        try {
            i2pRenderer = controller.acquireRenderer(preparation, ownership, this, view,
                    combine ? pending.url() : null, new I2pController.RendererCallback() {
                private boolean granted;
                @Override public void ready(I2pController.RendererRoute route) {
                    if (pending != null && pending.preparation() == preparation) displayOpenUntil = -1;
                    i2pRenderer = route; granted = true;
                    try {
                        callback.acquired(route.nativeLease());
                        if (combine && pending.current()) connectAndOpen(view, pending.url(),
                                () -> pending.current() && controller.consumeInitialVisit(route, pending.url()));
                    } finally {
                        controller.discardInitialVisit(route);
                    }
                    if (visible) render(controller.preparationSnapshot(preparation));
                }
                @Override public void refused(NativeFormProxyCoordinator.Failure reason) {
                    if (pending != null && pending.preparation() == preparation) displayOpenUntil = -1;
                    if (granted) callback.invalidated(reason); else callback.failed(reason);
                    if (visible) render(controller.preparationSnapshot(preparation));
                }
            });
        } catch (IOException unavailable) {
            displayOpenUntil = -1;
            callback.failed(NativeFormProxyCoordinator.Failure.STALE);
        }
    }
    private boolean resumedForInitialOpen() {
        return getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED);
    }

    private void discardInitialOpen() {
        initialOpenAcceptedAt = -1;
        displayOpenUntil = -1;
        initialOpen = null;
        if (controller != null) controller.discardInitialVisit(i2pRenderer);
    }

    @Override protected void releaseI2pRendererAfterDestroy(WebView view) {
        final var route = i2pRenderer;
        if (route != null && route.owns(view)) {
            controller.releaseRendererAfterDestroy(route); i2pRenderer = null;
        }
    }
    @Override protected void authorizeI2pLoad(String exactUrl) throws IOException {
        if (!initialEntryAllowed() || displayOnly || controller == null || i2pRenderer == null || !exactUrl.equals(controller.consumeLoad(i2pRenderer, exactUrl)))
            throw new IOException("I2P Load unavailable");
    }
    @Override protected ViewerNetworkDisplay.Stage i2pNetworkStage() {
        if (pendingStart != null) return ViewerNetworkDisplay.Stage.PREPARING;
        final var snapshot = controller == null ? null : controller.preparationSnapshot(preparation);
        final var observed = I2pVisitDisplay.state(snapshot, preparation == null ? null : preparation.observedStage);
        final boolean withdrawn = displayOnly || (controller != null && controller.ownerWithdrawn(preparation, ownership, this));
        final var renderer = i2pRenderer;
        return ViewerNetworkDisplay.i2pStage(observed, !withdrawn && renderer != null && renderer.isCurrent(),
                withdrawn || localRefusal != 0 && localRefusal != R.string.i2p_address_missing);
    }
    @Override protected String i2pDetailsText() {
        final var snapshot = controller == null ? null : controller.preparationSnapshot(preparation);
        final var counters = pendingStart != null || snapshot == null ? null : snapshot.wire;
        return super.i2pDetailsText() + "\n\n" + getString(R.string.i2p_visit_observed_phase, phaseText(snapshot))
                + "\n\n" + (counters == null
                ? getString(R.string.i2p_wire_unknown)
                : getString(R.string.i2p_wire_last_observed, counters.received, counters.sent,
                    counters.total, counters.peers, counters.peerLimit, counters.reseeds,
                    Math.max(0, (android.os.SystemClock.elapsedRealtime() - counters.at) / 1000)));
    }

    @Override protected String i2pStatusText() {
        final var snapshot = controller == null ? null : controller.preparationSnapshot(preparation);
        return statusText(snapshot, i2pNetworkStage());
    }
    private String statusText(I2pGenerationOwner.Snapshot snapshot, ViewerNetworkDisplay.Stage stage) {
        if (pendingStart != null) return getString(pendingStart.deadlines.observe().elapsedSinceStartMs < 60_000
                ? R.string.i2p_check_preparing : R.string.i2p_check_still);
        return stage == ViewerNetworkDisplay.Stage.CONNECTING
                ? getString(R.string.i2p_visit_connecting_phase, phaseText(snapshot)) : getString(statusResource(stage));
    }
    private String phaseText(I2pGenerationOwner.Snapshot snapshot) {
        if (pendingStart != null) return getString(R.string.i2p_check_local);
        return getString(switch (I2pVisitDisplay.phase(snapshot, preparation == null ? null : preparation.observedStage)) {
            case NONE -> R.string.i2p_phase_none;
            case UNKNOWN -> R.string.i2p_phase_unknown;
            case PRIVATE_WORKER -> R.string.i2p_phase_private_worker;
            case ROUTER_STATE -> R.string.i2p_phase_router_state;
            case NAMING -> R.string.i2p_phase_naming;
            case BOOTSTRAP -> R.string.i2p_phase_bootstrap;
            case CACHED_PEERS -> R.string.i2p_phase_cached_peers;
            case PEERS -> R.string.i2p_phase_peers;
            case CLIENT -> R.string.i2p_phase_client;
            case TUNNELS -> R.string.i2p_phase_tunnels;
            case VIEWER -> R.string.i2p_visit_preparing_viewer;
        });
    }
    private static int statusResource(ViewerNetworkDisplay.Stage stage) {
        return switch (stage) {
            case NOT_STARTED -> R.string.i2p_visit_not_started;
            case CONNECTING -> R.string.i2p_visit_connecting;
            case PREPARING -> R.string.i2p_visit_preparing_viewer;
            case READY -> R.string.i2p_visit_ready;
            case RETIRING -> R.string.i2p_visit_stopping;
            case OFF -> R.string.i2p_visit_off;
            case RECOVERY_BLOCKED -> R.string.i2p_visit_recovery_blocked;
            default -> R.string.i2p_visit_blocked;
        };
    }

    private static int startReason(I2pController.StartRefusal refusal) {
        return switch (refusal) {
            case UNSUPPORTED_PORT -> R.string.i2p_visit_destination_refused;
            case FOREGROUND -> R.string.i2p_visit_foreground_required;
            case DEVICE_LOCKED -> R.string.i2p_visit_start_locked;
            case DEVICE_INACTIVE -> R.string.i2p_visit_inactive;
            case METERED -> R.string.i2p_visit_unmetered_required;
            case NETWORK -> R.string.i2p_visit_network_required;
            case NATIVE_CONFLICT, OTHER_OWNER -> R.string.i2p_visit_conflict;
            case NATIVE_UNSUPPORTED -> R.string.i2p_visit_webview_unsupported;
            case NATIVE_CONFIGURATION -> R.string.i2p_visit_webview_unavailable;
            default -> R.string.i2p_visit_observation_unavailable;
        };
    }
    private int causeReason(I2pGenerationOwner.Snapshot state) {
        final var bootstrap = I2pVisitDisplay.bootstrapRefusal(state, preparation == null ? null : preparation.observedStage);
        if (bootstrap == I2pVisitDisplay.BootstrapRefusal.RATE_LIMITED) return R.string.i2p_bootstrap_rate_limited;
        if (bootstrap == I2pVisitDisplay.BootstrapRefusal.HTTP_REFUSED) return R.string.i2p_bootstrap_http_refused;
        final var limit = I2pVisitDisplay.observedLimit(state);
        if (limit != null) return limit == I2pGenerationDeadlines.Reason.STARTUP_LIMIT
                ? R.string.i2p_visit_timeout : R.string.i2p_visit_session_limit;
        if (state.cause == I2pGenerationOwner.Cause.PROCESS_LOST && state.wireTerminal != null)
            return switch (state.wireTerminal) {
                case BYTE_LIMIT -> R.string.i2p_wire_byte_limit;
                case CHANNEL_LIMIT -> R.string.i2p_wire_channel_limit;
                case OWNERSHIP -> R.string.i2p_wire_ownership;
                case CLOSE_UNPROVED -> R.string.i2p_wire_close_unproved;
                case COUNTER_OVERFLOW -> R.string.i2p_wire_counter_overflow;
                case STOP -> R.string.i2p_wire_stopped;
                case SAVED_STATE_UNAVAILABLE -> R.string.i2p_visit_saved_state_unavailable;
            };
        return switch (state.cause) {
            case BACKGROUND -> R.string.i2p_visit_background;
            case LOCKED -> R.string.i2p_visit_locked;
            case NETWORK_CHANGED -> R.string.i2p_visit_network_changed;
            case OWNER_LOST -> R.string.i2p_visit_owner_lost;
            case RESOURCE_REFUSAL -> R.string.i2p_visit_resource_refused;
            case DEADLINE -> state.deadlines.reason == I2pGenerationDeadlines.Reason.STARTUP_LIMIT
                    ? R.string.i2p_visit_timeout : R.string.i2p_visit_session_limit;
            case CANCEL, STOP -> R.string.i2p_visit_stopped;
            default -> R.string.i2p_visit_connection_failed;
        };
    }
}
