package crypto.crab.app.purl.ui.web;

import okhttp3.HttpUrl;

/** Navigation-owned, thread-safe notice identity; no cookies, URLs or state are logged/persisted. */
final class RedirectCookieNoticeState {
    private Page page;
    private String pendingAddress;
    private long lifecycleEpoch;
    private boolean foreground;
    private boolean destroyed;

    synchronized void resume() {
        if (!destroyed) { foreground = true; lifecycleEpoch++; }
    }

    synchronized void pause() {
        foreground = false;
        lifecycleEpoch++;
    }

    synchronized void destroy() {
        destroyed = true;
        pause();
        cancelNavigation();
    }

    synchronized void prepareNavigation(final String address) {
        if (destroyed) return;
        page = new Page();
        pendingAddress = normalize(address);
    }

    synchronized void cancelNavigation() {
        page = null;
        pendingAddress = null;
    }

    synchronized Token requestStarted(final String address, final boolean mainFrame, final boolean redirect) {
        if (destroyed) return null;
        if (mainFrame) {
            if (pendingAddress != null) {
                // A late main-frame callback from the replaced load cannot adopt
                // the token reserved before the app requested a different URL.
                if (!pendingAddress.equals(normalize(address))) return null;
                pendingAddress = null;
            } else if (page == null || !redirect) {
                // Also owns renderer-initiated loads (e.g. POST), which do not
                // necessarily call shouldOverrideUrlLoading.
                page = new Page();
            }
        } else if (pendingAddress != null) {
            // Old-document resources arriving before the new main request are
            // not allowed to spend that new page's notice.
            return null;
        }
        return page == null ? null : new Token(page, lifecycleEpoch);
    }

    synchronized boolean isCurrent(final Token token) {
        return token != null && !destroyed && foreground && token.page == page
                && token.lifecycleEpoch == lifecycleEpoch;
    }

    synchronized boolean claim(final Token token) {
        if (!isCurrent(token) || page.shown) return false;
        page.shown = true;
        return true;
    }

    synchronized boolean claimIssued(final Token token) {
        if (!isCurrent(token) || page.shown || page.issuedShown) return false;
        page.issuedShown = true;
        return true;
    }

    static boolean samePage(final Token left, final Token right) {
        return left != null && right != null && left.page == right.page;
    }

    private static String normalize(final String address) {
        final var parsed = HttpUrl.parse(address);
        return parsed == null ? address : parsed.newBuilder().fragment(null).build().toString();
    }

    private static final class Page { boolean shown; boolean issuedShown; }

    static final class Token {
        private final Page page;
        private final long lifecycleEpoch;
        private Token(final Page page, final long lifecycleEpoch) {
            this.page = page;
            this.lifecycleEpoch = lifecycleEpoch;
        }
    }
}
