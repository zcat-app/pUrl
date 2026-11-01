package crypto.crab.app.purl.ui.addressbook;

/** Chooses a full-height anchored menu when possible, or a window-centred scrollable menu. */
final class SavedPopupPlacement {
    enum Position { BELOW, ABOVE, CENTER }
    record Placement(Position position, int height) { }

    private SavedPopupPlacement() { }

    static Placement choose(int wantedHeight, int windowHeight, int above, int below) {
        final int height = Math.max(1, Math.min(wantedHeight, windowHeight));
        if (below >= height) return new Placement(Position.BELOW, height);
        if (above >= height) return new Placement(Position.ABOVE, height);
        return new Placement(Position.CENTER, height);
    }
}
