package crypto.crab.app.purl.model;

import java.io.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ArchiveLimitsTest {
    public static ArchiveLimits legacyAllowance() { return ArchiveLimits.LEGACY; }
    public static ArchiveLimits lowerAllowance() { return ArchiveLimits.current(); }
    public static ArchiveLimits futureAllowance(int mib) { return ArchiveLimits.future(mib); }
    private static final int MIB = 1024 * 1024;

    @Test public void defaultAndDeliberateOptInUseTheSameStorageFormat() throws Exception {
        var initial = ArchiveLimits.current();
        assertEquals(OwnedContentJournal.ARCHIVE_SERVICE, initial.version);
        assertEquals(64L * MIB, initial.reservation(-1));
        assertEquals(128 * MIB, initial.supportedBytes);
        assertThrows(IOException.class, () -> initial.reservation(64L * MIB + 1));
        var selected = ArchiveLimits.snapshot(() -> 128);
        assertEquals(initial.version, selected.version);
        assertEquals(128L * MIB, selected.reservation(-1));
        assertEquals(64L * MIB, ArchiveLimits.current().reservation(-1));
        assertEquals(128L * MIB, initial.stored().reservation(-1));
        assertEquals(32L * MIB, initial.transfer(32, false).receiveBytes);
    }

    @Test public void actualCountsAreInclusiveAndUnknownProvidersStillHaveABound() throws Exception {
        for (final int mib : new int[]{16, 64, 128}) {
            final var limits = mib == 16 ? ArchiveLimits.LEGACY : ArchiveLimits.future(mib);
            final long n = (long)mib * MIB;
            assertEquals(n, limits.reservation(-1));
            assertEquals(n - 1, limits.reservation(n - 1));
            assertEquals(n, limits.reservation(n));
            assertEquals(n, limits.advance(n, n - 1, 1));
            for (final long invalid : new long[]{-2, 0, n + 1, Long.MIN_VALUE, Long.MAX_VALUE})
                assertThrows(IOException.class, () -> limits.reservation(invalid));
            assertThrows(IOException.class, () -> limits.advance(n, n, 1));
            assertThrows(IOException.class, () -> limits.advance(n, n - 1, Long.MAX_VALUE));
            assertThrows(IOException.class, () -> limits.advance(n, -1, 1));
            assertThrows(IOException.class, () -> limits.advance(n, 1, -1));
            assertThrows(IOException.class, () -> limits.advance(n + 1, 0, 1));
            assertThrows(IOException.class, () -> limits.advance(2, 1, 2));
        }
    }

    @Test public void preferenceReadFailsClosedAndReviewIsRecheckedBeforeStart() throws Exception {
        for (Object invalid : new Object[]{null, "128", 128L, 0, 16, 32, 63, 65, 127, 129})
            assertThrows(IOException.class, () -> ArchiveLimits.snapshot(() -> invalid));
        assertThrows(IOException.class, () -> ArchiveLimits.snapshot(() -> {throw new IOException();}));
        assertThrows(IOException.class, () -> ArchiveLimits.snapshot(() -> {throw new SecurityException();}));
        final var value = new AtomicReference<>(128);
        final var reviewed = ArchiveLimits.snapshot(value::get).transfer(128, false);
        assertTrue(reviewed.matchesStart(128, ArchiveLimits.snapshot(value::get)));
        assertFalse(reviewed.matchesStart(127, ArchiveLimits.snapshot(value::get)));
        value.set(64);
        final var next = ArchiveLimits.snapshot(value::get);
        assertFalse(reviewed.matchesStart(128, next));
        assertEquals(128L * MIB, reviewed.receiveBytes);
        final var lowered = next.transfer(128, false);
        assertEquals(64L * MIB, lowered.receiveBytes);
        assertTrue(lowered.reviewed(128L * MIB, false));
        assertFalse(lowered.reviewed(128L * MIB + 1, false));
        assertFalse(next.transfer(127, false).reviewed(128L * MIB, false));
        assertTrue(lowered.reviewed(16L * MIB, true));
        assertFalse(lowered.reviewed(16L * MIB + 1, true));
        assertEquals(7200000, lowered.receiveMillis);
        assertEquals(300000, next.transfer(16, false).receiveMillis);
        assertEquals(7200000, next.transfer(17, false).receiveMillis);
        assertEquals(7200000, next.transfer(1, true).receiveMillis);
        assertEquals(2047L * MIB, next.transfer(2047, true).receiveBytes);
        assertEquals(16L * MIB, ArchiveLimits.LEGACY.transfer(128, false).receiveBytes);
    }

    private static DataInputStream encodedList(int kind, long length) throws IOException {
        final var bytes = new ByteArrayOutputStream();
        try (final var out = new DataOutputStream(bytes)) {
            out.writeInt(2);
            for (int id = 1; id <= 2; id++) {
                out.writeLong(id);
                out.writeInt(id == 1 ? kind : 0);
                out.writeLong(id == 1 ? length : 80);
                out.write(new byte[32]);
            }
        }
        return new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
    }

    @Test public void onlyRawMetadataUsesLargerFormatIndependentOfNewInput() throws Exception {
        final var limits = ArchiveLimits.current();
        final long n = 128L * MIB;
        final var list = OwnedLibraryClient.list(encodedList(1, n), limits);
        assertEquals(2, list.size());
        assertEquals(n, list.get(0).length());
        assertEquals(80, list.get(1).length());
        assertThrows(IOException.class, () -> OwnedLibraryClient.list(encodedList(1, n + 1), limits));
        assertThrows(IOException.class, () -> OwnedLibraryClient.list(encodedList(1, n), ArchiveLimits.LEGACY));
        for (int other : new int[]{0, 4, 5})
            assertThrows(IOException.class, () -> OwnedLibraryClient.list(encodedList(other, 16L * MIB + 1), limits));
        assertEquals(Integer.MAX_VALUE, OwnedLibraryClient.list(encodedList(17, Integer.MAX_VALUE), limits).get(0).length());
    }

    @Test public void effectivePreviewReceiveAndPostLimitsFollowFrozenPolicy() {
        final long postMax = SelectedPostCodec.MAX_PACKAGE_BYTES;
        assertEquals(16L * MIB, postMax);

        final var current = ArchiveLimits.LEGACY;
        for (int fileMiB : new int[]{128, 16, 8}) {
            final var preview = current.transfer(fileMiB, false);
            final long expected = Math.min(fileMiB, 16) * (long) MIB;
            assertEquals(expected, preview.receiveBytes);
            assertEquals(expected, Math.min(preview.receiveBytes, postMax));
            assertEquals(fileMiB * (long) MIB, current.transfer(fileMiB, true).receiveBytes);
        }

        for (int archiveMiB : new int[]{64, 128}) {
            final var policy = ArchiveLimits.future(archiveMiB);
            for (int fileMiB : new int[]{200, 128, 64, 40, 17, 16, 8}) {
                final var preview = policy.transfer(fileMiB, false);
                final long expectedPage = Math.min(fileMiB, archiveMiB) * (long) MIB;
                final long expectedPost = Math.min(expectedPage, postMax);
                assertEquals(expectedPage, preview.receiveBytes);
                assertEquals(Math.min(fileMiB, 16) * (long) MIB, expectedPost);
                assertEquals(fileMiB > 16, preview.receiveBytes > expectedPost);
                assertEquals(fileMiB * (long) MIB, policy.transfer(fileMiB, true).receiveBytes);
            }
        }
    }
}
