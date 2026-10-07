package crypto.crab.app.purl.ui.web;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;

import static crypto.crab.app.purl.utils.TextUtils.DD_MM_YY_HH_MM_DATE_FORMAT;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SafeBrowsingResponse;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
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

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.utils.RedirectCookieUtils;
import crypto.crab.app.purl.utils.WebResponseUtils;
import crypto.crab.app.purl.utils.WebRequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.Call;
import okhttp3.Headers;
import okhttp3.Response;

/**
 * Created by Iam on 05.07.2024.
 */
public class WebActivity extends WebViewExportActivity {

    public static final String URL_TO_LOAD_IN_WEBVIEW = "crypto.crab.app.purl.URL_TO_LOAD_IN_WEBVIEW";
    private static final String DEFAULT_URL = "https://check.torproject.org";
    private View addAddress;
    private TextView urlView;
    private TextView loadingView;
    private WebView webView;
    private ImageView torStatus;
    private TextView requestCounterView;
    /** P-029: paused checkpoints (oldest request first); never released by elapsed time. */
    private RequestDebugger debugger;
    private RequestDebugger.Pause promptedPause;
    private RequestDebugger.Pause promptScheduledFor;
    private AlertDialog debugPrompt;
    private final Handler debugPromptHandler = new Handler(Looper.getMainLooper());
    /** Keep waiting: when each pause may be asked about again (UI thread only). */
    private final java.util.IdentityHashMap<RequestDebugger.Pause, Long> debugSnoozedUntil = new java.util.IdentityHashMap<>();
    private TextView debugPausedView;
    private Runnable debugPromptCheck;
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
    private Button actionReload;

    private View consoleLayout;
    private Dialog consoleDialog;
    private RecyclerView consoleLogPreview;
    private TextView status;

    private SwitchCompat enableDebugSwitch;

    private boolean showDebug;
    private RequestInspectorWebViewClient webViewClient;

    private int requestCounter, responseCounter;
    private boolean pageLoaded;

    private Map<Button, Boolean> buttonMap;

    // Keep the last 20 DROP confirmations through page-start/error callbacks in this Activity.
    private final List<WebConsoleItem> debugDropFeedback = new ArrayList<>();
    private List<WebConsoleItem> consoleLogItems;
    private List<WebConsoleItem> consoleLogPreviewItems;
    private WebConsoleRecycleAdapter consoleLogPreviewAdapter;

    private WebConsoleRecycleAdapter consoleLogDialogAdapter;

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
    private final AppRequestMatcher requestMatcher = new AppRequestMatcher(this::onCaptureUnavailable);
    private final ViewerRequestScope requestScope = new ViewerRequestScope();
    private final RedirectHandoffRegistry<RetainedRedirect> redirectHandoffs =
            new RedirectHandoffRegistry<>(retained -> retained.work.finish());
    private final Handler redirectExpiryHandler = new Handler(Looper.getMainLooper());
    private final Runnable expireRedirects = () -> {
        redirectHandoffs.expire(SystemClock.uptimeMillis());
        scheduleRedirectExpiry();
    };
    private long observedTorGeneration = Long.MIN_VALUE;
    private final RedirectCookieNoticeState redirectCookieNotices = new RedirectCookieNoticeState();
    private RedirectCookieNoticeState.Token displayedCookieNotice;
    private final Runnable dismissCookieNotice = this::hideCookieNotice;
    private static final String STATE_NAVIGATION = "viewer.navigationAttempted";
    private static final String STATE_URL = "viewer.url";
    private static final String STATE_TOR_JAVASCRIPT = "viewer.torJavaScriptChoice";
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
    private int nativeFormsFailure;
    private long nativeFormsEpoch;
    private AlertDialog nativeFormsDialog;
    private AlertDialog nativeScriptDialog;
    private final Handler nativeFormsHandler = new Handler(Looper.getMainLooper());
    private Runnable nativeFormsTimeout;
    private final NativeFormProxyCoordinator nativeFormsProxy = NativeFormProxyCoordinator.getInstance();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        this.debugger = new RequestDebugger(() -> runOnUiThread(this::refreshDebugControls));
        this.showDebug = false;
        this.pageLoaded = false;
        this.requestCounter = 0;
        this.responseCounter = 0;
        this.buttonMap = new HashMap<>();
        lastJavaScriptPreference = SharedPreferencesUtils.isAppUseJavascript(context);

//        EdgeToEdge.enable(this);
        setContentView(R.layout.webview_activity);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        final View backButton = findViewById(R.id.back_arrow);
        addAddress =findViewById(R.id.add_address);
        urlView = findViewById(R.id.web_url);
        loadingView = findViewById(R.id.activity_web_view_loading);
        webView = findViewById(R.id.activity_web_view);
        // P-028: Tor viewers remove WebRTC before any page script runs.
        torScriptsContainable = !isTorEnabled || TorBrowserContainment.install(webView);
        final TextView cookieNotice = findViewById(R.id.redirect_cookie_notice).findViewById(R.id.info_view);
        cookieNotice.setText(R.string.redirect_cookies_blocked);
        cookieNotice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        torStatus = findViewById(R.id.tor_status);
        requestCounterView = findViewById(R.id.request_counter_value);

        addAddress.setOnClickListener(v -> {
            createSaveDialog(url, webView.getTitle());
        });

        if (isTorEnabled) {
            torStatus.setImageDrawable(AppCompatResources.getDrawable(context, R.drawable.circle_orange));
        } else {
            torStatus.setImageDrawable(AppCompatResources.getDrawable(context, R.drawable.circle_red));
        }

        setAdvancedLayout();

        Intent i = getIntent();
        if (i != null && i.getStringExtra(URL_TO_LOAD_IN_WEBVIEW) != null) {
            url = i.getStringExtra(URL_TO_LOAD_IN_WEBVIEW);

            urlView.setText(url);
            addAddress.setVisibility(VISIBLE);
            loadingView.setVisibility(VISIBLE);
            webView.setVisibility(GONE);

            findViewById(R.id.open_archive).setVisibility(GONE);
        }
        else {
            isImport = true;
            url = null;

            loadingView.setVisibility(GONE);
            webView.setVisibility(GONE);

            addAddress.setVisibility(GONE);
            findViewById(R.id.open_archive).setVisibility(VISIBLE);
            findViewById(R.id.open_archive).setOnClickListener(v -> {
                onImportArchive();
            });
        }

        if (savedInstanceState != null) {
            // Do not restore WebView history: restoration can resend navigation/form data.
            url = savedInstanceState.getString(STATE_URL, url);
            urlView.setText(url);
            navigationAttempted = savedInstanceState.getBoolean(STATE_NAVIGATION);
            initialNavigationPending = false;
            needsExplicitLoad = !isImport;
            torJavaScriptChoice = savedInstanceState.getInt(STATE_TOR_JAVASCRIPT, JS_UNDECIDED);
            nativeFormsConsent = savedInstanceState.getBoolean(STATE_NATIVE_FORMS);
            sessionJavaScriptEnabled = savedInstanceState.getBoolean(STATE_SESSION_JAVASCRIPT);
            lastJavaScriptPreference = savedInstanceState.getBoolean(STATE_LAST_JAVASCRIPT, lastJavaScriptPreference);
            if (torJavaScriptChoice != JS_ON && torJavaScriptChoice != JS_OFF) {
                torJavaScriptChoice = JS_UNDECIDED;
            }
        }
        findViewById(R.id.native_forms_enable).setOnClickListener(v -> {
            if (nativeFormsConsent && nativeFormsReady) {
                nativeFormsConsent = false;
                webView.stopLoading();
                refreshNativeForms();
            } else if (nativeFormsConsent) {
                routeAttemptAllowed = true;
                refreshNativeForms();
            } else showNativeFormsConfirmation();
        });
        findViewById(R.id.native_forms_javascript).setOnClickListener(v -> showNativeScriptExplanation(true));
        findViewById(R.id.native_forms_help).setOnClickListener(v -> showNativeScriptExplanation(false));
        findViewById(R.id.tor_retry).setOnClickListener(v -> {
            initialNavigationPending = false;
            needsExplicitLoad = !isImport;
            if ((!isTorEnabled || isTorReady) && !torRouteReady()) {
                routeAttemptAllowed = true;
                refreshNativeForms();
            } else torController.retry();
        });
        findViewById(R.id.tor_load_page).setOnClickListener(v -> loadPageExplicitly());
        findViewById(R.id.tor_javascript_choice).setOnClickListener(v -> {
            torJavaScriptChoice = JS_UNDECIDED;
            initialNavigationPending = false;
            needsExplicitLoad = !isImport;
            configureViewer();
            updateTorPanel();
            showTorJavaScriptChoice();
        });
        archiveLinks = new ArchiveLinksController(this, isTorEnabled,
                () -> resumed && isSafeContext(context), this::openArchiveLink);
        findViewById(R.id.archive_panel).setVisibility(isImport ? VISIBLE : GONE);
        archiveLinks.replace(null);
        configureViewer();

        backButton.setOnClickListener(v -> {
            getOnBackPressedDispatcher().onBackPressed();
        });
    }

    private void setAdvancedLayout() {
        final View advancedLayout = findViewById(R.id.advanced_layout);
        advancedLayout.setVisibility(GONE);
        TextView advancedLabel = findViewById(R.id.advanced_label);
        ImageView advancedIcon = findViewById(R.id.advanced_icon);

        final View advancedButton = findViewById(R.id.advanced);
        advancedButton.setOnClickListener(v-> {
            if (showDebug) {
                advancedLayout.setVisibility(GONE);
                advancedLabel.setText(R.string.advanced);
                advancedIcon.setImageResource(android.R.drawable.arrow_down_float);
                showDebug = false;
            }
            else {
                advancedLayout.setVisibility(VISIBLE);
                advancedLabel.setText(R.string.hide);
                advancedIcon.setImageResource(android.R.drawable.arrow_up_float);
                showDebug = true;
            }
        });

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
        enableDebugSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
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
        });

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

        initButtons();

        findViewById(R.id.console_log_label).setOnClickListener(v -> {
            showConsoleDialog();
        });


        consoleLogItems = new ArrayList<>();
        consoleLogPreviewItems = new ArrayList<>();

        consoleLayout = findViewById(R.id.console_layout);
        status = findViewById(R.id.status);

        final var layoutManager = new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false);
        consoleLogPreview = findViewById(R.id.console_log_preview);
        consoleLogPreview.setLayoutManager(layoutManager);
        consoleLogPreviewAdapter = new WebConsoleRecycleAdapter(consoleLogPreviewItems);
        consoleLogPreview.setAdapter(consoleLogPreviewAdapter);
        consoleLogPreviewAdapter.notifyDataSetChanged();
    }

    private WebConsoleItem updateConsoleLog(final String statusInfo) {
        final String date = DD_MM_YY_HH_MM_DATE_FORMAT.format(new Date());
        final var consoleItem = new WebConsoleItem(date, statusInfo);
        consoleLogItems.add(consoleItem);

        if (consoleLogPreviewItems.size() == 20) {
            consoleLogPreviewItems.remove(0);
        }
        consoleLogPreviewItems.add(consoleItem);

        WebActivity.this.runOnUiThread(() -> {
            if (showDebug) {
                consoleLogPreviewAdapter.notifyDataSetChanged();
                consoleLogPreview.scrollToPosition(consoleLogPreviewAdapter.getItemCount()-1);
            }
            if (consoleDialog != null && consoleLogDialogAdapter != null) {
                consoleLogDialogAdapter.notifyDataSetChanged();
            }
        });
        return consoleItem;
    }

    @Override
    public void onResume() {
        super.onResume();
        resumed = true;
        routeAttemptAllowed = true;
        requestScope.resume();
        redirectHandoffs.resume();
        // Apply a preference change before a previously paused document can resume scripts.
        redirectCookieNotices.resume();
        configureViewer();
        webView.onResume();
        updateTorPanel();
        showTorJavaScriptChoice();
        loadInitialPageIfReady();
    }

    @Override
    protected void onPause() {
        resumed = false;
        if (archiveLinks != null) archiveLinks.dismiss();
        if (afterTorBlank != null || explicitRouteWait) {
            // An interrupted scripted or explicit load is not resumed automatically (B-2).
            afterTorBlank = null;
            explicitRouteWait = false;
            initialNavigationPending = false;
            needsExplicitLoad = !isImport;
        }
        // A pending import is the user's request for this visit; returning later does not open it.
        suspendNativeForms();
        dismissNativeDialogs();
        cancelDebugPrompt();
        if (isTorEnabled && webView.getUrl() != null && webView.getProgress() < 100) {
            // P-028: a navigation in flight at pause may leave a document whose containment is
            // uncertain, so scripts wait for a new document and loading is an explicit action.
            // (A WebView that has never loaded anything has no document and may report progress 0.)
            torDocumentScriptless = true;
            initialNavigationPending = false;
            needsExplicitLoad = !isImport;
        }
        // Tor: no navigation may commit while scripts are paused off (it would miss the WebRTC removal).
        if (nativeFormsConsent || isTorEnabled) webView.stopLoading();
        retireCaptures();
        redirectHandoffs.pause();
        requestScope.pause();
        redirectExpiryHandler.removeCallbacks(expireRedirects);
        wakeRequestWaiters();
        if (isTorEnabled) webView.getSettings().setJavaScriptEnabled(false);
        redirectCookieNotices.pause();
        hideCookieNotice();
        webView.onPause();
        dismissTorJavaScriptDialog();
        super.onPause();
        resetConsoleDialog();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle state) {
        state.putBoolean(STATE_NAVIGATION, navigationAttempted);
        state.putString(STATE_URL, url);
        state.putInt(STATE_TOR_JAVASCRIPT, torJavaScriptChoice);
        state.putBoolean(STATE_NATIVE_FORMS, nativeFormsConsent);
        state.putBoolean(STATE_SESSION_JAVASCRIPT, sessionJavaScriptEnabled);
        state.putBoolean(STATE_LAST_JAVASCRIPT, lastJavaScriptPreference);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onDestroy() {
        if (archiveLinks != null) archiveLinks.dismiss();
        dismissNativeDialogs();
        cancelDebugPrompt();
        suspendNativeForms();
        dismissTorJavaScriptDialog();
        retireCaptures();
        redirectHandoffs.close();
        requestScope.close();
        redirectExpiryHandler.removeCallbacks(expireRedirects);
        wakeRequestWaiters();
        redirectCookieNotices.destroy();
        hideCookieNotice();
        webView.stopLoading();
        webView.getSettings().setBlockNetworkLoads(true);
        if (webView.getParent() instanceof ViewGroup) ((ViewGroup) webView.getParent()).removeView(webView);
        webView.destroy();
        nativeFormsProxy.releaseAfterDestroy(webView);
        super.onDestroy();
    }

    @Override
    protected void onTorStateChanged(TorController.Snapshot snapshot) {
        if (isTorEnabled && (snapshot.state != TorController.State.READY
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
            redirectCookieNotices.cancelNavigation();
            hideCookieNotice();
            webView.stopLoading();
        }
        updateTorPanel();
        refreshNativeForms();
        loadInitialPageIfReady();
    }

    /** Internal confirmed viewers also require a matching native route for direct browsing. */
    protected boolean requiresFixedNativeRoute() { return false; }

    private void loadInitialPageIfReady() {
        if (requiresFixedNativeRoute() && isTorEnabled && initialNavigationPending
                && torController.snapshot().state != TorController.State.READY) {
            initialNavigationPending = false;
            needsExplicitLoad = true;
            updateTorPanel();
        }
        if (resumed && !isImport && initialNavigationPending && !needsTorJavaScriptChoice()) {
            torProtectedRestCalls();
        }
    }

    private void loadPageExplicitly() {
        if (needsTorJavaScriptChoice()) {
            showTorJavaScriptChoice();
            return;
        }
        if (!isImport && (!isTorEnabled || isTorReady)) {
            restCalls(isTorEnabled);
        }
    }

    private void updateTorPanel() {
        final var snapshot = torController.snapshot();
        isTorReady = isTorEnabled && snapshot.state == TorController.State.READY;
        torStatus.setImageResource(!isTorEnabled ? R.drawable.circle_red
                : isTorReady ? R.drawable.circle_green
                : snapshot.state == TorController.State.STARTING ? R.drawable.circle_orange
                : R.drawable.circle_red);
        final var panel = findViewById(R.id.tor_connection_panel);
        final TextView message = findViewById(R.id.tor_connection_message);
        final var retry = findViewById(R.id.tor_retry);
        final var load = findViewById(R.id.tor_load_page);
        retry.setVisibility(GONE);
        load.setVisibility(GONE);
        panel.setVisibility(GONE);
        if (isImport) {
            // P-028: the archive itself is local; only its network links wait for the Tor route.
            if (!isTorEnabled || torRouteReady()) return;
            panel.setVisibility(VISIBLE);
            message.setText(routeBlockedMessage(snapshot));
            if (routeFailed(snapshot)) retry.setVisibility(VISIBLE);
            return;
        }
        if (isTorEnabled && !isTorReady) {
            panel.setVisibility(VISIBLE);
            loadingView.setVisibility(GONE);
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
            loadingView.setVisibility(GONE);
            message.setText(routeBlockedMessage(snapshot));
            if (routeFailed(snapshot)) retry.setVisibility(VISIBLE);
        } else if (needsExplicitLoad) {
            panel.setVisibility(VISIBLE);
            loadingView.setVisibility(GONE);
            message.setText(isTorEnabled ? R.string.tor_ready_load_explicitly : R.string.page_load_explicitly);
            load.setVisibility(VISIBLE);
        }
    }

    /** True when the Tor route is not merely preparing: only an explicit Retry (or resume) tries again. */
    private boolean routeFailed(final TorController.Snapshot snapshot) {
        if (!isTorEnabled) return nativeFormsFailure != 0;
        if (snapshot.state == TorController.State.STARTING) return false;
        return snapshot.state != TorController.State.READY || nativeFormsFailure != 0;
    }

    /** Explains why a Tor viewer's network loads are blocked; archive viewers keep showing the archive. */
    private int routeBlockedMessage(final TorController.Snapshot snapshot) {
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
            webViewClient = new RequestInspectorWebViewClient(webView, requestMatcher,
                    new RequestInspectorOptions(InspectorRequestCompat.SCRIPT)) {

                @Override
                public void onSafeBrowsingHit(final WebView view, final WebResourceRequest request, final int threatType, final SafeBrowsingResponse callback) {
                    super.onSafeBrowsingHit(view, request, threatType, callback);
                }

                @Override
                public boolean shouldOverrideUrlLoading(final WebView view, final WebResourceRequest request) {
                    if (isImport) {
                        // Native rows own online intent. Forms, refresh and links in the document
                        // cannot replace it; same-document fragment handling may stay inside WebView.
                        Toast.makeText(context, R.string.archive_use_links, Toast.LENGTH_SHORT).show();
                        return true;
                    }
                    if (!request.isForMainFrame()) return false;
                    // Internal/ambiguous loads must reach the interception gate unchanged.
                    // Browser callbacks cannot grant authority to fetch a reserved target.
                    if (hasRedirectMarker(request.getRequestHeaders())
                            || redirectHandoffs.requiresFetchToken(request.getUrl().toString())) return false;
                    final String scheme = request.getUrl().getScheme();
                    if ((isTorEnabled || requiresFixedNativeRoute()) && !torRouteReady()
                            && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
                        // P-028: e.g. a link from an imported archive must wait for the Tor route.
                        Toast.makeText(context, routeBlockedMessage(torController.snapshot()), Toast.LENGTH_LONG).show();
                        return true;
                    }
                    url = request.getUrl().toString();
                    urlView.setText(url);
                    prepareCookieNavigation(url);
                    addAddress.setVisibility(VISIBLE);
                    return false;
                }

                @Nullable
                @Override
                public WebResourceResponse shouldInterceptRequest(@NonNull final WebView view, @NonNull final WebViewRequest request) {
                    if (isImport) {
                        // This precedes retained responses, debugger admission and the HTTP adapter.
                        // Only the owned initial main file reaches the platform file/archive loader.
                        if (request.isForMainFrame() && "GET".equals(request.getMethod())
                                && request.getUrl().equals(archivePath)) return null;
                        return failedRequest(R.string.archive_use_links);
                    }
                    final var handoff = redirectHandoffs.claim(request.getHeaders(), request.getUrl(),
                            request.isForMainFrame(), request.getMethod(), SystemClock.uptimeMillis());
                    if (handoff.outcome == RedirectHandoffRegistry.Outcome.REJECT)
                        return failedRequest(R.string.web_redirect_unsupported);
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
                        cookieNoticeToken = redirectCookieNotices.requestStarted(
                                request.getUrl(), request.isForMainFrame(), request.isRedirect());
                        if (!local && request.isForMainFrame()
                                && redirectCookieNotices.isCurrent(cookieNoticeToken)) retireCaptures();
                        work = local ? null : request.isForMainFrame()
                                ? (redirectCookieNotices.isCurrent(cookieNoticeToken)
                                    ? requestScope.beginNavigation() : null)
                                : requestScope.beginRequest();
                    }
                    if (request.isForMainFrame()) {
                        WebActivity.this.runOnUiThread(() -> {
                            if (isSafeContext(context) && redirectCookieNotices.isCurrent(cookieNoticeToken)) {
                                // Native form POSTs skip shouldOverrideUrlLoading too.
                                if (!local) {
                                    url = request.getUrl();
                                    urlView.setText(url);
                                    addAddress.setVisibility(VISIBLE);
                                }
                                if (!RedirectCookieNoticeState.samePage(displayedCookieNotice, cookieNoticeToken)) {
                                    hideCookieNotice();
                                }
                            }
                        });
                    }
                    if (local) {
                        // Preserve platform handling without the inspector's full-request log.
                        return null;
                    }

                    if (requiresFixedNativeRoute() && !nativeFormsReady) {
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
                    requestUi(work, () -> { ++requestCounter; printRequestCounter(); });
                    final var method = request.getMethod();
                    final var address = request.getUrl();
                    boolean delivered = false;
                    boolean retained = false;
                    boolean nativeForwarded = false;
                    try {
                        checkRequestActive(work);
                        if (AppRequestMatcher.hasCaptureFailure(request)) {
                            if (!effectiveJavaScriptEnabled && nativeFormsConsent && !isImport
                                    && "POST".equals(method)) {
                                final long generation = torController.snapshot().generation;
                                final var selectedClient = withTor ? torController.requireReadyClient() : null;
                                requireNativeFormRoute(work);
                                requestStatus(work, getString(R.string.native_forms_preparing_request));
                                runOrDebug(work, method + " " + address, false);
                                requestUi(work, () -> {
                                    requestUrl.setText(address);
                                    requestType.setText(method);
                                    requestUserAgent.setText(request.getHeaders().getOrDefault("user-agent", "-"));
                                    requestProxy.setText(nativeFormsEndpoint == null ? "-" : "SOCKS:" + nativeFormsEndpoint);
                                    responseLayout.setVisibility(GONE);
                                });
                                runOrDebug(work, method + " " + address, false);
                                checkRequestTransport(work, withTor, generation, selectedClient);
                                requireNativeFormRoute(work);
                                requestStatus(work, getString(R.string.native_forms_sending));
                                // Returning null continues Chromium's ORIGINAL POST; no
                                // guessed/reconstructed body or second call is created.
                                nativeForwarded = true;
                                delivered = true;
                                return null;
                            }
                            requestUi(work, () -> showCaptureFailure(false));
                            return failedRequest(R.string.web_request_body_unavailable);
                        }
                        final var requestGeneration = torController.snapshot().generation;
                        final var requestClient = withTor ? torController.requireReadyClient() : null;
                        requestStatus(work, "Creating " + method + " request for " + address);
                        runOrDebug(work, method + " " + address, false);
                        final var call = printRequestAndCreateCall(request, withTor, cookieNoticeToken, work);
                        if (call == null || !work.registerCall(call)) throw new IOException("Request cancelled");
                        requestStatus(work, method + " request created for " + address);
                        runOrDebug(work, method + " " + address, false);
                        checkRequestTransport(work, withTor, requestGeneration, requestClient);
                        requestStatus(work, "Sending " + method + " request to " + address);
                        final var response = call.execute();
                        if (!work.ownResponse(response)) throw new IOException("Request cancelled");
                        checkRequestTransport(work, withTor, requestGeneration, requestClient);
                        requestStatus(work, "Received response for " + method + " from " + address);
                        printResponse(response, work);
                        runOrDebug(work, method + " " + address, true);
                        requestStatus(work, "Parsing response for " + method + " from " + address);
                        if (!WebResponseUtils.isSupportedStatus(response.code())) {
                            requestStatus(work, "Invalid HTTP code: " + response.code() + " dropping the response");
                            return failedRequest();
                        }
                        WebResponseUtils.requireDecodedBody(response);
                        final var contentType = WebResponseUtils.contentType(response.header("content-type"));
                        final var map = WebResponseUtils.responseHeaders(response.headers());
                        // Chromium adds the constructor MIME as Content-Type; adding it again
                        // exposes a duplicate field to scripts. Charset is supplied separately.
                        map.remove("Content-Type");

                        requestStatus(work, "Finished parsing response for " + method + " from " + address);
                        runOrDebug(work, method + " " + address, true);
                        checkRequestTransport(work, withTor, requestGeneration, requestClient);
                        if (hasRedirected(request.getUrl(), response)) {
                            if (!request.isForMainFrame() || !"GET".equals(response.request().method())) {
                                requestUi(work, () -> Toast.makeText(context, R.string.web_redirect_unsupported,
                                        Toast.LENGTH_SHORT).show());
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
                            // Destination bytes must never render beneath the original URL.
                            return new WebResourceResponse("text/plain", "UTF-8", 200, "OK",
                                    Map.of("Cache-Control", "no-store"), new ByteArrayInputStream(new byte[0]));
                        }
                        final var result = new WebResourceResponse(contentType.mimeType, contentType.charset, response.code(),
                                WebResponseUtils.reasonPhrase(response.message()), map, work.transferBody());
                        delivered = true;
                        requestStatus(work, "Response for " + method + " request from " + address + " was successfully finished.");
                        return result;
                    } catch (DropException dropped) {
                        requestStatus(work, method + " request for " + address + " was dropped!");
                    } catch (Exception error) {
                        requestStatus(work, method + " request for " + address + " failed: " + error.getMessage());
                        requestUi(work, () -> Toast.makeText(context, R.string.web_request_error, Toast.LENGTH_SHORT).show());
                    } catch (Error error) {
                        requestStatus(work, method + " request for " + address + " failed.");
                        Log.e("WebActivity", "Request processing failed");
                    } finally {
                        if (nativeForwarded || (!delivered && !retained)) work.finish();
                        debugger.forget(work);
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
                    // Notice identity is reserved before app loads and adopted at
                    // main-frame interception. This callback may arrive after the
                    // intercepted redirect: resetting here would allow duplicates.
                    if (isSafeContext(context)) {
                        if (view.getSettings().getJavaScriptEnabled()) {
                            // Inspector 1.1.4 uses this argument only for its URL log and
                            // the platform no-op callback. Injection uses the actual view.
                            // Recheck this contract when upgrading the dependency.
                            super.onPageStarted(view, "[redacted]", favicon);
                        }
                        WebActivity.this.runOnUiThread(() -> {
                            if (isSafeContext(context)) {
                                consoleLogItems.clear();
                                consoleLogPreviewItems.clear();
                                consoleLogItems.addAll(debugDropFeedback);
                                consoleLogPreviewItems.addAll(debugDropFeedback);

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
                    if (isSafeContext(context)) {
                        super.onPageFinished(view, url);
                        WebActivity.this.runOnUiThread(() -> {
                            if (isSafeContext(context)) {
                                if (afterTorBlank != null && resumed && "about:blank".equals(url)) {
                                    final Runnable then = afterTorBlank;
                                    afterTorBlank = null;
                                    torDocumentScriptless = false;
                                    then.run();
                                    return;
                                }
                                if (loadingView.getVisibility() != GONE) {
                                    loadingView.setVisibility(GONE);
                                    webView.setVisibility(VISIBLE);
                                }
                                putDebugControls();
                                buttonMap.put(actionReload, true);
                                adjustButtonMap();
                                adjustButton(actionReload, true);
                            }
                        });
                        processStatus("Loading of the webpage from " + url + " was finished!");
                        pageLoaded = true;
                    }
                }

                @Override
                public void doUpdateVisitedHistory(final WebView view, final String url, final boolean isReload) {
                    super.doUpdateVisitedHistory(view, url, isReload);
                    // P-028: a document committed while scripts are off (choice, pause or a pending
                    // route) never ran the WebRTC removal; scripts may only start in a new document.
                    if (isTorEnabled && !view.getSettings().getJavaScriptEnabled()) torDocumentScriptless = true;
                }

                @Override
                public boolean onRenderProcessGone(final WebView view, final RenderProcessGoneDetail detail) {
                    retireCaptures();
                    redirectHandoffs.close();
                    requestScope.close();
                    redirectExpiryHandler.removeCallbacks(expireRedirects);
                    wakeRequestWaiters();
                    return super.onRenderProcessGone(view, detail);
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
        if (withTor && (torController.requireReadyClient() != client
                || torController.snapshot().generation != generation)) throw new IOException("Tor connection changed");
        // P-028: nothing network-bound (e.g. an archive's iframe) loads before this viewer's Tor route.
        if (withTor && (!nativeFormsReady || !java.util.Objects.equals(nativeFormsEndpoint, nativeFormEndpoint())))
            throw new IOException("Tor browser route not ready");
    }

    private void requestUi(final ViewerRequestScope.Handle work, final Runnable update) {
        WebActivity.this.runOnUiThread(() -> {
            if (work.isCurrent() && isSafeContext(context)) update.run();
        });
    }

    private void requestStatus(final ViewerRequestScope.Handle work, final String message) {
        requestUi(work, () -> processStatus(message));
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
                requestUi(retained.work, () -> {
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
        if (!resumed || !isSafeContext(context)
                || (scriptNotice && !webView.getSettings().getJavaScriptEnabled())) return;
        final View notice = findViewById(R.id.request_body_failure_notice);
        if (notice.getVisibility() == VISIBLE) return;
        final TextView message = notice.findViewById(R.id.info_view);
        message.setText(R.string.web_request_body_unavailable);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        notice.setVisibility(VISIBLE);
    }

    private void retireCaptures() {
        final long epoch = captureEpoch.incrementAndGet();
        requestMatcher.clear();
        runOnUiThread(() -> {
            if (epoch != captureEpoch.get()) return;
            final View notice = findViewById(R.id.request_body_failure_notice);
            if (notice != null) notice.setVisibility(GONE);
        });
    }

    private void configureViewer() {
        final boolean globalJavaScript = SharedPreferencesUtils.isAppUseJavascript(context);
        if (lastJavaScriptPreference && !globalJavaScript) sessionJavaScriptEnabled = false;
        lastJavaScriptPreference = globalJavaScript;
        final boolean requestedJavaScript = wantsJavaScript();
        if (isTorEnabled && !requestedJavaScript) torJavaScriptChoice = JS_UNDECIDED;
        // Scripts-off states mark the document; while the initial choice is pending, a document that
        // commits anyway (e.g. a link) is marked at commit by doUpdateVisitedHistory.
        if (isTorEnabled && !torScriptsRequested() && !needsTorJavaScriptChoice()) torDocumentScriptless = true;
        // Tor scripts also need the native route (P-028) and a document that started with containment.
        final var allowJsAndOthers = requestedJavaScript && (!isTorEnabled
                || (torJavaScriptChoice == JS_ON && torRouteReady() && !torDocumentScriptless))
                && torScriptsContainable && (!requiresFixedNativeRoute() || torRouteReady());
        effectiveJavaScriptEnabled = allowJsAndOthers;
        final var settings = webView.getSettings();
        if (isTorEnabled || !allowJsAndOthers) settings.setJavaScriptEnabled(false);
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
        findViewById(R.id.request_body_inspection_notice).setVisibility(isImport || allowJsAndOthers ? GONE : VISIBLE);
        final View scriptPanel = findViewById(R.id.tor_javascript_panel);
        scriptPanel.setVisibility(isTorEnabled && !isImport ? VISIBLE : GONE);
        final TextView scriptNotice = findViewById(R.id.tor_javascript_notice);
        scriptNotice.setText(!torScriptsContainable ? R.string.tor_javascript_unavailable
                : allowJsAndOthers ? R.string.tor_javascript_reduced_protection
                : torScriptsRequested() ? R.string.tor_javascript_next_document : R.string.tor_javascript_off_notice);
        findViewById(R.id.tor_javascript_choice).setVisibility(isTorEnabled && requestedJavaScript && torScriptsContainable ? VISIBLE : GONE);
        if (isImport) {
            settings.setDefaultTextEncodingName("UTF-8");
            settings.setAllowFileAccess(true);
            settings.setAllowContentAccess(false);
            settings.setAllowFileAccessFromFileURLs(false);
            settings.setAllowUniversalAccessFromFileURLs(false);
            settings.setBlockNetworkLoads(true);
        }
        refreshNativeForms();
    }

    private boolean wantsJavaScript() {
        return !isImport && (SharedPreferencesUtils.isAppUseJavascript(context) || sessionJavaScriptEnabled);
    }

    private void suspendNativeForms() {
        nativeFormsReady = false;
        nativeFormsPreparing = false;
        nativeFormsEpoch++;
        if (nativeFormsTimeout != null) nativeFormsHandler.removeCallbacks(nativeFormsTimeout);
        nativeFormsProxy.cancelPending(webView);
        if (webView != null && !effectiveJavaScriptEnabled) webView.getSettings().setBlockNetworkLoads(true);
    }

    /** Consent authorizes future submissions only; neither this method nor callbacks navigate. */
    private void refreshNativeForms() {
        if (webView == null) return;
        if (!routeLeaseWanted()) {
            suspendNativeForms();
            if (effectiveJavaScriptEnabled && resumed) webView.getSettings().setBlockNetworkLoads(false);
            updateNativeFormsNotice();
            updateTorPanel();
            return;
        }
        final InetSocketAddress endpoint;
        try {
            endpoint = nativeFormEndpoint();
        } catch (IOException unavailable) {
            suspendNativeForms();
            nativeFormsFailure = R.string.native_forms_connection_unavailable;
            updateNativeFormsNotice();
            return;
        }
        if (nativeFormsReady && java.util.Objects.equals(nativeFormsEndpoint, endpoint)
                && nativeFormsProxy.isOwnerReady(webView, endpoint)) {
            applyNativeLoadBlock();
            updateNativeFormsNotice();
            return;
        }
        // Tor updates arrive repeatedly: keep an acquisition (and its timeout) already in progress,
        // and keep a failed route failed until an explicit Retry or a resume.
        if ((nativeFormsPreparing && java.util.Objects.equals(nativeFormsPendingEndpoint, endpoint))
                || (nativeFormsFailure != 0 && !routeAttemptAllowed)) {
            updateNativeFormsNotice();
            updateTorPanel();
            return;
        }
        suspendNativeForms();
        nativeFormsFailure = 0;
        nativeFormsPreparing = true;
        nativeFormsPendingEndpoint = endpoint;
        final long epoch = nativeFormsEpoch;
        nativeFormsProxy.acquire(webView, endpoint, new NativeFormProxyCoordinator.Callback() {
            @Override public void acquired() {
                if (epoch != nativeFormsEpoch || !routeLeaseWanted() || !isSafeContext(context)) return;
                try {
                    if (!java.util.Objects.equals(endpoint, nativeFormEndpoint())
                            || !nativeFormsProxy.isOwnerReady(webView, endpoint)) throw new IOException("Route changed");
                    nativeFormsEndpoint = endpoint;
                    nativeFormsReady = true;
                    nativeFormsPreparing = false;
                    nativeFormsHandler.removeCallbacks(nativeFormsTimeout);
                    // Scripts chosen for a contained document may run once the route is ready.
                    if ((isTorEnabled && torScriptsRequested()) || requiresFixedNativeRoute()) {
                        markInFlightDocumentScriptless();
                        configureViewer();
                    }
                    applyNativeLoadBlock();
                    updateNativeFormsNotice();
                    updateTorPanel();
                    loadInitialPageIfReady();
                } catch (IOException changed) {
                    suspendNativeForms();
                    nativeFormsFailure = R.string.native_forms_connection_unavailable;
                    routeAttemptAllowed = false;
                    cancelPendingTorNavigation();
                    updateNativeFormsNotice();
                }
            }
            @Override public void failed(NativeFormProxyCoordinator.Failure reason) {
                if (epoch != nativeFormsEpoch || !resumed || !isSafeContext(context)) return;
                suspendNativeForms();
                nativeFormsFailure = reason == NativeFormProxyCoordinator.Failure.UNSUPPORTED
                        ? R.string.native_forms_unsupported : reason == NativeFormProxyCoordinator.Failure.BUSY
                        ? R.string.native_forms_busy : R.string.native_forms_connection_unavailable;
                routeAttemptAllowed = false;
                cancelPendingTorNavigation();
                updateNativeFormsNotice();
                updateTorPanel();
            }
        });
        nativeFormsTimeout = () -> {
            if (epoch != nativeFormsEpoch || nativeFormsReady) return;
            suspendNativeForms();
            nativeFormsFailure = R.string.native_forms_connection_unavailable;
            routeAttemptAllowed = false;
            cancelPendingTorNavigation();
            updateNativeFormsNotice();
            updateTorPanel();
        };
        nativeFormsHandler.postDelayed(nativeFormsTimeout, 10_000);
        updateNativeFormsNotice();
    }

    /** Native loads stay blocked in scripts-off viewers unless consented forms have a ready route. */
    private void applyNativeLoadBlock() {
        if (webView == null) return;
        webView.getSettings().setBlockNetworkLoads(isImport || (!effectiveJavaScriptEnabled && !(nativeFormsConsent && nativeFormsReady)));
    }

    /** Tor viewers and confirmed archive children retain matching native route leases. */
    private boolean routeLeaseWanted() {
        if (!resumed) return false;
        // A Tor archive keeps its route lease for the separate confirmed online child.
        if (isTorEnabled || requiresFixedNativeRoute()) return true;
        return !isImport && nativeFormsConsent && !effectiveJavaScriptEnabled && !needsTorJavaScriptChoice();
    }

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
        return (!isTorEnabled && !requiresFixedNativeRoute())
                || (nativeFormsReady && nativeFormsProxy.isOwnerReady(webView, nativeFormsEndpoint));
    }

    private InetSocketAddress nativeFormEndpoint() throws IOException {
        if (!isTorEnabled) return null;
        final Proxy proxy = torController.requireReadyClient().proxy();
        if (proxy == null || proxy.type() != Proxy.Type.SOCKS || !(proxy.address() instanceof InetSocketAddress))
            throw new IOException("Tor proxy unavailable");
        final var endpoint = (InetSocketAddress) proxy.address();
        if (endpoint.isUnresolved() || !endpoint.getAddress().isLoopbackAddress() || endpoint.getPort() < 1)
            throw new IOException("Tor endpoint unavailable");
        return endpoint;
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
        notice.setVisibility(!isImport && !effectiveJavaScriptEnabled ? VISIBLE : GONE);
        final TextView message = findViewById(R.id.native_forms_status);
        final boolean formsActive = nativeFormsConsent && nativeFormsReady;
        message.setText(formsActive ? R.string.native_forms_enabled : nativeFormsConsent && nativeFormsFailure != 0
                ? nativeFormsFailure : nativeFormsConsent && nativeFormsPreparing ? R.string.native_forms_preparing : R.string.native_forms_blocked);
        final Button enable = findViewById(R.id.native_forms_enable);
        enable.setText(formsActive ? R.string.native_forms_disable : nativeFormsConsent
                ? R.string.native_forms_retry : R.string.native_forms_enable);
        enable.setEnabled(!nativeFormsPreparing);
    }

    private void showNativeFormsConfirmation() {
        if (!resumed || effectiveJavaScriptEnabled || isImport || !isSafeContext(context)
                || nativeFormsDialog != null) return;
        nativeFormsDialog = new AlertDialog.Builder(this).setTitle(R.string.native_forms_warning_title)
                .setMessage(R.string.native_forms_warning)
                .setPositiveButton(R.string.native_forms_confirm, (dialog, which) -> {
                    if (dialog != nativeFormsDialog || !resumed) return;
                    nativeFormsConsent = true;
                    dismissNativeDialogs();
                    refreshNativeForms();
                }).setNegativeButton(android.R.string.cancel, null).create();
        final var shown = nativeFormsDialog;
        shown.setOnDismissListener(dialog -> { if (nativeFormsDialog == shown) nativeFormsDialog = null; });
        shown.show();
    }

    private void showNativeScriptExplanation(final boolean enableChoice) {
        if (!resumed || !isSafeContext(context) || nativeScriptDialog != null) return;
        final String explanation = getString(R.string.native_forms_javascript_explanation)
                + (isTorEnabled ? "\n\n" + getString(R.string.tor_javascript_warning) : "");
        final var builder = new AlertDialog.Builder(this).setTitle(R.string.native_forms_javascript)
                .setMessage(explanation);
        if (enableChoice) {
            builder.setPositiveButton(R.string.native_forms_javascript, (dialog, which) -> {
                if (dialog != nativeScriptDialog || !resumed) return;
                dismissNativeDialogs();
                suspendNativeForms();
                webView.stopLoading();
                requestScope.replaceWork();
                wakeRequestWaiters();
                sessionJavaScriptEnabled = true;
                if (isTorEnabled) torJavaScriptChoice = JS_ON;
                markInFlightDocumentScriptless();
                configureViewer();
                Toast.makeText(context, R.string.native_forms_javascript_reload, Toast.LENGTH_LONG).show();
            }).setNegativeButton(android.R.string.cancel, null);
        } else builder.setPositiveButton(android.R.string.ok, null);
        nativeScriptDialog = builder.create();
        final var shown = nativeScriptDialog;
        shown.setOnDismissListener(dialog -> { if (nativeScriptDialog == shown) nativeScriptDialog = null; });
        shown.show();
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
        if (!isSafeContext(context) || isImport) return;
        final boolean startup = initialNavigationPending && !navigationAttempted;
        if (needsTorJavaScriptChoice()) {
            showTorJavaScriptChoice();
            return;
        }
        if (withTor) {
            try {
                torController.requireReadyClient();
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
            if (!startup) explicitRouteWait = true;
            updateTorPanel();
            return;
        }
        if (withTor && torDocumentScriptless && torScriptsRequested()) {
            replaceScriptlessDocument(() -> restCalls(withTor));
            return;
        }
        initialNavigationPending = false;
        explicitRouteWait = false;
        needsExplicitLoad = false;
        navigationAttempted = true;
        updateTorPanel();
        loadingView.setVisibility(VISIBLE);
        prepareCookieNavigation(url);
        if (redirectHandoffs.requiresFetchToken(url)) {
            final var ticket = redirectHandoffs.authorizeFetch(url, SystemClock.uptimeMillis());
            if (ticket == null) {
                loadingView.setVisibility(GONE);
                Toast.makeText(context, R.string.web_redirect_unsupported, Toast.LENGTH_SHORT).show();
                return;
            }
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
        if (isTorEnabled && webView.getUrl() != null && !webView.getSettings().getJavaScriptEnabled()
                && webView.getProgress() < 100) torDocumentScriptless = true;
    }

    /** The user chose scripts for this Tor viewer and the engine can remove WebRTC. */
    private boolean torScriptsRequested() {
        return isTorEnabled && torScriptsContainable && wantsJavaScript() && torJavaScriptChoice == JS_ON;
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

    private boolean needsTorJavaScriptChoice() {
        return isTorEnabled && torScriptsContainable && wantsJavaScript()
                && torJavaScriptChoice == JS_UNDECIDED;
    }

    private void showTorJavaScriptChoice() {
        if (!resumed || !isSafeContext(context) || !needsTorJavaScriptChoice()
                || torJavaScriptDialog != null) return;
        retireCaptures();
        webView.getSettings().setJavaScriptEnabled(false);
        torJavaScriptDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.tor_javascript_warning_title)
                .setMessage(R.string.tor_javascript_warning)
                .setPositiveButton(R.string.tor_javascript_choose_off, (dialog, which) -> resolveTorJavaScript(dialog, false, true))
                .setNegativeButton(R.string.tor_javascript_continue, (dialog, which) -> resolveTorJavaScript(dialog, true, true))
                .setNeutralButton(android.R.string.cancel, (dialog, which) -> resolveTorJavaScript(dialog, false, false))
                .setOnCancelListener(dialog -> resolveTorJavaScript(dialog, false, false))
                .create();
        final AlertDialog shownDialog = torJavaScriptDialog;
        shownDialog.setOnDismissListener(dialog -> {
            if (torJavaScriptDialog == shownDialog) torJavaScriptDialog = null;
        });
        torJavaScriptDialog.show();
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
    private void runOrDebug(final ViewerRequestScope.Handle work, final String label, final boolean sent)
            throws InterruptedException, DropException, IOException {
        checkRequestActive(work);
        if (isSafeContext(context) && debugger.isPausing()) {
            final var decision = debugger.await(work, label, sent, SystemClock.uptimeMillis(),
                    () -> work.isCurrent() && isSafeContext(context));
            checkRequestActive(work);
            if (decision == RequestDebugger.Decision.DROP) throw new DropException();
        }
        checkRequestActive(work);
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
        final var item = updateConsoleLog(message);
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

    /** UI thread: reflects the queue and keeps the 60-second prompt on the current oldest pause. */
    private void refreshDebugControls() {
        if (!isSafeContext(context)) return;
        putDebugControls();
        // Reload (which cancels paused work) stays reachable while a load is held by the debugger.
        if (debugger.pendingCount() > 0) buttonMap.put(actionReload, true);
        adjustButtonMap();
        final var head = debugger.head();
        if (head != null) {
            final int count = debugger.pendingCount();
            final String next = head.sent ? getString(R.string.debug_paused_response, head.label) : head.label;
            debugPausedView.setText(getResources().getQuantityString(R.plurals.debug_paused_head, count, count, next));
            debugPausedView.setVisibility(VISIBLE);
        } else {
            debugPausedView.setVisibility(GONE);
        }
        if (debugPrompt != null && !debugger.isPaused(promptedPause)) dismissDebugPrompt();
        debugSnoozedUntil.keySet().removeIf(pause -> !debugger.isPaused(pause));
        if (debugPrompt != null) return; // a visible prompt keeps its pause until it is answered or ends
        if (head == null) {
            promptScheduledFor = null;
            if (debugPromptCheck != null) debugPromptHandler.removeCallbacks(debugPromptCheck);
        } else if (head != promptScheduledFor) {
            final Long snoozed = debugSnoozedUntil.get(head);
            scheduleDebugPrompt(head, Math.max(head.pausedAt + debugPromptDelayMs, snoozed == null ? 0 : snoozed));
        }
    }

    private void scheduleDebugPrompt(final RequestDebugger.Pause pause, final long at) {
        if (debugPromptCheck != null) debugPromptHandler.removeCallbacks(debugPromptCheck);
        promptScheduledFor = pause;
        debugPromptCheck = () -> showDebugPrompt(pause);
        debugPromptHandler.postAtTime(debugPromptCheck, Math.max(at, SystemClock.uptimeMillis()));
    }

    /** Names the oldest paused request; nothing is sent or dropped unless the user chooses. */
    private void showDebugPrompt(final RequestDebugger.Pause pause) {
        if (!resumed || !isSafeContext(context) || debugPrompt != null
                || !debugger.isPaused(pause) || debugger.head() != pause) {
            // Re-evaluate for whatever is oldest now; nothing is lost by skipping this one.
            promptScheduledFor = null;
            if (resumed && isSafeContext(context) && debugPrompt == null) refreshDebugControls();
            return;
        }
        promptedPause = pause;
        debugPrompt = new AlertDialog.Builder(this)
                .setTitle(R.string.debug_prompt_title)
                .setMessage(getString(pause.sent ? R.string.debug_prompt_message_sent : R.string.debug_prompt_message, pause.label))
                .setPositiveButton(R.string.debug_prompt_keep, (dialog, which) -> keepWaiting(pause))
                .setNegativeButton(R.string.debug_prompt_drop, (dialog, which) -> {
                    answeredDebugPrompt();
                    if (debugger.drop(pause)) processDebugDrop(pause);
                    refreshDebugControls();
                })
                .setNeutralButton(R.string.debug_prompt_run, (dialog, which) -> {
                    answeredDebugPrompt();
                    runAllAndStopPausing();
                    refreshDebugControls();
                })
                .setOnCancelListener(dialog -> keepWaiting(pause))
                .create();
        debugPrompt.show();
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
    }

    /** Pause/destroy: paused requests are invalidated anyway; no prompt may outlive the visit. */
    private void cancelDebugPrompt() {
        dismissDebugPrompt();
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
        WebActivity.this.runOnUiThread(() -> {
            if (isSafeContext(context)) {
                updateConsoleLog(statusInfo);
                status.setText(statusInfo);
            }
        });
    }

    private void prepareCookieNavigation(final String address) {
        synchronized (navigationAdmission) {
            retireCaptures();
            redirectHandoffs.invalidate();
            requestScope.replaceWork();
            redirectCookieNotices.prepareNavigation(address);
        }
        redirectExpiryHandler.removeCallbacks(expireRedirects);
        wakeRequestWaiters();
        requestCounter = responseCounter = 0;
        pageLoaded = false;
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
                                          final ViewerRequestScope.Handle work) throws IOException {
        if (isSafeContext(context)) {
            final var headers = Headers.of(request.getHeaders()).newBuilder()
                    .removeAll(RedirectHandoffRegistry.HEADER).build();
            final var okHttpRequest = WebRequestUtils.build(request.getUrl(), request.getMethod(),
                    headers, request.getBody());
            final var client = withTor ? torController.requireReadyClient() : TorUtils.getHttpClient(false);
            final var call = RedirectCookieUtils.createCall(client, okHttpRequest, request.isForMainFrame(),
                    () -> requestUi(work, () -> onRedirectCookiesBlocked(cookieNoticeToken)),
                    () -> requestUi(work, () -> onRedirectCookiesUsed(cookieNoticeToken)));

            final var url = request.getUrl().toString();
            final var method = request.getMethod();
            final var userAgent = okHttpRequest.header("user-agent") != null
                    ? okHttpRequest.header("user-agent")
                    : "-";
            final var proxy = client.proxy();
            final String proxyInfo;
            // Proxy.NO_PROXY is DIRECT with a null address.
            if (proxy != null && proxy.address() != null) {
                proxyInfo = proxy.type().name() + ":" + proxy.address();
            } else {
                proxyInfo = "-";
            }

            requestUi(work, () -> {
                    requestUrl.setText(url);
                    requestType.setText(method);
                    requestUserAgent.setText(userAgent);
                    requestProxy.setText(proxyInfo);
            });

            return call;
        }
        return null;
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

    private final static float DISABLED_ALPHA = 0.6f;
    private final static float ENABLED_ALPHA = 1f;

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
            for (Map.Entry<Button, Boolean> entry : buttonMap.entrySet()) {
                adjustButton(entry.getKey(), entry.getValue());
            }
        }
    }

    private void adjustButton(Button button, boolean enabled) {
        float alpha = enabled? ENABLED_ALPHA : DISABLED_ALPHA;
        if (isSafeContext(context)) {
            button.setAlpha(alpha);
            button.setEnabled(enabled);
            button.setClickable(enabled);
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

    private void showConsoleDialog() {
        if (consoleDialog != null) {
            consoleDialog.dismiss();
        }

        consoleDialog = new Dialog(context);
        consoleDialog.setTitle("Console Log");
        consoleDialog.setContentView(R.layout.webview_console_dialog);
        consoleDialog.setCanceledOnTouchOutside(true);

        consoleDialog.findViewById(R.id.close).setOnClickListener(v1 -> {
            resetConsoleDialog();
        });

        consoleDialog.setOnCancelListener(dialogLocal -> {
            resetConsoleDialog();
        });

        final var layoutManager = new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false);
        final RecyclerView consoleLogRecyclerView = consoleDialog.findViewById(R.id.dialog_console_log);
        consoleLogRecyclerView.setLayoutManager(layoutManager);
        consoleLogDialogAdapter = new WebConsoleRecycleAdapter(consoleLogItems);
        consoleLogRecyclerView.setAdapter(consoleLogDialogAdapter);
        consoleLogDialogAdapter.notifyDataSetChanged();

        WindowManager.LayoutParams params = consoleDialog.getWindow().getAttributes();
        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        consoleDialog.getWindow().setAttributes(params);
        consoleDialog.show();
    }
    private void resetConsoleDialog() {
        if (consoleDialog != null) {
            consoleDialog.dismiss();
            consoleDialog = null;
            consoleLogDialogAdapter = null;
        }
    }

    private void printRequestCounter() {
        if (isSafeContext(context)) {
            WebActivity.this.runOnUiThread(() -> {
                requestCounterView.setText(String.valueOf(requestCounter));
            });
        }
    }

    protected WebView getWebView() {
        return webView;
    }

    @Override
    protected void onArchiveSelected(android.net.Uri uri) {
        // A new selection invalidates every old dialog, even if the replacement later fails.
        archiveLinks.dismiss();
        super.onArchiveSelected(uri);
    }

    @Override
    protected void loadArchiveDocument(String path, String name, ArchiveDocument document) {
        archiveLinks.replace(document);
        archivePath = path;
        loadLocalFile(path, name);
    }

    private void loadLocalFile(final String filePath, final String fileName) {
        // Only a validated, owned snapshot is a display authority.
        if (!isImport || !filePath.equals(archivePath)) return;
        configureViewer();
        findViewById(R.id.open_archive).setVisibility(GONE);
        webView.setVisibility(VISIBLE);
        webView.loadUrl(filePath);
        urlView.setText(fileName != null ? fileName : getString(R.string.archive_snapshot));
    }

    private void openArchiveLink(String destination) {
        if (!isImport || !resumed || archivePath == null) return;
        if (isTorEnabled && (!isTorReady || !torRouteReady()
                || torController.snapshot().state != TorController.State.READY)) {
            Toast.makeText(context, routeBlockedMessage(torController.snapshot()), Toast.LENGTH_LONG).show();
            return; // Refused destinations are never queued for readiness/recovery.
        }
        startActivity(ArchiveOnlineActivity.intent(this, destination, isTorEnabled));
    }

    static class DropException extends RuntimeException {
    }
}
