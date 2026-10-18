package crypto.crab.app.purl.model;

import org.junit.Test;
import static org.junit.Assert.*;

public class OwnedRasterBirthTest {
    @Test public void onlyTheTwoFixedPlatformSpellingsIdentifyTheOriginalIsolatedComponent() {
        final var base="crypto.crab.app.purl:post_raster";
        assertTrue(OwnedRasterBirth.matchesRole("crypto.crab.app.purl",base));
        assertTrue(OwnedRasterBirth.matchesRole("crypto.crab.app.purl",base+":crypto.crab.app.purl.model.OwnedRasterService"));
        for(final var name:new String[]{null,"",base+":other.Service",base+"x",base+":crypto.crab.app.purl.model.OwnedRasterService:helper",
            "other.app:post_raster",base+"\u0000",base.toUpperCase(),"crypto.crab.app.purl:owned_content"})
            assertFalse(OwnedRasterBirth.matchesRole("crypto.crab.app.purl",name));
    }
}
