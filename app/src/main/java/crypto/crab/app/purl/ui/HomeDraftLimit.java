package crypto.crab.app.purl.ui;

/** Whole-edit URL admission shared by Home, Visit and Saved. */
final class HomeDraftLimit {
    static final int MAX_UNITS = 65_536;

    private HomeDraftLimit() { }

    static boolean fits(int retained, int inserted) {
        // Allow deletion even while a legacy record still exceeds the interactive limit.
        return inserted == 0 || inserted <= MAX_UNITS - retained;
    }
}
