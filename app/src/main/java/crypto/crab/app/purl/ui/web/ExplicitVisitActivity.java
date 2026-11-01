package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.utils.ViewerDestination;

/** Non-exported explicit opening. Never changes the global default or an existing route. */
public final class ExplicitVisitActivity extends WebActivity {
    public static final String WITH_TOR = "crypto.crab.app.purl.internal.VISIT_TOR";
    @Override protected boolean initialTorSelection() { return getIntent().getBooleanExtra(WITH_TOR, true); }
    @Override protected boolean initialEntryAllowed() {
        return getIntent().hasExtra(WITH_TOR) && ViewerDestination.classifyUrl(
                getIntent().getStringExtra(URL_TO_LOAD_IN_WEBVIEW)).kind() == ViewerDestination.Kind.ORDINARY;
    }
}
