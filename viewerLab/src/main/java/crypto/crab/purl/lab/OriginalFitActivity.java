package crypto.crab.purl.lab;

/** Opt-in P-021 candidate; the original adapter comparison stays unchanged. */
public final class OriginalFitActivity extends LabActivity {
    @Override protected LabBackend createBackend() { return new OriginalFitBackend(); }
    @Override protected int engineName() { return R.string.original_fit; }
}
