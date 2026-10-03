package crypto.crab.purl.lab;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Synthetic Fetch header experiment, NOT the production B-6 cookie policy.
 *
 * Chromium 133 stores response cookies before a Fetch response pause, and its network jar can
 * replace an overridden request Cookie. Therefore neither an acknowledgment nor these diagnostic
 * counters establishes wire filtering or storage prevention. Same-origin destination-only cookie
 * authority is deliberately unimplemented; browser-proposed cookies pass through in that case.
 * No URL, method, upload body, cookie jar, or browser setting is changed by this helper.
 */
public final class CdpCookieProbePolicy {
    public enum Mode {
        NATIVE_CONTROL,
        FILTER_KEEP_REFERER,
        FILTER_OMIT_REFERER
    }

    private static final int MAX_TRACKED_REQUESTS = 512;
    private final Mode mode;
    private final String mainFrameId;
    private final Map<String, Chain> chains = new HashMap<>();

    /** mainFrameId must come from Page.getFrameTree, not the first observed Document request. */
    public CdpCookieProbePolicy(Mode mode, String mainFrameId) {
        this.mode = Objects.requireNonNull(mode);
        if (mainFrameId == null || mainFrameId.isEmpty()) {
            throw new IllegalArgumentException("Main frame identity is required");
        }
        this.mainFrameId = mainFrameId;
    }

    /**
     * Call once per Fetch.requestPaused event. The caller retains the returned immutable decision
     * for STEP/RUN retries, and owns DROP, command acknowledgment, lifecycle and controller loss.
     * Do not feed a previously handled event back after command failure.
     */
    public synchronized Result onPaused(JSONObject paused) throws JSONException {
        String requestId = paused.getString("requestId");
        if (requestId.isEmpty()) throw new JSONException("Empty Fetch request identity");
        JSONObject command = new JSONObject().put("requestId", requestId);
        if (mode == Mode.NATIVE_CONTROL) {
            return new Result("Fetch.continueRequest", command,
                    "NATIVE_CONTROL; no header overrides; native cookie policy, not B-6");
        }

        JSONObject request = paused.getJSONObject("request");
        Origin current = Origin.parse(request.getString("url"));
        if (current == null) return reject(command, "unsupported or ambiguous HTTP origin");
        boolean response = paused.has("responseStatusCode") || paused.has("responseErrorReason");
        Chain chain = chains.get(requestId);
        if (!response) {
            if (chain != null) return reject(command, "duplicate request pause");
            String predecessor = paused.optString("redirectedRequestId");
            if (!predecessor.isEmpty()) {
                chain = chains.remove(predecessor);
                if (chain == null) return reject(command, "redirect predecessor unavailable");
            } else {
                chain = new Chain(current, "Document".equals(paused.optString("resourceType"))
                        && mainFrameId.equals(paused.optString("frameId")));
            }
            if (chains.size() >= MAX_TRACKED_REQUESTS) {
                return reject(command, "chain capacity exceeded");
            }
            chains.put(requestId, chain);
        } else if (chain == null) {
            return reject(command, "response request identity unavailable");
        }

        boolean sameOrigin = chain.initialOrigin.equals(current);
        if (response) {
            if (!isRedirect(paused)) chains.remove(requestId);
            return responseDecision(paused, command, sameOrigin && chain.topLevel);
        }
        return requestDecision(request, command, sameOrigin);
    }

    /** Call only after canceling/abandoning all outstanding checkpoints. */
    public synchronized void clear() {
        chains.clear();
    }

    private Result requestDecision(JSONObject request, JSONObject command, boolean sameOrigin)
            throws JSONException {
        JSONObject original = request.getJSONObject("headers");
        JSONArray replacement = new JSONArray();
        boolean proposedCookie = false;
        boolean proposedReferer = false;
        for (Iterator<String> names = original.keys(); names.hasNext();) {
            String name = names.next();
            String value = original.getString(name);
            if ("Cookie".equalsIgnoreCase(name)) {
                proposedCookie |= !value.isEmpty();
                if (!sameOrigin) continue;
            }
            if ("Referer".equalsIgnoreCase(name)) {
                proposedReferer = true;
                // In Chromium 133 an explicitly copied Referer sets NEVER_CLEAR. Omitting it
                // leaves the separate native referrer field/policy intact; verify on the wire.
                if (mode == Mode.FILTER_OMIT_REFERER) continue;
            }
            replacement.put(header(name, value));
        }
        if (!sameOrigin) {
            // Deliberately test the common empty-header hypothesis. Native jar processing may
            // replace this value after Fetch continuation; this is NOT a verified cookie block.
            replacement.put(header("Cookie", ""));
        }
        command.put("headers", replacement);
        return new Result("Fetch.continueRequest", command,
                mode + "; initialOriginMatch=" + sameOrigin
                        + "; proposedCookie=" + proposedCookie
                        + "; proposedReferer=" + proposedReferer
                        + "; emptyCookieOverride=" + !sameOrigin
                        + "; native jar may replace override; same-origin destination-only"
                        + " authority filtering UNIMPLEMENTED; wire receipt required; not B-6");
    }

    private Result responseDecision(JSONObject paused, JSONObject command, boolean allowSetCookie)
            throws JSONException {
        JSONArray original = paused.optJSONArray("responseHeaders");
        if (original == null || !paused.has("responseStatusCode")) {
            return new Result("Fetch.continueRequest", command,
                    mode + "; response has no editable headers; cookie storage not controlled");
        }
        JSONArray replacement = new JSONArray();
        int removed = 0;
        for (int i = 0; i < original.length(); i++) {
            JSONObject entry = original.getJSONObject(i);
            String name = entry.getString("name");
            String value = entry.getString("value");
            if (!allowSetCookie && "Set-Cookie".equalsIgnoreCase(name)) removed++;
            else replacement.put(header(name, value));
        }
        String diagnostic = mode + "; responseSetCookieLinesRemoved=" + removed
                + "; originalOriginTopLevel=" + allowSetCookie
                + "; native cookie storage precedes Fetch response pause; stripping is too late"
                + " to prevent storage; acceptance/provenance not established; not B-6";
        if (removed == 0) return new Result("Fetch.continueRequest", command, diagnostic);
        command.put("responseCode", paused.getInt("responseStatusCode"))
                .put("responseHeaders", replacement);
        if (paused.has("responseStatusText")) {
            command.put("responsePhrase", paused.getString("responseStatusText"));
        }
        return new Result("Fetch.continueResponse", command, diagnostic);
    }

    private static boolean isRedirect(JSONObject paused) throws JSONException {
        int status = paused.optInt("responseStatusCode");
        if (status != 301 && status != 302 && status != 303 && status != 307 && status != 308) {
            return false;
        }
        JSONArray headers = paused.optJSONArray("responseHeaders");
        if (headers == null) return false;
        for (int i = 0; i < headers.length(); i++) {
            JSONObject entry = headers.getJSONObject(i);
            if ("Location".equalsIgnoreCase(entry.getString("name"))) return true;
        }
        return false;
    }

    private static JSONObject header(String name, String value) throws JSONException {
        return new JSONObject().put("name", name).put("value", value);
    }

    private Result reject(JSONObject command, String reason) throws JSONException {
        return new Result("Fetch.failRequest", command.put("errorReason", "BlockedByClient"),
                mode + "; probe rejected: " + reason + "; response rejection cannot undo storage");
    }

    /** No mutable JSON object escapes; each parameters() call returns an independent copy. */
    public static final class Result {
        public final String method;
        public final String diagnostic;
        private final String encodedParameters;

        private Result(String method, JSONObject parameters, String diagnostic) {
            this.method = method;
            this.diagnostic = diagnostic;
            this.encodedParameters = parameters.toString();
        }

        public JSONObject parameters() throws JSONException {
            return new JSONObject(encodedParameters);
        }
    }

    private static final class Chain {
        final Origin initialOrigin;
        final boolean topLevel;

        Chain(Origin initialOrigin, boolean topLevel) {
            this.initialOrigin = initialOrigin;
            this.topLevel = topLevel;
        }
    }

    private static final class Origin {
        final String scheme;
        final String host;
        final int port;

        Origin(String scheme, String host, int port) {
            this.scheme = scheme;
            this.host = host;
            this.port = port;
        }

        static Origin parse(String url) {
            try {
                URI uri = new URI(url);
                if (uri.getScheme() == null || uri.getHost() == null || uri.getRawUserInfo() != null) {
                    return null;
                }
                String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
                if (!"http".equals(scheme) && !"https".equals(scheme)) return null;
                int port = uri.getPort();
                if (port > 65535) return null;
                if (port == -1) port = "https".equals(scheme) ? 443 : 80;
                return new Origin(scheme, uri.getHost().toLowerCase(Locale.ROOT), port);
            } catch (URISyntaxException error) {
                return null;
            }
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Origin)) return false;
            Origin that = (Origin) other;
            return port == that.port && scheme.equals(that.scheme) && host.equals(that.host);
        }

        @Override public int hashCode() {
            return Objects.hash(scheme, host, port);
        }
    }
}
