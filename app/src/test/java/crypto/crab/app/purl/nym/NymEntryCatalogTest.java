package crypto.crab.app.purl.nym;

import java.io.IOException;
import java.util.List;

import org.junit.Test;

import static org.junit.Assert.*;

public class NymEntryCatalogTest {
    private static final String FIRST = "7yGz9bkJKrY35p8ZHTqsPYT5KTGqHgCLthziHbz3zKTu";
    private static final String SECOND = "HemuzVJzjqw1curAC1xaV3wj111tnKjcPofzrQ3PCkRE";

    @Test public void fullIdentitiesAndOptionalCountrySurviveCollidingShortIds() throws Exception {
        final var expected = List.of(
                new NymEntryCatalog.Gateway(FIRST, "DE", "EB68F39"),
                new NymEntryCatalog.Gateway(SECOND, null, "EB68F3F"));
        assertEquals(expected, NymEntryCatalog.decode(FIRST + "\tDE\n" + SECOND + "\t"));
        assertEquals(expected, NymEntryCatalog.decode(SECOND + "\t\n" + FIRST + "\tDE"));
    }

    @Test public void emptyAndFailedDirectoryAreDistinctAndNonCanonicalRowsRefuse() throws Exception {
        assertTrue(NymEntryCatalog.decode("").isEmpty());
        assertThrows(IOException.class, () -> NymEntryCatalog.decode(null));
        assertThrows(IOException.class, () -> NymEntryCatalog.decode(FIRST + "\t" + "\n" + FIRST + "\tDE"));
        assertThrows(IOException.class, () -> NymEntryCatalog.decode(FIRST + "\tUnknown"));
        assertThrows(IOException.class, () -> NymEntryCatalog.decode("short ID\t"));
        assertFalse(NymEntryCatalog.validIdentity(""));
        assertFalse(NymEntryCatalog.validIdentity("EB68F39"));
    }
}
