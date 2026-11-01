package crypto.crab.app.purl.ui.addressbook;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class SavedPopupPlacementTest {
    @Test public void keepsMenuBelowWhenItFits() {
        assertEquals(new SavedPopupPlacement.Placement(SavedPopupPlacement.Position.BELOW, 400),
                SavedPopupPlacement.choose(400, 800, 500, 400));
    }

    @Test public void movesAboveLowAnchorWhenFullMenuFitsThere() {
        assertEquals(new SavedPopupPlacement.Placement(SavedPopupPlacement.Position.ABOVE, 652),
                SavedPopupPlacement.choose(652, 1015, 777, 118));
    }

    @Test public void centersRatherThanCroppingWhenNeitherSideFits() {
        assertEquals(new SavedPopupPlacement.Placement(SavedPopupPlacement.Position.CENTER, 700),
                SavedPopupPlacement.choose(700, 800, 350, 350));
    }

    @Test public void capsOversizedMenuToVisibleWindowForScrolling() {
        assertEquals(new SavedPopupPlacement.Placement(SavedPopupPlacement.Position.CENTER, 300),
                SavedPopupPlacement.choose(900, 300, 100, 150));
    }
}
