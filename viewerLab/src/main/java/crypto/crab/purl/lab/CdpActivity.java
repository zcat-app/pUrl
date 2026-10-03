package crypto.crab.purl.lab;

public final class CdpActivity extends LabActivity {
    @Override protected LabBackend createBackend() { return new CdpBackend(); }
    @Override protected int engineName() { return R.string.cdp; }
}
