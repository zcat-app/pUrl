package crypto.crab.purl.lab;

public final class CdpActivity extends LabActivity {
    static final String PROTECTIVE_STOP = "lab.cdp.protectiveStop";
    static final String COOKIE_PROBE = "lab.cdp.cookieProbe";
    @Override protected LabBackend createBackend() {
        String mode = getIntent().getStringExtra(COOKIE_PROBE);
        return new CdpBackend(getIntent().getBooleanExtra(PROTECTIVE_STOP, false),
                mode == null ? null : CdpCookieProbePolicy.Mode.valueOf(mode));
    }
    @Override protected int engineName() { return R.string.cdp; }
}
