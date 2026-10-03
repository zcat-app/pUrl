package crypto.crab.purl.lab;

public final class AdapterActivity extends LabActivity {
    @Override protected LabBackend createBackend() { return new AdapterBackend(); }
    @Override protected int engineName() { return R.string.adapter; }
}
