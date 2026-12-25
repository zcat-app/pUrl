package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static android.view.View.GONE;
import static android.view.View.VISIBLE;

import static crypto.crab.app.purl.utils.TextUtils.DD_MM_YY_HH_MM_DATE_FORMAT;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.app.Dialog;
import android.net.Uri;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SafeBrowsingResponse;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceError;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.acsbendi.requestinspectorwebview.RequestInspectorWebViewClient;
import com.acsbendi.requestinspectorwebview.RequestInspectorOptions;
import com.acsbendi.requestinspectorwebview.WebViewRequest;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.lang.ref.WeakReference;
import java.util.function.Consumer;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.I2pController;
import crypto.crab.app.purl.i2p.I2pRequestTiming;
import crypto.crab.app.purl.utils.DestinationLabels;
import crypto.crab.app.purl.i2p.I2pVisitDestination;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.utils.RedirectCookieUtils;
import crypto.crab.app.purl.utils.NymDestinationPolicy;
import crypto.crab.app.purl.utils.NymDestinationPolicy.CredentialLink;
import crypto.crab.app.purl.utils.WebResponseUtils;
import crypto.crab.app.purl.utils.WebRequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.nym.WebDnsPreferences;
import crypto.crab.app.purl.nym.WebDnsEditor;
import crypto.crab.app.purl.ui.WebDnsPicker;
import crypto.crab.app.purl.utils.ViewerDestination;
import okhttp3.Call;
import okhttp3.Headers;
import okhttp3.Response;

/**
 * Created by Iam on 05.07.2024.
 */
public class WebActivity extends WebViewExportActivity {

    public static final String URL_TO_LOAD_IN_WEBVIEW = "crypto.crab.app.purl.URL_TO_LOAD_IN_WEBVIEW";
    /** Fixed lifetime policy for the shared viewer. */
    protected enum ViewerRoute { DIRECT, TOR, I2P, NYM }
    protected boolean isI2pViewer() { return false; }
    protected boolean isNymViewer() { return false; }
    protected boolean supportsNativeForms() { return true; }
    protected boolean supportsScriptNetwork() { return true; }
    @Override protected Object saveDocumentIdentity() {
        final var owner = renderer;
        return owner == null ? null : owner.page.documentIdentity();
    }
    @Override protected boolean canCaptureArchive() {
        final var owner = renderer;
        if (!resumed || !currentRenderer(owner) || webView != owner.view) return false;
        final String address = owner.view.getUrl();
        if (address == null) return false;
        if (isImport) return archiveCommitted != null && !archiveSuspended && !owner.readers.isEmpty();
        if (!entryAdmitted || !nativeFormsReady || owner.lease == null
                || !nativeFormsProxy.isRouteReady(owner.view, owner.lease)
                || !permitsViewerDestination(address) || !owner.page.canSave(address, !isNymViewer())) return false;
        if (isNymViewer()) {
            final var route = nymRendererRoute(owner.view);
            return route != null && route.permitsRequests();
        }
        if (isI2pViewer()) {
            final var route = i2pRendererRoute(owner.view); return route != null && route.isCurrent();
        }
        return !isTorEnabled || owner.transport != null && owner.transport.isCurrent();
    }
    protected final ViewerRoute viewerRoute() {
        if (isNymViewer()) return ViewerRoute.NYM;
        return isI2pViewer() ? ViewerRoute.I2P : isTorEnabled ? ViewerRoute.TOR : ViewerRoute.DIRECT;
    }
    private boolean privateViewer() { return viewerRoute() != ViewerRoute.DIRECT; }
    /** The viewer's actual route word for the Inspector subtitle (never a fixed Tor claim). */
    private int routeName() {
        return switch (viewerRoute()) {
            case DIRECT -> R.string.viewer_route_name_direct;
            case TOR -> R.string.viewer_route_name_tor;
            case I2P -> R.string.viewer_route_name_i2p;
            case NYM -> R.string.nym_route_name;
        };
    }
    protected NativeRouteIdentity i2pReadyIdentity() throws IOException { throw new IOException("I2P owner unavailable"); }
    protected I2pController.RendererRoute i2pRendererRoute(WebView view) { return null; }
    protected void acquireI2pRenderer(WebView view, NativeFormProxyCoordinator.RouteCallback callback) {
        callback.failed(NativeFormProxyCoordinator.Failure.STALE);
    }
    protected void releaseI2pRendererAfterDestroy(WebView view) { }
    protected void authorizeI2pLoad(String exactUrl) throws IOException { throw new IOException("I2P Load unavailable"); }
    protected void onI2pPageDisplay(boolean navigationStarted) { }
    protected void onI2pPrivacyDetailsRequested(View anchor) { }
    protected void onI2pScriptControlsChanged() { }
    protected void onI2pScriptDetailsRequested(View anchor) { }
    protected String i2pDetailsText() { return getString(R.string.i2p_visit_details_text); }
    protected String i2pStatusText() { return getString(R.string.i2p_visit_not_started); }
    protected ViewerNetworkDisplay.Stage i2pNetworkStage() { return ViewerNetworkDisplay.Stage.BLOCKED; }
    protected NativeRouteIdentity nymReadyIdentity() throws IOException { throw new IOException("Nym owner unavailable"); }
    protected crypto.crab.app.purl.nym.NymVisitController.RendererRoute nymRendererRoute(WebView view) { return null; }
    protected void acquireNymRenderer(WebView view, NativeFormProxyCoordinator.RouteCallback callback) {
        callback.failed(NativeFormProxyCoordinator.Failure.STALE);
    }
    protected void onNymRendererLost() { }
    protected void releaseNymRendererAfterDestroy(WebView view) { }
    protected String nymDetailsText() { return getString(R.string.nym_route_details); }
    protected String nymResolutionDetails() { return ""; }
    /** Endpoint hostname, empty for requester-managed resolution, null before selection. */
    protected String nymResolverHost() { return null; }
    protected String nymResolverSummary() { return getString(R.string.viewer_vpn_unknown); }
    protected int nymStatusText() { return R.string.nym_requester_unavailable; }
    protected ViewerNetworkDisplay.Stage nymNetworkStage() { return ViewerNetworkDisplay.Stage.BLOCKED; }
    protected void onNymProxyAvailabilityChanged() { }
    protected final void prepareNymRenderer() {
        if (!isNymViewer() || !resumed || !isSafeContext(context)) return;
        initialNavigationPending = false;
        routeAttemptAllowed = true;
        final var previous = renderer;
        if (ensureRenderer()) {
            if (renderer != previous) {
                requestCounter = responseCounter = 0;
                pageLoaded = false;
                printRequestCounter();
            }
            configureViewer();
        }
        updateTorPanel();
    }
    protected final void retireNymRenderer() {
        if (!isNymViewer()) return;
        initialNavigationPending = false;
        needsExplicitLoad = true;
        retireRenderer(renderer);
        if (nymViewerLayout != null) {
            nymViewerLayout.dismissMenu();
            nymViewerLayout.inspection.clear();
            closeNymDebug();
        }
        loadingView.setVisibility(GONE);
    }
    protected final void refreshNymStatus() { if (isNymViewer()) updateTorPanel(); }
    protected final boolean hasNymRendererLease() { return isNymViewer() && torRouteReady(); }
    protected final String viewerDestinationUrl() { return url; }
    protected CredentialLink nymInitialLink(String address) { return null; }
    protected void consumeNymInitialLink() { }
    protected final boolean permitsNymEntryUrl(String address) {
        return NymDestinationPolicy.permitsUrl(address) || nymInitialLink(address) != null;
    }
    protected final void refreshI2pRoute() {
        if (!isI2pViewer() || !resumed || !isSafeContext(context)) return;
        initialNavigationPending = false; explicitRouteWait = false; needsExplicitLoad = true;
        routeAttemptAllowed = true;
        if (ensureRenderer()) { configureViewer(); refreshNativeForms(); }
        updateTorPanel();
    }
    protected final void refreshI2pStatus() { if (isI2pViewer()) updateTorPanel(); }
    private boolean permitsViewerDestination(String exactUrl) {
        return permitsViewerDestination(exactUrl, null);
    }

    private boolean permitsViewerDestination(String exactUrl, CredentialLink initialLink) {
        if (isNymViewer()) {
            final var active = renderer;
            final var route = active == null ? null : nymRendererRoute(active.view);
            return route != null && route.permitsRequests()
                    && (NymDestinationPolicy.permitsUrl(exactUrl)
                        || initialLink != null && initialLink.original().equals(exactUrl));
        }
        if (!isI2pViewer()) return ViewerDestination.classifyUrl(exactUrl).permits(isTorEnabled);
        final var active = renderer;
        final var route = active == null ? null : i2pRendererRoute(active.view);
        return route != null && route.admits(exactUrl);
    }
    private okhttp3.OkHttpClient rendererRequestClient(Renderer owner, boolean tor) throws IOException {
        if (isNymViewer()) {
            final var route = owner == null ? null : nymRendererRoute(owner.view);
            if (route == null || !route.permitsRequests()) throw new IOException("Nym renderer unavailable");
            return route.client();
        }
        if (isI2pViewer()) {
            final var route = owner == null ? null : i2pRendererRoute(owner.view);
            if (route == null) throw new IOException("I2P renderer unavailable");
            return route.client();
        }
        if (tor) return requireRendererTransport(owner).client();
        final var client = owner == null ? null : owner.directClient;
        if (client == null || owner.retired || owner.lease == null || !owner.lease.isCurrent()
                || client != owner.directClient)
            throw new IOException("Direct renderer unavailable");
        return client;
    }
    private static final String DEFAULT_URL = "https://check.torproject.org";
    private View addAddress;
    private AlertDialog archiveDetailsDialog;
    private TextView urlView;
    private View loadingView;
    private long connectionWaitStarted = -1;
    private long torWaitGeneration = -1;
    private boolean nymViewerPending;
    private boolean torWaitCancelled;

    private int i2pWaitStep;
    private String i2pWaitDetails = "";
    private boolean i2pSessionWarning;
    private VisitProgressPanel visitProgress;
    private boolean viewerRevealed;
    private long progressSerial;
    private VisitProgressPanel.Stage progressStage;
    private boolean progressAutomatic, progressExpired;
    private CharSequence progressDetails;

    protected boolean pendingVisitOpen() { return initialNavigationPending && !needsExplicitLoad; }
    protected long visitOpenRemainingMs() { return Long.MAX_VALUE; }
    protected void cancelVisitPreparation() { cancelViewerLoad(); }

    protected final void setI2pWait(long elapsedMs, int step, String details, boolean sessionWarning) {
        i2pWaitDetails = details;
        i2pSessionWarning = sessionWarning;
        i2pWaitStep = step;
        connectionWaitStarted = elapsedMs < 0 ? -1 : SystemClock.uptimeMillis() - elapsedMs;
    }

    // Clock ticks only read the latest display observations. In particular, do not
    // poll a route owner here: even a readiness query can process a deadline.
    private final Runnable refreshPageWait = () -> syncPageWait(true);
    private ViewerNetworkDisplay.Stage displayedRouteStage;
    private ViewerPresentation.BlockedTorDetails blockedTorDetails;
    private WebView webView;
    private DefaultNetworkVpnObserver vpnObserver;
    private volatile VpnObservation.Result vpnResult = VpnObservation.Result.UNKNOWN;
    private NativeFormProxyCoordinator.Observation routeDisplayObservation;
    private boolean displayingNetwork;
    private ViewerPageState displayedPage = new ViewerPageState();
    /** Observation only; the existing failure message still owns recovery behavior. */
    private NativeFormProxyCoordinator.Failure displayedRouteFailure;
    private int displayedRouteProblem;
    private TextView requestCounterView;
    /** P-029: paused checkpoints (oldest request first); never released by elapsed time. */
    private RequestDebugger debugger;
    private RequestDebugger.Pause promptedPause;
    private RequestDebugger.Pause promptScheduledFor;
    private AlertDialog debugPrompt;
    /** The pending prompt is drawn in the Debugger section instead of a dialog. */
    private boolean debugPromptInline;
    private final Handler debugPromptHandler = new Handler(Looper.getMainLooper());
    /** Keep waiting: when each pause may be asked about again (UI thread only). */
    private final java.util.IdentityHashMap<RequestDebugger.Pause, Long> debugSnoozedUntil = new java.util.IdentityHashMap<>();
    private TextView debugPausedView;
    private Runnable debugPromptCheck;
    private TextView i2pDebugTimeView;
    private Runnable i2pDebugTick;
    private RequestDebugger.Pause timedPause;
    private boolean timeWarningAnnounced;
    /** Test seam: how long a request stays paused before the user is asked (60 s). */
    static volatile long debugPromptDelayMs = 60_000;
    //private String url; //-defined in parent

    private View requestLayout;
    private TextView requestType;
    private TextView requestUrl;
    private TextView requestProxy;
    private TextView requestUserAgent;

    private View responseLayout;
    private TextView responseCode;
    private TextView responseDate;
    private TextView responseContentType;
    private TextView responseContentLength;

    private Button actionStep;
    private Button actionDrop;
    private Button actionRun;
    private View actionReload;

    private InspectorWorkspace compactDebugger;
    private View consoleLayout;
    private Dialog consoleDialog;
    private RecyclerView consoleLogPreview;
    private TextView status;

    private SwitchCompat enableDebugSwitch;

    private boolean showDebug;
    private View inspectorOpener;
    private NymViewerLayout nymViewerLayout;
    private LoadedViewerNotices loadedNotices;
    private DirectTorNetworkDetails networkDetails;
    private ViewerNetworkDisplay.Stage networkStage;
    private RequestInspectorWebViewClient webViewClient;

    private int requestCounter, responseCounter;
    // BEGIN selected admitted-counter observation
    /** Inactive unless an instrumentation test installs a bounded passive observer. */
    private volatile Consumer<AdmittedRequestObservation> admittedRequestObserverForTests;
    private static final class AdmittedRequestObservation {
        final String method, url;
        final boolean mainFrame;
        AdmittedRequestObservation(String method, String url, boolean mainFrame) {
            this.method = method; this.url = url; this.mainFrame = mainFrame;
        }
    }
    // END selected admitted-counter observation
    // BEGIN selected returned-main observation
    /** Inactive unless an instrumentation test installs a bounded passive observer. */
    private volatile Consumer<ReturnedMainResponseObservation> returnedMainResponseObserverForTests;
    private static final class ReturnedMainResponseObservation {
        final String method, url, mime, charset;
        final boolean mainFrame;
        final int status;
        ReturnedMainResponseObservation(String method, String url, boolean mainFrame,
                                        int status, String mime, String charset) {
            this.method = method; this.url = url; this.mainFrame = mainFrame;
            this.status = status; this.mime = mime; this.charset = charset;
        }
    }
    // END selected returned-main observation
    /** Passive instrumentation receipt containing only request class and coarse outcome. */
    record AdapterOutcome(Resource resource, int status, Failure failure) {
        enum Resource { DOCUMENT, FAVICON, OTHER }
        enum Failure { NONE, LOOKUP_REFUSED, TIMEOUT, TLS, DEBUGGER_REFUSED, DROPPED, ADAPTER_REFUSED, IO, PROCESSING }

        static Failure classify(Exception error) {
            if (error instanceof DebuggerFailure) return Failure.DEBUGGER_REFUSED;
            if (error instanceof javax.net.ssl.SSLException) return Failure.TLS;
            if (error instanceof java.net.SocketTimeoutException) return Failure.TIMEOUT;
            // Android's SOCKS client reports broker reply 4 this way. Do not retain or emit the exception text.
            if (error instanceof java.net.SocketException && "SOCKS: Host unreachable".equals(error.getMessage()))
                return Failure.LOOKUP_REFUSED;
            return error instanceof IOException ? Failure.IO : Failure.PROCESSING;
        }

        static Resource resource(WebViewRequest request) {
            if (request.isForMainFrame()) return Resource.DOCUMENT;
            final var address = okhttp3.HttpUrl.parse(request.getUrl());
            if (address == null) return Resource.OTHER;
            final String path = address.encodedPath();
            return path.endsWith("/favicon.ico") || path.endsWith("/favicon.svg") ? Resource.FAVICON : Resource.OTHER;
        }
    }

    volatile Consumer<AdapterOutcome> adapterOutcomeObserverForTests;
    private boolean pageLoaded;

    private Map<View, Boolean> buttonMap;

    // Keep the last 20 DROP confirmations through page-start/error callbacks in this Activity.
    private final List<WebConsoleItem> debugDropFeedback = new ArrayList<>();
    private final List<WebConsoleItem> consoleLogItems = new ArrayList<>();
    private final List<WebConsoleItem> beforeSendConsoleRows = new ArrayList<>();
    private final List<WebConsoleItem> responseConsoleRows = new ArrayList<>();
    private List<WebConsoleItem> consoleLogPreviewItems;
    private WebConsoleRecycleAdapter consoleLogPreviewAdapter;

    private WebConsoleRecycleAdapter consoleLogDialogAdapter;
    private NymConsoleUi nymConsoleUi;

    private boolean isImport;
    private volatile String archivePath;
    private ArchiveLinksController archiveLinks;
    private boolean resumed;
    private boolean initialNavigationPending = true;
    /** False when a Tor viewer's provider cannot remove WebRTC; scripts then stay off. */
    private boolean torScriptsContainable = true;
    /**
     * P-028: a document committed while this Tor viewer's scripts were not chosen on never ran the
     * WebRTC removal, so scripts may not start in it; they start with a new document instead.
     */
    private boolean torDocumentScriptless;
    /** A scripted load that waits until about:blank has replaced a scriptless document. */
    private Runnable afterTorBlank;
    /** An explicit Load (not the untouched startup) waiting for the route; a pause cancels it. */
    private boolean explicitRouteWait;
    private boolean needsExplicitLoad;
    private boolean navigationAttempted;
    private final Object navigationAdmission = new Object();
    private final java.util.concurrent.atomic.AtomicLong captureEpoch = new java.util.concurrent.atomic.AtomicLong();
    private AppRequestMatcher requestMatcher;
    private ViewerRequestScope requestScope;
    private RedirectHandoffRegistry<RetainedRedirect> redirectHandoffs;
    private final Handler redirectExpiryHandler = new Handler(Looper.getMainLooper());
    private final Runnable expireRedirects = () -> {
        redirectHandoffs.expire(SystemClock.uptimeMillis());
        scheduleRedirectExpiry();
    };
    private long observedTorGeneration = Long.MIN_VALUE;
    private RedirectCookieNoticeState redirectCookieNotices;
    private RedirectCookieNoticeState.Token displayedCookieNotice;
    private final Runnable dismissCookieNotice = this::hideCookieNotice;
    private static final String STATE_NAVIGATION = "viewer.navigationAttempted";
    private static final String STATE_URL = "viewer.url";
    private static final String STATE_TOR_JAVASCRIPT = "viewer.torJavaScriptChoice";
    private static final String STATE_TOR_WARNING_DISMISSED = "viewer.torWarningDismissed";
    private static final String STATE_FORMS_WARNING_DISMISSED = "viewer.formsWarningDismissed";
    private static final int JS_UNDECIDED = 0;
    private static final int JS_OFF = 1;
    private static final int JS_ON = 2;
    // This choice belongs to this viewer, including recreation, never to ordinary browsing preferences.
    private int torJavaScriptChoice = JS_UNDECIDED;
    private AlertDialog torJavaScriptDialog;
    private static final String STATE_NATIVE_FORMS = "viewer.nativeFormsConsent";
    private static final String STATE_SESSION_JAVASCRIPT = "viewer.sessionJavaScript";
    private static final String STATE_LAST_JAVASCRIPT = "viewer.lastJavaScriptPreference";
    private boolean sessionJavaScriptEnabled;
    private boolean lastJavaScriptPreference;
    private volatile boolean effectiveJavaScriptEnabled;
    private volatile boolean nativeFormsConsent;
    private volatile boolean nativeFormsReady;
    private volatile InetSocketAddress nativeFormsEndpoint;
    /** Endpoint of the acquisition in progress; a refresh must not restart it (and its timeout). */
    private InetSocketAddress nativeFormsPendingEndpoint;
    /** Cleared by a route failure; only an explicit Retry or a resume tries the route again. */
    private boolean routeAttemptAllowed = true;
    private boolean nativeFormsPreparing;
    private RouteRecovery routeRecovery;
    private String revealedTorRecoveryMessage;
    private boolean compactTorDock;
    private static final class RouteRecovery {
        final long deadline = SystemClock.elapsedRealtime() + 10_000;
        final boolean directRetirement;
        boolean checkedRetirement;
        NativeFormProxyCoordinator.Observation observation;
        Runnable timeout;

        RouteRecovery(boolean directRetirement) { this.directRetirement = directRetirement; }
    }
    private int nativeFormsFailure;
    private long nativeFormsEpoch;
    private AlertDialog nativeFormsDialog;
    private AlertDialog nativeScriptDialog;
    private final Handler nativeFormsHandler = new Handler(Looper.getMainLooper());
    private Runnable nativeFormsTimeout;
    private NativeFormProxyCoordinator nativeFormsProxy;
    private static final String STATE_DIRECT_ORIGINAL = "viewer.originalDirectDns";
    private DirectDnsVisit directVisit;

    private int lookupNotice;

    protected final void showLookupFailure() { showLookupFailure(R.string.web_dns_lookup_failed); }

    final void showLookupFailure(int message) {
        if (loadedNotices == null || isImport || lookupNotice == message) return;
        if (message == R.string.web_dns_lookup_failed && lookupNotice == R.string.web_dns_offline) return;
        final var action = webDnsAction();
        if (action != null) {
            lookupNotice = message;
            loadedNotices.showLookupFailure(action, message);
            if (viewerRoute() == ViewerRoute.DIRECT) updateStatusRow();
        }
    }

    protected final void clearLookupFailure() {
        clearLookupFailureUi();
        if (directVisit != null) directVisit.clearLookupFailure();
    }

    private void clearLookupFailureUi() {
        lookupNotice = 0;
        if (loadedNotices != null) loadedNotices.clearLookupFailure();
        if (viewerRoute() == ViewerRoute.DIRECT) updateStatusRow();
    }

    // Keep raw request details in Network details and Console while the offline remedy is visible.
    private void updateStatusRow() {
        final TextView label = findViewById(R.id.status);
        final View row = (View) label.getParent();
        row.setVisibility(isNymViewer() || lookupNotice == R.string.web_dns_offline || label.length() == 0
                ? GONE : VISIBLE);
    }

    String directDnsDescription() {
        if (directVisit == null || !directVisit.original() && directVisit.resolverHost() == null)
            return getString(R.string.web_dns_broken);
        return getString(R.string.web_dns_direct, directVisit.original()
                ? getString(R.string.web_dns_android) : directVisit.resolverHost());
    }

    protected String activeNymDns() { return null; }
    protected void onWebDnsSaved() { /* No change to a fixed visit. */ }

    @Nullable final TextView webDnsAction() {
        return switch (viewerRoute()) {
            case DIRECT -> WebDnsPicker.action(this, WebDnsEditor.Scope.DIRECT,
                    this::directDnsDescription, this::onWebDnsSaved);
            case NYM -> WebDnsPicker.action(this, WebDnsEditor.Scope.NYM,
                    this::activeNymDns, this::onWebDnsSaved);
            case TOR, I2P -> null;
        };
    }

    /** Keep private endpoint data in memory across configuration changes, never in the saved Bundle. */
    public static final class DirectDnsState extends androidx.lifecycle.ViewModel {
        private DirectDnsVisit visit;
    }

    private volatile Renderer renderer;
    private ViewGroup rendererContainer;
    private ViewGroup.LayoutParams rendererParams;
    private int rendererIndex;
    static ViewerProviderStartup providerStartupForTests;
    private final ViewerProviderStartup providerStartup = providerStartupForTests == null
            ? ViewerProviderStartup.PROCESS : providerStartupForTests;
    private final Runnable providerCompletion = this::completeInitialRenderer;
    private OneShotPreDrawListener providerFirstDraw;
    private long rendererGeneration;
    private boolean rendererDestructionFailed;
    private boolean entryAdmitted;
    private boolean onionOverridePending;
    private AlertDialog onionOverrideDialog;
    private boolean archiveSuspended;
    private boolean archiveFormBlocked;
    private ArchiveFormRecovery formRecovery;
    private ArchiveSnapshotOwners.ReadRequest localRead;
    private ArchiveSnapshotOwners.Committed interruptedLocalRead;
    private PendingChild pendingChild;
    private long childEpoch;
    private final Handler childHandler = new Handler(Looper.getMainLooper());
    static volatile boolean deferChildLaunchForTests;
    static volatile Consumer<WebView> afterRendererDestroyForTests;
    static volatile Consumer<Intent> beforeArchiveChildLaunchForTests;
    private static final String STATE_ARCHIVE_SUSPENDED = "archive.rendererSuspended";
    private static final String STATE_ARCHIVE_FORM_BLOCKED = "archive.formBlocked";

    // TLS close_notify can write to the network. Only idle-pool cleanup is asynchronous.
    // On saturation, detached pools retain OkHttp's own idle expiry. Never run on the caller.
    private static final ThreadPoolExecutor DIRECT_POOL_CLEANUP = new ThreadPoolExecutor(
            0, 1, 15, TimeUnit.SECONDS, new ArrayBlockingQueue<>(16), action -> {
                final var thread = new Thread(action, "purl-direct-pool-cleanup");
                thread.setDaemon(true);
                return thread;
            }, new ThreadPoolExecutor.DiscardPolicy());

    /** No Activity escapes through snapshot retention. Each actual WebView owns fresh request state. */
    private final class Renderer {
        final long generation = ++rendererGeneration;
        final WebView view;
        volatile boolean nativeFormsSupported;
        volatile boolean scriptNetworkSupported;
        final AppRequestMatcher matcher;
        final ViewerRequestScope scope = new ViewerRequestScope();
        final RedirectHandoffRegistry<RetainedRedirect> handoffs = new RedirectHandoffRegistry<>(value -> value.work.finish());
        final RedirectCookieNoticeState cookies = new RedirectCookieNoticeState();
        final ViewerPageState page = new ViewerPageState();
        final List<ArchiveSnapshotOwners.Reader> readers = new ArrayList<>();
        volatile boolean retired;
        volatile NativeFormProxyCoordinator.RouteLease lease;
        volatile TorController.ReadyRoute transport;
        volatile okhttp3.OkHttpClient directClient;
        NativeRouteIdentity requestedIdentity;
        Renderer(WebView view) {
            this.view = view;
            refreshCapabilities();
            matcher = new AppRequestMatcher(() -> { if (renderer == this && !retired) onCaptureUnavailable(); });
        }

        void detachDirectClient() {
            final var detached = directClient;
            directClient = null;
            // DirectDnsVisit gives each client a private pool but the dispatcher can be shared.
            if (detached != null) DIRECT_POOL_CLEANUP.execute(detached.connectionPool()::evictAll);
        }

        boolean refreshCapabilities() {
            final boolean forms = supportsNativeForms();
            final boolean scripts = supportsScriptNetwork();
            final boolean changed = nativeFormsSupported != forms || scriptNetworkSupported != scripts;
            nativeFormsSupported = forms;
            scriptNetworkSupported = scripts;
            return changed;
        }
    }

    protected final void refreshRendererCapabilities() {
        final var owner = renderer;
        if (!currentRenderer(owner) || !owner.refreshCapabilities()) return;
        configureViewer();
        updateTorPanel();
        updateNativeFormsNotice();
    }
    private void bindRenderer(WebView view) {
        if (view instanceof ViewerWebView direct && viewerRoute() == ViewerRoute.DIRECT)
            direct.setRefresh(this::directRefreshAnchor, this::reloadAfterPull);
        final var next = new Renderer(view);
        renderer = next; webView = view; webViewClient = null;
        displayedPage = next.page;
        requestMatcher = next.matcher; requestScope = next.scope; redirectHandoffs = next.handoffs; redirectCookieNotices = next.cookies;
        torDocumentScriptless = false;
        torScriptsContainable = !privateViewer() || TorBrowserContainment.install(view);
        view.getSettings().setJavaScriptEnabled(false); view.getSettings().setBlockNetworkLoads(true);
        if (resumed) { next.scope.resume(); next.handoffs.resume(); next.cookies.resume(); }
    }
    private boolean ensureRenderer() {
        if (renderer != null && !renderer.retired) return true;
        if (!viewerShellReady() || !viewerProviderAvailable() || rendererDestructionFailed
                || rendererContainer == null) return false;
        final var view = new ViewerWebView(this);
        view.setId(R.id.activity_web_view);
        view.setVisibility(GONE);
        rendererContainer.addView(view, Math.min(rendererIndex, rendererContainer.getChildCount()), rendererParams);
        bindRenderer(view);
        return true;
    }

    protected final boolean viewerProviderAvailable() {
        return providerStartup.state() == ViewerProviderStartup.State.READY;
    }

    protected final boolean viewerProviderFailed() {
        return providerStartup.state() == ViewerProviderStartup.State.FAILED;
    }

    private boolean showingTerminalProviderFailure() {
        return viewerProviderFailed() && !isI2pViewer() && !isNymViewer();
    }

    protected boolean viewerShellReady() { return true; }
    protected void onViewerProviderCompleted() { }

    private void observeInitialRenderer() {
        providerStartup.observe(providerCompletion);
        if (providerStartup.state() != ViewerProviderStartup.State.NOT_STARTED) return;
        final View root = findViewById(R.id.main);
        providerFirstDraw = OneShotPreDrawListener.add(root, () -> root.post(() -> {
            if (resumed && !isFinishing() && !isDestroyed()) providerStartup.start(this);
        }));
    }

    private void stopObservingInitialRenderer() {
        providerStartup.remove(providerCompletion);
        if (providerFirstDraw != null) {
            providerFirstDraw.removeListener();
            providerFirstDraw = null;
        }
    }

    private void completeInitialRenderer() {
        if (!resumed || isFinishing() || isDestroyed()) return;
        if (!archiveSuspended && !archiveFormBlocked && ensureRenderer()) resumeRenderer();
        if (viewerProviderFailed()) {
            routeAttemptAllowed = false;
            cancelPendingTorNavigation();
            dismissNativeDialogs();
            dismissTorJavaScriptDialog();
            if (onionOverrideDialog != null) {
                onionOverrideDialog.dismiss();
                onionOverrideDialog = null;
            }
            if (compactDebugger != null) compactDebugger.dismissDialogs();
            if (isImport) {
                cancelArchiveImport();
                closeLocalRead();
            }
        }
        updateTorPanel();
        onViewerProviderCompleted();
    }

    @Override protected boolean archiveRendererStartupPending() {
        return !viewerProviderAvailable() && !viewerProviderFailed();
    }

    private boolean currentRenderer(Renderer expected) { return expected != null && renderer == expected && !expected.retired; }
    private boolean retireRenderer(Renderer expected) {
        if (expected == null) return !rendererDestructionFailed;
        if (expected.retired) return !rendererDestructionFailed;
        if (renderer == expected) invalidateArchiveCapture();
        expected.retired = true;
        if (renderer == expected && usesPageWait()) {
            hideVisitProgress();
            loadingView.removeCallbacks(refreshPageWait);
            loadingView.setVisibility(GONE);
            findViewById(R.id.viewer_slow_load).setVisibility(GONE);
            findViewById(R.id.viewer_wait_steps).setVisibility(GONE);
            if (viewerPageLoading()) expected.page.reset();
            connectionWaitStarted = -1;
        }
        if (renderer == expected && isTorEnabled && !isImport) {
            // The route status and completion text must describe the current document.
            expected.page.reset();
            pageLoaded = false;
            if (status != null) status.setText(null);
        }
        if (localRead != null) { localRead.close(); localRead = null; }
        afterTorBlank = null; explicitRouteWait = false;
        nativeFormsReady = false; nativeFormsPreparing = false; nativeFormsEpoch++;
        nativeFormsHandler.removeCallbacksAndMessages(null);
        nativeFormsProxy.cancelPending(expected.view);
        expected.matcher.clear(); captureEpoch.incrementAndGet();
        expected.handoffs.close(); expected.scope.close(); expected.cookies.destroy();
        expected.detachDirectClient();
        if (isNymViewer() && renderer == expected) {
            expected.page.reset();
            if (nymViewerLayout != null) nymViewerLayout.showScriptsWithoutRenderer();
            pageLoaded = false;
            effectiveJavaScriptEnabled = false;
            if (enableDebugSwitch != null) {
                enableDebugSwitch.setEnabled(false);
                enableDebugSwitch.setChecked(false);
            }
            // The pause switch can log synchronously. Clear the retired status after its listener.
            if (status != null) status.setText(null);
        }
        redirectExpiryHandler.removeCallbacks(expireRedirects); wakeRequestWaiters();
        cancelDebugPrompt(); dismissNativeDialogs(); dismissTorJavaScriptDialog(); hideCookieNotice();
        if (isI2pViewer() && renderer == expected) {
            effectiveJavaScriptEnabled = false;
            updateScriptNotice();
            updateNativeFormsNotice();
        }
        try {
            expected.view.getSettings().setJavaScriptEnabled(false);
            expected.view.getSettings().setBlockNetworkLoads(true); expected.view.stopLoading();
            if (expected.view.getParent() instanceof ViewGroup) ((ViewGroup) expected.view.getParent()).removeView(expected.view);
            expected.view.destroy();
        } catch (RuntimeException failedDestroy) {
            rendererDestructionFailed = true; loadingView.setVisibility(GONE); return false;
        }
        final var observer = afterRendererDestroyForTests;
        if (observer != null) observer.accept(expected.view);
        for (final var reader : expected.readers) reader.close(); expected.readers.clear();
        if (isNymViewer()) releaseNymRendererAfterDestroy(expected.view);
        else if (isI2pViewer()) releaseI2pRendererAfterDestroy(expected.view);
        else nativeFormsProxy.releaseAfterDestroy(expected.view);
        if (renderer == expected) { renderer = null; webView = null; webViewClient = null; }
        return true;
    }
    boolean hasRendererForTests() { return renderer != null && !renderer.retired; }
    long rendererGenerationForTests() { return rendererGeneration; }
    ArchiveSnapshotSession.Snapshot archiveSnapshotForTests() { return archiveCommitted == null ? null : archiveCommitted.snapshot; }
    boolean hasPendingArchiveChildForTests() { return pendingChild != null; }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isNymViewer()) isTorEnabled = false;
        if (viewerRoute() == ViewerRoute.DIRECT) {
            var state = new androidx.lifecycle.ViewModelProvider(this).get(DirectDnsState.class);
            if (state.visit == null) {
                // A lost managed snapshot requires a new visit. Never silently adopt a later default.
                var snapshot = savedInstanceState == null ? WebDnsPreferences.direct(this)
                        : savedInstanceState.getBoolean(STATE_DIRECT_ORIGINAL, true)
                                ? WebDnsPreferences.originalDirect() : null;
                state.visit = new DirectDnsVisit(this, snapshot);
            }
            directVisit = state.visit;
        }
        nativeFormsProxy = NativeFormProxyCoordinator.getInstance(getApplicationContext());
        this.debugger = new RequestDebugger(() -> runOnUiThread(this::refreshDebugControls));
        this.showDebug = false;
        this.pageLoaded = false;
        this.requestCounter = 0;
        this.responseCounter = 0;
        this.buttonMap = new HashMap<>();
        lastJavaScriptPreference = SharedPreferencesUtils.isAppUseJavascript(context);

//        EdgeToEdge.enable(this);
        setContentView(R.layout.webview_activity);
        if (isNymViewer()) new NymViewerStatusStrip(findViewById(R.id.main), isZorro(this));

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        final View backButton = findViewById(R.id.back_arrow);
        addAddress =findViewById(R.id.add_address);
        urlView = findViewById(R.id.web_url);
        loadingView = findViewById(R.id.activity_web_view_loading);
        // Inflate the shell without invoking Chromium. Reuse its exact renderer slot once ready.
        final View slot = findViewById(R.id.activity_web_view);
        rendererContainer = (ViewGroup) slot.getParent();
        rendererIndex = rendererContainer.indexOfChild(slot);
        rendererParams = slot.getLayoutParams();
        rendererContainer.removeView(slot);
        if (viewerProviderAvailable()) ensureRenderer();
        final TextView cookieNotice = findViewById(R.id.redirect_cookie_notice).findViewById(R.id.info_view);
        cookieNotice.setText(R.string.redirect_cookies_blocked);
        cookieNotice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        vpnObserver = new DefaultNetworkVpnObserver(this, nativeFormsHandler, result -> {
            if (!displayingNetwork || isImport || !isSafeContext(context)) return;
            vpnResult = result; updateNetworkDisplay();
        });
        findViewById(R.id.viewer_network_details_toggle).setOnClickListener(v -> {
            final var details = findViewById(R.id.viewer_network_details);
            final boolean expanded = details.getVisibility() != VISIBLE;
            details.setVisibility(expanded ? VISIBLE : GONE);
            ((TextView) findViewById(R.id.viewer_network_details_toggle_label)).setText(expanded
                    ? R.string.viewer_network_details_hide
                    : usesDirectTorDock() ? R.string.viewer_dock_details_short : R.string.viewer_details_short);
            syncDetailsSheet();
            updateNetworkDisplay();
        });
        findViewById(R.id.viewer_cancel_loading).setOnClickListener(v -> cancelViewerLoad());
        findViewById(R.id.viewer_close).setOnClickListener(v -> finish());
        requestCounterView = findViewById(R.id.request_counter_value);

        addAddress.setOnClickListener(v -> {
            if (isImport) {
                if (archiveCommitted != null && webView != null && webView.getVisibility() == VISIBLE)
                    onImportArchive();
            } else if (webView != null && currentRenderer(renderer)) createSaveDialog(canCaptureArchive() ? webView.getUrl() : url, webView.getTitle());
        });

        final Intent i = getIntent();
        final String requestedUrl = i == null ? null : i.getStringExtra(URL_TO_LOAD_IN_WEBVIEW);
        if (!isNymViewer() && requestedUrl != null) {
            compactDebugger = InspectorWorkspace.install(findViewById(R.id.main), isI2pViewer());
            compactDebugger.log.bindConsole(consoleLogItems);
        }
        setAdvancedLayout();
        if (usesDirectTorDock()) {
            this.<TextView>findViewById(R.id.advanced_label)
                    .setText(ViewerPresentation.inspectorDockLabel(findViewById(R.id.main)));
            this.<TextView>findViewById(R.id.viewer_network_details_toggle_label)
                    .setText(R.string.viewer_dock_details_short);
            findViewById(R.id.viewer_network_details_toggle)
                    .setContentDescription(getText(R.string.viewer_dock_details_name));
        }
        ViewerPresentation.showRequestCount(findViewById(R.id.main), 0, routeName());
        ViewerPresentation.arrangeTaskBar(findViewById(R.id.main), getResources().getConfiguration().fontScale);
        if (!isNymViewer() && compactDebugger == null) ViewerPresentation.bindInspectorSections(findViewById(R.id.main));
        ViewerPresentation.bindHeader(findViewById(R.id.main));
        if (isNymViewer())
            nymViewerLayout = new NymViewerLayout(this, findViewById(R.id.main), isZorro(this));
        findViewById(R.id.viewer_stage).addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> syncScene());
        final TextView statusText = findViewById(R.id.status);
        updateStatusRow();
        // Nym displays request messages in Console, with page state in the header.
        if (!isNymViewer()) {
            statusText.addTextChangedListener(new android.text.TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
                @Override public void afterTextChanged(android.text.Editable s) {
                    updateStatusRow();
                    if (networkDetails != null) networkDetails.showDiagnostics(findViewById(R.id.main));
                }
            });
        }

        if (requestedUrl != null) {
            if (usesPageWait()) {
                // Measure the wait and its Stop action before the notices can fill the entire stage.
                final LinearLayout stage = findViewById(R.id.viewer_stage);
                final View wait = (View) loadingView.getParent();
                stage.removeView(wait);
                stage.addView(wait, 0);
            }
            url = requestedUrl;

            urlView.setText(url);
            addAddress.setVisibility(isNymViewer() ? GONE : VISIBLE);
            loadingView.setVisibility(isNymViewer() ? GONE : VISIBLE);

            findViewById(R.id.open_archive).setVisibility(GONE);
        }
        else {
            isImport = true;
            url = null;

            loadingView.setVisibility(GONE);

            ViewerPresentation.showImportMode(findViewById(R.id.main)); // no Save, the import entry and snapshot panel (one shared owner)
            final View chooseArchive = findViewById(R.id.archive_choose_visual);
            if (!(chooseArchive instanceof Button)) {
                ViewCompat.setAccessibilityDelegate(chooseArchive, new AccessibilityDelegateCompat() {
                    @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfoCompat info) {
                        super.onInitializeAccessibilityNodeInfo(host, info);
                        info.setClassName(Button.class.getName());
                    }
                });
            }
            chooseArchive.setOnClickListener(v -> onImportArchive());
        }

        if (!isImport) {
            if (!isNymViewer()) installPrivateStatusStrip();
            final View root = findViewById(R.id.main);
            loadedNotices = new LoadedViewerNotices(root, viewerRoute(), this::onI2pPrivacyDetailsRequested);
            if (directVisit != null) directVisit.observe(this);
            if (!isNymViewer() && !isI2pViewer()) {
                networkDetails = new DirectTorNetworkDetails(this, root, isZorro(this));
            }
            final var destination = ViewerDestination.classifyUrl(url);
            entryAdmitted = (isNymViewer() ? permitsNymEntryUrl(url)
                    : isI2pViewer() ? I2pVisitDestination.parse(url) != null : destination.permits(isTorEnabled)) && initialEntryAllowed();
            onionOverridePending = !isNymViewer() && initialEntryAllowed() && destination.kind() == ViewerDestination.Kind.ONION
                    && (!isTorEnabled || !torController.hasStarted());
            if (onionOverridePending) entryAdmitted = false;
            if (!entryAdmitted) { initialNavigationPending = false; needsExplicitLoad = false; }
        } else entryAdmitted = true;
        if (savedInstanceState != null) {
            archiveSuspended = savedInstanceState.getBoolean(STATE_ARCHIVE_SUSPENDED);
            archiveFormBlocked = archiveCommitted != null && savedInstanceState.getBoolean(STATE_ARCHIVE_FORM_BLOCKED);
            // Do not restore WebView history: restoration can resend navigation/form data.
            url = savedInstanceState.getString(STATE_URL, url);
            if (isNymViewer()) entryAdmitted = entryAdmitted && NymDestinationPolicy.permitsUrl(url);
            urlView.setText(url);
            navigationAttempted = savedInstanceState.getBoolean(STATE_NAVIGATION);
            initialNavigationPending = false;
            needsExplicitLoad = !isImport;
            torJavaScriptChoice = savedInstanceState.getInt(STATE_TOR_JAVASCRIPT, JS_UNDECIDED);
            nativeFormsConsent = savedInstanceState.getBoolean(STATE_NATIVE_FORMS);
            if (compactDebugger != null) {
                compactDebugger.restoreTorWarningDismissal(savedInstanceState.getBoolean(STATE_TOR_WARNING_DISMISSED));
                compactDebugger.restoreFormsWarningDismissal(savedInstanceState.getBoolean(STATE_FORMS_WARNING_DISMISSED));
            }
            sessionJavaScriptEnabled = savedInstanceState.getBoolean(STATE_SESSION_JAVASCRIPT);
            lastJavaScriptPreference = savedInstanceState.getBoolean(STATE_LAST_JAVASCRIPT, lastJavaScriptPreference);
            if (torJavaScriptChoice != JS_ON && torJavaScriptChoice != JS_OFF) {
                torJavaScriptChoice = JS_UNDECIDED;
            }
        }
        findViewById(R.id.native_forms_enable).setOnClickListener(v -> applyNativeFormsAction(nativeFormsAction()));
        findViewById(R.id.native_forms_javascript).setOnClickListener(v -> showNativeScriptExplanation(true));
        if (!isNymViewer()) {
            findViewById(R.id.viewer_scripts_pill).setOnClickListener(v -> findViewById(R.id.native_forms_javascript).performClick());
        }
        findViewById(R.id.native_forms_help).setOnClickListener(v -> showNativeScriptExplanation(false));
        findViewById(R.id.tor_retry).setOnClickListener(v -> retryRouteExplicitly());
        findViewById(R.id.tor_load_page).setOnClickListener(v -> loadPageExplicitly());
        findViewById(R.id.tor_javascript_choice).setOnClickListener(v -> {
            if (isNymViewer()) {
                reviewNymScripts();
                return;
            }
            torJavaScriptChoice = JS_UNDECIDED;
            initialNavigationPending = false;
            needsExplicitLoad = !isImport;
            configureViewer();
            updateTorPanel();
            showTorJavaScriptChoice();
        });
        archiveLinks = new ArchiveLinksController(this, isTorEnabled,
                () -> resumed && isSafeContext(context), this::openArchiveLink);
        findViewById(R.id.archive_snapshot_details).setOnClickListener(v -> showArchiveDetails());
        final TextView archiveLinkStatus = findViewById(R.id.archive_links_status);
        archiveLinkStatus.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                ViewCompat.setStateDescription(findViewById(R.id.archive_links), s);
            }
            @Override public void afterTextChanged(android.text.Editable s) { }
        });
        findViewById(R.id.archive_panel).setVisibility(isImport ? VISIBLE : GONE);
        archiveLinks.replace(null);
        findViewById(R.id.archive_display_snapshot).setOnClickListener(v -> displayCommittedArchive());
        findViewById(R.id.archive_pending_cancel).setOnClickListener(v -> cancelArchiveChild(R.string.archive_child_cancelled));
        configureViewer();
        if (isImport) {
            archiveCommittedChanged();
            if (archiveCommitted != null && !archiveSuspended && !archiveFormBlocked) displayCommittedArchive();
            else if (lostArchiveAuthority(savedInstanceState)) archiveRecovery(R.string.archive_import_again);
            if (archiveSuspended || archiveFormBlocked) retireRenderer(renderer);
        } else if (!entryAdmitted && !onionOverridePending) {
            Toast.makeText(this, initialEntryRefusalMessage(), Toast.LENGTH_LONG).show();
        }

        backButton.setOnClickListener(v -> {
            getOnBackPressedDispatcher().onBackPressed();
        });
    }

    private boolean usesDirectTorDock() {
        return compactDebugger != null && compactDebugger.offersConsoleShortcut();
    }

    /** Presentation only: the sheet/side pane is visible exactly while Network details or Inspect is expanded. */
    private void syncDetailsSheet() {
        if (nymViewerLayout != null) {
            if (consoleLogPreviewAdapter != null)
                ViewerPresentation.syncConsoleEmpty(findViewById(R.id.main), consoleLogPreviewAdapter.getItemCount());
            syncScene();
            rehomeDebugPrompt();
            return;
        }
        final boolean details = findViewById(R.id.viewer_network_details).getVisibility() == VISIBLE;
        final boolean inspect = findViewById(R.id.advanced_layout).getVisibility() == VISIBLE;
        final View sheet = findViewById(R.id.viewer_details_sheet);
        final boolean show = !isImport && (details || inspect);
        sheet.setVisibility(show ? VISIBLE : GONE);
        ViewerPresentation.syncDetailsSubtitle(findViewById(R.id.main));
        ((TextView) findViewById(R.id.viewer_details_title)).setText(inspect && !details ? R.string.viewer_inspect : R.string.viewer_network_details);
        findViewById(R.id.advanced).setSelected(inspect);
        final View detailsToggle = findViewById(R.id.viewer_network_details_toggle);
        detailsToggle.setSelected(details);
        final String detailsAction = getString(details ? R.string.viewer_network_details_hide
                : usesDirectTorDock() ? R.string.viewer_dock_details_name : R.string.viewer_network_details);
        if (!android.text.TextUtils.equals(detailsToggle.getContentDescription(), detailsAction))
            detailsToggle.setContentDescription(detailsAction);
        if (!isI2pViewer()) {
            final var strip = PrivateViewerStatusStrip.find(findViewById(R.id.main));
            if (strip != null) strip.showRouteActionLabel(details
                    ? R.string.viewer_network_details_hide : R.string.viewer_network_details);
        }
        if (consoleLogPreviewAdapter != null) ViewerPresentation.syncConsoleEmpty(findViewById(R.id.main), consoleLogPreviewAdapter.getItemCount());
        syncScene();
        rehomeDebugPrompt();
    }

    /** Presentation only: allocates the stage between header and task bar from the visible state. WebView untouched. */
    private void syncScene() {
        final View root = findViewById(R.id.main);
        if (root == null || findViewById(R.id.viewer_notices) == null) return;
        if (showingTerminalProviderFailure()) {
            hideVisitProgress();
            if (loadingView != null && usesPageWait()) {
                loadingView.removeCallbacks(refreshPageWait);
                loadingView.setVisibility(GONE);
                root.findViewById(R.id.viewer_slow_load).setVisibility(GONE);
                root.findViewById(R.id.viewer_wait_steps).setVisibility(GONE);
            }
            showTorRecoveryExplanation(root.findViewById(R.id.tor_connection_panel),
                    root.findViewById(R.id.tor_connection_message), false);
            ViewerPresentation.showProviderFailure(root);
            return;
        }
        if (nymViewerLayout != null) nymViewerLayout.render(showDebug);
        final boolean recoveryVisible = archiveFormBlocked && pendingChild == null && archiveCommitted != null;
        if (recoveryVisible && formRecovery == null) {
            formRecovery = new ArchiveFormRecovery(root, this::displayCommittedArchive, this::onImportArchive);
        }
        if (formRecovery != null) formRecovery.show(recoveryVisible,
                localRead == null && !rendererDestructionFailed);
        final boolean pageVisible = recoveryVisible || webView != null && webView.getVisibility() == VISIBLE;
        if (loadedNotices != null) {
            final var pageOutcome = displayedPage == null ? null : displayedPage.outcome();
            final boolean collapsed = !needsExplicitLoad && !explicitRouteWait && routeRecovery == null
                    && (LoadedViewerNotices.canCollapse(pageVisible, pageOutcome, networkStage)
                    || usesPageWait() && LoadedViewerNotices.staysCollapsedWhileNavigating(
                            loadedNotices.isCollapsed(), pageVisible, pageOutcome, networkStage));
            final boolean scriptDisclosure = effectiveJavaScriptEnabled
                    || findViewById(R.id.tor_javascript_choice).getVisibility() == VISIBLE;
            loadedNotices.update(collapsed, scriptDisclosure, nativeFormsConsent);
            if (isI2pViewer()) bindI2pScriptsShortcut(root, collapsed);
            if (compactDebugger != null) compactDebugger.setNoticesCollapsed(collapsed);
        }
        final boolean formsRecovery = torFormsRecovery();
        ViewerPresentation.setVisible(actionReload, !isImport && !formsRecovery);
        final var size = getResources().getConfiguration();
        final boolean compactRecovery = formsRecovery && size.fontScale >= 1.3f
                && (size.screenWidthDp <= 360 || size.screenHeightDp < 600);
        final boolean showBlockedTorDetails = !isImport && viewerRoute() == ViewerRoute.TOR
                && displayedRouteStage == ViewerNetworkDisplay.Stage.BLOCKED
                && size.screenWidthDp < 600
                && root.findViewById(R.id.viewer_network_details).isShown()
                && !root.findViewById(R.id.advanced_layout).isShown();
        if (showBlockedTorDetails && blockedTorDetails == null) {
            blockedTorDetails = new ViewerPresentation.BlockedTorDetails(root);
        } else if (!showBlockedTorDetails && blockedTorDetails != null) {
            blockedTorDetails.restore();
            blockedTorDetails = null;
        }
        var plan = ViewerPresentation.observe(root, pageVisible);
        // Keep the 502 body intact for WebView, but present its reason once in the themed
        // notices. A real destination error page and a body-read failure still own the pane.
        if (!isImport && currentRenderer(renderer) && renderer.page == displayedPage
                && displayedPage.localErrorDocument()) {
            plan = new ViewerPresentation.Plan(ViewerPresentation.Scene.STATE, 1f, false, plan.closeVisible());
        }
        ViewerPresentation.apply(root, plan, formsRecovery, compactRecovery);
        if (compactTorDock != compactRecovery) {
            compactTorDock = compactRecovery;
            final LinearLayout dock = root.findViewById(R.id.viewer_task_bar);
            ViewerPresentation.fitDockLabels(root, dock, compactRecovery);
        }
        if (networkDetails != null) {
            networkDetails.showWarning(findViewById(R.id.viewer_privacy_full).getVisibility() == VISIBLE);
            networkDetails.showDiagnostics(root);
        }
        if (nymViewerLayout != null) nymViewerLayout.showRequestInspection(viewerInspectionNotice());
    }

    protected final void setViewerDockRequested(boolean visible) {
        if (compactDebugger == null) ViewerPresentation.setVisible(findViewById(R.id.viewer_task_bar_wrap), visible);
        else compactDebugger.setDockRequested(visible);
    }

    void switchNymDebugPane() {
        nymViewerLayout.switchPane();
        syncDetailsSheet();
    }

    void openNymDebug() {
        if (!showDebug && !hasNymRendererLease()) return;
        if (findViewById(R.id.viewer_network_details).getVisibility() == VISIBLE)
            findViewById(R.id.viewer_network_details_toggle).performClick();
        showDebug = true;
        syncDetailsSheet();
        nymViewerLayout.focusDebugPager();
    }

    void closeNymDebug() {
        if (!showDebug) return;
        showDebug = false;
        syncDetailsSheet();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (nymViewerLayout != null) {
            if (nymViewerLayout.swipe(event)) {
                final var cancel = MotionEvent.obtain(event);
                try {
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                } finally {
                    cancel.recycle();
                }
                nymViewerLayout.consumeSwipe();
                switchNymDebugPane();
            }
            if (nymViewerLayout.consuming()) return true;
        }
        return super.dispatchTouchEvent(event);
    }

    private Object directRefreshAnchor(ViewerWebView view) {
        final var current = renderer;
        if (!resumed || isImport || !entryAdmitted || viewerRoute() != ViewerRoute.DIRECT
                || !currentRenderer(current) || current.view != view || !view.isShown()
                || actionReload == null || !actionReload.isEnabled() || !torRouteReady()
                || !nativeFormsProxy.isRouteReady(view, current.lease)) return null;
        final var address = view.getUrl();
        final var page = current.page.loadedGet(address);
        return page != null && address.equals(url) ? new DirectRefreshAnchor(page, address, current.lease) : null;
    }

    private void reloadAfterPull(ViewerWebView view, Object original) {
        synchronized (navigationAdmission) {
            if (original.equals(directRefreshAnchor(view))) actionReload.performClick();
        }
    }

    private record DirectRefreshAnchor(RedirectCookieNoticeState.Token page, String address,
                                       NativeFormProxyCoordinator.RouteLease lease) { }

    private void closeDetailsSheet() {
        if (findViewById(R.id.viewer_network_details).getVisibility() == VISIBLE) {
            findViewById(R.id.viewer_network_details_toggle).performClick();
            if (nymViewerLayout != null) return;
        }
        if (findViewById(R.id.advanced_layout).getVisibility() == VISIBLE) findViewById(R.id.advanced).performClick();
    }

    protected final void openViewerInspector(View opener) {
        inspectorOpener = opener;
        setViewerInspectorVisible(true);
    }

    private void setViewerInspectorVisible(boolean show) {
        showDebug = show;
        findViewById(R.id.advanced_layout).setVisibility(show ? VISIBLE : GONE);
        this.<TextView>findViewById(R.id.advanced_label).setText(show ? R.string.hide
                : ViewerPresentation.inspectorDockLabel(findViewById(R.id.main)));
        syncDetailsSheet();
        if (!show && inspectorOpener != null) {
            final View opener = inspectorOpener;
            inspectorOpener = null;
            opener.post(() -> {
                if (showDebug || !opener.isShown() || !opener.hasWindowFocus()) return;
                opener.requestFocus();
                opener.performAccessibilityAction(
                        android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
            });
        }
    }

    private void setAdvancedLayout() {
        findViewById(R.id.advanced_layout).setVisibility(GONE);
        findViewById(R.id.advanced).setOnClickListener(view -> {
            if (nymViewerLayout != null) {
                showDebug = !showDebug;
                syncDetailsSheet();
            } else if (!showDebug && compactDebugger != null && compactDebugger.offersConsoleShortcut()) {
                openViewerInspector(view);
            } else setViewerInspectorVisible(!showDebug);
        });
        findViewById(R.id.viewer_details_close).setOnClickListener(v -> closeDetailsSheet());

        requestLayout = findViewById(R.id.request_layout);
        requestType = findViewById(R.id.request_type);
        requestUrl = findViewById(R.id.request_url);
        requestProxy = findViewById(R.id.request_proxy);
        requestUserAgent = findViewById(R.id.request_user_agent);

        responseLayout = findViewById(R.id.response_layout);
        responseCode = findViewById(R.id.response_code);
        responseDate = findViewById(R.id.response_date);
        responseContentType = findViewById(R.id.response_type);
        responseContentLength = findViewById(R.id.response_content_length);

        enableDebugSwitch = findViewById(R.id.enable_debug_switch);
        // The switch reflects this viewer's debugger. Restoring it could re-arm a hidden inspector.
        enableDebugSwitch.setSaveFromParentEnabled(false);
        enableDebugSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked && isNymViewer() && (!resumed || !hasNymRendererLease())) {
                buttonView.setChecked(false);
                return;
            }
            if (isChecked) {
                adjustButtonMap();
                processStatus("DEBUG: Debug turned on.");
                debugger.setPausing(true);
            } else {
                adjustButton(actionStep, false);
                adjustButton(actionDrop, false);
                adjustButton(actionRun, false);
                // Turning debugging off releases every paused request, as RUN does.
                debugger.setPausing(false);
                processStatus("DEBUG: Debug turned off.");
            }
            if (compactDebugger != null) compactDebugger.render();
        });

        if (isNymViewer()) {
            enableDebugSwitch.setEnabled(false);
        } else if (isI2pViewer()) {
            enableDebugSwitch.setChecked(false);
            final TextView notice = findViewById(R.id.i2p_debugger_unavailable);
            notice.setText(R.string.i2p_debug_notice);
            notice.setVisibility(VISIBLE);
        }

        actionStep = findViewById(R.id.action_step);
        actionStep.setOnClickListener(v-> {
            if (debugger.step())
                processStatus("DEBUG: STEP - the oldest paused request continues.");
        });

        actionDrop = findViewById(R.id.action_drop);
        actionDrop.setOnClickListener(v-> {
            final var dropped = debugger.dropOldest();
            if (dropped != null) processDebugDrop(dropped);
        });

        actionRun = findViewById(R.id.action_run);
        actionRun.setOnClickListener(v-> {
            if (debugger.isPausing()) runAllAndStopPausing();
        });
        debugPausedView = findViewById(R.id.debug_paused);
        i2pDebugTimeView = findViewById(R.id.i2p_debugger_time);

        // The inline "Request still paused" prompt: the same three answers (Keep waiting / Drop / Run all, debug off) as the dialog, plus
        // Step where the pinned bar is hidden behind it. They never act unless pressed; no timer is involved.
        findViewById(R.id.debug_prompt_keep).setOnClickListener(v -> {
            final var pause = promptedPause;
            if (debugPromptInline && pause != null) keepWaiting(pause);
        });
        final View promptStep = findViewById(R.id.debug_prompt_step), promptDrop = findViewById(R.id.debug_prompt_drop), promptRun = findViewById(R.id.debug_prompt_run);
        if (promptStep != null) promptStep.setOnClickListener(v -> { if (debugPromptInline && actionStep.isEnabled()) actionStep.performClick(); });
        if (promptDrop != null) promptDrop.setOnClickListener(v -> {
            final var pause = promptedPause;
            if (debugPromptInline && pause != null) dropPrompted(pause);
        });
        if (promptRun != null) promptRun.setOnClickListener(v -> { if (debugPromptInline && promptedPause != null) runAllPrompted(); });

        actionReload = findViewById(R.id.action_reload);
        actionReload.setOnClickListener(v -> {
            // Cancel here as well: archive/choice/readiness paths can return before restCalls.
            if (debugger.pendingCount() > 0) {
                synchronized (navigationAdmission) {
                    retireCaptures();
                    requestScope.replaceWork();
                }
                wakeRequestWaiters();
                // Old completion updates are invalidated too; count only the new workload.
                requestCounter = responseCounter = 0;
                printRequestCounter();
                processStatus("DEBUG: RELOAD - paused work cancelled; requesting a fresh load if available.");
            } else {
                processStatus("DEBUG: RELOAD - requesting a fresh load if available.");
            }
            loadPageExplicitly();
        });

        // Clear's pinned bar carries its own Reload entry to the dock command above (same listener, same owner).
        final View reloadCommand = findViewById(R.id.action_reload_command);
        if (reloadCommand != null) reloadCommand.setOnClickListener(v -> { if (actionReload.isEnabled()) actionReload.performClick(); });

        initButtons();

        findViewById(R.id.console_log_label).setOnClickListener(v -> {
            showConsoleDialog();
        });


        consoleLogPreviewItems = new ArrayList<>();

        consoleLayout = findViewById(R.id.console_layout);
        status = findViewById(R.id.status);

        final var layoutManager = new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false);
        consoleLogPreview = findViewById(R.id.console_log_preview);
        consoleLogPreview.setLayoutManager(layoutManager);
        consoleLogPreviewAdapter = new WebConsoleRecycleAdapter(consoleLogPreviewItems, false, isNymViewer());
        consoleLogPreview.setAdapter(consoleLogPreviewAdapter);
        final View previewRoot = findViewById(R.id.main);
        consoleLogPreviewAdapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            @Override public void onChanged() { ViewerPresentation.syncConsoleEmpty(previewRoot, consoleLogPreviewAdapter.getItemCount()); }
            @Override public void onItemRangeInserted(int start, int count) { onChanged(); }
            @Override public void onItemRangeRemoved(int start, int count) { onChanged(); }
        });
        consoleLogPreviewAdapter.notifyDataSetChanged();
    }

    private int consolePreviewRows() { return isNymViewer() ? 2 : 20; }

    List<WebConsoleItem> consoleRows(WebConsoleItem.Phase phase) {
        if (phase == null) return consoleLogItems;
        return switch (phase) {
            case BEFORE_SEND -> beforeSendConsoleRows;
            case RESPONSE -> responseConsoleRows;
        };
    }

    private void addConsoleRow(WebConsoleItem row) {
        consoleLogItems.add(row);
        if (isNymViewer() && row.phase != null) consoleRows(row.phase).add(row);
    }

    private void replaceConsoleLog(List<WebConsoleItem> replacement) {
        consoleLogItems.clear();
        beforeSendConsoleRows.clear();
        responseConsoleRows.clear();
        replacement.forEach(this::addConsoleRow);
        consoleLogPreviewItems.clear();
        final int start = Math.max(0, replacement.size() - consolePreviewRows());
        consoleLogPreviewItems.addAll(replacement.subList(start, replacement.size()));
        syncConsoleDialogState(false, null);
    }

    private WebConsoleItem updateConsoleLog(String statusInfo, WebConsoleItem.Phase phase) {
        final String date = DD_MM_YY_HH_MM_DATE_FORMAT.format(new Date());
        final var consoleItem = new WebConsoleItem(date, statusInfo, phase);
        addConsoleRow(consoleItem);

        if (consoleLogPreviewItems.size() == consolePreviewRows()) {
            consoleLogPreviewItems.remove(0);
        }
        consoleLogPreviewItems.add(consoleItem);

        WebActivity.this.runOnUiThread(() -> {
            if (showDebug) {
                consoleLogPreviewAdapter.notifyDataSetChanged();
                consoleLogPreview.scrollToPosition(consoleLogPreviewAdapter.getItemCount()-1);
            }
            syncConsoleDialogState(true, phase);
        });
        return consoleItem;
    }

    @Override
    protected void onStart() {
        super.onStart();
        displayingNetwork = !isImport;
        if (displayingNetwork) {
            vpnObserver.start();
            routeDisplayObservation = nativeFormsProxy.observeAvailability(() -> {
                if (displayingNetwork && isSafeContext(context)) {
                    if (isNymViewer()) onNymProxyAvailabilityChanged();
                    updateNetworkDisplay();
                }
            });
            updateNetworkDisplay();
        }
    }

    @Override
    protected void onStop() {
        displayingNetwork = false;
        if (vpnObserver != null) vpnObserver.stop();
        vpnResult = VpnObservation.Result.UNKNOWN;
        if (routeDisplayObservation != null) { routeDisplayObservation.close(); routeDisplayObservation = null; }
        super.onStop();
    }

    @Override
    public void onResume() {
        super.onResume();
        resumed = true;
        if (viewerRoute() == ViewerRoute.DIRECT && !isImport)
            WebDnsPicker.resumeSave(this, WebDnsEditor.Scope.DIRECT, this::directDnsDescription, this::onWebDnsSaved);
        else if (isNymViewer())
            WebDnsPicker.resumeSave(this, WebDnsEditor.Scope.NYM, this::activeNymDns, this::onWebDnsSaved);
        routeAttemptAllowed = true;
        showOnionOverride();
        resumeViewerShell();
        updateTorPanel();
        final var interrupted = interruptedLocalRead;
        interruptedLocalRead = null;
        if (isImport && interrupted != null && interrupted == archiveCommitted && pendingChild == null)
            displayCommittedArchive();
    }

    /** A specialized shell can finish mounting before enabling its initial renderer and dialogs. */
    protected final void resumeViewerShell() {
        if (!resumed || !viewerShellReady() || isFinishing() || isDestroyed()) return;
        if (currentRenderer(renderer)) resumeRenderer();
        else if (rendererGeneration == 0) {
            if (archiveRendererStartupPending()) observeInitialRenderer();
            else completeInitialRenderer();
        }
    }

    private void resumeRenderer() {
        requestScope.resume();
        redirectHandoffs.resume();
        // Apply a preference change before a previously paused document can resume scripts.
        redirectCookieNotices.resume();
        configureViewer();
        if (webView != null) webView.onResume();
        showTorJavaScriptChoice();
        loadInitialPageIfReady();
    }

    @Override
    protected void onPause() {
        stopObservingInitialRenderer();
        if (webView instanceof ViewerWebView view) view.cancelRefresh();
        if (nymViewerLayout != null) {
            nymViewerLayout.dismissMenu();
            nymViewerLayout.dismissScriptCompatibility();
            nymViewerLayout.inspection.dismiss();
        }
        resumed = false;
        hideVisitProgress();
        if (routeRecovery != null) nativeFormsFailure = R.string.native_forms_connection_unavailable;
        cancelRouteRecovery();
        cancelArchiveChild(0);
        if (!isImport && initialNavigationPending && !navigationAttempted) {
            initialNavigationPending = false; needsExplicitLoad = entryAdmitted;
        }
        if (localRead != null) {
            interruptedLocalRead = isImport ? archiveCommitted : null;
            localRead.close(); localRead = null;
        }
        if (onionOverrideDialog != null) { onionOverrideDialog.dismiss(); onionOverrideDialog = null; }
        dismissArchiveDetails();
        if (archiveLinks != null) archiveLinks.dismiss();
        if (afterTorBlank != null || explicitRouteWait) {
            // An interrupted scripted or explicit load is not resumed automatically (B-2).
            afterTorBlank = null;
            explicitRouteWait = false;
            initialNavigationPending = false;
            needsExplicitLoad = !isImport;
        }
        // A transient pause suspends work but keeps the exact granted Nym lease.
        // A genuinely stopped Nym viewer retires the renderer and releases that lease.
        suspendNativeForms(isNymViewer() && nymRendererRoute(webView) != null);
        dismissNativeDialogs();
        cancelDebugPrompt();
        if (!isImport && webView != null && privateViewer() && webView.getUrl() != null && webView.getProgress() < 100) {
            // P-028: a navigation in flight at pause may leave a document whose containment is
            // uncertain, so scripts wait for a new document and loading is an explicit action.
            // (A WebView that has never loaded anything has no document and may report progress 0.)
            torDocumentScriptless = true;
            initialNavigationPending = false;
            needsExplicitLoad = !isImport;
        }
        // Online Tor/form navigation must stop; an imported snapshot is scriptless and network-blocked.
        if (!isImport && webView != null && (nativeFormsConsent || privateViewer())) webView.stopLoading();
        retireCaptures();
        if (redirectHandoffs != null) redirectHandoffs.pause();
        if (requestScope != null) requestScope.pause();
        redirectExpiryHandler.removeCallbacks(expireRedirects);
        wakeRequestWaiters();
        if (webView != null && privateViewer()) webView.getSettings().setJavaScriptEnabled(false);
        if (redirectCookieNotices != null) redirectCookieNotices.pause();
        if (usesPageWait() && loadingView != null) {
            loadingView.removeCallbacks(refreshPageWait);
            connectionWaitStarted = -1;
            loadingView.setVisibility(GONE);
            if (displayedPage.outcome() == ViewerPageState.Outcome.LOADING) {
                displayedPage.reset();
                initialNavigationPending = false;
                needsExplicitLoad = true;
            }
            findViewById(R.id.viewer_slow_load).setVisibility(GONE);
            findViewById(R.id.viewer_wait_steps).setVisibility(GONE);
        }
        hideCookieNotice();
        if (webView != null) webView.onPause();
        dismissTorJavaScriptDialog();
        super.onPause();
        resetConsoleDialog();
        if (compactDebugger != null) compactDebugger.dismissDialogs();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle state) {
        if (directVisit != null) state.putBoolean(STATE_DIRECT_ORIGINAL, directVisit.original());
        state.putBoolean(STATE_ARCHIVE_SUSPENDED, archiveSuspended);
        state.putBoolean(STATE_ARCHIVE_FORM_BLOCKED, archiveFormBlocked);
        state.putBoolean(STATE_NAVIGATION, navigationAttempted);
        state.putString(STATE_URL, url);
        state.putInt(STATE_TOR_JAVASCRIPT, torJavaScriptChoice);
        state.putBoolean(STATE_NATIVE_FORMS, nativeFormsConsent);
        if (compactDebugger != null) {
            state.putBoolean(STATE_TOR_WARNING_DISMISSED, compactDebugger.torWarningDismissed());
            state.putBoolean(STATE_FORMS_WARNING_DISMISSED, compactDebugger.formsWarningDismissed());
        }
        state.putBoolean(STATE_SESSION_JAVASCRIPT, sessionJavaScriptEnabled);
        state.putBoolean(STATE_LAST_JAVASCRIPT, lastJavaScriptPreference);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onDestroy() {
        hideVisitProgress();
        if (loadingView != null) loadingView.removeCallbacks(refreshPageWait);
        stopObservingInitialRenderer();
        // BEGIN selected admitted-counter observation
        admittedRequestObserverForTests = null;
        // END selected admitted-counter observation
        // BEGIN selected returned-main observation
        returnedMainResponseObserverForTests = null;
        // END selected returned-main observation
        adapterOutcomeObserverForTests = null;
        cancelArchiveChild(0);
        cancelRouteRecovery();
        dismissArchiveDetails();
        if (archiveLinks != null) archiveLinks.dismiss();
        retireRenderer(renderer);
        super.onDestroy();
    }

    @Override
    protected void onTorStateChanged(TorController.Snapshot snapshot) {
        if (isImport) return;
        retireStaleTorRenderer(renderer);
        if (currentRenderer(renderer) && isTorEnabled && (snapshot.state != TorController.State.READY
                || observedTorGeneration != snapshot.generation)) {
            retireCaptures();
            redirectHandoffs.invalidate();
            requestScope.replaceWork();
            redirectExpiryHandler.removeCallbacks(expireRedirects);
            wakeRequestWaiters();
        }
        observedTorGeneration = snapshot.generation;
        if (snapshot.state == TorController.State.FAILED) {
            initialNavigationPending = false;
            needsExplicitLoad = !isImport;
            afterTorBlank = null;
            explicitRouteWait = false;
            if (redirectCookieNotices != null) redirectCookieNotices.cancelNavigation();
            hideCookieNotice();
            if (webView != null) webView.stopLoading();
        }
        updateTorPanel();
        refreshNativeForms();
        loadInitialPageIfReady();
    }

    /** Internal confirmed viewers also require a matching native route for direct browsing. */
    protected boolean requiresFixedNativeRoute() { return !isImport; }

    private void loadInitialPageIfReady() {
        if (currentRenderer(renderer) && !isNymViewer() && !isI2pViewer() && resumed && !isImport
                && initialNavigationPending && !needsTorJavaScriptChoice()) {
            torProtectedRestCalls();
        }
    }

    protected final void loadPageExplicitly() {
        if (!resumed || !isSafeContext(context) || isImport || !entryAdmitted || !ensureRenderer()) return;
        routeAttemptAllowed = true;
        if (needsTorJavaScriptChoice()) {
            showTorJavaScriptChoice();
            return;
        }
        if (!isImport && (!isTorEnabled || isTorReady)) {
            restCalls(isTorEnabled);
        }
    }

    /** The combined decision may use only a ready, original renderer. It never waits or opens a consent dialog. */
    protected final boolean canConnectAndOpen(WebView originalView, String exactUrl) {
        final var current = renderer;
        return resumed && isSafeContext(context) && !isImport && entryAdmitted && !navigationAttempted
                && (isI2pViewer() || isNymViewer()) && currentRenderer(current) && current.view == originalView
                && exactUrl.equals(url) && torRouteReady()
                && nativeFormsProxy.isRouteReady(originalView, current.lease)
                && !needsTorJavaScriptChoice() && (!torDocumentScriptless || !torScriptsRequested())
                && (isNymViewer() ? NymDestinationPolicy.permitsUrl(exactUrl) : permitsViewerDestination(exactUrl));
    }

    protected final void connectAndOpen(WebView originalView, String exactUrl, java.util.function.BooleanSupplier authorize) {
        if (!canConnectAndOpen(originalView, exactUrl) || !authorize.getAsBoolean()
                || !permitsViewerDestination(exactUrl)) return;
        configureViewer();
        dispatchPage(null);
    }

    private void updateTorPanel() {
        if (showingTerminalProviderFailure()) {
            syncScene();
            return;
        }
        if (isNymViewer()) {
            if (enableDebugSwitch != null) enableDebugSwitch.setEnabled(resumed && hasNymRendererLease());
            findViewById(R.id.tor_privacy_notice).setVisibility(GONE);
            findViewById(R.id.tor_connection_panel).setVisibility(GONE);
            updateNetworkDisplay();
            return;
        }
        if (isI2pViewer()) {
            findViewById(R.id.tor_privacy_notice).setVisibility(GONE);
            ViewerPresentation.syncPrivacyDetails(findViewById(R.id.main));
            findViewById(R.id.tor_connection_panel).setVisibility(GONE);
            updateNetworkDisplay(); return;
        }
        // A retired renderer cannot refresh the Forms presentation on its own.
        if (torFormsRecovery()) {
            findViewById(R.id.tor_javascript_panel).setVisibility(GONE);
            updateNativeFormsNotice();
        }
        final TextView privacyNotice = findViewById(R.id.tor_privacy_notice);
        ViewerPresentation.showPrivacy(findViewById(R.id.main), R.string.tor_network_privacy_lead, R.string.tor_network_privacy_limits);
        final boolean showWarning = isTorEnabled && !isImport && entryAdmitted;
        if (compactDebugger == null) privacyNotice.setVisibility(showWarning ? VISIBLE : GONE);
        else compactDebugger.setTorWarningRequired(showWarning);
        ViewerPresentation.syncPrivacyDetails(findViewById(R.id.main));
        final var snapshot = torController.snapshot();
        isTorReady = isTorEnabled && snapshot.state == TorController.State.READY;
        updateNetworkDisplay();
        final var panel = findViewById(R.id.tor_connection_panel);
        final TextView message = findViewById(R.id.tor_connection_message);
        final var retry = findViewById(R.id.tor_retry);
        final var load = findViewById(R.id.tor_load_page);
        retry.setVisibility(GONE);
        retry.setEnabled(viewerProviderAvailable());
        load.setVisibility(GONE);
        panel.setVisibility(GONE);
        message.setVisibility(GONE);
        if (isImport || !entryAdmitted) return;
        if (isTorEnabled && !isTorReady) {
            panel.setVisibility(VISIBLE);
            message.setVisibility(VISIBLE);
            if (snapshot.state == TorController.State.STARTING) {
                message.setText(R.string.tor_connecting_blocked);
            } else {
                message.setText(snapshot.failure == TorController.Failure.RESTART_REQUIRED
                        ? R.string.tor_restart_required
                        : snapshot.failure == TorController.Failure.TIMEOUT
                        ? R.string.tor_timeout : R.string.tor_unavailable);
                retry.setVisibility(VISIBLE);
            }
        } else if ((isTorEnabled || requiresFixedNativeRoute()) && !torRouteReady()) {
            panel.setVisibility(VISIBLE);
            if (!isTorEnabled) loadingView.setVisibility(GONE);
            // Ordinary Direct acquisition has no compact bootstrap sequence.
            if (!isTorEnabled && !routeFailed(snapshot)) message.setText("");
            else message.setText(routeBlockedMessage(snapshot));
            message.setVisibility(isTorEnabled || routeFailed(snapshot) ? VISIBLE : GONE);
            if (routeFailed(snapshot)) retry.setVisibility(VISIBLE);
        } else if (needsExplicitLoad) {
            panel.setVisibility(VISIBLE);
            message.setVisibility(VISIBLE);
            loadingView.setVisibility(GONE);
            message.setText(isTorEnabled ? R.string.tor_ready_load_explicitly : R.string.page_load_explicitly);
            load.setVisibility(VISIBLE);
        }
        if ((isTorEnabled && torRouteReady() && !hasLoadedHttpPage() && !viewerPageLoading())
                || (!isTorEnabled && entryAdmitted && !routeFailed(snapshot) && !hasLoadedDirectPage())) {
            panel.setVisibility(VISIBLE);
            load.setVisibility(VISIBLE);
            load.setEnabled(resumed && torRouteReady());
        } else load.setEnabled(true);
        showTorRecoveryExplanation(panel, message, torFormsRecovery());
        syncScene();
        revealTorRecoveryMessage(message);
    }

    /** Keep the existing route message in the notice column during Forms recovery. */
    private static void showTorRecoveryExplanation(View panel, TextView message, boolean recovering) {
        final var position = (RouteMessagePosition) message.getTag(R.id.tor_connection_panel);
        if (recovering) {
            if (position == null) {
                final var owner = (android.view.ViewGroup) message.getParent();
                final var column = (LinearLayout) panel.getParent();
                final var original = new RouteMessagePosition(owner, owner.indexOfChild(message), message.getLayoutParams());
                message.setTag(R.id.tor_connection_panel, original);
                owner.removeView(message);
                final var params = new LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                params.topMargin = Math.round(8 * message.getResources().getDisplayMetrics().density);
                column.addView(message, column.indexOfChild(panel), params);
            }
            panel.setVisibility(GONE);
        } else if (position != null) {
            restoreTorRouteMessage(message, position);
        }
    }

    private static void restoreTorRouteMessage(TextView message, RouteMessagePosition position) {
        ((android.view.ViewGroup) message.getParent()).removeView(message);
        position.owner().addView(message, position.index(), position.params());
        message.setTag(R.id.tor_connection_panel, null);
    }

    private record RouteMessagePosition(android.view.ViewGroup owner, int index, android.view.ViewGroup.LayoutParams params) { }

    private void revealTorRecoveryMessage(TextView message) {
        if (!torFormsRecovery() || message.getVisibility() != VISIBLE) {
            revealedTorRecoveryMessage = null;
            return;
        }
        final String text = message.getText().toString();
        if (text.equals(revealedTorRecoveryMessage)) return;
        revealedTorRecoveryMessage = text;
        final View notices = findViewById(R.id.viewer_notices);
        // Keep the existing explanation first on entry to each recovery state.
        // Subsequent renders leave the user's scroll position alone.
        OneShotPreDrawListener.add(notices, () -> {
            if (!torFormsRecovery() || !text.equals(revealedTorRecoveryMessage)) return;
            notices.scrollTo(0, 0);
            final var layout = message.getLayout();
            if (layout != null && layout.getLineCount() != 0) {
                final int top = message.getTotalPaddingTop();
                final int bottom = top + layout.getLineBottom(layout.getLineCount() - 1);
                // Keep the opening visible when more text needs to be scrolled into view.
                if (bottom <= notices.getHeight()) {
                    message.requestRectangleOnScreen(new android.graphics.Rect(0, 0,
                            message.getWidth(), bottom), true);
                }
            }
        });
    }

    private boolean hasLoadedDirectPage() {
        return viewerRoute() == ViewerRoute.DIRECT && hasLoadedHttpPage() && torRouteReady();
    }

    private boolean hasLoadedHttpPage() {
        return !needsExplicitLoad && !explicitRouteWait && routeRecovery == null
                && webView != null && webView.getVisibility() == VISIBLE && displayedPage != null
                && displayedPage.outcome() == ViewerPageState.Outcome.LOADED;
    }

    /** All reads here are observational. This method cannot acquire/retry a route or load a page. */
    private void updateNetworkDisplay() {
        if (showingTerminalProviderFailure()) {
            syncScene();
            return;
        }
        final var panel = findViewById(R.id.viewer_network_panel);
        if (panel == null) return;
        // Task-bar entries that only describe an online viewer stay hidden for local snapshots, as their panels were.
        if (isImport) ViewerPresentation.showImportMode(findViewById(R.id.main));
        else {
            panel.setVisibility(VISIBLE);
            findViewById(R.id.viewer_online_actions).setVisibility(VISIBLE);
            if (nymViewerLayout == null) {
                findViewById(R.id.advanced).setVisibility(VISIBLE);
                findViewById(R.id.viewer_network_details_toggle).setVisibility(VISIBLE);
            }
        }
        if (isImport) {
            syncDetailsSheet();
            return;
        }
        final var snapshot = torController.snapshot();
        final var active = renderer;
        final boolean lease = currentRenderer(active) && nativeFormsReady && active.lease != null
                && active.lease.isCurrent() && nativeFormsProxy.isRouteReady(active.view, active.lease);
        boolean verifiedTransport = !isTorEnabled;
        if (isTorEnabled) {
            try { verifiedTransport = torController.requireReadyRoute().isCurrent(); }
            catch (IOException unavailable) { /* Read only: no freshness recovery or request. */ }
        }
        final boolean matchingLease = lease && active.lease.identity().policy() == (isTorEnabled
                ? NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION : NativeRouteIdentity.Policy.DIRECT_HTTP)
                && (!isTorEnabled || (active.transport != null && active.transport.isCurrent()
                && active.lease.identity().equals(NativeRouteIdentity.tor(active.transport.generation, active.transport.endpoint))));
        final var availability = nativeFormsProxy.availability();
        final boolean staleLease = currentRenderer(active) && active.lease != null
                && (!active.lease.isCurrent() || !nativeFormsProxy.isRouteReady(active.view, active.lease)
                    || (isTorEnabled && (active.transport == null || !active.transport.isCurrent())));
        final boolean routeFailed = (isTorEnabled && snapshot.state == TorController.State.STARTING
                ? displayedRouteFailure != null : nativeFormsFailure != 0) || !entryAdmitted || staleLease;
        final var stage = isNymViewer() ? nymNetworkStage() : isI2pViewer() ? i2pNetworkStage() : ViewerNetworkDisplay.stage(isTorEnabled, snapshot.state, matchingLease, verifiedTransport,
                routeFailed, availability);
        // The Direct label can appear during admission, so it alone cannot hide a connection explanation.
        networkStage = stage == ViewerNetworkDisplay.Stage.DIRECT && !matchingLease ? null : stage;
        displayedRouteStage = stage;
        syncDetailsSheet();
        // Read-only restatement of the same observations for the Route checks list (Tor viewers only).
        checklistEngine = isTorEnabled && !isI2pViewer() ? snapshot.state : null;
        checklistTransport = verifiedTransport; checklistMatching = matchingLease; checklistFailed = routeFailed;
        redrawChecklist();
        final int summary = stage == ViewerNetworkDisplay.Stage.DIRECT ? R.string.viewer_route_direct
                : stage == ViewerNetworkDisplay.Stage.CONNECTING ? R.string.viewer_tor_connecting
                : stage == ViewerNetworkDisplay.Stage.PREPARING ? R.string.viewer_tor_preparing
                : stage == ViewerNetworkDisplay.Stage.READY ? R.string.viewer_tor_ready
                : stage == ViewerNetworkDisplay.Stage.RETIRING ? R.string.viewer_tor_retiring
                : isTorEnabled ? R.string.viewer_tor_blocked : R.string.viewer_direct_blocked;
        if (isTorEnabled && torWaitGeneration != snapshot.generation) {
            torWaitGeneration = snapshot.generation;
            connectionWaitStarted = -1;
            torWaitCancelled = false;
        }
        final int nymStatus = isNymViewer() ? nymStatusText() : 0;
        // Only the pre-Start shell uses this message. WORKER_READY awaiting
        // its lease uses nym_preparing and keeps the same progress panel.
        nymViewerPending = nymStatus == R.string.nym_preparing_viewer;
        String routeText = isNymViewer() ? getString(nymStatus) : isI2pViewer() ? i2pStatusText() : getString(summary);
        if (!isNymViewer() && !isI2pViewer() && stage == ViewerNetworkDisplay.Stage.BLOCKED) {
            final int reason = staleLease && snapshot.state != TorController.State.FAILED
                    && availability != NativeFormProxyCoordinator.Availability.QUARANTINED
                    && availability != NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED
                    ? R.string.viewer_route_stale : displayedBlockingReason(snapshot, availability);
            routeText += "\n" + getString(reason);
        }
        ViewerPresentation.showStatus(findViewById(R.id.main), isZorro(this), routeText, stage,
                scriptsStatusText(), effectiveJavaScriptEnabled);
        final int vpn = vpnResult == VpnObservation.Result.VPN_REPORTED ? R.string.viewer_vpn_reported
                : vpnResult == VpnObservation.Result.NO_VPN_REPORTED ? R.string.viewer_vpn_none
                : vpnResult == VpnObservation.Result.NO_DEFAULT_NETWORK ? R.string.viewer_vpn_no_default : R.string.viewer_vpn_unknown;
        if (nymViewerLayout != null) nymViewerLayout.showConnection(stage == ViewerNetworkDisplay.Stage.READY
                ? getString(R.string.nym_route_name) : ViewerPresentation.plain(routeText), nymResolverSummary(), nymResolutionDetails(), vpnResult);
        setNetworkText(R.id.viewer_vpn_compact, getString(vpn));
        findViewById(R.id.viewer_vpn_details).setAccessibilityLiveRegion(privateViewer()
                && findViewById(R.id.viewer_network_details).getVisibility() == VISIBLE
                ? View.ACCESSIBILITY_LIVE_REGION_POLITE : View.ACCESSIBILITY_LIVE_REGION_NONE);
        setNetworkText(R.id.viewer_vpn_details, getString(vpn));
        if (networkDetails != null) networkDetails.showConnection(routeText, vpnResult);
        // The themed Page blocked card already presents a Direct connection conflict.
        if (torFormsRecovery() || (viewerRoute() == ViewerRoute.DIRECT && entryAdmitted
                && nativeFormsFailure == R.string.viewer_route_conflict && !torRouteReady())) {
            ViewerPresentation.setVisible(findViewById(R.id.viewer_route_reason), false);
        }
        final var statusStrip = PrivateViewerStatusStrip.find(findViewById(R.id.main));
        if (!privateViewer() && statusStrip != null)
            statusStrip.showDirectChecks(getString(vpn));
        findViewById(R.id.viewer_direct_checks).setVisibility(!privateViewer() && statusStrip == null ? VISIBLE : GONE);
        setNetworkText(R.id.viewer_route_details, isNymViewer() ? nymDetailsText()
                : isI2pViewer() ? i2pDetailsText() : getString(isTorEnabled ? R.string.viewer_tor_details : R.string.viewer_direct_details));
        updatePageDisplay();
    }

    private int displayedBlockingReason(TorController.Snapshot snapshot, NativeFormProxyCoordinator.Availability availability) {
        if (!entryAdmitted) return ViewerDestination.classifyUrl(url).kind() == ViewerDestination.Kind.UNSUPPORTED_I2P
                ? R.string.destination_i2p_unsupported : R.string.destination_invalid;
        if (isTorEnabled && snapshot.state == TorController.State.FAILED)
            return snapshot.failure == TorController.Failure.RESTART_REQUIRED ? R.string.tor_restart_required
                    : snapshot.failure == TorController.Failure.TIMEOUT ? R.string.tor_timeout : R.string.tor_unavailable;
        if (availability == NativeFormProxyCoordinator.Availability.QUARANTINED) return R.string.viewer_route_quarantined;
        if (availability == NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED) return R.string.viewer_route_retirement_blocked;
        if (displayedRouteProblem != 0) return displayedRouteProblem;
        if (displayedRouteFailure == NativeFormProxyCoordinator.Failure.RETIREMENT_BLOCKED) return R.string.viewer_route_retirement_blocked;
        if (displayedRouteFailure == NativeFormProxyCoordinator.Failure.STALE) return R.string.viewer_route_stale;
        if (displayedRouteFailure == NativeFormProxyCoordinator.Failure.CONFIG) return R.string.viewer_route_configuration_failed;
        if (displayedRouteFailure == NativeFormProxyCoordinator.Failure.BROKER_START) return R.string.viewer_route_broker_failed;
        return routeBlockedMessage(snapshot);
    }

    private TorController.State checklistEngine;
    private boolean checklistTransport, checklistMatching, checklistFailed;

    /** Presentation only: re-states the observations updateNetworkDisplay already read. */
    private void redrawChecklist() {
        final View root = findViewById(R.id.main);
        if (root == null) return;
        final var rows = checklistEngine == null ? null
                : ViewerChecklist.tor(checklistEngine, checklistTransport, checklistMatching, checklistFailed,
                        displayedPage == null ? null : displayedPage.outcome());
        ViewerPresentation.showChecklist(root, R.id.viewer_checklist, rows);
        if (networkDetails != null) ViewerPresentation.showChecklist(root, R.id.viewer_details_route_checks, rows);
    }

    private void setNetworkText(int id, String text) {
        final TextView view = findViewById(id);
        // Polite live regions announce only an actual changed summary, without moving focus.
        if (!text.contentEquals(view.getText())) view.setText(text);
        if (id == R.id.viewer_vpn_compact) ViewerPresentation.hangingIndent(view);
    }

    private void updatePageDisplay() {
        if (isImport || displayedPage == null) return;
        final var state = displayedPage.outcome();
        final int reason = displayedPage.failureMessage();
        final boolean lookup = viewerRoute() == ViewerRoute.DIRECT && displayedPage.localErrorDocument()
                && (reason == R.string.web_dns_offline || reason == R.string.web_dns_lookup_failed);
        // Keep specific proxy warnings, and restore DNS correction on a later connected
        // failure even if DirectDnsVisit already reported a generic failure on this visit.
        if (lookupNotice == R.string.web_dns_offline && (!lookup || reason != lookupNotice)) {
            if (lookup && reason == R.string.web_dns_lookup_failed) clearLookupFailureUi();
            else clearLookupFailure();
        }
        if (lookup && (lookupNotice == 0 || lookupNotice == R.string.web_dns_lookup_failed)) showLookupFailure(reason);
        String text = getString(state == ViewerPageState.Outcome.NOT_LOADED ? R.string.viewer_page_not_loaded
                : state == ViewerPageState.Outcome.LOADING ? R.string.viewer_page_loading
                : state == ViewerPageState.Outcome.LOADED ? R.string.viewer_page_loaded : R.string.viewer_page_failed);
        if (state == ViewerPageState.Outcome.FAILED) {
            if (!lookup && reason != 0) text += "\n" + getString(reason);
            if (displayedPage.httpStatus() != 0) text += "\n" + getString(R.string.viewer_page_http_error, displayedPage.httpStatus());
        }
        if (state == ViewerPageState.Outcome.NOT_LOADED && displayedPage.cancelled())
            text += "\n" + getString(R.string.viewer_page_stopped);
        ViewerPresentation.showPage(findViewById(R.id.main), isZorro(this), text, state);
        if (viewerRoute() == ViewerRoute.TOR && actionReload != null)
            ViewerPresentation.torDockReload(actionReload,
                    state == ViewerPageState.Outcome.LOADING || displayedPage.cancelled());
        redrawChecklist();
        if (isI2pViewer()) {
            updateBodyInspectionNotice();
            onI2pPageDisplay(state != ViewerPageState.Outcome.NOT_LOADED);
        }
        if (hasLoadedDirectPage()) {
            if (compactDebugger != null) compactDebugger.keepPageControls();
            findViewById(R.id.tor_connection_panel).setVisibility(GONE);
            findViewById(R.id.tor_load_page).setVisibility(GONE);
        }
        if (isTorEnabled && !isI2pViewer() && !isNymViewer() && entryAdmitted && torRouteReady()) {
            final View load = findViewById(R.id.tor_load_page);
            if (hasLoadedHttpPage() || state == ViewerPageState.Outcome.LOADING) load.setVisibility(GONE);
            else if (state == ViewerPageState.Outcome.FAILED && !explicitRouteWait && routeRecovery == null) {
                findViewById(R.id.tor_connection_panel).setVisibility(VISIBLE);
                load.setVisibility(VISIBLE);
                load.setEnabled(resumed);
            }
        }
        // The wait indicator may disappear before the error document finishes. Recheck
        // both observations on finish, response and resume, always on the same renderer.
        if (usesPageWait() && resumed && afterTorBlank == null && currentRenderer(renderer)
                && renderer.page == displayedPage && renderer.view.getVisibility() != VISIBLE
                && displayedPage.hasFinishedDocument()) {
            renderer.view.setVisibility(VISIBLE);
            if (isTorEnabled) findViewById(R.id.tor_javascript_panel).setVisibility(VISIBLE);
        }
        syncScene();
        final boolean loading = state == ViewerPageState.Outcome.LOADING;

        final boolean showCancel = isNymViewer() ? viewerProviderAvailable() && loading
                : isI2pViewer() ? loading
                : loading || explicitRouteWait || initialNavigationPending || routeRecovery != null;
        findViewById(R.id.viewer_cancel_loading).setVisibility(showCancel ? VISIBLE : GONE);
        if (usesPageWait()) syncPageWait();
    }

    protected final boolean viewerPageLoading() {
        return displayedPage != null && displayedPage.outcome() == ViewerPageState.Outcome.LOADING;
    }

    private boolean usesPageWait() {
        return !isImport && privateViewer();
    }

    /** Keep one reachable action outside the folding notices. Never grant a load from a timer. */
    private void syncPageWait() { syncPageWait(false); }

    private void syncPageWait(boolean tick) {
        if (loadingView == null || !usesPageWait() || showingTerminalProviderFailure()) return;
        loadingView.removeCallbacks(refreshPageWait);
        final var page = displayedPage;
        final boolean loading = page.outcome() == ViewerPageState.Outcome.LOADING;
        final boolean ready = resumed && currentRenderer(renderer) && renderer.page == page
                && displayedRouteStage == ViewerNetworkDisplay.Stage.READY && (tick || torRouteReady());
        final boolean active = loading && ready;
        final boolean held = debugger.pendingCount() != 0 || torJavaScriptDialog != null
                || nativeFormsDialog != null || nativeScriptDialog != null;
        final boolean waiting = active && !held;
        final long now = SystemClock.uptimeMillis();
        final long pageElapsed = tick && waiting ? page.observedWait(now) : page.elapsedWait(now, waiting);
        final boolean connecting = resumed && !held && !nymViewerPending && !torWaitCancelled
                && (displayedRouteStage == ViewerNetworkDisplay.Stage.CONNECTING
                || displayedRouteStage == ViewerNetworkDisplay.Stage.PREPARING);
        if (!connecting) connectionWaitStarted = -1;
        else if (connectionWaitStarted == -1) connectionWaitStarted = now;
        final long elapsed = connecting ? now - connectionWaitStarted : pageElapsed;
        final LinearLayout row = findViewById(R.id.viewer_slow_load);
        final TextView note = findViewById(R.id.viewer_slow_load_note);
        final Button cancel = findViewById(R.id.viewer_cancel_loading);
        if (cancel.getParent() != row) {
            ((ViewGroup) cancel.getParent()).removeView(cancel);
            row.addView(cancel);
        }
        final String label = getString(loading ? R.string.viewer_stop_loading : R.string.i2p_visit_cancel);
        if (!label.contentEquals(cancel.getText())) cancel.setText(label);
        row.setVisibility(elapsed >= 0 || cancel.getVisibility() == VISIBLE && resumed ? VISIBLE : GONE);
        final String host = pageElapsed < 0 ? "" : page.displayHost();
        note.setVisibility(host.isEmpty() ? GONE : VISIBLE);
        if (!host.contentEquals(note.getText())) note.setText(host);
        // Never cover an already visible document while following a link.
        final boolean blank = webView == null || webView.getVisibility() != VISIBLE;
        final int step = elapsed < 0 || !blank ? 0 : switch (viewerRoute()) {
            case TOR -> waiting ? R.string.wait_tor_page : ViewerWait.torStep(checklistEngine, checklistTransport);
            case I2P -> waiting ? R.string.wait_i2p_page : i2pWaitStep;
            case NYM -> waiting ? R.string.wait_nym_page : displayedRouteStage == ViewerNetworkDisplay.Stage.PREPARING
                    ? R.string.wait_nym_viewer : R.string.nym_starting;
            case DIRECT -> 0;
        };
        ViewerWait.steps(findViewById(R.id.main), step);
        if (!blank || page.outcome() == ViewerPageState.Outcome.FAILED || page.cancelled())
            viewerRevealed = true;
        final long remaining = connecting ? visitOpenRemainingMs() : Long.MAX_VALUE;
        if (step != 0 && entryAdmitted && !viewerRevealed && !showDebug && !i2pSessionWarning
                && !isFinishing() && !isDestroyed() && !torFormsRecovery()
                && findViewById(R.id.redirect_cookie_notice).getVisibility() != VISIBLE
                && findViewById(R.id.request_body_failure_notice).getVisibility() != VISIBLE) {
            final boolean expired = !waiting && isI2pViewer() && remaining <= 0;
            final boolean automatic = !waiting && !expired && pendingVisitOpen() && !needsTorJavaScriptChoice();
            // The card already names the route and page state. Preserve the
            // more specific worker observations behind its coarse stages.
            String details = isI2pViewer() ? i2pWaitDetails : "";
            if (isI2pViewer() && !waiting && step != R.string.i2p_check_local
                    && step != R.string.wait_i2p_check && step != R.string.wait_i2p_client)
                details = getString(step) + (details.isEmpty() ? "" : "\n" + details);
            showVisitProgress(ViewerWait.stage(step, waiting), elapsed, automatic, expired, details);
        } else hideVisitProgress();
        if (elapsed >= 0) {
            ViewerWait.show(findViewById(R.id.main), waiting, elapsed,
                    connecting && isI2pViewer() && i2pWaitStep == R.string.i2p_check_local);
            final long nextSecond = 1000 - elapsed % 1000;
            loadingView.postDelayed(refreshPageWait, remaining > 0 ? Math.min(nextSecond, remaining) : nextSecond);
        } else {
            findViewById(R.id.viewer_wait_line).setVisibility(GONE);
            loadingView.setVisibility(GONE);
        }
    }

    /** The screen is a sibling of the viewer, never a new renderer, route owner or dialog. */
    private void showVisitProgress(VisitProgressPanel.Stage stage, long elapsed, boolean automatic,
                                   boolean expired, CharSequence details) {
        if (visitProgress == null) {
            final var link = isNymViewer() ? NymDestinationPolicy.credentialLink(url) : null;
            final String route = isI2pViewer() ? "I2P" : isNymViewer() ? "Nym" : "Tor";
            final long serial = ++progressSerial;
            final var panel = new VisitProgressPanel(this, route, link == null ? url : link.clean(), () -> {
                if (serial == progressSerial) cancelVisitProgress();
            });
            if (isNymViewer()) panel.setNymWarning(nymResolverHost());
            panel.setTools(() -> {
                if (visitProgress != panel) return;
                viewerRevealed = true;
                hideVisitProgress();
            });
            visitProgress = panel;
            final View root = findViewById(R.id.main);
            root.setVisibility(View.INVISIBLE);
            ViewCompat.setOnApplyWindowInsetsListener(panel, (v, insets) -> {
                final var bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                        | WindowInsetsCompat.Type.displayCutout());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
            addContentView(panel, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            ViewCompat.requestApplyInsets(panel);
        }
        if (progressStage != stage || automatic != progressAutomatic || expired != progressExpired
                || !android.text.TextUtils.equals(progressDetails, details)) {
            progressStage = stage;
            progressAutomatic = automatic;
            progressExpired = expired;
            progressDetails = details;
            visitProgress.render(stage, elapsed, automatic, expired, details);
        } else visitProgress.setElapsed(elapsed);
        if (!isI2pViewer() && !isNymViewer()) visitProgress.setTorChoicePending(needsTorJavaScriptChoice());
    }

    private void hideVisitProgress() {
        if (visitProgress == null) return;
        final var panel = visitProgress;
        visitProgress = null;
        progressStage = null;
        if (panel.getParent() instanceof ViewGroup parent) parent.removeView(panel);
        findViewById(R.id.main).setVisibility(VISIBLE);
    }

    private void cancelVisitProgress() {
        if (visitProgress == null || !resumed || isFinishing() || isDestroyed()) return;
        final boolean page = progressStage == VisitProgressPanel.Stage.PAGE;
        viewerRevealed = true;
        hideVisitProgress();
        if (!page) cancelVisitPreparation();
        else if (viewerPageLoading()) cancelViewerLoad();
    }

    private void cancelViewerLoad() {
        if (isImport) return;
        if (isTorEnabled && !viewerPageLoading()) torWaitCancelled = true;
        invalidateArchiveCapture();
        initialNavigationPending = false; explicitRouteWait = false; afterTorBlank = null;
        cancelRouteRecovery();
        needsExplicitLoad = entryAdmitted;
        synchronized (navigationAdmission) {
            if (currentRenderer(renderer)) {
                retireCaptures(); redirectHandoffs.invalidate(); requestScope.replaceWork(); redirectCookieNotices.cancelNavigation();
            }
        }
        wakeRequestWaiters();
        if (webView != null) webView.stopLoading();
        if (displayedPage != null) {
            if (usesPageWait() && displayedPage.outcome() == ViewerPageState.Outcome.LOADING) displayedPage.cancel();
            else displayedPage.reset();
        }
        loadingView.setVisibility(GONE); updateTorPanel();
    }

    /** Explicit recovery only prepares an empty owner; Load is a separate fresh GET. */
    private void retryRouteExplicitly() {
        if (isI2pViewer() || isNymViewer()) return; // Private workers have their own explicit Start.
        if (!viewerProviderAvailable() || !resumed || isImport || !entryAdmitted || !isSafeContext(context)
                || routeRecovery != null) return;
        torWaitCancelled = false;
        initialNavigationPending = false; needsExplicitLoad = true;
        explicitRouteWait = false; afterTorBlank = null; routeAttemptAllowed = false;
        if (!retireRenderer(renderer)) {
            nativeFormsFailure = R.string.native_forms_connection_unavailable;
            updateTorPanel(); return;
        }
        if (isTorEnabled && torController.snapshot().state != TorController.State.READY) torController.retry();
        final var recovery = beginRouteRecovery(false);
        continueRouteRecovery(recovery);
        updateTorPanel();
    }

    private RouteRecovery beginRouteRecovery(boolean directRetirement) {
        final var recovery = new RouteRecovery(directRetirement);
        routeRecovery = recovery; nativeFormsFailure = 0; displayedRouteFailure = null; displayedRouteProblem = 0;
        recovery.observation = nativeFormsProxy.observeAvailability(() -> continueRouteRecovery(recovery));
        recovery.timeout = () -> failRouteRecovery(recovery);
        nativeFormsHandler.postDelayed(recovery.timeout, 10_000);
        return recovery;
    }

    private void continueRouteRecovery(RouteRecovery recovery) {
        if (routeRecovery != recovery || !resumed || isImport || !entryAdmitted || !isSafeContext(context)) return;
        if (SystemClock.elapsedRealtime() >= recovery.deadline) { failRouteRecovery(recovery); return; }
        final var availability = nativeFormsProxy.availability();
        if (availability == NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED
                && !recovery.checkedRetirement
                && (!recovery.directRetirement || nativeFormsProxy.retiringDirectRoute())) {
            // Retry may arrive while the first stop receipt is still pending. Recheck that
            // same owner once, when a check can actually run, before failing recovery.
            recovery.checkedRetirement = true;
            nativeFormsProxy.retryRetirement();
            return;
        }
        if (availability == NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED
                || availability == NativeFormProxyCoordinator.Availability.QUARANTINED
                || availability == NativeFormProxyCoordinator.Availability.FAILED) {
            failRouteRecovery(recovery); return;
        }
        if (availability != NativeFormProxyCoordinator.Availability.IDLE
                && availability != NativeFormProxyCoordinator.Availability.READY) return;
        cancelRouteRecovery();
        routeAttemptAllowed = true;
        if (!ensureRenderer()) { nativeFormsFailure = R.string.native_forms_connection_unavailable; updateTorPanel(); return; }
        configureViewer(); updateTorPanel();
    }

    private void failRouteRecovery(RouteRecovery recovery) {
        if (routeRecovery != recovery) return;
        cancelRouteRecovery(); routeAttemptAllowed = false;
        if (recovery.directRetirement) {
            cancelPendingTorNavigation();
            retireRenderer(renderer);
        }
        nativeFormsFailure = R.string.native_forms_connection_unavailable;
        displayedRouteProblem = R.string.viewer_route_recovery_failed;
        updateTorPanel();
    }

    private void cancelRouteRecovery() {
        final var recovery = routeRecovery; routeRecovery = null;
        if (recovery == null) return;
        if (recovery.timeout != null) nativeFormsHandler.removeCallbacks(recovery.timeout);
        if (recovery.observation != null) recovery.observation.close();
    }

    /** True when the Tor route is not merely preparing: only an explicit Retry (or resume) tries again. */
    private boolean routeFailed(final TorController.Snapshot snapshot) {
        if (!isTorEnabled) return nativeFormsFailure != 0;
        if (snapshot.state == TorController.State.STARTING) return false;
        return snapshot.state != TorController.State.READY || nativeFormsFailure != 0;
    }

    /** Explains why a Tor viewer's network loads are blocked; archive viewers keep showing the archive. */
    private int routeBlockedMessage(final TorController.Snapshot snapshot) {
        if (nativeFormsFailure == R.string.viewer_route_conflict) return R.string.viewer_route_conflict;
        if (!isTorEnabled && requiresFixedNativeRoute()) {
            return nativeFormsFailure == R.string.native_forms_unsupported ? R.string.archive_direct_unsupported
                    : nativeFormsFailure == R.string.native_forms_busy ? R.string.tor_route_busy
                    : nativeFormsFailure != 0 ? R.string.archive_direct_failed : R.string.archive_direct_preparing;
        }
        if (isImport) {
            if (snapshot.state == TorController.State.FAILED
                    && snapshot.failure == TorController.Failure.RESTART_REQUIRED) return R.string.tor_archive_links_restart;
            if (!routeFailed(snapshot)) return R.string.tor_archive_links_preparing;
            return nativeFormsFailure == R.string.native_forms_unsupported ? R.string.tor_archive_links_unsupported
                    : nativeFormsFailure == R.string.native_forms_busy ? R.string.tor_archive_links_busy
                    : R.string.tor_archive_links_failed;
        }
        return nativeFormsFailure == R.string.native_forms_unsupported ? R.string.tor_route_unsupported
                : nativeFormsFailure == R.string.native_forms_busy ? R.string.tor_route_busy
                : routeFailed(snapshot) ? R.string.tor_route_failed : R.string.tor_route_preparing;
    }

    private RequestInspectorWebViewClient getTorWebViewClient(final WebView webView, final boolean withTor) {
        if (webViewClient == null) {
            final Renderer owner = renderer;
            final var requestMatcher = owner.matcher;
            final var requestScope = owner.scope;
            final var redirectHandoffs = owner.handoffs;
            final var redirectCookieNotices = owner.cookies;
            webViewClient = new RequestInspectorWebViewClient(webView, requestMatcher,
                    new RequestInspectorOptions(InspectorRequestCompat.SCRIPT)) {

                @Override
                public void onSafeBrowsingHit(final WebView view, final WebResourceRequest request, final int threatType, final SafeBrowsingResponse callback) {
                    if (!currentRenderer(owner)) return;
                    super.onSafeBrowsingHit(view, request, threatType, callback);
                }

                @Override
                public boolean shouldOverrideUrlLoading(final WebView view, final WebResourceRequest request) {
                    if (!currentRenderer(owner)) return true;
                    if (isImport) {
                        // Native rows own online intent. Forms, refresh and links in the document
                        // cannot replace it; same-document fragment handling may stay inside WebView.
                        Toast.makeText(context, R.string.archive_use_links, Toast.LENGTH_SHORT).show();
                        return true;
                    }
                    if (!permitsViewerDestination(request.getUrl().toString())) {
                        Toast.makeText(context, R.string.destination_invalid, Toast.LENGTH_LONG).show(); return true;
                    }
                    if (!request.isForMainFrame()) return false;
                    // Internal/ambiguous loads must reach the interception gate unchanged.
                    // Browser callbacks cannot grant authority to fetch a reserved target.
                    if (hasRedirectMarker(request.getRequestHeaders())) return false;
                    if (redirectHandoffs.requiresFetchToken(request.getUrl().toString())) {
                        synchronized (navigationAdmission) {
                            if (currentRenderer(owner)) {
                                final var token = owner.cookies.requestStarted(request.getUrl().toString(), false, false);
                                if (owner.cookies.isCurrent(token)) owner.page.observeRefusalNavigation(
                                        token, view.getUrl(), request.getUrl().toString());
                            }
                        }
                        return false;
                    }
                    final String scheme = request.getUrl().getScheme();
                    if ((isTorEnabled || requiresFixedNativeRoute()) && !torRouteReady()
                            && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
                        // P-028: e.g. a link from an imported archive must wait for the Tor route.
                        Toast.makeText(context, routeBlockedMessage(torController.snapshot()), Toast.LENGTH_LONG).show();
                        return true;
                    }
                    url = request.getUrl().toString();
                    urlView.setText(url);
                    prepareCookieNavigation(url, request.isRedirect());
                    addAddress.setVisibility(VISIBLE);
                    return false;
                }

                @Nullable
                @Override
                public WebResourceResponse shouldInterceptRequest(@NonNull final WebView view, @NonNull final WebViewRequest request) {
                    if (!currentRenderer(owner)) return failedRequest();
                    if (isImport) {
                        // This precedes retained responses, debugger admission and the HTTP adapter.
                        // Only the owned initial main file reaches the platform file/archive loader.
                        final String path = archivePath;
                        if (request.isForMainFrame()) {
                            if ("GET".equals(request.getMethod()) && request.getUrl().equals(path)) return null;
                            if ("POST".equals(request.getMethod())) {
                                childHandler.post(() -> showBlockedArchiveForm(owner, path));
                            }
                        }
                        return failedRequest(R.string.archive_use_links);
                    }
                    final boolean normalDestination = permitsViewerDestination(request.getUrl());
                    if (!normalDestination && !isNymViewer()) return failedRequest(R.string.destination_invalid);
                    final var handoff = redirectHandoffs.claim(request.getHeaders(), request.getUrl(),
                            request.isForMainFrame(), request.getMethod(), SystemClock.uptimeMillis(),
                            isNymViewer() && !request.isRedirect());
                    if (handoff.outcome == RedirectHandoffRegistry.Outcome.REJECT) {
                        recordReservedRedirectRefusal(owner, request, handoff);
                        return failedRequest(R.string.web_redirect_unsupported);
                    }
                    final var initialLink = handoff.initialLink;
                    final String admittedUrl = initialLink == null ? request.getUrl() : initialLink.original();
                    if ((initialLink == null && !normalDestination)
                            || (initialLink != null && !permitsViewerDestination(admittedUrl, initialLink))) {
                        if (handoff.payload != null) handoff.payload.work.finish();
                        return failedRequest(R.string.destination_invalid);
                    }
                    if (handoff.outcome == RedirectHandoffRegistry.Outcome.RETAINED)
                        return deliverRetainedRedirect(handoff.payload);
                    // FETCH is a one-use explicit app authorization. Its marker is stripped
                    // by printRequestAndCreateCall before any inspection or network request.
                    final boolean local = request.getUrl().startsWith("context://")
                            || request.getUrl().startsWith("file://");
                    final RedirectCookieNoticeState.Token cookieNoticeToken;
                    final ViewerRequestScope.Handle work;
                    // POST navigations skip shouldOverrideUrlLoading. Pair page attribution
                    // and scope replacement so concurrent callbacks cannot invert ownership.
                    synchronized (navigationAdmission) {
                        if (handoff.outcome == RedirectHandoffRegistry.Outcome.FETCH
                                && !redirectHandoffs.isCurrent(handoff))
                            return failedRequest(R.string.web_redirect_unsupported);
                        // The confirmed first load was prepared with its original URL, even
                        // if WebView reports the same address without the user information.
                        cookieNoticeToken = redirectCookieNotices.requestStarted(
                                admittedUrl, request.isForMainFrame(), request.isRedirect());
                        if (!local && request.isForMainFrame()
                                && redirectCookieNotices.isCurrent(cookieNoticeToken)) retireCaptures(owner);
                        work = local ? null : request.isForMainFrame()
                                ? (redirectCookieNotices.isCurrent(cookieNoticeToken)
                                    ? requestScope.beginNavigation() : null)
                                : requestScope.beginRequest();
                        if (isI2pViewer() && work != null) work.recordDebuggerAdmission(debugger.admit(work));
                        if (!local && request.isForMainFrame() && work != null
                                && redirectCookieNotices.isCurrent(cookieNoticeToken))
                            owner.page.request(cookieNoticeToken, request.getUrl(), request.getMethod());
                    }
                    if (request.isForMainFrame()) {
                        WebActivity.this.runOnUiThread(() -> {
                            if (currentRenderer(owner) && isSafeContext(context) && redirectCookieNotices.isCurrent(cookieNoticeToken)) {
                                // Native form POSTs skip shouldOverrideUrlLoading too.
                                if (!local) {
                                    url = request.getUrl();
                                    urlView.setText(url);
                                    addAddress.setVisibility(VISIBLE);
                                }
                                if (!RedirectCookieNoticeState.samePage(displayedCookieNotice, cookieNoticeToken)) {
                                    hideCookieNotice();
                                }
                                updatePageDisplay();
                            }
                        });
                    }
                    if (local) {
                        // Preserve platform handling without the inspector's full-request log.
                        return null;
                    }

                    if (requiresFixedNativeRoute() && !nativeFormsReady) {
                        recordMainPageFailure(owner, request, cookieNoticeToken, work, R.string.native_forms_connection_unavailable);
                        if (work != null) work.finish();
                        return failedRequest(R.string.native_forms_connection_unavailable);
                    }
                    if (work == null) return failedRequest();
                    if (request.isForMainFrame()) wakeRequestWaiters();
                    if (handoff.outcome == RedirectHandoffRegistry.Outcome.FETCH
                            && !redirectHandoffs.isCurrent(handoff)) {
                        work.finish();
                        return failedRequest(R.string.web_redirect_unsupported);
                    }
                    // BEGIN selected admitted-counter observation
                    final var admittedObserver = admittedRequestObserverForTests;
                    final var admittedObservation = admittedObserver == null ? null : new AdmittedRequestObservation(
                            request.getMethod(), request.getUrl(), request.isForMainFrame());
                    requestUi(work, () -> {
                        ++requestCounter; printRequestCounter();
                        if (admittedObserver != null && admittedRequestObserverForTests == admittedObserver)
                            admittedObserver.accept(admittedObservation);
                    });
                    // END selected admitted-counter observation
                    final var method = request.getMethod();
                    final var address = request.getUrl();
                    final var outcomeObserver = adapterOutcomeObserverForTests;
                    final var observedLease = outcomeObserver == null ? null : owner.lease;
                    final var observedI2pRoute = outcomeObserver != null && isI2pViewer() ? i2pRendererRoute(view) : null;
                    int adapterStatus = 0;
                    var adapterFailure = AdapterOutcome.Failure.NONE;
                    boolean delivered = false;
                    boolean retained = false;
                    boolean nativeForwarded = false;
                    try {
                        checkRequestActive(work);
                        if (isI2pViewer() && work.debuggerAdmission().wasEligible()) {
                            final var route = i2pRendererRoute(owner.view);
                            if (route == null) throw new DebuggerFailure(R.string.i2p_debug_time_refused);
                            final var claim = route.reserveDebugger();
                            if (claim == null) throw new DebuggerFailure(R.string.i2p_debug_capacity);
                            if (!work.ownDebugger(claim) || !work.ownTiming(route.newRequestTiming()))
                                throw new IOException("Request retired");
                        }
                        if (AppRequestMatcher.hasCaptureFailure(request)) {
                            if (owner.nativeFormsSupported && !effectiveJavaScriptEnabled && nativeFormsConsent && !isImport
                                    && "POST".equals(method)) {
                                if (isI2pViewer()) work.nativeTiming();
                                final long generation = torController.snapshot().generation;
                                final var selectedClient = rendererRequestClient(owner, withTor);
                                requireNativeFormRoute(work);
                                requestStatus(work, getString(R.string.native_forms_preparing_request), WebConsoleItem.Phase.BEFORE_SEND);
                                final String proxy = nativeFormsEndpoint == null ? "-" : "SOCKS:" + nativeFormsEndpoint;
                                final var inspection = nymRequestDetails(request, proxy);
                                runOrDebug(work, method + " " + address, false, inspection);
                                requestUi(work, () -> {
                                    if (inspection != null) {
                                        nymViewerLayout.inspection.latest(inspection);
                                        return;
                                    }
                                    requestUrl.setText(address);
                                    requestType.setText(method);
                                    requestUserAgent.setText(request.getHeaders().getOrDefault("user-agent", "-"));
                                    requestProxy.setText(proxy);
                                    responseLayout.setVisibility(GONE);
                                });
                                runOrDebug(work, method + " " + address, false, inspection);
                                checkRequestTransport(work, withTor, generation, selectedClient);
                                requireNativeFormRoute(work);
                                requestStatus(work, getString(R.string.native_forms_sending), WebConsoleItem.Phase.BEFORE_SEND);
                                // Returning null continues Chromium's ORIGINAL POST; no
                                // guessed/reconstructed body or second call is created.
                                nativeForwarded = true;
                                delivered = true;
                                owner.page.forwarded(cookieNoticeToken);
                                return null;
                            }
                            requestUi(work, () -> showCaptureFailure(false));
                            recordMainPageFailure(owner, request, cookieNoticeToken, work, R.string.web_request_body_unavailable);
                            adapterFailure = AdapterOutcome.Failure.ADAPTER_REFUSED;
                            return failedRequest(R.string.web_request_body_unavailable);
                        }
                        final var requestGeneration = torController.snapshot().generation;
                        final var requestClient = rendererRequestClient(owner, withTor);
                        final String inspectionProxy = isNymViewer() ? debugProxy(requestClient.proxy()) : "-";
                        final var initialInspection = nymRequestDetails(request, inspectionProxy);
                        requestStatus(work, "Creating " + method + " request for " + address, WebConsoleItem.Phase.BEFORE_SEND);
                        runOrDebug(work, method + " " + address, false, initialInspection);
                        final var call = printRequestAndCreateCall(request, withTor, cookieNoticeToken, work, initialLink);
                        if (call == null || !work.registerCall(call)) throw new IOException("Request cancelled");
                        requestStatus(work, method + " request created for " + address, WebConsoleItem.Phase.BEFORE_SEND);
                        final var sentInspection = isNymViewer()
                                ? new DebugRequestDetails(call.request().method(), call.request().url().toString(),
                                    debugAgent(call.request().header("user-agent")), inspectionProxy, null)
                                : null;
                        runOrDebug(work, method + " " + address, false, sentInspection);
                        checkRequestTransport(work, withTor, requestGeneration, requestClient);
                        requestStatus(work, "Sending " + method + " request to " + address, WebConsoleItem.Phase.BEFORE_SEND);
                        final var response = call.execute();
                        if (!work.ownResponse(response)) throw new IOException("Request cancelled");
                        checkRequestTransport(work, withTor, requestGeneration, requestClient);
                        adapterStatus = response.code();
                        requestStatus(work, "Received response for " + method + " from " + address, WebConsoleItem.Phase.RESPONSE);
                        final var receivedInspection = sentInspection == null ? null : sentInspection.withResponse(response);
                        if (receivedInspection == null) printResponse(response, work);
                        else requestUi(work, () -> nymViewerLayout.inspection.latest(receivedInspection));
                        runOrDebug(work, method + " " + address, true, receivedInspection);
                        requestStatus(work, "Parsing response for " + method + " from " + address, WebConsoleItem.Phase.RESPONSE);
                        if (!WebResponseUtils.isSupportedStatus(response.code())) {
                            requestStatus(work, "Invalid HTTP code: " + response.code() + " dropping the response",
                                    WebConsoleItem.Phase.RESPONSE);
                            recordMainPageFailure(owner, request, cookieNoticeToken, work, R.string.web_request_error);
                            return failedRequest();
                        }
                        WebResponseUtils.requireDecodedBody(response);
                        final var contentType = WebResponseUtils.contentType(response.header("content-type"));
                        final var map = WebResponseUtils.responseHeaders(response.headers());
                        // Chromium adds the constructor MIME as Content-Type; adding it again
                        // exposes a duplicate field to scripts. Charset is supplied separately.
                        map.remove("Content-Type");

                        requestStatus(work, "Finished parsing response for " + method + " from " + address, WebConsoleItem.Phase.RESPONSE);
                        runOrDebug(work, method + " " + address, true, receivedInspection);
                        checkRequestTransport(work, withTor, requestGeneration, requestClient);
                        if (isI2pViewer() && work.debuggerAdmission().responseWasInspected()) {
                            work.onBodyFailure(() -> {
                                recordMainPageFailure(owner, request, cookieNoticeToken, work, R.string.i2p_debug_response_expired);
                                requestStatus(work, getString(R.string.i2p_debug_response_expired));
                            });
                        }
                        if (isNymViewer() && request.isForMainFrame()) {
                            work.onBodyFailure(() -> recordNymResponseFailure(owner, cookieNoticeToken));
                        }
                        if (hasRedirected(admittedUrl, response)) {
                            if (!request.isForMainFrame() || !"GET".equals(response.request().method())) {
                                recordMainPageFailure(owner, request, cookieNoticeToken, work, R.string.web_redirect_unsupported);
                                if (!request.isForMainFrame()) {
                                    requestStatus(work, method + " " + address + ": " + getString(R.string.web_redirect_unsupported));
                                }
                                return failedRequest(R.string.web_redirect_unsupported);
                            }
                            if (!redirectCookieNotices.isCurrent(cookieNoticeToken))
                                return failedRequest(R.string.web_redirect_unsupported);
                            final var saved = new RetainedRedirect(response, work, withTor,
                                    requestGeneration, requestClient, cookieNoticeToken);
                            final var ticket = redirectHandoffs.retain(response.request().url().toString(),
                                    saved, SystemClock.uptimeMillis());
                            if (ticket == null) return failedRequest(R.string.web_redirect_unsupported);
                            retained = true;
                            queueRedirectHandoff(view, ticket, saved);
                            // Keep the current document until the handoff. An empty 200 can commit
                            // the initiating URL to history and trigger a favicon request.
                            return new WebResourceResponse("text/plain", "UTF-8", 204, "No Content",
                                    Map.of("Cache-Control", "no-store"), new ByteArrayInputStream(new byte[0]));
                        }
                        final var result = new WebResourceResponse(contentType.mimeType, contentType.charset, response.code(),
                                WebResponseUtils.reasonPhrase(response.message()), map, work.transferBody());
                        if (request.isForMainFrame() && redirectCookieNotices.isCurrent(cookieNoticeToken) && work.isCurrent()) {
                            owner.page.response(cookieNoticeToken, response.code());
                            requestUi(work, () -> {
                                if (currentRenderer(owner) && redirectCookieNotices.isCurrent(cookieNoticeToken)) updatePageDisplay();
                            });
                        }
                        // BEGIN selected returned-main observation
                        final var returnedObserver = returnedMainResponseObserverForTests;
                        if (returnedObserver != null && request.isForMainFrame()) {
                            final var returnedObservation = new ReturnedMainResponseObservation(
                                    request.getMethod(), request.getUrl(), request.isForMainFrame(),
                                    result.getStatusCode(), result.getMimeType(), result.getEncoding());
                            requestUi(work, () -> {
                                if (returnedMainResponseObserverForTests == returnedObserver)
                                    returnedObserver.accept(returnedObservation);
                            });
                        }
                        // END selected returned-main observation
                        delivered = true;
                        requestStatus(work, "Response for " + method + " request from " + address + " was successfully finished.",
                                WebConsoleItem.Phase.RESPONSE);
                        return result;
                    } catch (DropException dropped) {
                        adapterFailure = AdapterOutcome.Failure.DROPPED;
                        recordMainPageFailure(owner, request, cookieNoticeToken, work, R.string.viewer_page_dropped);
                        requestStatus(work, method + " request for " + address + " was dropped!");
                    } catch (Exception error) {
                        if (outcomeObserver != null) adapterFailure = AdapterOutcome.classify(error);
                        // Snapshot the foreground observation here. Reconnection cannot rewrite
                        // this navigation's reason, and visit-wide broker notices have no page identity.
                        final var recovery = ViewerPageState.lookupRecovery(
                                !withTor && directVisit != null && directVisit.original(),
                                request.isForMainFrame(), error, vpnResult);
                        final int reason = switch (recovery) {
                            case CHECK_CONNECTION -> R.string.web_dns_offline;
                            case DNS_SETTINGS -> R.string.web_dns_lookup_failed;
                            case NONE -> error instanceof DebuggerFailure failure ? failure.reason
                                    : error instanceof javax.net.ssl.SSLException ? R.string.viewer_page_tls_error
                                    : R.string.web_request_error;
                        };
                        recordMainPageFailure(owner, request, cookieNoticeToken, work, reason);
                        requestStatus(work, method + " request for " + address + " failed: "
                                + (error instanceof DebuggerFailure ? getString(reason) : error.getMessage()));
                        if (!request.isForMainFrame() && (error instanceof DebuggerFailure
                                || error instanceof javax.net.ssl.SSLException)) {
                            requestUi(work, () -> Toast.makeText(context, reason, Toast.LENGTH_SHORT).show());
                        }
                    } catch (Error error) {
                        adapterFailure = AdapterOutcome.Failure.PROCESSING;
                        recordMainPageFailure(owner, request, cookieNoticeToken, work, R.string.web_request_error);
                        requestStatus(work, method + " request for " + address + " failed.");
                        Log.e("WebActivity", "Request processing failed");
                    } finally {
                        if (nativeForwarded || (!delivered && !retained)) work.finish();
                        if (isI2pViewer()) work.producerFinished();
                        if (outcomeObserver != null && adapterOutcomeObserverForTests == outcomeObserver
                                && currentRenderer(owner) && observedLease != null && owner.lease == observedLease
                                && observedLease.isCurrent() && work.isCurrent() && owner.cookies.isCurrent(cookieNoticeToken)
                                && (!isI2pViewer() || observedI2pRoute != null && observedI2pRoute.isCurrent()
                                    && observedI2pRoute == i2pRendererRoute(view))) {
                            final var failure = !delivered && !retained && adapterFailure == AdapterOutcome.Failure.NONE
                                    ? AdapterOutcome.Failure.ADAPTER_REFUSED : adapterFailure;
                            outcomeObserver.accept(new AdapterOutcome(AdapterOutcome.resource(request), adapterStatus, failure));
                        }
                        debugger.forget(isI2pViewer() ? work.debuggerAdmission() : work);
                        final boolean browserForwarded = nativeForwarded;
                        requestUi(work, () -> {
                            if (!browserForwarded) ++responseCounter;
                            updateCompletedRequestButtons();
                        });
                    }
                    return failedRequest();
                }

                @Override
                public void onPageStarted(final WebView view, final String url, final Bitmap favicon) {
                    if (!currentRenderer(owner)) return;
                    owner.page.navigationStarted();
                    archiveNavigationStarted(url);
                    // Notice identity is reserved before app loads and adopted at
                    // main-frame interception. This callback may arrive after the
                    // intercepted redirect: resetting here would allow duplicates.
                    if (currentRenderer(owner) && isSafeContext(context)) {
                        if (view.getSettings().getJavaScriptEnabled()) {
                            // Inspector 1.1.4 uses this argument only for its URL log and
                            // the platform no-op callback. Injection uses the actual view.
                            // Recheck this contract when upgrading the dependency.
                            super.onPageStarted(view, "[redacted]", favicon);
                        }
                        WebActivity.this.runOnUiThread(() -> {
                            if (currentRenderer(owner) && isSafeContext(context)) {
                                replaceConsoleLog(debugDropFeedback);

                                putDebugControls();
                                buttonMap.put(actionReload, debugger.pendingCount() > 0);
                                adjustButtonMap();
                                //initAdvancedData();
                                processStatus("Starting loading the webpage for " + url);
                            }
                        });
                    }
                }

                @Override
                public void onPageFinished(final WebView view, final String url) {
                    if (!currentRenderer(owner)) return;
                    if (currentRenderer(owner) && isSafeContext(context)) {
                        super.onPageFinished(view, url);
                        WebActivity.this.runOnUiThread(() -> {
                            if (currentRenderer(owner) && isSafeContext(context)) {
                                if (afterTorBlank != null && resumed && "about:blank".equals(url)) {
                                    final Runnable then = afterTorBlank;
                                    afterTorBlank = null;
                                    torDocumentScriptless = false;
                                    then.run();
                                    return;
                                }
                                if (!usesPageWait() && loadingView.getVisibility() != GONE) {
                                    loadingView.setVisibility(GONE);
                                    webView.setVisibility(VISIBLE);
                                    syncScene();
                                }
                                if (!isImport && !"about:blank".equals(url)) {
                                    owner.page.finished(url, view.getUrl(), !isNymViewer()); updatePageDisplay();
                                }
                                putDebugControls();
                                buttonMap.put(actionReload, true);
                                adjustButtonMap();
                                adjustButton(actionReload, true);
                            }
                        });
                        if (currentRenderer(owner)) processStatus("Loading of the webpage from " + url + " was finished!", null, true);
                        pageLoaded = true;
                    }
                }

                @Override
                public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                    if (!currentRenderer(owner)) return;
                    super.onReceivedError(view, request, error);
                    if (!isImport && request.isForMainFrame()) {
                        owner.page.providerFailure(request.getUrl().toString(),
                                error.getErrorCode() == ERROR_FAILED_SSL_HANDSHAKE ? R.string.viewer_page_tls_error : R.string.web_request_error, 0);
                        updatePageDisplay();
                    }
                }

                @Override
                public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
                    if (!currentRenderer(owner)) return;
                    super.onReceivedHttpError(view, request, response);
                    if (!isImport && request.isForMainFrame()) {
                        owner.page.providerFailure(request.getUrl().toString(), 0, response.getStatusCode());
                        updatePageDisplay();
                    }
                }

                @Override
                public void onReceivedSslError(WebView view, android.webkit.SslErrorHandler handler, android.net.http.SslError error) {
                    if (!currentRenderer(owner)) { handler.cancel(); return; }
                    super.onReceivedSslError(view, handler, error);
                    if (!isImport) { owner.page.providerFailure(error.getUrl(), R.string.viewer_page_tls_error, 0); updatePageDisplay(); }
                }

                @Override
                public void doUpdateVisitedHistory(final WebView view, final String url, final boolean isReload) {
                    if (!currentRenderer(owner)) return;
                    super.doUpdateVisitedHistory(view, url, isReload);
                    if (!isImport) {
                        archiveAddressObserved(url);
                        final String displayed = view.getUrl();
                        if (java.util.Objects.equals(displayed, url))
                            owner.page.visited(url, isReload);
                        else if (!isNymViewer() && !isReload)
                            owner.page.originalEntry(url, view.getOriginalUrl(), displayed);
                    }
                    // P-028: a document committed while scripts are off (choice, pause or a pending
                    // route) never ran the WebRTC removal; scripts may only start in a new document.
                    if (privateViewer() && !view.getSettings().getJavaScriptEnabled()) torDocumentScriptless = true;
                }

                @Override
                public boolean onRenderProcessGone(final WebView view, final RenderProcessGoneDetail detail) {
                    if (!currentRenderer(owner)) return true;
                    cancelArchiveChild(0); initialNavigationPending = false; needsExplicitLoad = !isImport;
                    if (!isImport) {
                        routeAttemptAllowed = false;
                        nativeFormsFailure = R.string.native_forms_connection_unavailable;
                        if (isNymViewer()) onNymRendererLost();
                    }
                    retireRenderer(owner);
                    if (isImport) archiveRecovery(R.string.archive_display_failed); else updateTorPanel();
                    return true;
                }
            };
        }
        return webViewClient;
    }

    private void updateCompletedRequestButtons() {
        if (pageLoaded && requestCounter == responseCounter) {
            putDebugControls();
            buttonMap.put(actionReload, true);
            adjustButtonMap();
            adjustButton(actionReload, true);
        }
    }

    private void wakeRequestWaiters() {
        debugger.wake();
    }

    private void checkRequestActive(final ViewerRequestScope.Handle work) throws IOException {
        if (!work.isCurrent() || !isSafeContext(context)) throw new IOException("Request cancelled");
    }

    private void checkRequestTransport(final ViewerRequestScope.Handle work, final boolean withTor,
                                       final long generation, final okhttp3.OkHttpClient client) throws IOException {
        checkRequestActive(work);
        final var owner = renderer;
        if (!currentRenderer(owner) || owner.lease == null || !owner.lease.isCurrent() || !nativeFormsReady)
            throw new IOException("Browser route retired");
        if (isNymViewer()) {
            if (rendererRequestClient(owner, false) != client) throw new IOException("Nym transport changed");
        } else if (isI2pViewer()) {
            final var route = i2pRendererRoute(owner.view);
            if (route == null || !route.isCurrent() || route.client() != client)
                throw new IOException("I2P transport changed");
        } else if (withTor) {
            final var transport = requireRendererTransport(owner);
            if (transport.client() != client || transport.generation != generation)
                throw new IOException("Tor transport changed");
        } else if (rendererRequestClient(owner, false) != client) {
            throw new IOException("Direct transport changed");
        }
    }

    private void requestUi(final ViewerRequestScope.Handle work, final Runnable update) {
        WebActivity.this.runOnUiThread(() -> {
            if (work.isCurrent() && isSafeContext(context)) update.run();
        });
    }

    private void requestStatus(final ViewerRequestScope.Handle work, final String message) {
        requestUi(work, () -> processStatus(message));
    }

    private void requestStatus(ViewerRequestScope.Handle work, String message, WebConsoleItem.Phase phase) {
        requestUi(work, () -> processStatus(message, isNymViewer() ? phase : null));
    }

    private void recordMainPageFailure(Renderer owner, WebViewRequest request,
                                       RedirectCookieNoticeState.Token token, ViewerRequestScope.Handle work, int message) {
        if (isImport || !request.isForMainFrame() || !currentRenderer(owner) || work == null
                || !work.isCurrent() || !owner.cookies.isCurrent(token)) return;
        owner.page.localFailure(token, message);
        requestUi(work, () -> {
            if (currentRenderer(owner) && owner.cookies.isCurrent(token)) updatePageDisplay();
        });
    }

    private void recordNymResponseFailure(Renderer owner, RedirectCookieNoticeState.Token token) {
        if (!currentRenderer(owner) || !owner.cookies.isCurrent(token)) return;
        owner.page.fail(token, R.string.web_request_error);
        // Stream cleanup retires the request before this UI update. The original
        // renderer and page token still need to match when the update runs.
        runOnUiThread(() -> {
            if (isSafeContext(context) && currentRenderer(owner) && owner.cookies.isCurrent(token))
                updatePageDisplay();
        });
    }

    private void recordReservedRedirectRefusal(Renderer owner, WebViewRequest request,
                                                RedirectHandoffRegistry.Decision<RetainedRedirect> decision) {
        // A rejected internal marker has lost its original page identity. Do not
        // assign its old failure to whichever same-address page is current now.
        if (isImport || !request.isForMainFrame() || hasRedirectMarker(request.getHeaders())) return;
        final RedirectCookieNoticeState.Token token;
        synchronized (navigationAdmission) {
            if (!currentRenderer(owner) || !redirectHandoffs.isCurrent(decision)) return;
            // Observe the existing page only; refusal grants neither a navigation nor work.
            token = owner.cookies.requestStarted(request.getUrl(), false, false);
            if (!owner.cookies.isCurrent(token)
                    || !owner.page.refuseNavigation(token, request.getUrl(), R.string.web_redirect_unsupported)) return;
        }
        runOnUiThread(() -> {
            if (currentRenderer(owner) && owner.cookies.isCurrent(token)) updatePageDisplay();
        });
    }

    private static final class RetainedRedirect {
        final Response response;
        final ViewerRequestScope.Handle work;
        final boolean withTor;
        final long generation;
        final okhttp3.OkHttpClient client;
        final RedirectCookieNoticeState.Token navigation;

        RetainedRedirect(final Response response, final ViewerRequestScope.Handle work,
                         final boolean withTor, final long generation, final okhttp3.OkHttpClient client,
                         final RedirectCookieNoticeState.Token navigation) {
            this.response = response;
            this.work = work;
            this.withTor = withTor;
            this.generation = generation;
            this.client = client;
            this.navigation = navigation;
        }
    }

    private static boolean hasRedirectMarker(final Map<String, String> headers) {
        if (headers == null) return false;
        for (final var name : headers.keySet()) {
            if (RedirectHandoffRegistry.HEADER.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private static boolean hasRedirected(final String originalAddress, final Response response) {
        final String original = RedirectHandoffRegistry.canonicalTarget(originalAddress);
        final String target = RedirectHandoffRegistry.canonicalTarget(response.request().url().toString());
        if (original == null || target == null || !original.equals(target)) return true;
        for (var prior = response.priorResponse(); prior != null; prior = prior.priorResponse()) {
            if (prior.code() >= 300 && prior.code() <= 399) return true;
        }
        return false;
    }

    private void queueRedirectHandoff(final WebView view, final RedirectHandoffRegistry.Ticket ticket,
                                      final RetainedRedirect retained) {
        runOnUiThread(() -> {
            try {
                // loadUrl posts provider work; serialize its issuance with page admission.
                synchronized (navigationAdmission) {
                    if (!resumed || !redirectCookieNotices.isCurrent(retained.navigation)
                            || !redirectHandoffs.isActive(ticket, SystemClock.uptimeMillis())) {
                        redirectHandoffs.cancel(ticket);
                        return;
                    }
                    checkRequestTransport(retained.work, retained.withTor, retained.generation, retained.client);
                    scheduleRedirectExpiry();
                    url = retained.response.request().url().toString();
                    urlView.setText(url);
                    addAddress.setVisibility(VISIBLE);
                    // This is the original request's response, not a new navigation workload.
                    // Omit Referer: copying it cannot reproduce the source's browser policy.
                    view.loadUrl(url, Map.of(RedirectHandoffRegistry.HEADER, ticket.nonce));
                }
            } catch (IOException | RuntimeException error) {
                redirectHandoffs.cancel(ticket);
                final var owner = renderer;
                if (currentRenderer(owner) && owner.cookies.isCurrent(retained.navigation) && retained.work.isCurrent())
                    owner.page.fail(retained.navigation, R.string.web_redirect_unsupported);
                requestUi(retained.work, () -> {
                    updatePageDisplay();
                    if (resumed) Toast.makeText(context, R.string.web_redirect_unsupported,
                            Toast.LENGTH_SHORT).show();
                });
            }
        });
    }


    private WebResourceResponse deliverRetainedRedirect(final RetainedRedirect retained) {
        boolean delivered = false;
        try {
            if (!redirectCookieNotices.isCurrent(retained.navigation))
                return failedRequest(R.string.web_redirect_unsupported);
            checkRequestTransport(retained.work, retained.withTor, retained.generation, retained.client);
            final var response = retained.response;
            if (!WebResponseUtils.isSupportedStatus(response.code()))
                return failedRequest(R.string.web_redirect_unsupported);
            WebResponseUtils.requireDecodedBody(response);
            final var contentType = WebResponseUtils.contentType(response.header("content-type"));
            final var headers = WebResponseUtils.responseHeaders(response.headers());
            headers.remove("Content-Type");
            checkRequestTransport(retained.work, retained.withTor, retained.generation, retained.client);
            final var result = new WebResourceResponse(contentType.mimeType, contentType.charset, response.code(),
                    WebResponseUtils.reasonPhrase(response.message()), headers, retained.work.transferBody());
            final var owner = renderer;
            if (currentRenderer(owner) && owner.cookies.isCurrent(retained.navigation) && retained.work.isCurrent()) {
                owner.page.retainedResponse(retained.navigation, response.request().url().toString(), response.code());
                requestUi(retained.work, () -> {
                    if (currentRenderer(owner) && owner.cookies.isCurrent(retained.navigation)) updatePageDisplay();
                });
            }
            delivered = true;
            return result;
        } catch (IOException | RuntimeException error) {
            return failedRequest(R.string.web_redirect_unsupported);
        } catch (Error error) {
            Log.e("WebActivity", "Redirect response processing failed");
            return failedRequest(R.string.web_redirect_unsupported);
        } finally {
            if (!delivered) retained.work.finish();
        }
    }

    /** UI-owned single deadline callback; consumed tickets do not accumulate timers. */
    private void scheduleRedirectExpiry() {
        redirectExpiryHandler.removeCallbacks(expireRedirects);
        final long next = redirectHandoffs.nextExpiryMillis();
        if (next != Long.MAX_VALUE) redirectExpiryHandler.postAtTime(expireRedirects, next);
    }

    private void onCaptureUnavailable() {
        final long epoch = captureEpoch.get();
        runOnUiThread(() -> {
            if (epoch == captureEpoch.get()) showCaptureFailure(true);
        });
    }

    private void showCaptureFailure(final boolean scriptNotice) {
        if (!resumed || webView == null || !isSafeContext(context)
                || (scriptNotice && !webView.getSettings().getJavaScriptEnabled())) return;
        final View notice = findViewById(R.id.request_body_failure_notice);
        if (notice.getVisibility() == VISIBLE) return;
        final TextView message = notice.findViewById(R.id.info_view);
        final var palette = presentationPalette();
        final boolean zorro = isZorro(this);
        crypto.crab.app.purl.ui.OperationFailure.surface(palette, zorro, notice, message);
        message.setText(LoadedViewerNotices.failureText(palette, zorro, getString(R.string.web_request_body_unavailable)));
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        notice.setVisibility(VISIBLE);
    }

    private void retireCaptures() { retireCaptures(renderer); }
    private void retireCaptures(Renderer owner) {
        if (!currentRenderer(owner)) return;
        final long epoch = captureEpoch.incrementAndGet();
        owner.matcher.clear();
        runOnUiThread(() -> {
            if (!currentRenderer(owner) || epoch != captureEpoch.get()) return;
            final View notice = findViewById(R.id.request_body_failure_notice);
            if (notice != null) notice.setVisibility(GONE);
        });
    }

    @Override protected void onBrowsingChange(Preference key) {
        if (!resumed || !entryAdmitted || !viewerShellReady() || !currentRenderer(renderer)
                || webView == null || renderer.view != webView) return;
        if (key == Preference.SAFE) {
            webView.getSettings().setSafeBrowsingEnabled(SharedPreferencesUtils.isAppUseSafeBrowsing(context));
        } else if (key == Preference.SCRIPTS && !isImport && !isNymViewer()) {
            // Reuse the current document's restrictions. A setting cannot acquire a route or load a page.
            configureViewer(false);
            if (!needsTorJavaScriptChoice()) dismissTorJavaScriptDialog();
            updateTorPanel();
            showTorJavaScriptChoice();
        }
    }

    private void configureViewer() { configureViewer(true); }

    private void configureViewer(boolean refreshRoute) {
        if (webView == null || renderer == null || renderer.retired) return;
        final boolean globalJavaScript = SharedPreferencesUtils.isAppUseJavascript(context);
        if (!isNymViewer() && lastJavaScriptPreference && !globalJavaScript) sessionJavaScriptEnabled = false;
        lastJavaScriptPreference = globalJavaScript;
        final boolean requestedJavaScript = wantsJavaScript();
        if (privateViewer() && !requestedJavaScript) torJavaScriptChoice = JS_UNDECIDED;
        // Scripts-off states mark the document; while the initial choice is pending, a document that
        // commits anyway (e.g. a link) is marked at commit by doUpdateVisitedHistory.
        if (privateViewer() && !torScriptsRequested() && !needsTorJavaScriptChoice()
                && (!isNymViewer() || webView.getUrl() != null)) torDocumentScriptless = true;
        final var nymRoute = isNymViewer() ? nymRendererRoute(webView) : null;
        final boolean scriptRouteReady = isNymViewer() ? nymRoute != null && nymRoute.permitsRequests()
                : torRouteReady();
        // Private scripts require the original route and a document that started with containment.
        final var allowJsAndOthers = requestedJavaScript && (!privateViewer()
                || (torJavaScriptChoice == JS_ON && scriptRouteReady && !torDocumentScriptless))
                && torScriptsContainable && (!requiresFixedNativeRoute() || torRouteReady());
        effectiveJavaScriptEnabled = allowJsAndOthers;
        final var settings = webView.getSettings();
        if (privateViewer() || !allowJsAndOthers) settings.setJavaScriptEnabled(false);
        // Pending consent leaves the new WebView empty and its inspector unconstructed.
        // The inspector enables scripts in its constructor; it is constructed once, before
        // the first document load, then immediately receives the effective user setting.
        if (!needsTorJavaScriptChoice()) {
            webView.setWebViewClient(getTorWebViewClient(webView, isTorEnabled));
        }
        if (!allowJsAndOthers) retireCaptures();
        settings.setJavaScriptEnabled(allowJsAndOthers);
        settings.setLoadsImagesAutomatically(isImport || allowJsAndOthers);
        settings.setDomStorageEnabled(allowJsAndOthers);
        settings.setOffscreenPreRaster(allowJsAndOthers);
        settings.setSafeBrowsingEnabled(SharedPreferencesUtils.isAppUseSafeBrowsing(context));
        updateBodyInspectionNotice();
        final View scriptPanel = findViewById(R.id.tor_javascript_panel);
        scriptPanel.setVisibility(privateViewer() && !isImport && !isI2pViewer()
                && !torFormsRecovery() ? VISIBLE : GONE);
        updateScriptNotice();
        final boolean showScriptChoice = isNymViewer() ? renderer.scriptNetworkSupported : requestedJavaScript;
        findViewById(R.id.tor_javascript_choice).setVisibility(privateViewer() && showScriptChoice
                && torScriptsContainable ? VISIBLE : GONE);
        if (nymViewerLayout != null)
            nymViewerLayout.showScriptCompatibility(!torScriptsContainable || !renderer.scriptNetworkSupported, !allowJsAndOthers);
        if (isImport) {
            settings.setDefaultTextEncodingName("UTF-8");
            settings.setAllowFileAccess(true);
            settings.setAllowContentAccess(false);
            settings.setAllowFileAccessFromFileURLs(false);
            settings.setAllowUniversalAccessFromFileURLs(false);
            settings.setBlockNetworkLoads(true);
        }
        if (refreshRoute) refreshNativeForms();
        else {
            applyNativeLoadBlock();
            updateNativeFormsNotice();
        }
    }

    /** After route loss the next document requires explicit Load. */
    private boolean torFormsRecovery() {
        return compactDebugger != null && isTorEnabled && !isImport && nativeFormsConsent
                && needsExplicitLoad && (webView == null || webView.getVisibility() != VISIBLE);
    }

    private void updateBodyInspectionNotice() {
        final boolean pageStarted = displayedPage != null && displayedPage.outcome() != ViewerPageState.Outcome.NOT_LOADED;
        // The standing Direct/Tor Forms warning already includes the request-body limitation.
        final boolean coveredByFormsWarning = compactDebugger != null && !isI2pViewer()
                && nativeFormsConsent && nativeFormsReady;
        final boolean show = !isImport && !effectiveJavaScriptEnabled && !coveredByFormsWarning
                && (!isI2pViewer() || pageStarted) && !torFormsRecovery();
        final View notice = findViewById(R.id.request_body_inspection_notice);
        final int visibility = show ? VISIBLE : GONE;
        if (notice.getVisibility() != visibility) notice.setVisibility(visibility);
    }

    private void updateScriptNotice() {
        final TextView notice = findViewById(R.id.tor_javascript_notice);
        notice.setText(!torScriptsContainable ? privateScriptText(R.string.tor_javascript_unavailable,
                R.string.i2p_javascript_unavailable, R.string.i2p_javascript_unavailable)
                : isNymViewer() && !renderer.scriptNetworkSupported ? R.string.nym_javascript_unverified
                : effectiveJavaScriptEnabled ? privateScriptText(R.string.tor_javascript_reduced_protection,
                        R.string.i2p_javascript_reduced_protection, R.string.nym_javascript_reduced_protection)
                : torScriptsRequested() ? privateScriptText(R.string.tor_javascript_next_document,
                        R.string.i2p_javascript_next_document, R.string.nym_javascript_next_document)
                : privateScriptText(R.string.tor_javascript_off_notice, R.string.i2p_javascript_off_notice,
                        R.string.nym_javascript_off_notice));
    }

    private boolean wantsJavaScript() {
        if (isImport) return false;
        if (isNymViewer()) return currentRenderer(renderer) && renderer.scriptNetworkSupported && sessionJavaScriptEnabled;
        return SharedPreferencesUtils.isAppUseJavascript(context) || sessionJavaScriptEnabled;
    }

    private void suspendNativeForms() { suspendNativeForms(false); }

    private void suspendNativeForms(boolean keepGrantedLease) {
        nativeFormsReady = false;
        nativeFormsPreparing = false;
        nativeFormsEpoch++;
        if (nativeFormsTimeout != null) nativeFormsHandler.removeCallbacks(nativeFormsTimeout);
        if (webView != null && !keepGrantedLease) nativeFormsProxy.cancelPending(webView);
        if (webView != null && (isNymViewer() || !effectiveJavaScriptEnabled))
            webView.getSettings().setBlockNetworkLoads(true);
    }

    /** Pending acquisition and granted ownership retain the same exact Tor transport authority. */
    private boolean retireStaleTorRenderer(Renderer owner) {
        if (!isTorEnabled || !currentRenderer(owner) || owner.transport == null || owner.transport.isCurrent()) return false;
        initialNavigationPending = false; needsExplicitLoad = true; routeAttemptAllowed = false;
        displayedRouteProblem = R.string.viewer_route_stale;
        nativeFormsFailure = R.string.native_forms_connection_unavailable; retireRenderer(owner);
        return true;
    }

    /** Consent authorizes future submissions only; neither this method nor callbacks navigate. */
    private void refreshNativeForms() {
        final Renderer owner = renderer;
        if (owner == null || owner.retired || webView == null) return;
        if (retireStaleTorRenderer(owner)) { updateNativeFormsNotice(); updateTorPanel(); return; }
        if (!routeLeaseWanted()) { suspendNativeForms(); updateNativeFormsNotice(); return; }
        final NativeRouteIdentity identity;
        final TorController.ReadyRoute requestedTransport;
        try {
            identity = isNymViewer() ? nymReadyIdentity() : isI2pViewer() ? i2pReadyIdentity()
                    : isTorEnabled ? nativeFormsProxy.readyIdentity(NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION)
                    : directVisit.identity();
            requestedTransport = isTorEnabled ? torController.requireReadyRoute() : null;
            if (isTorEnabled && (!identity.equals(NativeRouteIdentity.tor(requestedTransport.generation, requestedTransport.endpoint))
                    || !requestedTransport.isCurrent())) throw new IOException("Transport stale");
        } catch (IOException unavailable) {
            if (viewerRoute() == ViewerRoute.DIRECT && !directVisit.original() && directVisit.resolverHost() == null)
                displayedRouteProblem = R.string.web_dns_broken;
            if (!retireStaleTorRenderer(owner)) suspendNativeForms();
            nativeFormsFailure = R.string.native_forms_connection_unavailable; updateNativeFormsNotice(); updateTorPanel(); return;
        }
        if (owner.lease != null && nativeFormsProxy.isRouteReady(owner.view, owner.lease)) {
            nativeFormsReady = true; applyNativeLoadBlock(); updateNativeFormsNotice(); return;
        }
        if (nativeFormsPreparing && identity.equals(owner.requestedIdentity)) {
            if (isI2pViewer()) updateNativeFormsNotice();
            return;
        }
        if (nativeFormsFailure != 0 && !routeAttemptAllowed) return;
        if (routeRecovery != null && routeRecovery.directRetirement) return;
        // Fresh and restored Direct viewers can meet the previous broker while it retires.
        // Recovery leaves the navigation decision intact, including a restored viewer's explicit Load.
        final boolean newDirectNavigation = initialNavigationPending && !navigationAttempted && initialNavigationAllowed();
        if (viewerRoute() == ViewerRoute.DIRECT && (newDirectNavigation || needsExplicitLoad)
                && !explicitRouteWait && nativeFormsProxy.retiringDirectRoute()) {
            continueRouteRecovery(beginRouteRecovery(true));
            return;
        }
        suspendNativeForms(); nativeFormsPreparing = true; nativeFormsFailure = 0; displayedRouteFailure = null; displayedRouteProblem = 0;
        owner.requestedIdentity = identity; owner.transport = requestedTransport; final long epoch = nativeFormsEpoch;
        final var routeCallback = new NativeFormProxyCoordinator.RouteCallback() {
            @Override public void acquired(NativeFormProxyCoordinator.RouteLease lease) {
                if (!currentRenderer(owner) || epoch != nativeFormsEpoch || !routeLeaseWanted() || !isSafeContext(context)) return;
                try {
                    if (!lease.isCurrent() || !nativeFormsProxy.isRouteReady(owner.view, lease)) throw new IOException("Route stale");
                    if (isTorEnabled) {
                        final var ready = torController.requireReadyRoute();
                        if (owner.transport == null || !owner.transport.isCurrent()
                                || !identity.equals(NativeRouteIdentity.tor(ready.generation, ready.endpoint)) || !ready.isCurrent()) throw new IOException("Transport stale");
                        owner.transport = ready;
                    }
                    if (identity.policy() == NativeRouteIdentity.Policy.DIRECT_HTTP) {
                        owner.detachDirectClient();
                        owner.directClient = directVisit.client(lease);
                    }
                    owner.lease = lease; nativeFormsEndpoint = lease.endpoint(); nativeFormsReady = true;
                    nativeFormsPreparing = false; nativeFormsHandler.removeCallbacks(nativeFormsTimeout);
                    configureViewer(); applyNativeLoadBlock(); updateNativeFormsNotice(); updateTorPanel(); loadInitialPageIfReady();
                } catch (IOException stale) { invalidated(NativeFormProxyCoordinator.Failure.STALE); }
            }
            @Override public void failed(NativeFormProxyCoordinator.Failure reason) {
                if (!currentRenderer(owner) || epoch != nativeFormsEpoch) return;
                displayedRouteFailure = reason;
                displayedRouteProblem = 0;
                nativeFormsPreparing = false; nativeFormsReady = false; routeAttemptAllowed = false;
                nativeFormsFailure = reason == NativeFormProxyCoordinator.Failure.UNSUPPORTED ? R.string.native_forms_unsupported
                        : reason == NativeFormProxyCoordinator.Failure.BUSY ? R.string.viewer_route_conflict : R.string.native_forms_connection_unavailable;
                cancelPendingTorNavigation();
                retireRenderer(owner);
                applyNativeLoadBlock(); updateNativeFormsNotice(); updateTorPanel();
            }
            @Override public void invalidated(NativeFormProxyCoordinator.Failure reason) {
                if (!currentRenderer(owner)) return;
                displayedRouteFailure = reason;
                displayedRouteProblem = 0;
                initialNavigationPending = false; needsExplicitLoad = true; routeAttemptAllowed = false;
                nativeFormsFailure = R.string.native_forms_connection_unavailable; retireRenderer(owner);
                if (!isI2pViewer()) updateNativeFormsNotice();
                updateTorPanel();
            }
        };
        if (isNymViewer()) acquireNymRenderer(owner.view, routeCallback);
        else if (isI2pViewer()) acquireI2pRenderer(owner.view, routeCallback);
        else nativeFormsProxy.acquire(owner.view, identity, routeCallback);
        nativeFormsTimeout = () -> {
            if (!currentRenderer(owner) || epoch != nativeFormsEpoch || nativeFormsReady) return;
            suspendNativeForms(); nativeFormsFailure = R.string.native_forms_connection_unavailable;
            displayedRouteProblem = R.string.viewer_route_timeout;
            routeAttemptAllowed = false; cancelPendingTorNavigation();
            retireRenderer(owner); updateNativeFormsNotice(); updateTorPanel();
        };
        nativeFormsHandler.postDelayed(nativeFormsTimeout, 10_000); updateNativeFormsNotice();
    }

    /** Native loads stay blocked in scripts-off viewers unless consented forms have a ready route. */
    private void applyNativeLoadBlock() {
        final var owner = renderer;
        if (!currentRenderer(owner)) return;
        final boolean nativeFormsAllowed = owner.nativeFormsSupported && nativeFormsConsent && nativeFormsReady;
        if (isNymViewer()) {
            final var route = nymRendererRoute(owner.view);
            final boolean scriptNetworkAllowed = owner.scriptNetworkSupported && effectiveJavaScriptEnabled && nativeFormsReady;
            owner.view.getSettings().setBlockNetworkLoads((!nativeFormsAllowed && !scriptNetworkAllowed)
                    || route == null || !route.permitsRequests());
        } else {
            owner.view.getSettings().setBlockNetworkLoads(isImport || (!effectiveJavaScriptEnabled && !nativeFormsAllowed));
        }
    }

    /** Tor viewers and confirmed archive children retain matching native route leases. */
    private boolean routeLeaseWanted() { return resumed && entryAdmitted && !isImport && renderer != null && !renderer.retired; }

    /** After a route failure, a later recovery must not load by itself (B-2): require explicit Load. */
    private void cancelPendingTorNavigation() {
        if (!isTorEnabled && !requiresFixedNativeRoute()) return;
        initialNavigationPending = false;
        needsExplicitLoad = !isImport;
        afterTorBlank = null;
        explicitRouteWait = false;
    }

    /** P-028: a Tor viewer may navigate only once its native route lease is ready. */
    private boolean torRouteReady() {
        final var active = renderer;
        if (active == null || active.retired || active.lease == null || !active.lease.isCurrent() || !nativeFormsReady) return false;
        if (isNymViewer()) return nymRendererRoute(active.view) != null;
        return isI2pViewer() ? i2pRendererRoute(active.view) != null
                    && i2pRendererRoute(active.view).isCurrent()
                    : !isTorEnabled || (active.transport != null && active.transport.isCurrent());
    }

    private InetSocketAddress nativeFormEndpoint() throws IOException {
        final var active = renderer;
        if (active == null || active.retired || active.lease == null || !active.lease.isCurrent()) throw new IOException("Route unavailable");
        if (isTorEnabled) requireRendererTransport(active);
        if (isNymViewer()) {
            final var route = nymRendererRoute(active.view);
            if (route == null || !route.permitsRequests()) throw new IOException("Nym form route unavailable");
        }
        if (isI2pViewer() && (i2pRendererRoute(active.view) == null || !i2pRendererRoute(active.view).isCurrent()))
            throw new IOException("I2P form route unavailable");
        return active.lease.endpoint();
    }
    private TorController.ReadyRoute requireRendererTransport(Renderer active) throws IOException {
        if (!currentRenderer(active) || active.transport == null || !active.transport.isCurrent()) throw new IOException("Transport unavailable");
        return active.transport;
    }

    /** Interception-thread gate; coordinator/WebView settings are main-thread only. */
    private void requireNativeFormRoute(final ViewerRequestScope.Handle work) throws IOException {
        checkRequestActive(work);
        if (!nativeFormsConsent || !nativeFormsReady || effectiveJavaScriptEnabled
                || !java.util.Objects.equals(nativeFormsEndpoint, nativeFormEndpoint())) {
            throw new IOException("Native form connection unavailable");
        }
    }

    private void updateNativeFormsNotice() {
        final View notice = findViewById(R.id.native_forms_notice);
        if (notice == null) return;
        final var owner = renderer;
        final boolean showNotice = !isNymViewer() && !isI2pViewer() && !isImport && !effectiveJavaScriptEnabled;
        if (compactDebugger == null) notice.setVisibility(showNotice ? VISIBLE : GONE);
        final boolean nymScriptsAvailable = currentRenderer(owner) && owner.scriptNetworkSupported && torScriptsContainable;
        if (isNymViewer()) {
            findViewById(R.id.native_forms_javascript).setEnabled(nymScriptsAvailable);
            findViewById(R.id.native_forms_help).setEnabled(nymScriptsAvailable);
        }
        final View root = findViewById(R.id.main);
        final boolean scriptsOff = !isImport && !effectiveJavaScriptEnabled;
        final boolean canEnable = !isI2pViewer() || canUseI2pJavaScript();
        ViewerPresentation.scriptsAction(root, !isNymViewer() && scriptsOff && canEnable);
        final var strip = PrivateViewerStatusStrip.find(root);
        if (strip != null && !isI2pViewer()) {
            strip.bindScriptsAction(scriptsOff ? anchor -> showNativeScriptExplanation(true) : null,
                    R.string.native_forms_javascript);
        }
        final TextView message = findViewById(R.id.native_forms_status);
        final boolean formsPreparing = nativeFormsPreparing || routeRecovery != null;
        final boolean formsOperational = nativeFormsConsent && nativeFormsReady && !formsPreparing && nativeFormsFailure == 0;
        final CharSequence description = getText(formsOperational
                ? R.string.native_forms_enabled : nativeFormsConsent && nativeFormsFailure != 0
                ? nativeFormsFailure : nativeFormsConsent && formsPreparing
                ? R.string.native_forms_preparing : R.string.native_forms_blocked);
        final Button enable = findViewById(R.id.native_forms_enable);
        final CharSequence actionLabel = getText(nativeFormsAction().label);
        final boolean actionEnabled = !formsPreparing;
        if (nymViewerLayout != null && (enable.isEnabled() != actionEnabled
                || !android.text.TextUtils.equals(enable.getText(), actionLabel)
                || !android.text.TextUtils.equals(message.getText(), description))) {
            nymViewerLayout.dismissScriptCompatibility();
        }
        message.setText(description);
        enable.setText(actionLabel);
        enable.setEnabled(actionEnabled);
        if (isNymViewer()) {
            final var nymStrip = NymViewerStatusStrip.find(root);
            if (nymStrip != null) nymStrip.showScripts(scriptsStatusText(), effectiveJavaScriptEnabled);
        } else {
            ViewerPresentation.arrangeFormsNotice(findViewById(R.id.main));
        }
        if (compactDebugger != null) compactDebugger.setFormsNoticeRequired(showNotice, nativeFormsConsent,
                formsOperational, nativeFormsAction().label, torFormsRecovery()
                        && (nativeFormsFailure == 0 || nativeFormsFailure == R.string.native_forms_connection_unavailable));
        updateBodyInspectionNotice();
        if (isI2pViewer()) onI2pScriptControlsChanged();
        syncScene();
    }

    private void bindI2pScriptsShortcut(View root, boolean loaded) {
        final var strip = PrivateViewerStatusStrip.find(root);
        if (strip == null) return;
        final boolean opensSettings = loaded || !canUseI2pJavaScript();
        strip.bindScriptsAction(effectiveJavaScriptEnabled ? null
                : opensSettings ? this::onI2pScriptDetailsRequested : anchor -> showNativeScriptExplanation(true),
                opensSettings ? R.string.js_title : R.string.native_forms_javascript);
    }

    protected final CharSequence viewerInspectionNotice() {
        final TextView notice = findViewById(R.id.request_body_inspection_notice);
        return notice.getVisibility() == VISIBLE ? notice.getText() : "";
    }

    private boolean canUseI2pJavaScript() {
        return !isImport && currentRenderer(renderer) && torScriptsContainable;
    }

    protected final int displayedI2pJavaScriptAction() {
        if (!canUseI2pJavaScript()) return 0;
        return findViewById(R.id.tor_javascript_choice).getVisibility() == VISIBLE
                ? R.string.tor_javascript_review_choice : R.string.native_forms_javascript;
    }

    protected final void activateI2pJavaScriptAction(int expected, Runnable dismiss) {
        if (expected == 0 || expected != displayedI2pJavaScriptAction() || !resumed || !isSafeContext(this)) return;
        dismiss.run();
        findViewById(expected == R.string.tor_javascript_review_choice
                ? R.id.tor_javascript_choice : R.id.native_forms_javascript).performClick();
    }

    protected final String displayedScriptsStatus() { return scriptsStatusText(); }

    protected final boolean displaysI2pForms() {
        return !isImport && !effectiveJavaScriptEnabled
                && (nativeFormsConsent || currentRenderer(renderer) && renderer.nativeFormsSupported);
    }

    protected final int displayedNativeFormsAction() {
        return nativeFormsAction().label;
    }

    protected final boolean canActivateDisplayedNativeFormsAction() {
        return resumed && isSafeContext(this) && !isImport
                && !effectiveJavaScriptEnabled && !nativeFormsPreparing
                && (!isI2pViewer() || currentRenderer(renderer) && renderer.nativeFormsSupported);
    }

    protected final void activateDisplayedNativeFormsAction(int expectedLabel, Runnable beforeAction) {
        final var action = nativeFormsAction();
        if (action.label != expectedLabel || !canActivateDisplayedNativeFormsAction()) return;
        beforeAction.run();
        applyNativeFormsAction(action);
    }

    protected final CharSequence i2pNativeFormsLimitation() {
        if (!nativeFormsConsent || effectiveJavaScriptEnabled || isImport) return "";
        if (nativeFormsReady) return getText(R.string.native_forms_enabled);
        return android.text.TextUtils.concat(getText(R.string.native_forms_fact_inspection), " ",
                getText(R.string.native_forms_fact_rules));
    }

    private enum NativeFormsAction {
        ENABLE(R.string.native_forms_enable),
        RETRY(R.string.native_forms_retry),
        DISABLE(R.string.native_forms_disable);

        final int label;
        NativeFormsAction(int label) { this.label = label; }
    }

    private NativeFormsAction nativeFormsAction() {
        if (nativeFormsConsent && nativeFormsReady) return NativeFormsAction.DISABLE;
        return nativeFormsConsent ? NativeFormsAction.RETRY : NativeFormsAction.ENABLE;
    }

    private void applyNativeFormsAction(NativeFormsAction action) {
        switch (action) {
            case ENABLE -> showNativeFormsConfirmation();
            case RETRY -> {
                if (compactDebugger != null && !isI2pViewer() && !currentRenderer(renderer)) {
                    retryRouteExplicitly();
                } else {
                    routeAttemptAllowed = true;
                    refreshNativeForms();
                }
            }
            case DISABLE -> {
                nativeFormsConsent = false;
                if (webView != null) webView.stopLoading();
                refreshNativeForms();
            }
        }
    }

    private String scriptsStatusText() {
        if (effectiveJavaScriptEnabled) return getString(R.string.viewer_scripts_on);
        if (isNymViewer() && nativeFormsConsent && nativeFormsReady) {
            return getString(R.string.nym_scripts_off_forms_limited);
        }
        return getString(R.string.viewer_scripts_off);
    }

    AlertDialog createNymScriptInfoDialog(boolean zorro, int title, CharSequence explanation,
                                        boolean scriptsAvailable) {
        final var owner = renderer;
        final boolean formsAvailable = currentRenderer(owner) && owner.nativeFormsSupported;
        final TextView formsStatus = findViewById(R.id.native_forms_status);
        final CharSequence detail = formsAvailable
                ? android.text.TextUtils.concat(explanation, "\n\n", nativeFormsConsent ? formsStatus.getText()
                        : getText(R.string.native_forms_fact_inspection)) : explanation;
        final var builder = ViewerPresentation.scriptInfoDialog(this, zorro, title, detail);
        if (scriptsAvailable && currentRenderer(owner) && owner.scriptNetworkSupported && torScriptsContainable) {
            builder.setNegativeButton(R.string.native_forms_javascript, (dialog, which) -> {
                if (nymViewerLayout.closeCurrentScriptInfo(dialog) && currentRenderer(owner)) reviewNymScripts();
            });
        }
        if (formsAvailable && !nativeFormsPreparing) {
            final var action = nativeFormsAction();
            builder.setNeutralButton(action.label, (dialog, which) -> {
                if (nymViewerLayout.closeCurrentScriptInfo(dialog) && resumed && currentRenderer(owner)
                        && !effectiveJavaScriptEnabled && !nativeFormsPreparing && action == nativeFormsAction()) {
                    applyNativeFormsAction(action);
                }
            });
        }
        return builder.create();
    }

    private void showNativeFormsConfirmation() {
        final var owner = renderer;
        if (!resumed || !currentRenderer(owner) || !owner.nativeFormsSupported || effectiveJavaScriptEnabled
                || isImport || !isSafeContext(context) || nativeFormsDialog != null) return;
        nativeFormsDialog = new AlertDialog.Builder(this).setTitle(R.string.native_forms_warning_title)
                .setView(ViewerPresentation.nativeFormsConsentView(this, isZorro(this), isNymViewer()))
                .setPositiveButton(R.string.native_forms_confirm, (dialog, which) -> {
                    if (dialog != nativeFormsDialog || !resumed || !currentRenderer(owner)) return;
                    nativeFormsConsent = true;
                    dismissNativeDialogs();
                    refreshNativeForms();
                }).setNegativeButton(android.R.string.cancel, null).create();
        final var shown = nativeFormsDialog;
        shown.setOnDismissListener(dialog -> {
            if (nativeFormsDialog == shown) {
                nativeFormsDialog = null;
                if (resumed) syncPageWait();
            }
        });
        ViewerPresentation.consentIcon(shown, this, isZorro(this), ViewerPresentation.Consent.FORMS);
        ScreenCapturePolicy.showDialog(shown, this);
        syncPageWait();
        ViewerPresentation.consentBody(shown, this, isZorro(this), ViewerPresentation.Consent.FORMS);
    }

    private void showNativeScriptExplanation(final boolean enableChoice) {
        if (isNymViewer() && enableChoice) {
            reviewNymScripts();
            return;
        }
        if (!resumed || !isSafeContext(context) || nativeScriptDialog != null) return;
        if (enableChoice && (!viewerProviderAvailable() || isI2pViewer() && !canUseI2pJavaScript())) return;
        // The existing explanation is the lead; a Tor/I2P viewer adds its existing warning as one icon fact (ViewerPresentation.nativeScriptDialog).
        final boolean zorro = isZorro(this);
        nativeScriptDialog = ViewerPresentation.nativeScriptDialog(this, zorro,
                privateViewer() ? privateScriptText(R.string.tor_javascript_warning, R.string.i2p_javascript_warning, R.string.nym_javascript_warning) : 0, enableChoice,
                (dialog, which) -> {
                    if (dialog != nativeScriptDialog || !resumed || isI2pViewer() && !canUseI2pJavaScript()) return;
                    dismissNativeDialogs();
                    suspendNativeForms();
                    if (webView != null) webView.stopLoading();
                    requestScope.replaceWork();
                    wakeRequestWaiters();
                    sessionJavaScriptEnabled = true;
                    if (privateViewer()) torJavaScriptChoice = JS_ON;
                    markInFlightDocumentScriptless();
                    configureViewer();
                    Toast.makeText(context, R.string.native_forms_javascript_reload, Toast.LENGTH_LONG).show();
                });
        final var shown = nativeScriptDialog;
        shown.setOnDismissListener(dialog -> {
            if (nativeScriptDialog == shown) {
                nativeScriptDialog = null;
                if (resumed) syncPageWait();
            }
        });
        if (isNymViewer()) {
            ViewerPresentation.showNymScriptHelp(shown, this, zorro);
            return;
        }
        if (enableChoice) {
            ViewerPresentation.consentIcon(shown, this, zorro, ViewerPresentation.Consent.SCRIPT_EXPLANATION);
        }
        ScreenCapturePolicy.showDialog(shown, this);
        syncPageWait();
        ViewerPresentation.consentBody(shown, this, zorro, ViewerPresentation.Consent.SCRIPT_EXPLANATION);
    }

    private void dismissNativeDialogs() {
        if (nativeFormsDialog != null) {
            nativeFormsDialog.setOnDismissListener(null);
            nativeFormsDialog.dismiss();
            nativeFormsDialog = null;
        }
        if (nativeScriptDialog != null) {
            nativeScriptDialog.setOnDismissListener(null);
            nativeScriptDialog.dismiss();
            nativeScriptDialog = null;
        }
    }

    @Override
    protected void restCalls(final boolean withTor) {
        if (!isSafeContext(context) || isImport || !entryAdmitted) return;
        final var initialLink = isNymViewer() ? nymInitialLink(url) : null;
        if (!permitsViewerDestination(url, initialLink)) {
            initialNavigationPending = false; needsExplicitLoad = true;
            Toast.makeText(this, R.string.destination_invalid, Toast.LENGTH_LONG).show(); return;
        }
        if (!ensureRenderer()) return;
        // A current explicit Load waiting for acquisition is separate from untouched startup.
        final boolean startup = initialNavigationPending && !navigationAttempted && !explicitRouteWait;
        if (startup && !initialNavigationAllowed()) {
            initialNavigationPending = false; needsExplicitLoad = true; updateTorPanel(); return;
        }
        if (needsTorJavaScriptChoice()) {
            showTorJavaScriptChoice();
            return;
        }
        if (withTor) {
            try {
                torController.requireReadyRoute();
            } catch (IOException unavailable) {
                initialNavigationPending = false;
                needsExplicitLoad = true;
                updateTorPanel();
                return;
            }
        }
        configureViewer();
        if ((withTor || requiresFixedNativeRoute()) && !torRouteReady()) {
            // The lease callback continues this requested navigation; nothing loads directly.
            initialNavigationPending = true;
            if (!startup) { explicitRouteWait = true; torWaitCancelled = false; }
            updateTorPanel();
            return;
        }
        if (privateViewer() && torDocumentScriptless && torScriptsRequested()) {
            replaceScriptlessDocument(() -> restCalls(withTor));
            return;
        }
        if (isI2pViewer()) {
            try { authorizeI2pLoad(url); }
            catch (IOException refused) { initialNavigationPending = false; needsExplicitLoad = true; updateTorPanel(); return; }
        }
        dispatchPage(initialLink);
    }

    private void dispatchPage(CredentialLink initialLink) {
        initialNavigationPending = false;
        explicitRouteWait = false;
        needsExplicitLoad = false;
        navigationAttempted = true;
        if (isNymViewer() && !effectiveJavaScriptEnabled) torDocumentScriptless = true;
        updateTorPanel();
        loadingView.setVisibility(VISIBLE);
        prepareCookieNavigation(url, false);
        if (initialLink != null || redirectHandoffs.requiresFetchToken(url)) {
            final long now = SystemClock.uptimeMillis();
            final var ticket = initialLink == null ? redirectHandoffs.authorizeFetch(url, now)
                    : redirectHandoffs.authorizeNymInitial(initialLink, now);
            if (ticket == null) {
                if (usesPageWait()) {
                    displayedPage.reset();
                    needsExplicitLoad = true;
                    updateTorPanel();
                }
                loadingView.setVisibility(GONE);
                Toast.makeText(context, R.string.web_redirect_unsupported, Toast.LENGTH_SHORT).show();
                return;
            }
            if (initialLink != null) consumeNymInitialLink();
            scheduleRedirectExpiry();
            webView.loadUrl(url, Map.of(RedirectHandoffRegistry.HEADER, ticket.nonce));
        } else {
            webView.loadUrl(url);
        }
    }

    /**
     * P-028: before scripts may switch on for the current document (route grant, choice), a
     * navigation still in flight with scripts off could commit without the WebRTC removal before
     * its commit callback arrives; its document then counts as scriptless.
     */
    private void markInFlightDocumentScriptless() {
        // A WebView that has never loaded anything has no document (and may report progress 0).
        if (webView != null && privateViewer() && webView.getUrl() != null && !webView.getSettings().getJavaScriptEnabled()
                && webView.getProgress() < 100) torDocumentScriptless = true;
    }

    /** The user chose scripts for this Tor viewer and the engine can remove WebRTC. */
    private boolean torScriptsRequested() {
        return privateViewer() && torScriptsContainable && wantsJavaScript() && torJavaScriptChoice == JS_ON;
    }

    /**
     * P-028: replace a scriptless document with about:blank while scripts are still off, then run
     * the requested load; the old document never runs scripts without the WebRTC removal.
     */
    private void replaceScriptlessDocument(final Runnable then) {
        afterTorBlank = then;
        webView.stopLoading();
        webView.loadUrl("about:blank");
    }

    private int privateScriptText(int tor, int i2p, int nym) {
        return switch (viewerRoute()) {
            case NYM -> nym;
            case I2P -> i2p;
            case DIRECT, TOR -> tor;
        };
    }

    private void reviewNymScripts() {
        if (!resumed || !entryAdmitted || !currentRenderer(renderer) || !renderer.scriptNetworkSupported
                || !torScriptsContainable || torJavaScriptDialog != null) return;
        markInFlightDocumentScriptless();
        sessionJavaScriptEnabled = true;
        torJavaScriptChoice = JS_UNDECIDED;
        configureViewer();
        updateTorPanel();
        showTorJavaScriptChoice();
    }

    private boolean needsTorJavaScriptChoice() {
        return privateViewer() && torScriptsContainable && wantsJavaScript()
                && torJavaScriptChoice == JS_UNDECIDED;
    }

    private void showTorJavaScriptChoice() {
        if (!resumed || !entryAdmitted || webView == null || !isSafeContext(context) || !needsTorJavaScriptChoice()
                || torJavaScriptDialog != null) return;
        retireCaptures();
        webView.getSettings().setJavaScriptEnabled(false);
        if (isNymViewer()) {
            torJavaScriptDialog = ViewerPresentation.nymJsChoiceDialog(this,
                    (dialog, which) -> resolveTorJavaScript(dialog, false, false),
                    (dialog, which) -> resolveTorJavaScript(dialog, true, false),
                    (dialog, which) -> resolveTorJavaScript(dialog, false, false),
                    dialog -> resolveTorJavaScript(dialog, false, false));
        } else {
            torJavaScriptDialog = ViewerPresentation.jsChoiceDialog(this, isI2pViewer(),
                    (dialog, which) -> resolveTorJavaScript(dialog, false, true),
                    (dialog, which) -> resolveTorJavaScript(dialog, true, true),
                    (dialog, which) -> resolveTorJavaScript(dialog, false, false),
                    dialog -> resolveTorJavaScript(dialog, false, false));
        }
        final AlertDialog shownDialog = torJavaScriptDialog;
        shownDialog.setOnDismissListener(dialog -> {
            if (torJavaScriptDialog == shownDialog) {
                torJavaScriptDialog = null;
                if (resumed) syncPageWait();
            }
        });
        ViewerPresentation.consentIcon(torJavaScriptDialog, this, isZorro(this), ViewerPresentation.Consent.JS_CHOICE);
        ScreenCapturePolicy.showDialog(torJavaScriptDialog, this);
        syncPageWait();
        ViewerPresentation.consentBody(torJavaScriptDialog, this, isZorro(this), ViewerPresentation.Consent.JS_CHOICE);
    }

    private void resolveTorJavaScript(final android.content.DialogInterface source,
                                      final boolean enabled, final boolean allowInitialLoad) {
        // Dialog callbacks are queued. A popup closed for pause/recreation must not
        // resolve or discard the selection belonging to a later popup.
        if (source != torJavaScriptDialog) return;
        // Clear the old dialog immediately: its asynchronous dismissal must not hide
        // a subsequent Review choice request or clear that newer dialog's reference.
        dismissTorJavaScriptDialog();
        torJavaScriptChoice = enabled ? JS_ON : JS_OFF;
        if (!allowInitialLoad) {
            cancelArchiveImport();
            initialNavigationPending = false;
            needsExplicitLoad = !isImport;
        }
        markInFlightDocumentScriptless();
        configureViewer();
        updateTorPanel();
        // An informed choice can complete the original untouched startup, never replay a loaded page.
        if (allowInitialLoad) {
            loadInitialPageIfReady();
        }
    }

    private void dismissTorJavaScriptDialog() {
        if (torJavaScriptDialog != null) {
            torJavaScriptDialog.setOnDismissListener(null);
            torJavaScriptDialog.dismiss();
            torJavaScriptDialog = null;
        }
    }

    /** A debugger checkpoint: pauses this request (oldest first) until STEP, DROP, RUN or invalidation. */
    private void runOrDebug(final ViewerRequestScope.Handle work, final String label, final boolean sent,
                            DebugRequestDetails inspection)
            throws InterruptedException, DropException, IOException {
        checkRequestActive(work);
        if (isI2pViewer()) {
            final var admission = work.debuggerAdmission();
            if (admission == null) throw new DebuggerFailure(R.string.i2p_debug_time_refused);
            boolean available = true;
            if (sent && debugger.canPause(admission)) {
                // The existing authenticated worker status arrives at most once per second.
                // Wait only on this request thread, within a fixed observation window.
                final long until = SystemClock.elapsedRealtime() + 2_000;
                do {
                    checkRequestActive(work);
                    available = responseTimeAvailable(work);
                    if (available || !debugger.canPause(admission)) break;
                    Thread.sleep(25);
                } while (SystemClock.elapsedRealtime() < until);
            }
            final var decision = debugger.awaitAdmitted(admission, label, sent, SystemClock.uptimeMillis(),
                    () -> work.isCurrent() && isSafeContext(context), available);
            checkRequestActive(work);
            if (decision == RequestDebugger.Decision.DROP) throw new DropException();
            if (decision == RequestDebugger.Decision.UNAVAILABLE)
                throw new DebuggerFailure(R.string.i2p_debug_time_refused);
            return;
        }
        if (isSafeContext(context) && debugger.isPausing()) {
            final var decision = debugger.await(work, label, sent, SystemClock.uptimeMillis(),
                    () -> work.isCurrent() && isSafeContext(context), inspection);
            checkRequestActive(work);
            if (decision == RequestDebugger.Decision.DROP) throw new DropException();
        }
        checkRequestActive(work);
    }

    private static boolean responseTimeAvailable(final ViewerRequestScope.Handle work) {
        final var timing = work.requestTiming();
        if (timing == null || work.isNativeTiming()) return false;
        final var observed = timing.snapshot();
        return observed.sessionMs > 0 && (observed.kind == I2pRequestTiming.Kind.RELEASED
                || observed.kind == I2pRequestTiming.Kind.CONNECTION && observed.idleMs > 0 && observed.activeMs > 0);
    }

    private static final class DebuggerFailure extends IOException {
        final int reason;
        DebuggerFailure(int reason) { super("I2P inspection unavailable"); this.reason = reason; }
    }

    /** Debug console text for a DROP; after sending, only the response is discarded. */
    private static String dropStatus(final RequestDebugger.Pause pause) {
        return "DEBUG: DROP - " + pause.label + ": " + (pause.sent
                ? "the response is discarded; the request was already sent."
                : "the paused request will not be sent.");
    }

    /** Both DROP controls run on the UI thread; keep confirmation after a main-page error starts. */
    private void processDebugDrop(final RequestDebugger.Pause pause) {
        if (!isSafeContext(context)) return;
        final String message = dropStatus(pause);
        final var item = updateConsoleLog(message, isNymViewer()
                ? (pause.sent ? WebConsoleItem.Phase.RESPONSE : WebConsoleItem.Phase.BEFORE_SEND) : null);
        if (debugDropFeedback.size() == 20) debugDropFeedback.remove(0);
        debugDropFeedback.add(item); // retain the original timestamp and request label
        status.setText(message);
    }

    /** STEP/DROP/RUN are available exactly while a request is paused. */
    private void putDebugControls() {
        final boolean paused = debugger.pendingCount() > 0;
        buttonMap.put(actionStep, paused);
        buttonMap.put(actionDrop, paused);
        buttonMap.put(actionRun, paused);
    }

    /** RUN (panel or prompt): release every paused request and turn pausing off, visibly. */
    private void runAllAndStopPausing() {
        debugger.run();
        processStatus("DEBUG: RUN - all paused requests continue; no further pauses.");
        // The switch listener releases again (idempotent) and disables the controls.
        if (enableDebugSwitch.isChecked()) enableDebugSwitch.setChecked(false);
    }

    private String pausedLabel(RequestDebugger.Pause pause) {
        String label = pause.label;
        if (nymViewerLayout != null && pause.details != null) {
            final var request = android.net.Uri.parse(pause.details.url());
            final var page = android.net.Uri.parse(viewerDestinationUrl());
            if (request.getHost() != null && request.getHost().equalsIgnoreCase(page.getHost())
                    && request.getPort() == page.getPort() && java.util.Objects.equals(request.getScheme(), page.getScheme())) {
                final String path = ViewerPresentation.displayPath(pause.details.url());
                label = pause.details.method() + " " + (path.isEmpty() ? "/" : path);
            }
        }
        return pause.sent ? getString(R.string.debug_paused_response, label) : label;
    }

    /** UI thread: reflects the queue and keeps the 60-second prompt on the current oldest pause. */
    private void refreshDebugControls() {
        if (!isSafeContext(context)) return;
        if (usesPageWait() && resumed) syncPageWait();
        putDebugControls();
        // One snapshot of the live paused checkpoints feeds the head, the count and the queue rows, so they cannot disagree.
        final var queue = debugger.queue();
        final var head = queue.isEmpty() ? null : queue.get(0);
        if (nymViewerLayout != null) {
            nymViewerLayout.inspection.queueChanged(queue);
            nymViewerLayout.showQueue(queue.size());
            nymViewerLayout.showNext(head == null ? "" : pausedLabel(head));
        }
        // Reload (which cancels paused work) stays reachable while a load is held by the debugger.
        if (!queue.isEmpty()) buttonMap.put(actionReload, true);
        adjustButtonMap();
        if (compactDebugger != null) {
            compactDebugger.showPaused(head == null ? "" : head.label, head != null && head.sent);
        } else if (head != null && nymViewerLayout == null) {
            final int count = queue.size();
            final String next = head.sent ? getString(R.string.debug_paused_response, head.label) : head.label;
            ViewerUrlBreaks.show(debugPausedView, getResources().getQuantityString(R.plurals.debug_paused_head, count, count, next), ViewerUrlBreaks.Kind.URL, true);
            debugPausedView.setVisibility(VISIBLE);
        } else {
            debugPausedView.setVisibility(GONE);
        }
        final var rows = new java.util.ArrayList<String>();
        for (final var pause : queue) rows.add(pausedLabel(pause));
        ViewerPresentation.showQueue(findViewById(R.id.main), rows);
        refreshI2pDebugTime(head);
        if (compactDebugger != null) compactDebugger.render();
        if (debugPromptActive() && !debugger.isPaused(promptedPause)) dismissDebugPrompt();
        debugSnoozedUntil.keySet().removeIf(pause -> !debugger.isPaused(pause));
        if (debugPromptActive()) return; // a visible prompt keeps its pause until it is answered or ends
        if (head == null) {
            promptScheduledFor = null;
            if (debugPromptCheck != null) debugPromptHandler.removeCallbacks(debugPromptCheck);
        } else if (head != promptScheduledFor) {
            final Long snoozed = debugSnoozedUntil.get(head);
            scheduleDebugPrompt(head, Math.max(head.pausedAt + debugPromptDelayMs, snoozed == null ? 0 : snoozed));
        }
    }

    private String debugPromptMessage(final RequestDebugger.Pause pause) {
        final var message = getString(pause.sent ? R.string.debug_prompt_message_sent : R.string.debug_prompt_message, pause.label)
                + "\n\n" + getString(R.string.debug_prompt_run_effect);
        return isI2pViewer() ? message + "\n\n" + i2pDebugTime(pause).text : message;
    }

    private record DebugTime(String text, boolean finalSeconds) { }

    /** Presentation only: no countdown value changes a debugger, route or Call state. */
    private DebugTime i2pDebugTime(final RequestDebugger.Pause pause) {
        if (pause == null || pause.admission == null || !(pause.admission.context() instanceof ViewerRequestScope.Handle work))
            return new DebugTime(getString(R.string.i2p_debug_time_unknown), false);
        final var timing = work.requestTiming();
        final var observed = timing == null ? null : timing.snapshot();
        if (observed == null || observed.kind == I2pRequestTiming.Kind.UNAVAILABLE || observed.kind == I2pRequestTiming.Kind.FAILED)
            return new DebugTime(getString(R.string.i2p_debug_time_unknown), false);
        final var session = getString(R.string.i2p_debug_session_time, remainingTime(observed.sessionMs));
        final String detail;
        long earliest = observed.sessionMs;
        int limit = R.string.i2p_debug_limit_session;
        if (work.isNativeTiming()) detail = getString(R.string.i2p_debug_native_time);
        else if (observed.kind == I2pRequestTiming.Kind.NOT_CONNECTED) detail = getString(R.string.i2p_debug_not_connected);
        else if (observed.kind == I2pRequestTiming.Kind.RELEASED) detail = getString(R.string.i2p_debug_released);
        else {
            detail = getString(R.string.i2p_debug_connection_time, remainingTime(observed.idleMs), remainingTime(observed.activeMs));
            if (observed.activeMs < earliest) { earliest = observed.activeMs; limit = R.string.i2p_debug_limit_active; }
            if (observed.idleMs < earliest) { earliest = observed.idleMs; limit = R.string.i2p_debug_limit_idle; }
        }
        final boolean warning = earliest <= 15_000;
        return new DebugTime((warning ? getString(R.string.i2p_debug_final_seconds) + "\n" : "")
                + detail + "\n" + session + "\n"
                + getString(R.string.i2p_debug_earliest, getString(limit), remainingTime(earliest))
                + "\n" + getString(R.string.i2p_debug_shared_warning), warning);
    }

    private static String remainingTime(long ms) {
        final long seconds = Math.max(0, ms + 999) / 1000;
        return String.format(java.util.Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60);
    }

    private void refreshI2pDebugTime(final RequestDebugger.Pause head) {
        if (i2pDebugTick != null) debugPromptHandler.removeCallbacks(i2pDebugTick);
        i2pDebugTick = null;
        if (i2pDebugTimeView == null) return;
        if (!isI2pViewer() || !resumed || head == null) {
            i2pDebugTimeView.setVisibility(GONE);
            if (compactDebugger != null) compactDebugger.closeTimeDisclosure();
            timedPause = null;
            return;
        }
        if (timedPause != head) {
            if (compactDebugger != null) compactDebugger.closeTimeDisclosure();
            timedPause = head;
            timeWarningAnnounced = false;
        }
        final var display = i2pDebugTime(head);
        i2pDebugTimeView.setText(display.text);
        i2pDebugTimeView.setVisibility(VISIBLE);
        i2pDebugTimeView.setTypeface(null, display.finalSeconds ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        final TextView timeMessage = compactDebugger == null ? null : compactDebugger.updateTimeDisclosure(display.text);
        if (display.finalSeconds && !timeWarningAnnounced) {
            timeWarningAnnounced = true;
            final TextView announcement = timeMessage == null ? i2pDebugTimeView : timeMessage;
            announcement.announceForAccessibility(getString(R.string.i2p_debug_final_seconds));
        }
        if (promptedPause == head) {
            if (debugPrompt != null) { debugPrompt.setMessage(debugPromptMessage(head)); ViewerPresentation.markDialogMessage(debugPrompt, debugPromptMessage(head)); }
            else if (debugPromptInline) ViewerPresentation.showInlinePrompt(findViewById(R.id.main), debugPromptMessage(head));
        }
        i2pDebugTick = () -> {
            if (resumed && isSafeContext(context)) refreshI2pDebugTime(debugger.head());
        };
        debugPromptHandler.postDelayed(i2pDebugTick, 1000);
    }

    private void scheduleDebugPrompt(final RequestDebugger.Pause pause, final long at) {
        if (debugPromptCheck != null) debugPromptHandler.removeCallbacks(debugPromptCheck);
        promptScheduledFor = pause;
        debugPromptCheck = () -> showDebugPrompt(pause);
        debugPromptHandler.postAtTime(debugPromptCheck, Math.max(at, SystemClock.uptimeMillis()));
    }

    /** Names the oldest paused request; nothing is sent or dropped unless the user chooses. */
    private void showDebugPrompt(final RequestDebugger.Pause pause) {
        if (!resumed || !isSafeContext(context) || debugPromptActive()
                || !debugger.isPaused(pause) || debugger.head() != pause) {
            // Re-evaluate for whatever is oldest now; nothing is lost by skipping this one.
            promptScheduledFor = null;
            if (resumed && isSafeContext(context) && !debugPromptActive()) refreshDebugControls();
            return;
        }
        promptedPause = pause;
        presentDebugPrompt(pause);
    }

    /** The prompt is drawn inline at the top of the open Debugger section (the templates), or as the dialog when that place is not in view. */
    private void presentDebugPrompt(final RequestDebugger.Pause pause) {
        final View root = findViewById(R.id.main);
        if (ViewerPresentation.inlinePromptVisible(root)) {
            debugPromptInline = true;
            ViewerPresentation.showInlinePrompt(root, debugPromptMessage(pause));
            return;
        }
        debugPrompt = new AlertDialog.Builder(this)
                .setTitle(R.string.debug_prompt_title)
                .setMessage(debugPromptMessage(pause))
                .setPositiveButton(R.string.debug_prompt_keep, (dialog, which) -> keepWaiting(pause))
                .setNegativeButton(R.string.debug_prompt_drop, (dialog, which) -> dropPrompted(pause))
                .setNeutralButton(R.string.debug_prompt_run, (dialog, which) -> runAllPrompted())
                .setOnCancelListener(dialog -> keepWaiting(pause))
                .create();
        ScreenCapturePolicy.showDialog(debugPrompt, this);
        ViewerPresentation.adaptDialog(debugPrompt, this); // presentation only: large-text breaks; the three answers are unchanged
        final var run = debugPrompt.getButton(AlertDialog.BUTTON_NEUTRAL);
        run.setContentDescription(getString(R.string.viewer_run_description));
        androidx.core.view.ViewCompat.setTooltipText(run, getString(R.string.viewer_run_description));
        final var drop = debugPrompt.getButton(AlertDialog.BUTTON_NEGATIVE);
        drop.setContentDescription(getString(R.string.debug_prompt_drop_description));
        androidx.core.view.ViewCompat.setTooltipText(drop, getString(R.string.debug_prompt_drop_description));
        ViewerPresentation.markDialogMessage(debugPrompt, debugPromptMessage(pause));
        ViewerPresentation.pinActions(debugPrompt, null); // the prompt scrolls; its three answers stay in view
    }

    /** The same answers whether asked inline or in the dialog. */
    private void dropPrompted(final RequestDebugger.Pause pause) {
        answeredDebugPrompt();
        if (debugger.drop(pause)) processDebugDrop(pause);
        refreshDebugControls();
    }

    private void runAllPrompted() {
        answeredDebugPrompt();
        runAllAndStopPausing();
        refreshDebugControls();
    }

    private boolean debugPromptActive() { return debugPrompt != null || debugPromptInline; }

    /**
     * Closing the Inspect pane (or opening it while a dialog is not up) moves the one pending question to where it can be seen: an inline
     * prompt whose place left the screen becomes the dialog. Same pause, same message, same answers; no timer is touched.
     */
    private void rehomeDebugPrompt() {
        final var pause = promptedPause;
        if (!debugPromptInline || pause == null) return;
        final View root = findViewById(R.id.main);
        if (ViewerPresentation.inlinePromptVisible(root)) return;
        debugPromptInline = false;
        ViewerPresentation.hideInlinePrompt(root);
        presentDebugPrompt(pause);
    }

    /** Keep waiting (or dismissing the prompt): this pause is asked about again after another interval. */
    private void keepWaiting(final RequestDebugger.Pause pause) {
        answeredDebugPrompt();
        debugSnoozedUntil.put(pause, SystemClock.uptimeMillis() + debugPromptDelayMs);
        refreshDebugControls();
    }

    private void answeredDebugPrompt() {
        clearDebugPrompt();
        promptScheduledFor = null;
    }

    private void clearDebugPrompt() {
        debugPrompt = null;
        promptedPause = null;
        if (debugPromptInline) {
            debugPromptInline = false;
            final View root = findViewById(R.id.main);
            if (root != null) ViewerPresentation.hideInlinePrompt(root);
        }
    }

    /** Pause/destroy: paused requests are invalidated anyway; no prompt may outlive the visit. */
    private void cancelDebugPrompt() {
        dismissDebugPrompt();
        if (i2pDebugTick != null) debugPromptHandler.removeCallbacks(i2pDebugTick);
        i2pDebugTick = null; timedPause = null;
        if (debugPromptCheck != null) debugPromptHandler.removeCallbacks(debugPromptCheck);
        promptScheduledFor = null;
        debugSnoozedUntil.clear();
    }

    private void dismissDebugPrompt() {
        final var prompt = debugPrompt;
        clearDebugPrompt();
        if (prompt != null) {
            prompt.setOnCancelListener(null);
            prompt.dismiss();
        }
    }

    private void processStatus(final String statusInfo) {
        processStatus(statusInfo, null);
    }

    private void processStatus(String statusInfo, WebConsoleItem.Phase phase) {
        processStatus(statusInfo, phase, false);
    }

    private void processStatus(String statusInfo, WebConsoleItem.Phase phase, boolean pageFinished) {
        WebActivity.this.runOnUiThread(() -> {
            if (isSafeContext(context)) {
                updateConsoleLog(statusInfo, phase);
                // The horizontal page status already announces a successful Direct load.
                status.setText(pageFinished && hasLoadedDirectPage() ? null : statusInfo);
            }
        });
    }

    private void prepareCookieNavigation(final String address, boolean redirect) {
        invalidateArchiveCapture();
        synchronized (navigationAdmission) {
            retireCaptures();
            redirectHandoffs.invalidate();
            requestScope.replaceWork();
            redirectCookieNotices.prepareNavigation(address);
            if (!isImport && renderer != null) {
                if (redirect) renderer.page.prepareRedirect();
                else renderer.page.prepare();
            }
        }
        redirectExpiryHandler.removeCallbacks(expireRedirects);
        wakeRequestWaiters();
        requestCounter = responseCounter = 0;
        pageLoaded = false;
        updatePageDisplay();
        printRequestCounter();
        hideCookieNotice();
    }

    private void onRedirectCookiesBlocked(final RedirectCookieNoticeState.Token token) {
        showCookieNotice(token, false);
    }

    private void onRedirectCookiesUsed(final RedirectCookieNoticeState.Token token) {
        showCookieNotice(token, true);
    }

    private void showCookieNotice(final RedirectCookieNoticeState.Token token, final boolean issued) {
        if (!redirectCookieNotices.isCurrent(token)) return;
        WebActivity.this.runOnUiThread(() -> {
            if (!isSafeContext(context) || isFinishing() || !resumed) return;
            if (!(issued ? redirectCookieNotices.claimIssued(token) : redirectCookieNotices.claim(token))) return;
            final View notice = findViewById(R.id.redirect_cookie_notice);
            final TextView text = notice.findViewById(R.id.info_view);
            text.setText(issued ? R.string.redirect_cookies_used : R.string.redirect_cookies_blocked);
            displayedCookieNotice = token;
            notice.removeCallbacks(dismissCookieNotice);
            notice.setBackgroundResource(R.drawable.background_violet);
            notice.setVisibility(VISIBLE);
            int duration = 5000;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                final var accessibility = getSystemService(AccessibilityManager.class);
                if (accessibility != null) {
                    duration = accessibility.getRecommendedTimeoutMillis(duration, AccessibilityManager.FLAG_CONTENT_TEXT);
                }
            }
            notice.postDelayed(dismissCookieNotice, duration);
        });
    }

    private void hideCookieNotice() {
        final View notice = findViewById(R.id.redirect_cookie_notice);
        if (notice != null) {
            notice.removeCallbacks(dismissCookieNotice);
            notice.setVisibility(GONE);
        }
        displayedCookieNotice = null;
    }

    private Call printRequestAndCreateCall(final WebViewRequest request, final boolean withTor,
                                          final RedirectCookieNoticeState.Token cookieNoticeToken,
                                          final ViewerRequestScope.Handle work, final CredentialLink initialLink) throws IOException {
        if (isSafeContext(context)) {
            final var headers = Headers.of(request.getHeaders()).newBuilder()
                    .removeAll(RedirectHandoffRegistry.HEADER).build();
            final var builtRequest = WebRequestUtils.build(
                    initialLink == null ? request.getUrl() : initialLink.original(),
                    request.getMethod(), headers, request.getBody());
            final var timing = work.requestTiming();
            final var okHttpRequest = initialLink != null
                    ? builtRequest.newBuilder().tag(CredentialLink.class, initialLink).build()
                    : timing == null ? builtRequest : builtRequest.newBuilder().tag(I2pRequestTiming.class, timing).build();
            final Renderer owner = renderer;
            final var lease = owner == null ? null : owner.lease;
            final var ready = withTor ? requireRendererTransport(owner) : null;
            if (!currentRenderer(owner) || lease == null || !lease.isCurrent()) throw new IOException("Route unavailable");
            final var i2p = isI2pViewer() ? i2pRendererRoute(owner.view) : null;
            final var client = rendererRequestClient(owner, withTor);
            final var redirectPolicy = isNymViewer() ? RedirectCookieUtils.RedirectPolicy.ADMITTED_NYM_HTTPS
                    : isI2pViewer() || (!withTor && !directVisit.original())
                            ? RedirectCookieUtils.RedirectPolicy.ADMITTED_HTTP_HTTPS
                    : RedirectCookieUtils.RedirectPolicy.SELECTED_CLIENT;
            final var call = RedirectCookieUtils.createCall(client, okHttpRequest, request.isForMainFrame(),
                    () -> requestUi(work, () -> onRedirectCookiesBlocked(cookieNoticeToken)),
                    () -> requestUi(work, () -> onRedirectCookiesUsed(cookieNoticeToken)),
                    hop -> {
                        final boolean confirmed = initialLink != null && okHttpRequest.url().equals(hop.url());
                        if (!permitsViewerDestination(confirmed ? initialLink.original() : hop.url().toString(),
                                confirmed ? initialLink : null)) throw new IOException("Destination refused");
                        if (!withTor && !isI2pViewer() && !isNymViewer())
                            directVisit.checkHop(hop.url(), () -> currentRenderer(owner) && owner.lease == lease
                                    && lease.isCurrent() && work.isCurrent());
                    },
                    () -> { checkRequestActive(work); if (!currentRenderer(owner) || owner.lease != lease || !lease.isCurrent()
                            || (ready != null && !ready.isCurrent()) || (isI2pViewer() && (i2p == null
                                || i2p != i2pRendererRoute(owner.view) || !i2p.isCurrent()))
                            || (isNymViewer() && rendererRequestClient(owner, false) != client)) throw new IOException("Route retired"); },
                    redirectPolicy);

            final var url = request.getUrl().toString();
            final var method = request.getMethod();
            final var userAgent = debugAgent(okHttpRequest.header("user-agent"));
            final String proxyInfo = debugProxy(client.proxy());

            requestUi(work, () -> {
                    if (nymViewerLayout != null) {
                        nymViewerLayout.inspection.latest(new DebugRequestDetails(method, url, userAgent, proxyInfo, null));
                        return;
                    }
                    requestUrl.setText(url);
                    requestType.setText(method);
                    requestUserAgent.setText(userAgent);
                    requestProxy.setText(proxyInfo);
            });

            return call;
        }
        return null;
    }

    private DebugRequestDetails nymRequestDetails(WebViewRequest request, String proxy) {
        if (!isNymViewer()) return null;
        return new DebugRequestDetails(request.getMethod(), request.getUrl().toString(),
                debugAgent(request.getHeaders().get("user-agent")), proxy, null);
    }

    private static String debugAgent(String value) { return value == null ? "-" : value; }

    private static String debugProxy(Proxy proxy) {
        return proxy == null || proxy.address() == null ? "-" : proxy.type().name() + ":" + proxy.address();
    }

    private void printResponse(final Response response, final ViewerRequestScope.Handle work) {
        if (isSafeContext(context)) {
            //if (debug) {
            final var contentType = response.header("content-type") == null ? "-" : response.header("content-type");
            final var contentLength = response.header("content-length") == null ? "-" : response.header("content-length");
            final var date = response.header("Date") == null ? "-" : response.header("Date");
            final var status = response.code() + ": " + response.message();

            requestUi(work, () -> {
                    responseLayout.setVisibility(VISIBLE);
                    responseContentType.setText(contentType);
                    responseContentLength.setText(contentLength);
                    responseCode.setText(status);
                    responseDate.setText(date);
            });
            //}
        }
    }

    private void initButtons() {
        if (isSafeContext(context)) {
            //init map
            buttonMap.put(actionStep, false);
            buttonMap.put(actionDrop, false);
            buttonMap.put(actionRun, false);
            buttonMap.put(actionReload, false);
            //init view
            adjustButton(actionStep, false);
            adjustButton(actionDrop, false);
            adjustButton(actionRun, false);
            adjustButton(actionReload, false);
        }
    }
    private void adjustButtonMap() {
        if (enableDebugSwitch.isChecked()) {
            for (Map.Entry<View, Boolean> entry : buttonMap.entrySet()) {
                adjustButton(entry.getKey(), entry.getValue());
            }
        }
    }

    private void adjustButton(View button, boolean enabled) {
        if (isSafeContext(context)) {
            ViewerPresentation.commandState(button, enabled); // the shared enabled look (alpha .6, not clickable)
            if (button == actionReload) {
                ViewerPresentation.syncInspectorBar(findViewById(R.id.main));
                if (isI2pViewer() && isZorro(this)) {
                    // Zorro places this command inside Inspect, outside the pinned Clear bar.
                    ViewerPresentation.commandState(findViewById(R.id.action_reload_command), enabled);
                }
            }
        }
    }

    private WebResourceResponse failedRequest() {
        return failedRequest(R.string.web_request_error);
    }

    private WebResourceResponse failedRequest(final int message) {
        return new WebResourceResponse("text/plain", "UTF-8", 502, "Request failed",
                Map.of("Cache-Control", "no-store"),
                new ByteArrayInputStream(getString(message).getBytes(StandardCharsets.UTF_8)));
    }

    /** The open console's empty text and its Copy command follow the row list (appended rows, replaced list). */
    private void syncConsoleDialogState(boolean appended, WebConsoleItem.Phase phase) {
        if (compactDebugger != null) compactDebugger.log.dataChanged();
        if (consoleDialog == null || consoleLogDialogAdapter == null) return;
        if (nymConsoleUi != null) {
            nymConsoleUi.rowsChanged(appended, phase);
            return;
        }
        consoleLogDialogAdapter.notifyDataSetChanged();
        final View empty = consoleDialog.findViewById(R.id.console_empty);
        if (empty != null) empty.setVisibility(consoleLogItems.isEmpty() ? VISIBLE : GONE);
        ConsoleCopy.refresh(consoleDialog.findViewById(R.id.console_copy), consoleLogItems);
    }

    private void showConsoleDialog() {
        resetConsoleDialog();
        consoleDialog = new Dialog(context);
        consoleDialog.setTitle(R.string.viewer_console_log);
        if (isNymViewer()) {
            nymConsoleUi = new NymConsoleUi(this, consoleDialog);
            consoleLogDialogAdapter = nymConsoleUi.adapter();
        } else {
            consoleDialog.setContentView(skinLayout(this, R.layout.webview_console_dialog));
            final RecyclerView log = consoleDialog.findViewById(R.id.dialog_console_log);
            log.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
            consoleLogDialogAdapter = new WebConsoleRecycleAdapter(consoleLogItems);
            log.setAdapter(consoleLogDialogAdapter);
            final TextView subtitle = consoleDialog.findViewById(R.id.console_subtitle);
            subtitle.setText(switch (viewerRoute()) {
                case DIRECT -> R.string.console_subtitle_direct;
                case TOR -> R.string.console_subtitle_tor;
                case I2P -> R.string.console_subtitle_i2p;
                case NYM -> R.string.nym_route_name;
            });
        }
        consoleDialog.setCanceledOnTouchOutside(true);

        consoleDialog.findViewById(R.id.close).setOnClickListener(v1 -> {
            resetConsoleDialog();
        });

        consoleDialog.setOnCancelListener(dialogLocal -> {
            resetConsoleDialog();
        });

        consoleLogDialogAdapter.notifyDataSetChanged();
        consoleDialog.findViewById(R.id.console_empty).setVisibility(consoleLogItems.isEmpty() ? VISIBLE : GONE);
        // SPEC B-5a: the explicit Copy console log command, both skins. The row list is the one the dialog shows; the guard is the viewer's own safe context.
        final var clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        final var consoleDialogNow = consoleDialog;
        ConsoleCopy.bind(consoleDialog.findViewById(R.id.console_copy), consoleLogDialogAdapter::displayedRows,
                () -> consoleDialog == consoleDialogNow && consoleDialogNow.isShowing() && isSafeContext(context),
                clipboard == null ? null : clipboard::setPrimaryClip);
        final View consoleBack = consoleDialog.findViewById(R.id.console_back);
        if (consoleBack != null) consoleBack.setOnClickListener(v1 -> resetConsoleDialog());

        if (nymConsoleUi == null) {
            WindowManager.LayoutParams params = consoleDialog.getWindow().getAttributes();
            params.width = ViewGroup.LayoutParams.MATCH_PARENT;
            params.height = ViewGroup.LayoutParams.MATCH_PARENT;
            consoleDialog.getWindow().setAttributes(params);
        }
        ScreenCapturePolicy.showDialog(consoleDialog, this);
        if (nymConsoleUi != null) nymConsoleUi.resize();
    }
    private void resetConsoleDialog() {
        final var closing = consoleDialog;
        consoleDialog = null;
        consoleLogDialogAdapter = null;
        if (nymConsoleUi != null) nymConsoleUi.close();
        nymConsoleUi = null;
        if (closing != null) closing.dismiss();
    }

    private void printRequestCounter() {
        if (isSafeContext(context)) {
            WebActivity.this.runOnUiThread(() -> {
                // The count, its spoken name ("Inspect, N requests") and the skins' request displays are one presentation write.
                ViewerPresentation.showRequestCount(findViewById(R.id.main), requestCounter, routeName());
            });
        }
    }

    protected WebView getWebView() {
        return webView;
    }

    @Override
    protected void onArchiveSelected(android.net.Uri uri) {
        if (viewerProviderFailed()) return;
        // A new selection invalidates every old dialog, even if the replacement later fails.
        dismissArchiveDetails(); archiveLinks.dismiss(); cancelArchiveChild(0); closeLocalRead();
        super.onArchiveSelected(uri);
        if (archiveFormBlocked) syncScene();
    }

    private void showArchiveDetails() {
        if (!resumed || !isImport || archiveCommitted == null || !isSafeContext(this)
                || (!archiveFormBlocked && (webView == null || webView.getVisibility() != VISIBLE))) return;
        dismissArchiveDetails();
        final CharSequence status = ((TextView) findViewById(R.id.archive_links_status)).getText();
        final String message = getString(R.string.archive_snapshot_notice)
                + (android.text.TextUtils.isEmpty(status) ? "" : "\n\n" + status);
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.viewer_details_short).setMessage(message)
                .setPositiveButton(R.string.close, (d, which) -> d.dismiss()).create();
        archiveDetailsDialog = dialog;
        dialog.setOnDismissListener(d -> { if (archiveDetailsDialog == d) archiveDetailsDialog = null; });
        ScreenCapturePolicy.showDialog(dialog, this);
        ViewerPresentation.pinActions(dialog, null);
    }

    private void dismissArchiveDetails() {
        final AlertDialog dialog = archiveDetailsDialog;
        archiveDetailsDialog = null;
        if (dialog != null) dialog.dismiss();
    }

    private void installPrivateStatusStrip() {
        final View root = findViewById(R.id.main);
        var strip = PrivateViewerStatusStrip.find(root);
        final boolean zorro = isZorro(this);
        if (strip == null) strip = new PrivateViewerStatusStrip(root, zorro, isI2pViewer());
        final boolean direct = viewerRoute() == ViewerRoute.DIRECT;
        strip.setDirect(direct);
        if (!isI2pViewer()) {
            final boolean detailsShortcut = direct
                    || zorro && getResources().getConfiguration().fontScale >= ViewerPresentation.LARGEST_TEXT;
            strip.bindRouteAction(detailsShortcut ? anchor -> findViewById(R.id.viewer_network_details_toggle).performClick() : null);
        }
    }

    protected final void bindI2pStatusDetails(java.util.function.Consumer<View> open) {
        final var strip = PrivateViewerStatusStrip.find(findViewById(R.id.main));
        if (strip != null) strip.bindRouteAction(open);
    }

    protected boolean initialEntryAllowed() { return true; }
    protected int initialEntryRefusalMessage() {
        return ViewerDestination.classifyUrl(url).kind() == ViewerDestination.Kind.UNSUPPORTED_I2P
                ? R.string.destination_i2p_unsupported : R.string.destination_invalid;
    }
    protected boolean initialNavigationAllowed() { return true; }
    @Override protected boolean shouldStartTor() {
        return !viewerProviderFailed() && !isNymViewer() && !isImport && entryAdmitted;
    }
    int archiveReadersForTests() { final var owners = snapshotOwners(); return owners == null ? 0 : owners.status().readers; }
    void continueArchiveChildForTests() { progressArchiveChild(pendingChild); }

    private void showOnionOverride() {
        if (viewerProviderFailed() || !resumed || !isSafeContext(this) || !onionOverridePending
                || onionOverrideDialog != null) return;
        final String destination = url;
        // The design's composition (destination well, question, the complete warning; B pins its first sentence above Open): the same decision and listeners.
        onionOverrideDialog = ViewerPresentation.onionDialog(this, destination, (dialog, which) -> {
                    if (!resumed || dialog != onionOverrideDialog || !onionOverridePending || !destination.equals(url)) return;
                    onionOverridePending = false; onionOverrideDialog = null;
                    isTorEnabled = true; entryAdmitted = true; initialNavigationPending = true;
                    loadedNotices.bindTorWarning();
                    installPrivateStatusStrip();
                    retireRenderer(renderer);
                    if (ensureRenderer()) configureViewer();
                    if (viewerProviderAvailable() || archiveRendererStartupPending()) beginTorObservation();
                    loadInitialPageIfReady();
                }, (dialog, which) -> {
                    onionOverridePending = false; onionOverrideDialog = null; finish();
                }, dialog -> { onionOverridePending = false; onionOverrideDialog = null; finish(); });
        ViewerPresentation.consentIcon(onionOverrideDialog, this, isZorro(this), ViewerPresentation.Consent.ONION);
        ScreenCapturePolicy.showDialog(onionOverrideDialog, this);
        ViewerPresentation.consentBody(onionOverrideDialog, this, isZorro(this), ViewerPresentation.Consent.ONION);
    }

    @Override protected ArchiveSnapshotOwners.Committed acceptArchiveSnapshot(ArchiveSnapshotOwners.Ready ready) throws IOException {
        if (!isImport || !resumed || !isSafeContext(this) || !ensureRenderer()) throw new IOException("Archive renderer unavailable");
        cancelArchiveChild(0);
        if (!ready.reader.attach()) throw new IOException("Archive reader retired");
        final var owner = renderer;
        owner.readers.add(ready.reader);
        archivePath = Uri.fromFile(ready.snapshot.file).toString();
        try {
            configureViewer(); owner.view.setVisibility(VISIBLE);
            owner.view.loadUrl(Uri.fromFile(ready.snapshot.file).toString());
            final var committed = ready.commit();
            archiveSuspended = false;
            archiveFormBlocked = false;
            return committed;
        } catch (RuntimeException | IOException failure) {
            retireRenderer(owner); archivePath = archiveCommitted == null ? null : Uri.fromFile(archiveCommitted.snapshot.file).toString();
            throw new IOException("Archive display refused", failure);
        }
    }
    @Override protected void archiveCommittedChanged() {
        if (archiveLinks == null) return;
        archiveLinks.replace(archiveCommitted == null ? null : archiveCommitted.snapshot.document);
        ViewerPresentation.restoreSnapshotLinkFace(findViewById(R.id.main));
        // One shared owner of the import header (the host fixtures call the same method): nothing committed claims no source or file name.
        ViewerPresentation.showArchiveHeader(findViewById(R.id.main), archiveCommitted == null ? null
                : getString(R.string.destination_offline_snapshot) + "\n"
                + DestinationLabels.savedSource(this, archiveCommitted.snapshot.document.sourceKind),
                archiveCommitted == null ? null : archiveCommitted.snapshot.name);
        archiveRecovery(archiveCommitted == null ? 0 : archiveSuspended ? R.string.archive_recovery_not_shown : 0);
    }
    @Override protected void onImportArchive() {
        if (!viewerProviderFailed()) super.onImportArchive();
    }

    private void showBlockedArchiveForm(Renderer owner, String path) {
        if (!currentRenderer(owner) || archiveCommitted == null || pendingChild != null || archiveImportPending()
                || !isSafeContext(this) || path == null || !path.equals(archivePath)) return;
        archiveFormBlocked = true;
        dismissArchiveDetails();
        archiveLinks.dismiss();
        if (!retireRenderer(owner)) {
            archiveDisplayFailed();
            return;
        }
        archiveRecovery(0);
    }

    @Override protected void archiveDisplayFailed() { archiveRecovery(R.string.archive_display_failed); }
    private void archiveRecovery(int message) {
        if (showingTerminalProviderFailure()) {
            syncScene();
            return;
        }
        final TextView text = findViewById(R.id.archive_recovery_status);
        if (message != 0) text.setText(message);
        // One shared owner of the recovery panel's visibility rules (the host fixtures call the same method).
        final boolean formBlocked = archiveFormBlocked && pendingChild == null && archiveCommitted != null;
        ViewerPresentation.showArchiveRecovery(findViewById(R.id.main), isImport && !formBlocked && (message != 0
                        || archiveCommitted != null && renderer == null && !archiveRendererStartupPending()),
                archiveCommitted != null, pendingChild != null);
        if (formBlocked || formRecovery != null) {
            syncScene();
            if (formRecovery != null) formRecovery.setOutcome(message);
        }
        // Presentation of the existing Import command (the same click as the page pane's), reachable from the recovery panel.
        findViewById(R.id.archive_import_again).setOnClickListener(v -> onImportArchive());
    }
    private void closeLocalRead() {
        if (localRead != null) { localRead.close(); localRead = null; }
    }
    private void displayCommittedArchive() {
        if (!isImport || viewerProviderFailed() || archiveCommitted == null || pendingChild != null
                || rendererDestructionFailed) return;
        if (archiveFormBlocked && (localRead != null || archiveImportPending())) return;
        if (currentRenderer(renderer) && Uri.fromFile(archiveCommitted.snapshot.file).toString().equals(archivePath)
                && webView.getVisibility() == VISIBLE) { archiveRecovery(0); return; }
        closeLocalRead();
        final var committed = archiveCommitted;
        final ArchiveSnapshotOwners.ReadRequest request;
        try { request = snapshotOwners().prepareReader(committed); }
        catch (IOException failure) { archiveDisplayFailed(); return; }
        localRead = request;
        if (archiveFormBlocked) syncScene();
        childHandler.post(new LocalCompletion(new WeakReference<>(this), committed, request));
    }
    private static final class LocalCompletion implements Runnable {
        final WeakReference<WebActivity> activity;
        final ArchiveSnapshotOwners.Committed committed;
        final ArchiveSnapshotOwners.ReadRequest request;
        LocalCompletion(WeakReference<WebActivity> activity, ArchiveSnapshotOwners.Committed committed, ArchiveSnapshotOwners.ReadRequest request) {
            this.activity = activity; this.committed = committed; this.request = request;
        }
        @Override public void run() {
            final var target = activity.get();
            if (target == null || !isSafeContext(target) || target.localRead != request || target.archiveCommitted != committed) { request.close(); return; }
            if (request.failure() != null) { target.closeLocalRead(); target.archiveDisplayFailed(); return; }
            if (!target.resumed || target.archiveRendererStartupPending()) {
                target.childHandler.postDelayed(this, 20); return;
            }
            final var reader = request.take();
            if (reader == null) { target.childHandler.postDelayed(this, 20); return; }
            target.localRead = null;
            if (!target.ensureRenderer() || !reader.attach()) { reader.close(); target.archiveDisplayFailed(); return; }
            final var owner = target.renderer;
            owner.readers.add(reader);
            target.archivePath = Uri.fromFile(committed.snapshot.file).toString();
            try {
                target.configureViewer(); owner.view.setVisibility(VISIBLE); target.syncScene();
                owner.view.loadUrl(Uri.fromFile(committed.snapshot.file).toString());
                target.archiveSuspended = false;
                target.archiveFormBlocked = false;
                target.archiveRecovery(0);
            } catch (RuntimeException failure) { target.retireRenderer(owner); target.archiveDisplayFailed(); }
        }
    }
    private final class PendingChild {
        final long epoch = ++childEpoch;
        final ArchiveSnapshotOwners.Committed committed = archiveCommitted;
        final String destination;
        final NativeRouteIdentity.Policy policy;
        long generation;
        TorController.ReadyRoute ready;
        NativeFormProxyCoordinator.Observation observation;
        TorController.Listener listener;
        PendingChild(String destination, NativeRouteIdentity.Policy policy) { this.destination = destination; this.policy = policy; }
    }
    private boolean currentChild(PendingChild operation) {
        return operation != null && pendingChild == operation && operation.epoch == childEpoch && resumed
                && archiveCommitted == operation.committed && isSafeContext(this);
    }
    private void cancelArchiveChild(int message) {
        final var operation = pendingChild; pendingChild = null; childEpoch++;
        if (operation != null) {
            if (operation.observation != null) operation.observation.close();
            if (operation.listener != null) torController.removeListener(operation.listener);
        }
        if (isImport && archiveLinks != null && (message != 0 || operation != null)) {
            final int visibleMessage = message == 0 && archiveSuspended ? R.string.archive_recovery_not_shown : message;
            archiveRecovery(visibleMessage);
        }
    }
    private void openArchiveLink(String destination, NativeRouteIdentity.Policy policy) {
        if (!resumed || archiveCommitted == null || pendingChild != null) return;
        if (!ArchiveChildRoute.permits(destination, policy)) {
            Toast.makeText(this, R.string.destination_invalid, Toast.LENGTH_LONG).show(); return;
        }
        // A confirmed visit supersedes any queued local display, even if its renderer is already gone.
        closeLocalRead();
        if (policy != (isTorEnabled ? NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION : NativeRouteIdentity.Policy.DIRECT_HTTP)) {
            archiveSuspended = true;
            if (!retireRenderer(renderer)) { archiveDisplayFailed(); return; }
        }
        final var operation = new PendingChild(destination, policy); pendingChild = operation;
        archiveRecovery(R.string.archive_child_preparing);
        operation.observation = nativeFormsProxy.observeAvailability(() -> progressArchiveChild(operation));
        if (policy == NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION) {
            torController.start(); operation.generation = torController.snapshot().generation;
            operation.listener = snapshot -> {
                if (!currentChild(operation)) return;
                if (snapshot.generation != operation.generation || snapshot.state == TorController.State.FAILED) {
                    cancelArchiveChild(R.string.archive_child_cancelled); return;
                }
                progressArchiveChild(operation);
            };
            torController.addListener(operation.listener);
        }
        progressArchiveChild(operation);
    }
    private void progressArchiveChild(PendingChild operation) {
        if (!currentChild(operation)) return;
        if (operation.policy == NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION) {
            if (torController.snapshot().generation != operation.generation) { cancelArchiveChild(R.string.archive_child_cancelled); return; }
            if (torController.snapshot().state != TorController.State.READY) return;
            try {
                if (operation.ready == null) operation.ready = torController.requireReadyRoute();
                if (!operation.ready.isCurrent()) throw new IOException("Retired child transport");
            } catch (IOException failure) { cancelArchiveChild(R.string.archive_child_cancelled); return; }
        }
        final var availability = nativeFormsProxy.availability();
        if (availability == NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED
                || availability == NativeFormProxyCoordinator.Availability.QUARANTINED
                || availability == NativeFormProxyCoordinator.Availability.FAILED) {
            cancelArchiveChild(R.string.archive_child_cancelled); return;
        }
        if (availability != NativeFormProxyCoordinator.Availability.IDLE && availability != NativeFormProxyCoordinator.Availability.READY) return;
        if (deferChildLaunchForTests) return;
        Intent intent;
        try { intent = ArchiveOnlineActivity.intent(this, operation.destination, operation.policy, operation.ready); }
        catch (IOException failure) { cancelArchiveChild(R.string.archive_child_cancelled); return; }
        cancelArchiveChild(0); // One current confirmation is consumed before entering another Activity.
        try {
            final var beforeLaunch = beforeArchiveChildLaunchForTests;
            if (beforeLaunch != null) beforeLaunch.accept(intent);
            startActivity(intent);
        }
        catch (RuntimeException failure) { ArchiveOnlineActivity.revoke(intent); archiveRecovery(R.string.archive_child_cancelled); }
    }


    static class DropException extends RuntimeException {
    }
}
