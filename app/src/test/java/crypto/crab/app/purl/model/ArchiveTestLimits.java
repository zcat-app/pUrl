package crypto.crab.app.purl.model;

/** Test source set only. No preference, IPC or file selects a future profile. */
public final class ArchiveTestLimits {
    private ArchiveTestLimits() {}
    public static ArchiveLimits profile(int mib) { return ArchiveLimits.future(mib); }
}
