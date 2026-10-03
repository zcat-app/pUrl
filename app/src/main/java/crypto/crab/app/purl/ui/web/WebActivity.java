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
import com.acsbendi.requestinspectorwebview.matcher.RequestUrlMatcher;
import com.acsbendi.requestinspectorwebview.WebViewRequest;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.utils.RedirectCookieUtils;
import crypto.crab.app.purl.utils.WebResponseUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.Call;
import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Created by Iam on 05.07.2024.
 */
public class WebActivity extends WebViewExportActivity {

    public static final String URL_TO_LOAD_IN_WEBVIEW = "crypto.crab.app.purl.URL_TO_LOAD_IN_WEBVIEW";
    private static final Set<Integer> VALID_STATUS_CODES = new HashSet<>(Arrays.asList(
            100, 101, 102, 200, 201, 202, 203, 204, 205, 206, 207, 208, 226,
            300, 301, 302, 303, 304, 305, 306, 307, 308,
            400, 401, 402, 403, 404, 405, 406, 407, 408, 409, 410, 411, 412, 413, 414, 415, 416, 417, 418, 421, 422, 423, 424, 425, 426, 428, 429, 431, 451,
            500, 501, 502, 503, 504, 505, 506, 507, 508, 510, 511
    ));

    private static final String DEFAULT_URL = "https://check.torproject.org";
    private View addAddress;
    private TextView urlView;
    private TextView loadingView;
    private WebView webView;
    private ImageView torStatus;
    private TextView requestCounterView;
    private Object lock;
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
    private volatile boolean debugStep;
    private volatile boolean shouldDrop;
    private RequestInspectorWebViewClient webViewClient;

    private int requestCounter, responseCounter;
    private boolean pageLoaded;

    private Map<Button, Boolean> buttonMap;

    private List<WebConsoleItem> consoleLogItems;
    private List<WebConsoleItem> consoleLogPreviewItems;
    private WebConsoleRecycleAdapter consoleLogPreviewAdapter;

    private WebConsoleRecycleAdapter consoleLogDialogAdapter;

    private boolean isImport;
    private boolean resumed;
    private boolean initialNavigationPending = true;
    private boolean needsExplicitLoad;
    private boolean navigationAttempted;
    private final ViewerRequestScope requestScope = new ViewerRequestScope();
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
    private String pendingArchivePath;
    private String pendingArchiveName;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        this.lock = new Object();
        this.showDebug = false;
        this.debugStep = false;
        this.shouldDrop = false;
        this.pageLoaded = false;
        this.requestCounter = 0;
        this.responseCounter = 0;
        this.buttonMap = new HashMap<>();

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
            if (torJavaScriptChoice != JS_ON && torJavaScriptChoice != JS_OFF) {
                torJavaScriptChoice = JS_UNDECIDED;
            }
        }
        findViewById(R.id.tor_retry).setOnClickListener(v -> {
            initialNavigationPending = false;
            needsExplicitLoad = true;
            torController.retry();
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
            //tryUnlock();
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
                shouldDrop = false;
                debugStep = true;
            } else {
                adjustButton(actionStep, false);
                adjustButton(actionDrop, false);
                adjustButton(actionRun, false);
                try {
                    //cleanup like
                    shouldDrop = false;
                    debugStep = false;
                    synchronized (lock) { lock.notifyAll(); }
                } catch (Exception e) {
                    // fuck it
                }
                processStatus("DEBUG: Debug turned off.");
            }
        });

        actionStep = findViewById(R.id.action_step);
        actionStep.setOnClickListener(v-> {
            if (debugStep) {
                processStatus("DEBUG: STEP - continue running and pause when reaching the next checkpoint.");
                tryUnlock();
            }
        });

        actionDrop = findViewById(R.id.action_drop);
        actionDrop.setOnClickListener(v-> {
            if (debugStep) {
                shouldDrop = true;
                debugStep = true;
                processStatus("DEBUG: DROP - dropping current request. Current request will not be processed.");
                tryUnlock();
            }
        });

        actionRun = findViewById(R.id.action_run);
        actionRun.setOnClickListener(v-> {
            if (debugStep) {
                shouldDrop = false;
                debugStep = false;
                processStatus("DEBUG: RUN - continue running without pause on next checkpoints.");
                tryUnlock();
            }
        });

        actionReload = findViewById(R.id.action_reload);
        actionReload.setOnClickListener(v -> {
            // restCalls starts a fresh workload and wakes obsolete debugger waits.
            shouldDrop = false;
            processStatus("DEBUG: RELOAD - trying to reload current page.");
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

    private void updateConsoleLog(final String statusInfo) {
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
    }

    @Override
    public void onResume() {
        super.onResume();
        resumed = true;
        requestScope.resume();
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
        requestScope.pause();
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
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onDestroy() {
        dismissTorJavaScriptDialog();
        requestScope.close();
        wakeRequestWaiters();
        redirectCookieNotices.destroy();
        hideCookieNotice();
        webView.stopLoading();
        webView.destroy();
        super.onDestroy();
    }

    @Override
    protected void onTorStateChanged(TorController.Snapshot snapshot) {
        if (isTorEnabled && (snapshot.state != TorController.State.READY
                || observedTorGeneration != snapshot.generation)) {
            requestScope.replaceWork();
            wakeRequestWaiters();
        }
        observedTorGeneration = snapshot.generation;
        if (snapshot.state == TorController.State.FAILED) {
            initialNavigationPending = false;
            needsExplicitLoad = !isImport;
            redirectCookieNotices.cancelNavigation();
            hideCookieNotice();
            webView.stopLoading();
        }
        updateTorPanel();
        loadInitialPageIfReady();
    }

    private void loadInitialPageIfReady() {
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
        if (isImport) return;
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
        } else if (needsExplicitLoad) {
            panel.setVisibility(VISIBLE);
            loadingView.setVisibility(GONE);
            message.setText(isTorEnabled ? R.string.tor_ready_load_explicitly : R.string.page_load_explicitly);
            load.setVisibility(VISIBLE);
        }
    }

    private RequestInspectorWebViewClient getTorWebViewClient(final WebView webView, final boolean withTor) {
        if (webViewClient == null) {
            webViewClient = new RequestInspectorWebViewClient(webView, new RequestUrlMatcher(),
                    new RequestInspectorOptions(InspectorFormCompat.SCRIPT)) {

                @Override
                public void onSafeBrowsingHit(final WebView view, final WebResourceRequest request, final int threatType, final SafeBrowsingResponse callback) {
                    super.onSafeBrowsingHit(view, request, threatType, callback);
                }

                @Override
                public boolean shouldOverrideUrlLoading(final WebView view, final WebResourceRequest request) {
                    url = request.getUrl().toString();
                    urlView.setText(url);
                    prepareCookieNavigation(url);
                    view.loadUrl(url);
                    addAddress.setVisibility(VISIBLE);
                    return true;
                }

                @Nullable
                @Override
                public WebResourceResponse shouldInterceptRequest(@NonNull final WebView view, @NonNull final WebViewRequest request) {
                    final var cookieNoticeToken = redirectCookieNotices.requestStarted(
                            request.getUrl(), request.isForMainFrame(), request.isRedirect());
                    if (request.isForMainFrame()) {
                        WebActivity.this.runOnUiThread(() -> {
                            if (isSafeContext(context) && redirectCookieNotices.isCurrent(cookieNoticeToken)
                                    && !RedirectCookieNoticeState.samePage(displayedCookieNotice, cookieNoticeToken)) {
                                hideCookieNotice();
                            }
                        });
                    }
                    if (request.getUrl().startsWith("context://") || request.getUrl().startsWith("file://")) {
                        // Preserve platform handling without the inspector's full-request log.
                        return null;
                    }

                    final var work = requestScope.beginRequest();
                    if (work == null) return failedRequest();
                    requestUi(work, () -> { ++requestCounter; printRequestCounter(); });
                    final var method = request.getMethod();
                    final var address = request.getUrl();
                    boolean delivered = false;
                    try {
                        checkRequestActive(work);
                        final var requestGeneration = torController.snapshot().generation;
                        final var requestClient = withTor ? torController.requireReadyClient() : null;
                        requestStatus(work, "Creating " + method + " request for " + address);
                        runOrDebug(work);
                        final var call = printRequestAndCreateCall(request, withTor, cookieNoticeToken, work);
                        if (call == null || !work.registerCall(call)) throw new IOException("Request cancelled");
                        requestStatus(work, method + " request created for " + address);
                        runOrDebug(work);
                        checkRequestTransport(work, withTor, requestGeneration, requestClient);
                        requestStatus(work, "Sending " + method + " request to " + address);
                        final var response = call.execute();
                        if (!work.ownResponse(response)) throw new IOException("Request cancelled");
                        checkRequestTransport(work, withTor, requestGeneration, requestClient);
                        requestStatus(work, "Received response for " + method + " from " + address);
                        printResponse(response, work);
                        runOrDebug(work);
                        requestStatus(work, "Parsing response for " + method + " from " + address);
                        if (!VALID_STATUS_CODES.contains(response.code())) {
                            requestStatus(work, "Invalid HTTP code: " + response.code() + " dropping the response");
                            return failedRequest();
                        }
                        String contentType = response.header("content-type");
                        String mimeType = null;
                        String encoding = "UTF-8"; // Default encoding
                        if (contentType != null) {
                            String[] parts = contentType.split(";");
                            mimeType = parts[0].trim();
                            if (parts.length > 1) {
                                for (String part : parts) {
                                    if (part.trim().startsWith("charset=")) {
                                        encoding = part.split("=")[1].trim();
                                        break;
                                    }
                                }
                            }
                        }
                        if (mimeType == null) {
                            mimeType = "text/html"; // Default MIME type
                        }

                        var map = new HashMap<String, String>();
                        var mmap = response.headers().toMultimap();
                        response.headers().toMultimap().keySet().forEach(key -> map.put(key, String.join(";", mmap.get(key))));


                        requestStatus(work, "Finished parsing response for " + method + " from " + address);
                        runOrDebug(work);
                        checkRequestTransport(work, withTor, requestGeneration, requestClient);
                        final var result = new WebResourceResponse(mimeType, encoding, response.code(),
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
                        if (!delivered) work.finish();
                        final boolean failed = !delivered;
                        requestUi(work, () -> {
                            if (failed) shouldDrop = false;
                            ++responseCounter;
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

                                buttonMap.put(actionStep, false);
                                buttonMap.put(actionDrop, false);
                                buttonMap.put(actionRun, false);
                                buttonMap.put(actionReload, false);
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
                                if (loadingView.getVisibility() != GONE) {
                                    loadingView.setVisibility(GONE);
                                    webView.setVisibility(VISIBLE);
                                }
                                buttonMap.put(actionStep, false);
                                buttonMap.put(actionDrop, false);
                                buttonMap.put(actionRun, false);
                                buttonMap.put(actionReload, true);
                                adjustButtonMap();
                                adjustButton(actionReload, true);
                            }
                        });
                        processStatus("Loading of the webpage from " + url + " was finished!");
                        shouldDrop = false;
                        pageLoaded = true;
                    }
                }

                @Override
                public boolean onRenderProcessGone(final WebView view, final RenderProcessGoneDetail detail) {
                    requestScope.close();
                    wakeRequestWaiters();
                    return super.onRenderProcessGone(view, detail);
                }
            };
        }
        return webViewClient;
    }

    private void updateCompletedRequestButtons() {
        if (pageLoaded && requestCounter == responseCounter) {
            buttonMap.put(actionStep, false);
            buttonMap.put(actionDrop, false);
            buttonMap.put(actionRun, false);
            buttonMap.put(actionReload, true);
            adjustButtonMap();
            adjustButton(actionReload, true);
        }
    }

    private void wakeRequestWaiters() {
        synchronized (lock) { lock.notifyAll(); }
    }

    private void checkRequestActive(final ViewerRequestScope.Handle work) throws IOException {
        if (!work.isCurrent() || !isSafeContext(context)) throw new IOException("Request cancelled");
    }

    private void checkRequestTransport(final ViewerRequestScope.Handle work, final boolean withTor,
                                       final long generation, final okhttp3.OkHttpClient client) throws IOException {
        checkRequestActive(work);
        if (withTor && (torController.requireReadyClient() != client
                || torController.snapshot().generation != generation)) throw new IOException("Tor connection changed");
    }

    private void requestUi(final ViewerRequestScope.Handle work, final Runnable update) {
        WebActivity.this.runOnUiThread(() -> {
            if (work.isCurrent() && isSafeContext(context)) update.run();
        });
    }

    private void requestStatus(final ViewerRequestScope.Handle work, final String message) {
        requestUi(work, () -> processStatus(message));
    }

    private void configureViewer() {
        final var requestedJavaScript = SharedPreferencesUtils.isAppUseJavascript(context);
        if (isTorEnabled && !requestedJavaScript) torJavaScriptChoice = JS_UNDECIDED;
        final var allowJsAndOthers = requestedJavaScript && (!isTorEnabled || torJavaScriptChoice == JS_ON);
        final var settings = webView.getSettings();
        if (isTorEnabled || !allowJsAndOthers) settings.setJavaScriptEnabled(false);
        // Pending consent leaves the new WebView empty and its inspector unconstructed.
        // The inspector enables scripts in its constructor; it is constructed once, before
        // the first document load, then immediately receives the effective user setting.
        if (!needsTorJavaScriptChoice()) {
            webView.setWebViewClient(getTorWebViewClient(webView, isTorEnabled));
        }
        settings.setJavaScriptEnabled(allowJsAndOthers);
        settings.setLoadsImagesAutomatically(allowJsAndOthers);
        settings.setDomStorageEnabled(allowJsAndOthers);
        settings.setOffscreenPreRaster(allowJsAndOthers);
        settings.setSafeBrowsingEnabled(SharedPreferencesUtils.isAppUseSafeBrowsing(context));
        findViewById(R.id.request_body_inspection_notice).setVisibility(allowJsAndOthers ? GONE : VISIBLE);
        final View scriptPanel = findViewById(R.id.tor_javascript_panel);
        scriptPanel.setVisibility(isTorEnabled ? VISIBLE : GONE);
        final TextView scriptNotice = findViewById(R.id.tor_javascript_notice);
        scriptNotice.setText(allowJsAndOthers ? R.string.tor_javascript_reduced_protection
                : R.string.tor_javascript_off_notice);
        findViewById(R.id.tor_javascript_choice).setVisibility(isTorEnabled && requestedJavaScript ? VISIBLE : GONE);
        if (isImport) settings.setAllowFileAccess(true);
    }

    @Override
    protected void restCalls(final boolean withTor) {
        if (!isSafeContext(context) || isImport) return;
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
        initialNavigationPending = false;
        needsExplicitLoad = false;
        navigationAttempted = true;
        updateTorPanel();
        loadingView.setVisibility(VISIBLE);
        prepareCookieNavigation(url);
        webView.loadUrl(url);
    }

    private boolean needsTorJavaScriptChoice() {
        return isTorEnabled && SharedPreferencesUtils.isAppUseJavascript(context)
                && torJavaScriptChoice == JS_UNDECIDED;
    }

    private void showTorJavaScriptChoice() {
        if (!resumed || !isSafeContext(context) || !needsTorJavaScriptChoice()
                || torJavaScriptDialog != null) return;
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
            initialNavigationPending = false;
            needsExplicitLoad = !isImport;
        }
        configureViewer();
        updateTorPanel();
        // An informed choice can complete the original untouched startup, never replay a loaded page.
        if (allowInitialLoad) {
            loadInitialPageIfReady();
            if (pendingArchivePath != null) loadLocalFile(pendingArchivePath, pendingArchiveName);
        }
        pendingArchivePath = null;
        pendingArchiveName = null;
    }

    private void dismissTorJavaScriptDialog() {
        if (torJavaScriptDialog != null) {
            torJavaScriptDialog.setOnDismissListener(null);
            torJavaScriptDialog.dismiss();
            torJavaScriptDialog = null;
        }
    }

    private void runOrDebug(final ViewerRequestScope.Handle work) throws InterruptedException, DropException, IOException {
        checkRequestActive(work);
        if (isSafeContext(context)) {
            if (debugStep) {
                tryLock(work);
                if (shouldDrop) {
                    throw new DropException();
                }
            }
        }
        checkRequestActive(work);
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
        requestScope.replaceWork();
        wakeRequestWaiters();
        requestCounter = responseCounter = 0;
        pageLoaded = false;
        printRequestCounter();
        redirectCookieNotices.prepareNavigation(address);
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
            final var headers = Headers.of(request.getHeaders());
            final var requestBuilder = new Request.Builder()
                    .headers(headers)
                    .url(request.getUrl());

            if (!request.getMethod().equals("GET")) {
                try {
                    final var contentType = request.getHeaders().get("content-type");
                    final var mediaType = contentType != null ? MediaType.parse(contentType) : null;
                    final var requestBodyString = request.getBody();
                    final var requestBody = RequestBody.create(mediaType, requestBodyString);
                    requestBuilder.method(request.getMethod(), requestBody);
                } catch (Exception e) {
                    Log.e("WebActivity", "Request body construction failed");
                    //requestBuilder.method(request.getMethod(), RequestBody.create(null, ""));
                }
            } else {
                requestBuilder.get();
            }

            final var okHttpRequest = requestBuilder.build();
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
            if (proxy != null) {
                proxyInfo = proxy.type().name() + ":" + proxy.address().toString();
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
                    responseContentType.setText(contentType);
                    responseContentLength.setText(contentLength);
                    responseCode.setText(status);
                    responseDate.setText(date);
            });
            //}
        }
    }

    private void tryUnlock() {
        if (isSafeContext(context)) {
            try {
                synchronized (lock) {
                    if (isSafeContext(context)) {
                        lock.notify();
                        WebActivity.this.runOnUiThread(() -> {
                            processStatus("DEBUG: Unlocking request. Continue processing request.");
                            buttonMap.put(actionStep, false);
                            buttonMap.put(actionDrop, false);
                            buttonMap.put(actionRun, false);
                            buttonMap.put(actionReload, false);
                            adjustButtonMap();
                        });
                    }
                }
            } catch (IllegalMonitorStateException e) {
                Log.d("LOCK", "Not acquired lock!");
            }
        }
    }

    private void tryLock(final ViewerRequestScope.Handle work) throws InterruptedException {
        if (work.isCurrent() && isSafeContext(context)) {
            synchronized (lock) {
                if (work.isCurrent() && isSafeContext(context)) {
                    requestUi(work, () -> {
                        processStatus("DEBUG:  Locked request. Request is paused. Choose: STEP (one step), DROP (request), or RUN (without stop).");
                        buttonMap.put(actionStep, true);
                        buttonMap.put(actionDrop, true);
                        buttonMap.put(actionRun, true);
                        buttonMap.put(actionReload, false);
                        adjustButtonMap();
                    });
                    lock.wait(30_000);
                }
            }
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
        return new WebResourceResponse("text/html", "UTF-8", 200, "Internal Error", Map.of(), new ByteArrayInputStream("Failed request".getBytes()));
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

    protected void loadLocalFile(final String filePath, final String fileName) {
        if (needsTorJavaScriptChoice()) {
            pendingArchivePath = filePath;
            pendingArchiveName = fileName;
            showTorJavaScriptChoice();
            return;
        }
        configureViewer();
        findViewById(R.id.open_archive).setVisibility(GONE);
        webView.setVisibility(VISIBLE);
        prepareCookieNavigation(filePath);
        webView.loadUrl(filePath);
        if (fileName != null) {
            urlView.setText(fileName);
        }
        else {
            urlView.setText(filePath);
        }
    }

    static class DropException extends RuntimeException {
    }
}
