package crypto.crab.purl.lab;

public final class GeckoActivity extends LabActivity {
    @Override protected LabBackend createBackend() { return new GeckoBackend(); }
    @Override protected int engineName() { return R.string.gecko; }
}
