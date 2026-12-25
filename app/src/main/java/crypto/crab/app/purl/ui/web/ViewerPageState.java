package crypto.crab.app.purl.ui.web;

import okhttp3.HttpUrl;

/** Token-owned request outcomes; provider page callbacks offer only renderer/address identity. */
final class ViewerPageState {
    enum Outcome { NOT_LOADED, LOADING, LOADED, FAILED }
    private RedirectCookieNoticeState.Token token;
    private String address, historyAddress;
    private boolean navigating;
    private RedirectCookieNoticeState.Token committedRequest;
    private boolean getOrigin;
    private Outcome outcome = Outcome.NOT_LOADED;
    private int failureMessage, httpStatus;
    private boolean terminalRefusal;
    private boolean localErrorDocument;

    // A broker refusal or a visit-wide DNS notice cannot identify this request's failure.
    enum LookupRecovery { NONE, CHECK_CONNECTION, DNS_SETTINGS }

    static LookupRecovery lookupRecovery(boolean directAndroidDns, boolean mainFrame, Exception failure,
                                         VpnObservation.Result observation) {
        if (!directAndroidDns || !mainFrame || !(failure instanceof java.net.UnknownHostException))
            return LookupRecovery.NONE;
        return observation == VpnObservation.Result.NO_DEFAULT_NETWORK
                ? LookupRecovery.CHECK_CONNECTION : LookupRecovery.DNS_SETTINGS;
    }

    synchronized void localFailure(RedirectCookieNoticeState.Token current, int message) {
        if (terminalRefusal || !RedirectCookieNoticeState.samePage(token, current)) return;
        fail(current, message);
        localErrorDocument = !responseObserved;
    }

    synchronized boolean localErrorDocument() { return localErrorDocument; }
    private RefusalNavigation refusalNavigation;
    private static final class RefusalNavigation {
        final RedirectCookieNoticeState.Token token;
        final String source, target;
        RefusalNavigation(RedirectCookieNoticeState.Token token, String source, String target) {
            this.token = token; this.source = source; this.target = target;
        }
    }
    private boolean responseObserved, nativeForwarded, finishObserved, adapterFailure, adapterHttpFailure;

    // Display time only. Preparing an app load and adopting its first token are one navigation.
    static final long SLOW_SITE_MS = 25_000;
    private long waitStarted = -1;
    private boolean cancelled;
    synchronized void prepare() { reset(); outcome = Outcome.LOADING; }
    synchronized void prepareRedirect() {
        final long previous = outcome == Outcome.LOADING ? waitStarted : -1;
        prepare();
        waitStarted = previous;
    }
    synchronized void cancel() { reset(); cancelled = true; }
    synchronized boolean cancelled() { return cancelled; }

    /** Re-evaluate the live owner on every wakeup, even if an old callback was already queued. */
    synchronized long elapsedWait(long now, boolean eligible) {
        if (!eligible || outcome != Outcome.LOADING) {
            waitStarted = -1;
            return -1;
        }
        if (waitStarted < 0) waitStarted = now;
        return now - waitStarted;
    }

    synchronized long observedWait(long now) {
        return outcome == Outcome.LOADING && waitStarted >= 0 ? now - waitStarted : -1;
    }

    synchronized long remainingWait(long now, boolean eligible) {
        final long elapsed = elapsedWait(now, eligible);
        return elapsed < 0 ? -1 : Math.max(0, SLOW_SITE_MS - elapsed);
    }

    synchronized String displayHost() {
        final var parsed = address == null ? null : HttpUrl.parse(address);
        if (parsed == null) return "";
        final String host = parsed.host();
        return host.length() <= 26 && host.matches("[a-z0-9.-]+") ? host : "";
    }
    synchronized void reset() { localErrorDocument = false; committedRequest = null; historyAddress = null; navigating = false; waitStarted = -1; cancelled = false; terminalRefusal = false; refusalNavigation = null; token = null; address = null; getOrigin = false; outcome = Outcome.NOT_LOADED; failureMessage = httpStatus = 0; responseObserved = nativeForwarded = finishObserved = adapterFailure = adapterHttpFailure = false; }
    synchronized void request(RedirectCookieNoticeState.Token current, String url) {
        request(current, url, null);
    }
    synchronized void request(RedirectCookieNoticeState.Token current, String url, String method) {
        if (current == null || (terminalRefusal && RedirectCookieNoticeState.samePage(token, current))) return;
        final String nextAddress = normalize(url);
        if (!RedirectCookieNoticeState.samePage(token, current)) {
            if (token != null || outcome != Outcome.LOADING) waitStarted = -1;
            localErrorDocument = false;
            cancelled = false;
            getOrigin = "GET".equals(method);
            terminalRefusal = false; refusalNavigation = null;
            outcome = Outcome.LOADING; failureMessage = httpStatus = 0;
            responseObserved = nativeForwarded = finishObserved = adapterFailure = adapterHttpFailure = false;
        } else if (address != null && !address.equals(nextAddress)) {
            refusalNavigation = null;
            // A retained redirect shares the request token, not the source document's finish.
            responseObserved = nativeForwarded = finishObserved = false;
            if (outcome != Outcome.FAILED) outcome = Outcome.LOADING;
        }
        committedRequest = null; historyAddress = null; token = current; address = nextAddress;
    }
    synchronized void response(RedirectCookieNoticeState.Token current, int status) {
        if (terminalRefusal || !RedirectCookieNoticeState.samePage(token, current)) return;
        localErrorDocument = false;
        responseObserved = true;
        if (status >= 400) { outcome = Outcome.FAILED; httpStatus = status; adapterHttpFailure = true; }
        else completeIfObserved();
    }
    /** Retained work may move an existing page, but cannot establish ownership after replacement. */
    synchronized boolean retainedResponse(RedirectCookieNoticeState.Token current, String url, int status) {
        if (terminalRefusal || !RedirectCookieNoticeState.samePage(token, current)) return false;
        request(current, url);
        response(current, status);
        return true;
    }
    synchronized boolean refuse(RedirectCookieNoticeState.Token current, String url, int message) {
        if (!RedirectCookieNoticeState.samePage(token, current) || !matches(url)) return false;
        fail(current, message);
        terminalRefusal = true; refusalNavigation = null;
        return true;
    }
    /** One current main-navigation observation, never request or route authority. */
    synchronized void observeRefusalNavigation(RedirectCookieNoticeState.Token current, String source, String target) {
        if (terminalRefusal || source == null || !RedirectCookieNoticeState.samePage(token, current) || !matches(source)) return;
        refusalNavigation = new RefusalNavigation(current, address, normalize(target));
    }
    synchronized boolean refuseNavigation(RedirectCookieNoticeState.Token current, String url, int message) {
        if (!RedirectCookieNoticeState.samePage(token, current)) return false;
        final var observed = refusalNavigation;
        if (!terminalRefusal && observed != null && RedirectCookieNoticeState.samePage(observed.token, current)
                && observed.source.equals(address) && observed.target.equals(normalize(url))) {
            address = observed.target; failureMessage = httpStatus = 0;
            responseObserved = nativeForwarded = finishObserved = adapterFailure = adapterHttpFailure = false;
        }
        return refuse(current, url, message);
    }
    synchronized void forwarded(RedirectCookieNoticeState.Token current) {
        if (!terminalRefusal && RedirectCookieNoticeState.samePage(token, current)) { nativeForwarded = true; completeIfObserved(); }
    }
    synchronized void fail(RedirectCookieNoticeState.Token current, int message) {
        if (terminalRefusal || !RedirectCookieNoticeState.samePage(token, current)) return;
        outcome = Outcome.FAILED; failureMessage = message; adapterFailure = true;
        // failedRequest's synthetic 502 is an adapter refusal, not a destination response.
        if (!adapterHttpFailure) httpStatus = 0;
    }
    synchronized void providerFailure(String url, int message, int status) {
        if (!matches(url) && !matchesHistory(url)) return;
        outcome = Outcome.FAILED;
        if (message != 0 && failureMessage == 0) failureMessage = message;
        if (status != 0 && !adapterFailure && !adapterHttpFailure) httpStatus = status;
    }
    synchronized void finished(String url) {
        finished(url, url, false);
    }
    synchronized void finished(String url, String displayed, boolean allowHistory) {
        if (url == null || "about:blank".equals(url)) return;
        final boolean rewritten = allowHistory && outcome == Outcome.LOADING
                && committedRequest != null && committedRequest == token && responseObserved
                && url.equals(displayed) && matchesHistory(url);
        if (matches(url) || rewritten) {
            navigating = false; finishObserved = true;
            completeIfObserved();
        }
    }
    /** A matching error document can be shown without granting loaded-page actions. */
    synchronized boolean hasFinishedDocument() {
        return finishObserved && (outcome == Outcome.LOADED || outcome == Outcome.FAILED);
    }
    private void completeIfObserved() {
        if (outcome == Outcome.LOADING && finishObserved && (responseObserved || nativeForwarded)) outcome = Outcome.LOADED;
    }
    private boolean matches(String url) { return address != null && address.equals(normalize(url)); }
    synchronized Outcome outcome() { return outcome; }
    synchronized boolean isLoadedAt(String url) { return url != null && outcome == Outcome.LOADED && matches(url); }
    // A provider history entry may name the displayed document for Save only.
    // Never change the network address used for request, reload or failure attribution.
    synchronized Object documentIdentity() { return token; }
    synchronized void navigationStarted() {
        navigating = true;
        committedRequest = null;
        historyAddress = null;
    }
    // Inline replaceState can advance getUrl() before the original history callback.
    // Witness only the intercepted entry. A subsequent displayed visit and finish
    // must independently confirm the rewritten address.
    synchronized void originalEntry(String url, String original, String displayed) {
        if (navigating && outcome == Outcome.LOADING && responseObserved && token != null
                && url != null && url.equals(original) && matches(url) && sameOrigin(displayed))
            committedRequest = token;
    }
    synchronized void visited(String url, boolean reload) {
        historyAddress = null;
        if (reload || address == null || url == null) {
            committedRequest = null;
            return;
        }
        if (outcome == Outcome.LOADING) {
            // Inline history edits can precede onPageFinished. First require
            // the provider's original entry for this exact intercepted response.
            if (matches(url) && token != null && responseObserved) committedRequest = token;
            if (committedRequest == null || committedRequest != token) return;
        } else if (navigating || outcome != Outcome.LOADED) return;
        if (sameOrigin(url)) historyAddress = normalize(url);
        else committedRequest = null;
    }
    private boolean sameOrigin(String url) {
        if (url == null || address == null) return false;
        final var source = HttpUrl.parse(address);
        final var target = HttpUrl.parse(url);
        return source != null && target != null && source.scheme().equals(target.scheme())
                && source.host().equals(target.host()) && source.port() == target.port();
    }
    private boolean matchesHistory(String url) {
        return url != null && historyAddress != null && historyAddress.equals(normalize(url));
    }
    synchronized boolean canSave(String url, boolean allowHistory) {
        return !navigating && outcome == Outcome.LOADED && url != null
                && (matches(url) || allowHistory && matchesHistory(url));
    }
    synchronized RedirectCookieNoticeState.Token loadedGet(String url) {
        return getOrigin && isLoadedAt(url) ? token : null;
    }
    synchronized int failureMessage() { return failureMessage; }
    synchronized int httpStatus() { return httpStatus; }
    private static String normalize(String url) {
        final var parsed = HttpUrl.parse(url);
        return parsed == null ? url : parsed.newBuilder().fragment(null).build().toString();
    }
}
