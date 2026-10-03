package crypto.crab.purl.lab;

public final class GeckoActivity extends LabActivity {
    static final String PROTECTIVE_STOP = "lab.gecko.protectiveStop";
    static final String COOKIE_PROBE = "lab.gecko.cookieProbe";
    @Override protected LabBackend createBackend() {
        return new GeckoBackend(getIntent().getBooleanExtra(PROTECTIVE_STOP, false),
                getIntent().getStringExtra(COOKIE_PROBE));
    }
    @Override protected int engineName() { return R.string.gecko; }
}
