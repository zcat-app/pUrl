package crypto.crab.app.purl.ui.web;

import okhttp3.Response;

/** Only the metadata already shown by the inspector. No response body or transport owner is retained. */
record DebugRequestDetails(String method, String url, String agent, String proxy, ResponseDetails response) {
    record ResponseDetails(String status, String contentType, String length, String date) { }

    DebugRequestDetails withResponse(Response original) {
        return new DebugRequestDetails(method, url, agent, proxy, new ResponseDetails(
                original.code() + ": " + original.message(), header(original, "content-type"),
                header(original, "content-length"), header(original, "Date")));
    }

    private static String header(Response response, String name) {
        final String value = response.header(name);
        return value == null ? "—" : value;
    }
}
