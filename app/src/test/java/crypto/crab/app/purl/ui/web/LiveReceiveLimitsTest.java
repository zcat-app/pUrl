package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.ArchiveLimits;
import crypto.crab.app.purl.model.ArchiveLimitsTest;
import crypto.crab.app.purl.ui.web.PrivateLibraryActivity.ReceiveLimits;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LiveReceiveLimitsTest {
    @Test public void ordinary16KeepsSingleLimitAndFileOnlyUnchanged() {
        final var policy = ArchiveLimitsTest.legacyAllowance();
        for (int fileMiB : new int[]{128, 64, 16, 8, 1}) {
            final var preview = ReceiveLimits.from(policy.transfer(fileMiB, false));
            final int expected = Math.min(fileMiB, 16);
            assertFalse(preview.fileOnly);
            assertFalse(preview.split());
            assertEquals(expected, preview.receiveMiB);
            assertEquals(expected, preview.postMiB);

            final var file = ReceiveLimits.from(policy.transfer(fileMiB, true));
            assertTrue(file.fileOnly);
            assertFalse(file.split());
            assertEquals(fileMiB, file.receiveMiB);
        }
    }

    @Test public void profile64DistinguishesSplitLowerAndUnchangedLimits() {
        final var policy = ArchiveLimits.current();
        assertSplit(policy, 128, 64, 16);
        assertSplit(policy, 64, 64, 16);
        assertSplit(policy, 40, 40, 16);
        assertSplit(policy, 17, 17, 16);
        assertSinglePreview(policy, 16, 16);
        assertSinglePreview(policy, 8, 8);
        assertFileOnly(policy, 128);
        assertFileOnly(policy, 40);
        assertFileOnly(policy, 8);
    }

    @Test public void profile128DistinguishesSplitLowerAndUnchangedLimits() {
        final var policy = ArchiveLimitsTest.futureAllowance(128);
        assertSplit(policy, 200, 128, 16);
        assertSplit(policy, 128, 128, 16);
        assertSplit(policy, 64, 64, 16);
        assertSplit(policy, 40, 40, 16);
        assertSplit(policy, 17, 17, 16);
        assertSinglePreview(policy, 16, 16);
        assertSinglePreview(policy, 8, 8);
        assertFileOnly(policy, 200);
        assertFileOnly(policy, 128);
        assertFileOnly(policy, 40);
        assertFileOnly(policy, 8);
    }

    private static void assertSplit(ArchiveLimits policy, int fileMiB, int pageMiB, int postMiB) {
        final var limits = ReceiveLimits.from(policy.transfer(fileMiB, false));
        assertFalse(limits.fileOnly);
        assertTrue(limits.split());
        assertEquals(pageMiB, limits.receiveMiB);
        assertEquals(postMiB, limits.postMiB);
    }

    private static void assertSinglePreview(ArchiveLimits policy, int fileMiB, int expectedMiB) {
        final var limits = ReceiveLimits.from(policy.transfer(fileMiB, false));
        assertFalse(limits.fileOnly);
        assertFalse(limits.split());
        assertEquals(expectedMiB, limits.receiveMiB);
        assertEquals(expectedMiB, limits.postMiB);
    }

    private static void assertFileOnly(ArchiveLimits policy, int fileMiB) {
        final var limits = ReceiveLimits.from(policy.transfer(fileMiB, true));
        assertTrue(limits.fileOnly);
        assertFalse(limits.split());
        assertEquals(fileMiB, limits.receiveMiB);
    }
}
