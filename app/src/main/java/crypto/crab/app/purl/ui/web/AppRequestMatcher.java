package crypto.crab.app.purl.ui.web;

import android.os.SystemClock;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;

import com.acsbendi.requestinspectorwebview.RequestInspectorJavaScriptInterface.RecordedRequest;
import com.acsbendi.requestinspectorwebview.WebViewRequest;
import com.acsbendi.requestinspectorwebview.WebViewRequestType;
import com.acsbendi.requestinspectorwebview.matcher.RequestMatcher;

import org.json.JSONObject;
import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** One-use inspector capture correlation. Failure metadata must be checked before creating a call. */
public final class AppRequestMatcher implements RequestMatcher {
    public static final String CAPTURE_FAILURE_HEADER = "x-purl-capture-failed";
    private static final String FORM_HEADER = "x-purl-capture-form";
    private static final String FORM_FIELDS_HEADER = "x-purl-capture-form-fields";
    private static final String FORM_ID_HEADER = "x-purl-capture-form-id";
    private static final String FORM_PENDING_HEADER = "x-purl-capture-form-pending";
    private static final long FORM_READY_WAIT_MS = 500;
    private static final String CANCEL_HEADER = "x-purl-capture-cancel";
    private static final String NOTICE_HEADER = "x-purl-capture-notice";
    private static final long MAX_AGE_MS = 30_000;
    private static final int MAX_RECORDS = 256;
    private static final Pattern TOKEN = Pattern.compile("x-purl-[0-9a-f]{8}(?:-[0-9a-f]{8}){3}");
    private final LinkedHashMap<String, Pending> marked = new LinkedHashMap<>();
    private final ArrayList<Pending> forms = new ArrayList<>();
    private final Runnable onCaptureFailure;

    public AppRequestMatcher() { this(() -> { }); }

    public AppRequestMatcher(final Runnable onCaptureFailure) {
        this.onCaptureFailure = java.util.Objects.requireNonNull(onCaptureFailure);
    }

    private static final class Pending {
        RecordedRequest record;
        final long recordedAt;
        Pending(final RecordedRequest record, final long recordedAt) {
            this.record = record;
            this.recordedAt = recordedAt;
        }
    }

    @Override public void addRecordedRequest(final RecordedRequest record) {
        final var headers = lowercase(record.getHeaders());
        if ("1".equals(headers.get(NOTICE_HEADER))) {
            onCaptureFailure.run();
            return;
        }
        synchronized (this) {
            final var now = SystemClock.elapsedRealtime();
            expire(now);
            if ("1".equals(headers.get(FORM_HEADER))) {
                final var id = headers.get(FORM_ID_HEADER);
                if (id == null || !TOKEN.matcher(id).matches()) return;
                if (headers.containsKey(CANCEL_HEADER)) {
                    forms.removeIf(pending -> id.equals(lowercase(pending.record.getHeaders()).get(FORM_ID_HEADER)));
                } else if ("1".equals(headers.get(FORM_PENDING_HEADER))) {
                    // Only the synchronous formdata event can create a pending form.
                    forms.add(new Pending(record, now));
                } else {
                    // A late timer must not recreate a consumed, timed-out or retired form.
                    for (final var pending : forms) {
                        if (id.equals(lowercase(pending.record.getHeaders()).get(FORM_ID_HEADER))) {
                            pending.record = record;
                            break;
                        }
                    }
                }
                notifyAll();
            } else {
                final var token = captureToken(headers);
                if (token != null && !token.isEmpty()) {
                    // A repeated ID is ambiguous, even if its body happens to be identical.
                    if (headers.containsKey(CANCEL_HEADER) || marked.containsKey(token)) marked.put(token, new Pending(null, now));
                    else marked.put(token, new Pending(record, now));
                }
            }
            while (marked.size() + forms.size() > MAX_RECORDS) {
                if (!forms.isEmpty()) forms.remove(0);
                else marked.remove(marked.keySet().iterator().next());
            }
        }
    }

    @Override public WebViewRequest createWebViewRequest(final WebResourceRequest request) {
        try {
            final var nativeHeaders = lowercase(request.getRequestHeaders());
            // A page cannot turn the failure/form metadata into a wire header.
            if (nativeHeaders.containsKey(CAPTURE_FAILURE_HEADER) || nativeHeaders.containsKey(FORM_HEADER)
                    || nativeHeaders.containsKey(FORM_FIELDS_HEADER) || nativeHeaders.containsKey(FORM_ID_HEADER)
                    || nativeHeaders.containsKey(CANCEL_HEADER) || nativeHeaders.containsKey(NOTICE_HEADER)
                    || nativeHeaders.containsKey(FORM_PENDING_HEADER)) {
                return failed(request);
            }
            final var token = captureToken(nativeHeaders);
            final RecordedRequest record;
            synchronized (this) {
                expire(SystemClock.elapsedRealtime());
                if (token != null) {
                    if (token.isEmpty()) return failed(request);
                    final var pending = marked.remove(token);
                    if (pending == null || pending.record == null || !matches(pending.record, request)) {
                        return failed(request);
                    }
                    record = pending.record;
                } else {
                    Pending selected = null;
                    int count = 0;
                    for (final var candidate : forms) {
                        if (matches(candidate.record, request)) { selected = candidate; count++; }
                    }
                    if (count > 1) {
                        forms.removeIf(pending -> matches(pending.record, request));
                        return failed(request);
                    }
                    if (selected != null) {
                        final long deadline = SystemClock.elapsedRealtime() + FORM_READY_WAIT_MS;
                        while (lowercase(selected.record.getHeaders()).containsKey(FORM_PENDING_HEADER)) {
                            final long remaining = deadline - SystemClock.elapsedRealtime();
                            if (remaining <= 0 || !forms.contains(selected)) {
                                forms.remove(selected);
                                return failed(request);
                            }
                            try { wait(remaining); }
                            catch (InterruptedException error) {
                                Thread.currentThread().interrupt();
                                forms.remove(selected);
                                return failed(request);
                            }
                            int currentMatches = 0;
                            for (final var candidate : forms) if (matches(candidate.record, request)) currentMatches++;
                            if (currentMatches != 1 || !forms.contains(selected)) {
                                forms.removeIf(pending -> matches(pending.record, request));
                                return failed(request);
                            }
                        }
                        forms.remove(selected);
                    }
                    record = selected == null ? null : selected.record;
                    final boolean preflight = request.getMethod().equals("OPTIONS")
                            && nativeHeaders.containsKey("origin") && nativeHeaders.containsKey("access-control-request-method");
                    if (record == null && !request.getMethod().equals("GET") && !request.getMethod().equals("HEAD") && !preflight) {
                        return failed(request);
                    }
                }
            }
            if (record != null && lowercase(record.getHeaders()).containsKey(CAPTURE_FAILURE_HEADER)) return failed(request);
            final var headers = new HashMap<String, String>();
            // Local schemes never carry cookies; CookieManager logs the full URL when parsing them fails (SPEC B-5).
            final var scheme = request.getUrl().getScheme();
            final var cookies = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)
                    ? CookieManager.getInstance().getCookie(request.getUrl().toString()) : null;
            headers.put("cookie", cookies == null ? "" : cookies);
            if (record != null) headers.putAll(lowercase(record.getHeaders()));
            headers.putAll(nativeHeaders);
            headers.remove(FORM_HEADER);
            headers.remove(FORM_FIELDS_HEADER);
            headers.remove(FORM_ID_HEADER);
            headers.remove(FORM_PENDING_HEADER);
            headers.remove(CAPTURE_FAILURE_HEADER);
            headers.remove(CANCEL_HEADER);
            headers.remove(NOTICE_HEADER);
            if (token != null) {
                stripToken(headers, token);
                if (captureToken(headers) != null) return failed(request);
            }
            final boolean form = record != null && "1".equals(lowercase(record.getHeaders()).get(FORM_HEADER));
            return new WebViewRequest(form ? WebViewRequestType.FORM : record == null ? WebViewRequestType.HTML : record.getType(),
                    request.getUrl().toString(), request.getMethod(), record == null ? "" : record.getBody(),
                    form ? formParameters(record) : record == null ? Map.of() : record.getFormParameters(), headers,
                    record == null ? "" : record.getTrace(), form ? headers.get("content-type") : record == null ? null : record.getEnctype(),
                    request.isForMainFrame(), request.isRedirect(), request.hasGesture());
        } catch (RuntimeException | JSONException error) {
            return failed(request);
        }
    }

    public static boolean hasCaptureFailure(final WebViewRequest request) {
        return request.getHeaders().containsKey(CAPTURE_FAILURE_HEADER);
    }

    public synchronized void clear() {
        marked.clear();
        forms.clear();
        notifyAll();
    }

    private void expire(final long now) {
        marked.values().removeIf(value -> now - value.recordedAt >= MAX_AGE_MS);
        forms.removeIf(value -> now - value.recordedAt >= MAX_AGE_MS);
    }

    private static boolean matches(final RecordedRequest record, final WebResourceRequest request) {
        // Fragments select document state and are never part of the HTTP address.
        // Fetch callbacks can retain one although the recorder normalizes it away.
        return record.getUrl().buildUpon().fragment(null).build()
                .equals(request.getUrl().buildUpon().fragment(null).build())
                && record.getMethod().equals(request.getMethod());
    }

    private static Map<String, String> formParameters(final RecordedRequest record) throws JSONException {
        final var result = new LinkedHashMap<String, String>();
        final var fields = new JSONArray(lowercase(record.getHeaders()).get(FORM_FIELDS_HEADER));
        for (int i = 0; i < fields.length(); i++) {
            final var pair = fields.getJSONArray(i);
            result.put(pair.getString(0), pair.getString(1));
        }
        return result;
    }

    static Map<String, String> lowercase(final Map<String, String> source) {
        final var result = new HashMap<String, String>();
        source.forEach((key, value) -> result.merge(key.toLowerCase(Locale.ROOT), value, (a, b) -> a + ", " + b));
        return result;
    }

    /** null means absent, empty means ambiguous/reserved malformed metadata. */
    static String captureToken(final Map<String, String> headers) {
        String found = null;
        for (final var field : new String[]{"content-language", "accept-language"}) {
            final var value = headers.get(field);
            if (value == null) continue;
            for (final var item : value.split(",", -1)) {
                final var candidate = item.trim();
                if (!candidate.toLowerCase(Locale.ROOT).contains("x-purl-")) continue;
                if (!TOKEN.matcher(candidate).matches() || found != null) return "";
                found = candidate;
            }
        }
        return found;
    }

    static void stripToken(final Map<String, String> headers, final String token) {
        for (final var field : new String[]{"content-language", "accept-language"}) {
            final var value = headers.get(field);
            if (value == null) continue;
            // Only our appended complete list member is removed; preceding caller text stays exact.
            if (value.equals(token)) headers.remove(field);
            else if (value.endsWith(", " + token)) headers.put(field, value.substring(0, value.length() - token.length() - 2));
        }
    }

    private static WebViewRequest failed(final WebResourceRequest request) {
        return new WebViewRequest(WebViewRequestType.HTML, request.getUrl().toString(), request.getMethod(), "",
                Map.of(), Map.of(CAPTURE_FAILURE_HEADER, "1"), "", null,
                request.isForMainFrame(), request.isRedirect(), request.hasGesture());
    }

    @Override public JSONObject getAdditionalHeaders(final String url) { return new JSONObject(); }
    @Override public String getAdditionalQueryParams() { return ""; }
    // Main-frame interception calls this before matching its form body: do not clear it here.
    @Override public void onLoadMainFrame(final String url) { }
    @Override public void onPageStarted(final String url) { }
}
