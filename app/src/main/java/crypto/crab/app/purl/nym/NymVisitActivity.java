package crypto.crab.app.purl.nym;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.Lifecycle;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.ArchiveOnlineActivity;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.NativeRouteIdentity;
import crypto.crab.app.purl.ui.web.ViewerNetworkDisplay;
import crypto.crab.app.purl.ui.web.ViewerPresentation;
import crypto.crab.app.purl.ui.web.ViewerStartChoice;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.NymDestinationPolicy;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.RequestUtils;

/** Fixed Nym viewer. A per-visit controller owns its original worker and renderer lease. */
public final class NymVisitActivity extends WebActivity {
    private static final String CREDENTIAL_CLEANED = "crypto.crab.app.purl.NYM_CREDENTIAL_CLEANED";
    private static final String CONFIRMED_LINK = "crypto.crab.app.purl.NYM_CONFIRMED_LINK";
    private static final int MAX_PENDING_LINKS = 16;
    private static final long LINK_HANDOFF_MS = 30_000;
    private static final Map<String, PendingLink> pendingLinks = new HashMap<>();

    private record PendingLink(NymDestinationPolicy.CredentialLink link, long expiresAt) { }
    private record PendingStart(String destination, String display, String gateway, String requester,
                                NymRequesterPolicy.Profile profile) { }

    private record InitialOpen(NymVisitController session, String destination) { }
    private boolean mayOfferInitialOpen;
    private InitialOpen initialOpen;
    private NymDestinationPolicy.CredentialLink initialLink;
    private String confirmedDestination;
    private volatile NymVisitController controller;
    private AlertDialog confirmation;
    private NymNodePicker nodePicker;
    private PendingStart pendingStart;
    private View start, load, stop;
    private LinearLayout controls, guidance;
    private android.widget.FrameLayout routeActions;
    private TextView guidanceTitle, guidanceMessage;
    private boolean foreground;
    private boolean arming;
    private boolean loadInterrupted;
    private int localFailure;
    private boolean archiveEntryRequired;
    private ArchiveOnlineActivity.PrivateEntry archiveEntry;
    private record RetainedArchiveEntry(ArchiveOnlineActivity.PrivateEntry entry, Object archive) { }

    /** Called on the main thread only by a live Visit/Cleaning Continue decision. */
    public static void openConfirmedLink(android.app.Activity activity, NymDestinationPolicy.CredentialLink link) {
        final long now = SystemClock.elapsedRealtime();
        pendingLinks.values().removeIf(pending -> pending.expiresAt() <= now);
        if (pendingLinks.size() >= MAX_PENDING_LINKS) {
            android.widget.Toast.makeText(activity, R.string.nym_start_unavailable, android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        final String token = UUID.randomUUID().toString();
        final Intent intent = RequestUtils.nymViewerIntent(activity, link.original()).putExtra(CONFIRMED_LINK, token);
        pendingLinks.put(token, new PendingLink(link, now + LINK_HANDOFF_MS));
        // Also clear a launch the framework never delivered, without retaining its Activity.
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                () -> pendingLinks.remove(token), LINK_HANDOFF_MS);
        try {
            activity.startActivity(intent);
        } catch (RuntimeException failure) {
            pendingLinks.remove(token);
            throw failure;
        }
    }

    /** The cleaned credential decision opens the same viewer, with separate Start and Load. */
    public static void openCleanedLink(android.app.Activity activity, String cleanUrl) {
        activity.startActivity(RequestUtils.nymViewerIntent(activity, cleanUrl).putExtra(CREDENTIAL_CLEANED, true));
    }

    @Override public void onCreate(Bundle savedState) {
        final Intent intent = getIntent();
        archiveEntryRequired = ArchiveOnlineActivity.isArchiveEntry(intent);
        mayOfferInitialOpen = savedState == null && !archiveEntryRequired && !intent.hasExtra(CONFIRMED_LINK)
                && !intent.getBooleanExtra(CREDENTIAL_CLEANED, false);
        final PendingLink pending = pendingLinks.remove(intent.getStringExtra(CONFIRMED_LINK));
        intent.removeExtra(CONFIRMED_LINK);
        if (savedState == null && !archiveEntryRequired && pending != null
                && SystemClock.elapsedRealtime() < pending.expiresAt()
                && pending.link().original().equals(intent.getStringExtra(URL_TO_LOAD_IN_WEBVIEW))) {
            initialLink = pending.link();
        }
        if (archiveEntryRequired) {
            final var retained = getLastCustomNonConfigurationInstance();
            if (retained instanceof RetainedArchiveEntry value) archiveEntry = value.entry();
            else if (savedState == null) archiveEntry = ArchiveOnlineActivity.consumeNymEntry(getIntent());
        }
        super.onCreate(savedState);
        if (!initialEntryAllowed() || viewerDestinationUrl() == null) { finish(); return; }
        controls = findViewById(R.id.i2p_controls_container);
        getLayoutInflater().inflate(isZorro(this) ? R.layout.e_nym_visit_controls : R.layout.nym_visit_controls, controls, true);
        controls.setVisibility(View.VISIBLE);
        start = findViewById(R.id.nym_visit_start);
        load = findViewById(R.id.nym_visit_load);
        stop = findViewById(R.id.nym_visit_stop);
        start.setOnClickListener(button -> confirmStart());
        load.setOnClickListener(button -> load());
        stop.setOnClickListener(button -> stopVisit());
        installRouteGuidance();
        render();
    }

    @Override protected void onStart() {
        super.onStart();
        foreground = true;
        render();
    }

    @Override public void onResume() {
        super.onResume();
        // Ready can arrive while paused after a stopped visit has destroyed its renderer.
        if (foreground && controller != null && controller.state() == NymVisitController.State.WORKER_READY
                && getWebView() == null) {
            prepareNymRenderer();
        }
        render();
    }

    @Override protected void onPause() {
        initialOpen = null;
        loadInterrupted = true;
        super.onPause();
    }

    @Override protected void onStop() {
        foreground = false;
        pendingStart = null;
        final var picker = nodePicker;
        final var dialog = confirmation;
        nodePicker = null;
        confirmation = null;
        if (picker != null) picker.dismiss();
        if (dialog != null) dialog.dismiss();
        stopVisit();
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (controller != null) controller.detachObserver();
        super.onDestroy();
    }

    @Override public Object onRetainCustomNonConfigurationInstance() {
        final var archive = super.onRetainCustomNonConfigurationInstance();
        return archiveEntry == null ? archive : new RetainedArchiveEntry(archiveEntry, archive);
    }

    @Override protected Object archiveRetentionPayload(Object retained) {
        return retained instanceof RetainedArchiveEntry value ? value.archive() : retained;
    }

    @Override protected boolean initialEntryAllowed() {
        return !archiveEntryRequired || archiveEntry != null && archiveEntry.matches(getIntent());
    }

    /** Local availability check. Entry still requires an exact one-use archive confirmation. */
    public static boolean archiveEntryAvailable(Context context) {
        return isAvailableForVisit(context);
    }

    /** Local release/profile check for offering a route. Start repeats its own admission. */
    public static boolean isAvailableForVisit(Context context) {
        return offerRefusal(context) == 0;
    }

    @androidx.annotation.StringRes
    public static int offerRefusal(Context context) {
        return selectedProfile() == null ? R.string.nym_requester_unavailable
                : NymReleaseAdmission.offerResult(context).message;
    }

    @Override protected NymDestinationPolicy.CredentialLink nymInitialLink(String address) {
        return initialLink != null && initialLink.original().equals(address) ? initialLink : null;
    }

    @Override protected void consumeNymInitialLink() { initialLink = null; }

    private void confirmStart() {
        if (!foreground || isFinishing() || pendingStart != null) return;
        if (!mayStart(selectedProfile())) { render(); return; }
        final var destination = viewerDestinationUrl();
        final var link = nymInitialLink(destination);
        final String requester = NymExitPicker.savedRequester(this);
        pendingStart = new PendingStart(destination, link == null ? destination : link.clean(),
                NymEntryPicker.savedGateway(this), requester, profileFor(requester));
        showStartConfirmation();
    }

    private static NymRequesterPolicy.Profile profileFor(String requester) {
        final var policy = NymRequesterPolicy.PRODUCTION;
        final var resolver = NymRequesterPolicy.DEFAULT_RESOLVER;
        return requester == null ? policy.chooseForStart(resolver) : policy.select(resolver, requester);
    }

    private void showStartConfirmation() {
        final var pending = pendingStart;
        final boolean offer = mayOfferInitialOpen;
        final boolean zorro = isZorro(this);
        final var body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        final var destination = startText(offer ? pending.display() : getString(R.string.nym_confirm_start, pending.display(), "").strip());
        destination.setId(R.id.nym_start_destination);
        final LinearLayout nodes;
        if (offer) {
            final var route = ViewerStartChoice.destination(body, zorro, destination, R.string.nym_route_name);
            ViewerStartChoice.text(route, zorro, getString(R.string.viewer_start_open_together,
                    getString(R.string.viewer_connect_and_open)));
            nodes = ViewerStartChoice.section(body, zorro, R.string.nym_start_nodes);
        } else {
            body.addView(destination);
            nodes = body;
        }
        final var configuration = getResources().getConfiguration();
        final boolean stackNodes = configuration.screenWidthDp <= 360 || configuration.fontScale >= 1.5f;
        final var entry = startChoice(nodes, stackNodes, getString(R.string.nym_entry_summary,
                NymEntryPicker.choiceSummary(this, pending.gateway())), R.id.nym_start_entry_summary,
                R.id.nym_start_change_entry, R.string.nym_entry_change_description);
        final var exit = startChoice(nodes, stackNodes, NymExitPicker.summary(this, pending.requester(), pending.profile()),
                R.id.nym_start_exit_summary, R.id.nym_start_change_exit, R.string.nym_exit_change_description);

        final android.widget.CheckBox only;
        if (offer) only = addStartDisclosures(body, zorro, pending.profile());
        else {
            final var details = startText(detailsFor(pending.profile()));
            details.setId(R.id.nym_start_disclosure);
            body.addView(details);
            only = ViewerStartChoice.details(body, zorro, getText(R.string.nym_start_technical), false, R.string.nym_load);
        }
        final var scroll = new ScrollView(this);
        scroll.addView(body);
        final var dialog = new AlertDialog.Builder(this, zorro ? R.style.E_Dialog_Pinned : R.style.B_Dialog_Pinned)
                .setTitle(offer ? R.string.nym_start_title : R.string.nym_start)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(offer ? R.string.viewer_connect_and_open : R.string.nym_start, null)
                .create();
        entry.setOnClickListener(view -> chooseSessionNode(pending, dialog, true));
        exit.setOnClickListener(view -> chooseSessionNode(pending, dialog, false));
        confirmation = dialog;
        dialog.setOnDismissListener(owner -> {
            if (confirmation != owner) return;
            confirmation = null;
            pendingStart = null;
        });
        ScreenCapturePolicy.showDialog(dialog, this);
        ViewerPresentation.adaptDialog(dialog, this);
        if (zorro) ViewerPresentation.actionsDivider(dialog);
        final boolean enabled = mayStart(pending.profile())
                && (pending.gateway() == null || NymEntryCatalog.validIdentity(pending.gateway()));
        ViewerStartChoice.bind(dialog, zorro, enabled, only, open -> acceptStart(dialog, pending, open));
    }

    private android.widget.CheckBox addStartDisclosures(LinearLayout body, boolean zorro, NymRequesterPolicy.Profile profile) {
        final var network = ViewerStartChoice.section(body, zorro, R.string.viewer_start_conditions);
        ViewerStartChoice.text(network, zorro, R.string.nym_start_network);
        ViewerStartChoice.text(network, zorro, R.string.nym_start_idle);
        if (profile != null) {
            final var dns = network;
            final var resolver = profile.resolver();
            final TextView summary;
            if (resolver == NymRequesterPolicy.Resolver.REQUESTER) {
                summary = ViewerStartChoice.text(dns, zorro, R.string.nym_start_requester_resolves);
            } else {
                summary = ViewerStartChoice.text(dns, zorro, getString(R.string.nym_start_managed_lookup, resolver.endpoint.host()));
                ViewerStartChoice.text(dns, zorro, R.string.nym_start_resolver_visibility);
            }
            summary.setId(R.id.nym_start_disclosure);
        }
        final var privacy = network;
        ViewerStartChoice.text(privacy, zorro, R.string.nym_start_dns_hints);
        ViewerStartChoice.text(privacy, zorro, R.string.nym_start_system_routes);
        ViewerStartChoice.text(privacy, zorro, R.string.nym_start_local_interface);
        return ViewerStartChoice.details(privacy, zorro, getText(R.string.nym_start_technical), true, R.string.nym_load);
    }

    private TextView startChoice(LinearLayout body, boolean stack, String label, int summaryId, int changeId, int description) {
        final var row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (stack) row.setOrientation(LinearLayout.VERTICAL);
        final var summary = startText(label);
        summary.setId(summaryId);
        summary.setPaddingRelative(0, 0, dp(12), 0);
        row.addView(summary, stack ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1));
        final var change = ViewerPresentation.detailsLink(this, isZorro(this));
        change.setId(changeId);
        ViewerStartChoice.focusRing(change, isZorro(this), false);
        change.setText(R.string.nym_exit_change);
        change.setContentDescription(getString(description));
        final var action = new LinearLayout.LayoutParams(-2, -2);
        if (stack) action.gravity = Gravity.END;
        row.addView(change, action);
        body.addView(row);
        return change;
    }

    private TextView startText(String label) {
        final var text = new TextView(this);
        text.setText(label);
        text.setTextColor(getColor(isZorro(this) ? R.color.e_ink : R.color.b_on_bg));
        text.setTextSize(16);
        text.setLineSpacing(0, 1.15f);
        text.setPaddingRelative(0, dp(6), 0, dp(8));
        return text;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void chooseSessionNode(PendingStart pending, AlertDialog dialog, boolean entry) {
        if (confirmation != dialog || pendingStart != pending || !foreground) return;
        confirmation = null;
        dialog.dismiss();
        final NymNodePicker picker = entry
                ? NymEntryPicker.forSession(this, true, pending.gateway(), gateway -> {
                    if (!foreground || pendingStart != pending) return;
                    pendingStart = new PendingStart(pending.destination(), pending.display(), gateway,
                            pending.requester(), pending.profile());
                })
                : NymExitPicker.forSession(this, pending.requester(), requester -> {
                    if (!foreground || pendingStart != pending) return;
                    if (java.util.Objects.equals(pending.requester(), requester)) return;
                    pendingStart = new PendingStart(pending.destination(), pending.display(), pending.gateway(),
                            requester, profileFor(requester));
                });
        nodePicker = picker;
        picker.setOnDismissListener(owner -> {
            if (nodePicker != owner) return;
            nodePicker = null;
            if (foreground && !isFinishing() && pendingStart != null
                    && pendingStart.destination().equals(viewerDestinationUrl()) && mayStart(selectedProfile())) {
                showStartConfirmation();
            } else {
                pendingStart = null;
            }
        });
        picker.showForOwner();
    }

    private static NymRequesterPolicy.Profile selectedProfile() {
        return NymRequesterPolicy.PRODUCTION.select(NymRequesterPolicy.DEFAULT_RESOLVER);
    }

    @Override protected void onViewerProviderCompleted() { render(); }

    private boolean mayStart(NymRequesterPolicy.Profile profile) {
        return viewerProviderAvailable() && initialEntryAllowed() && permitsNymEntryUrl(viewerDestinationUrl())
                && profile != null && NymReleaseAdmission.permits(this) && !proxyRetirementBlocked()
                && (controller == null || controller.state() == NymVisitController.State.STOPPED);
    }

    private boolean proxyRetirementBlocked() {
        return switch (NativeFormProxyCoordinator.getInstance().availability()) {
            case QUARANTINED, RETIREMENT_BLOCKED -> true;
            default -> false;
        };
    }

    private void acceptStart(android.content.DialogInterface dialog, PendingStart pending, boolean open) {
        if (confirmation != dialog || pendingStart != pending || !foreground || isFinishing()
                || open && (!mayOfferInitialOpen || !resumedForInitialOpen())) return;
        mayOfferInitialOpen = false;
        final var destination = pending.destination();
        final var profile = pending.profile();
        final var gateway = pending.gateway();
        if (!mayStart(profile) || !destination.equals(viewerDestinationUrl())) {
            render();
            return;
        }
        if (profile != NymRequesterPolicy.PRODUCTION.select(NymRequesterPolicy.DEFAULT_RESOLVER, profile.requester())) {
            localFailure = R.string.nym_start_unavailable;
            render();
            return;
        }
        if (gateway != null && !NymEntryCatalog.validIdentity(gateway)) {
            localFailure = R.string.nym_entry_unavailable;
            render();
            return;
        }
        localFailure = 0;
        try {
            controller = NymVisitController.start(this, destination, nymInitialLink(destination), profile, gateway, this::changed);
            confirmedDestination = destination;
            if (open) {
                loadInterrupted = false;
                initialOpen = new InitialOpen(controller, destination);
            }
        } catch (IOException unavailable) {
            localFailure = R.string.nym_start_unavailable;
        }
        render();
    }

    private boolean resumedForInitialOpen() {
        return getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED);
    }

    private void load() { load(false); }

    private void load(boolean open) {
        final var session = controller;
        final var view = getWebView();
        final var destination = confirmedDestination;
        if (!foreground || arming || session == null || view == null || !hasNymRendererLease()
                || !resumedForInitialOpen()) return;
        if (destination == null || !destination.equals(viewerDestinationUrl())) { stopVisit(); return; }
        if (open && !canConnectAndOpen(view, destination)) return;
        arming = true;
        loadInterrupted = false;
        try {
            session.armLoad(view, destination, () -> {
                arming = false;
                if (controller != session || getWebView() != view || !foreground || isFinishing()
                        || !destination.equals(viewerDestinationUrl())) {
                    session.stop();
                } else if (!loadInterrupted && resumedForInitialOpen()) {
                    if (open) connectAndOpen(view, destination, () -> session.activateLoad(view, destination));
                    else if (session.activateLoad(view, destination)) loadPageExplicitly();
                }
                render();
            });
        } catch (IOException unavailable) {
            localFailure = R.string.nym_start_unavailable;
            stopVisit();
        }
        render();
    }

    private void stopVisit() {
        initialOpen = null;
        arming = false;
        if (controller != null) controller.stop();
        retireNymRenderer();
        render();
    }

    private void changed() {
        if (controller != null) {
            switch (controller.state()) {
                case WORKER_READY -> { if (foreground) prepareNymRenderer(); }
                case STOPPING, STOPPED, RETIREMENT_UNPROVED -> {
                    initialOpen = null;
                    arming = false;
                    retireNymRenderer();
                }
                case STARTING -> { }
            }
        }
        render();
    }

    private void render() {
        if (start == null || isDestroyed()) return;
        refreshRendererCapabilities();
        renderControls();
        refreshNymStatus();
    }

    @Override protected void onNymProxyAvailabilityChanged() {
        if (start != null && !isDestroyed()) {
            refreshRendererCapabilities();
            renderControls();
        }
    }

    private void renderControls() {
        final var route = nymRendererRoute(getWebView());
        final var stage = visitPresentation().stage();
        start.setEnabled(foreground && mayStart(selectedProfile()));
        load.setEnabled(foreground && !arming && route != null && !route.permitsRequests() && hasNymRendererLease());
        stop.setEnabled(controller != null && (controller.state() == NymVisitController.State.STARTING
                || controller.state() == NymVisitController.State.WORKER_READY));
        final boolean readyForLoad = stage == ViewerNetworkDisplay.Stage.READY && route != null && !route.permitsRequests();
        final boolean preparingViewer = stage == ViewerNetworkDisplay.Stage.PREPARING && controller == null;
        final boolean stopped = stage == ViewerNetworkDisplay.Stage.OFF || stage == ViewerNetworkDisplay.Stage.NOT_STARTED;
        final boolean startShown = preparingViewer || stopped || stage == ViewerNetworkDisplay.Stage.BLOCKED;
        start.setVisibility(startShown ? View.VISIBLE : View.GONE);
        load.setVisibility(readyForLoad ? View.VISIBLE : View.GONE);
        routeActions.setVisibility(startShown || readyForLoad ? View.VISIBLE : View.GONE);
        stop.setVisibility(View.GONE); // The Tools overflow owns the visible entry to the same guarded Stop.
        renderGuidance(stopped, readyForLoad);
        controls.setVisibility(stage == ViewerNetworkDisplay.Stage.READY && !readyForLoad ? View.GONE : View.VISIBLE);
        ViewerPresentation.arrangeStateBar(findViewById(R.id.main));
    }

    private void renderGuidance(boolean stopped, boolean readyForLoad) {
        guidance.setVisibility(stopped || readyForLoad ? View.VISIBLE : View.GONE);
        if (stopped || readyForLoad) {
            final var heading = getText(readyForLoad ? R.string.nym_viewer_ready_title : R.string.nym_viewer_stopped_title);
            final var message = getText(readyForLoad ? R.string.nym_viewer_load_tip : R.string.nym_viewer_start_tip);
            if (!android.text.TextUtils.equals(guidanceTitle.getText(), heading)) guidanceTitle.setText(heading);
            if (!android.text.TextUtils.equals(guidanceMessage.getText(), message)) guidanceMessage.setText(message);
        }
    }

    private void installRouteGuidance() {
        final boolean zorro = isZorro(this);
        final var original = (LinearLayout) start.getParent();
        // The full route disclosure remains in Start confirmation and Network.
        original.getChildAt(0).setVisibility(View.GONE);
        final var stateBar = (LinearLayout) findViewById(R.id.viewer_state_bar);
        routeActions = new android.widget.FrameLayout(this);
        stateBar.addView(routeActions, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        for (View action : new View[] {start, load}) {
            original.removeView(action);
            action.setMinimumWidth(dp(180));
            final var params = new android.widget.FrameLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER);
            params.setMargins(dp(8), dp(5), dp(8), dp(5));
            routeActions.addView(action, params);
        }
        ((TextView) load).setText(R.string.nym_viewer_load);
        guidance = new LinearLayout(this);
        guidance.setId(R.id.nym_viewer_guidance);
        guidance.setOrientation(LinearLayout.VERTICAL);
        guidance.setPadding(dp(8), dp(9), dp(8), dp(9));
        if (!zorro) guidance.setBackgroundResource(R.drawable.b_bg_round16_outline);
        guidanceTitle = new TextView(this);
        guidanceTitle.setTextAppearance(zorro ? R.style.E_Purl_Text_Section : R.style.B_Text_TitleSmall);
        guidanceTitle.setAccessibilityHeading(true);
        guidance.addView(guidanceTitle);
        if (zorro) {
            final var illustration = getLayoutInflater().inflate(R.layout.e_nym_mixnet_guidance, guidance, false);
            guidance.addView(illustration);
            guidanceMessage = illustration.findViewById(R.id.nym_mixnet_explanation);
        } else {
            guidanceMessage = new TextView(this);
            guidanceMessage.setTextAppearance(R.style.B_Text_Secondary);
            guidance.addView(guidanceMessage);
        }
        final var notices = (android.view.ViewGroup) findViewById(R.id.viewer_notices);
        final var noticeColumn = (LinearLayout) notices.getChildAt(0);
        noticeColumn.addView(guidance, 2);
    }

    @Override protected boolean isNymViewer() { return true; }

    @Override protected boolean supportsNativeForms() {
        return NymReleaseAdmission.permitsNativeForms(this);
    }
    @Override protected boolean supportsScriptNetwork() {
        return NymReleaseAdmission.permitsScriptNetwork(this);
    }
    @Override protected boolean initialTorSelection() { return false; }
    @Override protected boolean initialNavigationAllowed() { return false; }
    @Override protected NativeRouteIdentity nymReadyIdentity() throws IOException {
        if (controller == null) return super.nymReadyIdentity();
        return controller.readyIdentity();
    }
    @Override protected NymVisitController.RendererRoute nymRendererRoute(WebView view) {
        final var current = controller;
        return current == null || view == null ? null : current.rendererRoute(view);
    }
    @Override protected void acquireNymRenderer(WebView view, NativeFormProxyCoordinator.RouteCallback callback) {
        final var current = controller;
        if (current == null) { super.acquireNymRenderer(view, callback); return; }
        final var pending = initialOpen;
        initialOpen = null; // Only the original controller's first acquisition can use this decision.
        current.acquireRenderer(view, new NativeFormProxyCoordinator.RouteCallback() {
            @Override public void acquired(NativeFormProxyCoordinator.RouteLease lease) {
                callback.acquired(lease);
                if (pending != null && pending.session() == controller && pending.session() == current
                        && view == getWebView() && !loadInterrupted && pending.destination().equals(confirmedDestination)) load(true);
                render();
            }
            @Override public void failed(NativeFormProxyCoordinator.Failure failure) { callback.failed(failure); }
            @Override public void invalidated(NativeFormProxyCoordinator.Failure failure) { callback.invalidated(failure); }
        });
    }
    @Override protected void onNymRendererLost() {
        if (controller != null) controller.rendererLost();
    }
    @Override protected void releaseNymRendererAfterDestroy(WebView view) {
        if (controller != null) controller.releaseRendererAfterDestroy(view);
    }
    private NymVisitPresentation visitPresentation() {
        final var current = controller;
        final boolean hasProfile = selectedProfile() != null;
        final boolean viewerPending = archiveRendererStartupPending();
        final int refusal = viewerProviderFailed() ? R.string.viewer_provider_start_failed
                : preflightRefusal(viewerPending, hasProfile);
        return NymVisitPresentation.from(current == null ? null : current.state(),
                current == null ? NymVisitController.Failure.NONE : current.failure(),
                permitsNymEntryUrl(viewerDestinationUrl()) || current != null && current.state() == NymVisitController.State.WORKER_READY
                        && viewerDestinationUrl().equals(confirmedDestination), hasProfile,
                hasNymRendererLease(), refusal, viewerPending);
    }

    private int preflightRefusal(boolean viewerPending, boolean hasProfile) {
        if (!viewerPending && hasProfile) {
            final int qualificationRefusal = NymReleaseAdmission.startResult(this).message;
            if (qualificationRefusal != 0) return qualificationRefusal;
        }
        return proxyRetirementBlocked() ? R.string.nym_retirement_unproved : localFailure;
    }

    @Override protected int nymStatusText() { return visitPresentation().message(); }
    @Override protected ViewerNetworkDisplay.Stage nymNetworkStage() { return visitPresentation().stage(); }

    private NymRequesterPolicy.Profile presentedProfile() {
        return controller == null || controller.state() == NymVisitController.State.STOPPED
                ? selectedProfile() : controller.profile();
    }

    @Override protected String nymResolutionDetails() {
        return resolutionFor(presentedProfile());
    }

    @Override protected String nymResolverSummary() {
        final var profile = presentedProfile();
        if (profile == null) return super.nymResolverSummary();
        return switch (profile.resolver()) {
            case QUAD9_SECURE -> "Quad9";
            case CLOUDFLARE_STANDARD -> "Cloudflare";
            case REQUESTER -> getString(R.string.nym_viewer_requester_resolver);
        };
    }

    private String detailsFor(NymRequesterPolicy.Profile profile) {
        final String basics = super.nymDetailsText();
        final String resolution = resolutionFor(profile);
        return resolution.isEmpty() ? basics : resolution + "\n\n" + basics;
    }

    private String resolutionFor(NymRequesterPolicy.Profile profile) {
        if (profile == null) return "";
        final var resolver = profile.resolver();
        return resolver == NymRequesterPolicy.Resolver.REQUESTER
                ? getString(R.string.nym_requester_resolution_details)
                : getString(R.string.nym_managed_resolution_details, resolver.endpoint.host());
    }
}
