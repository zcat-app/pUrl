package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Durable authority, actual filesystem replacement and adversarial leaf failures. */
public class ScreenCaptureStoreTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();
    private File file() { return new File(temporary.getRoot(), "policy"); }
    private static void install(Path pending, Path target) throws IOException {
        Files.move(pending, target, StandardCopyOption.ATOMIC_MOVE);
    }
    private static void clean(Path pending) throws IOException { Files.deleteIfExists(pending); }

    @Test public void missingDefaultsOnAndPendingNeverAuthorizesAnOptOut() throws Exception {
        final File file = file();
        Files.write(ScreenCaptureStore.pending(file).toPath(), new byte[]{'1', ':', '0', '\n'});
        assertTrue(ScreenCaptureStore.read(file));
        assertFalse(file.exists());
    }

    @Test public void actualAtomicInstallAndReplacementSurviveFreshReads() throws Exception {
        final File file = file();
        assertTrue(ScreenCaptureStore.write(file, false));
        assertFalse(ScreenCaptureStore.read(new File(file.getPath())));
        assertTrue(ScreenCaptureStore.write(file, true));
        assertTrue(ScreenCaptureStore.read(new File(file.getPath())));
        assertArrayEquals(new byte[]{'1', ':', '1', '\n'}, Files.readAllBytes(file.toPath()));
        assertFalse(ScreenCaptureStore.pending(file).exists());
    }

    @Test public void malformedTruncatedAndTrailingRecordsAreRejectedWithoutReadingUnboundedInput() throws Exception {
        final File file = file();
        for (byte[] bad : new byte[][]{new byte[0], new byte[]{'1', ':'},
                new byte[]{'2', ':', '0', '\n'}, new byte[]{'1', ':', 'x', '\n'},
                new byte[]{'1', ':', '0', '\n', 'x'}, new byte[1024 * 1024]}) {
            Files.write(file.toPath(), bad);
            assertThrows(IOException.class, () -> ScreenCaptureStore.read(file));
        }
    }

    @Test public void partialPendingWriteFailurePreservesBothOldChoicesAndRestartAuthority() throws Exception {
        for (boolean old : new boolean[]{false, true}) {
            final File file = file(); assertTrue(ScreenCaptureStore.write(file, old));
            final byte[] accepted = Files.readAllBytes(file.toPath());
            assertFalse(ScreenCaptureStore.write(file, !old, (pending, record) -> {
                Files.write(pending, new byte[]{record[0]}); throw new IOException("partial write");
            }, (pending, target) -> fail("Never install failed pending bytes"), ScreenCaptureStoreTest::clean));
            assertArrayEquals(accepted, Files.readAllBytes(file.toPath()));
            assertEquals(old, ScreenCaptureStore.read(new File(file.getPath())));
            assertFalse(ScreenCaptureStore.pending(file).exists());
        }
    }

    @Test public void syncOrCloseFailureBeforeInstallCannotAuthorizeWrittenCandidate() throws Exception {
        final File file = file(); assertTrue(ScreenCaptureStore.write(file, false));
        assertFalse(ScreenCaptureStore.write(file, true, (pending, record) -> {
            ScreenCaptureStore.writePending(pending, record);
            throw new IOException("pending sync or close failed");
        }, (pending, target) -> fail("No install after failed producer"), ScreenCaptureStoreTest::clean));
        assertFalse(ScreenCaptureStore.read(new File(file.getPath())));
    }

    @Test public void unsupportedAtomicReplacementNeverFallsBackToCopyOrDelete() throws Exception {
        for (boolean old : new boolean[]{false, true}) {
            final File file = file(); assertTrue(ScreenCaptureStore.write(file, old));
            final byte[] accepted = Files.readAllBytes(file.toPath());
            assertFalse(ScreenCaptureStore.write(file, !old, ScreenCaptureStore::writePending,
                    (pending, target) -> { throw new AtomicMoveNotSupportedException(pending.toString(), target.toString(), "fixture"); },
                    ScreenCaptureStoreTest::clean));
            assertArrayEquals(accepted, Files.readAllBytes(file.toPath()));
            assertEquals(old, ScreenCaptureStore.read(new File(file.getPath())));
        }
    }

    @Test public void rejectedInstallAndFailedCleanupLeavePendingBytesNonAuthoritative() throws Exception {
        final File file = file(); assertTrue(ScreenCaptureStore.write(file, false));
        assertFalse(ScreenCaptureStore.write(file, true, ScreenCaptureStore::writePending,
                (pending, target) -> { throw new IOException("rename refused"); },
                pending -> { throw new IOException("cleanup refused"); }));
        assertTrue(ScreenCaptureStore.pending(file).exists());
        assertFalse(ScreenCaptureStore.read(new File(file.getPath())));
        assertTrue(ScreenCaptureStore.write(file, true));
        assertTrue(ScreenCaptureStore.read(file));
    }

    @Test public void interruptedCandidateCannotInstallButPreservesInterruption() throws Exception {
        final File file = file(); assertTrue(ScreenCaptureStore.write(file, true));
        try {
            assertFalse(ScreenCaptureStore.write(file, false, (pending, record) -> {
                ScreenCaptureStore.writePending(pending, record); Thread.currentThread().interrupt();
            }, (pending, target) -> fail("Interrupted before acceptance"), ScreenCaptureStoreTest::clean));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
        assertTrue(ScreenCaptureStore.read(new File(file.getPath())));
    }

    @Test public void alreadyInterruptedCallTouchesNeitherAuthorityNorPending() throws Exception {
        final File file = file(); assertTrue(ScreenCaptureStore.write(file, false));
        try {
            Thread.currentThread().interrupt(); assertFalse(ScreenCaptureStore.write(file, true));
        } finally { Thread.interrupted(); }
        assertFalse(ScreenCaptureStore.read(file)); assertFalse(ScreenCaptureStore.pending(file).exists());
    }

    @Test public void acceptedInstallCannotBeReportedFailedByLateInterruptionOrCleanup() throws Exception {
        final File file = file(); assertTrue(ScreenCaptureStore.write(file, true));
        try {
            assertTrue(ScreenCaptureStore.write(file, false, ScreenCaptureStore::writePending,
                    (pending, target) -> { install(pending, target); Thread.currentThread().interrupt(); },
                    pending -> { throw new IOException("late cleanup failed"); }));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
        assertFalse(ScreenCaptureStore.read(new File(file.getPath())));
    }

    @Test public void realPendingPathFailureKeepsExistingAuthority() throws Exception {
        final File file = file(); assertTrue(ScreenCaptureStore.write(file, false));
        final File pending = ScreenCaptureStore.pending(file); assertTrue(pending.mkdir());
        Files.write(new File(pending, "blocker").toPath(), new byte[]{1});
        assertFalse(ScreenCaptureStore.write(file, true));
        assertFalse(ScreenCaptureStore.read(new File(file.getPath())));
    }
}
