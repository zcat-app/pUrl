package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import crypto.crab.app.purl.model.ArchiveLimits;
import crypto.crab.app.purl.model.ArchiveAdmissionException;
import crypto.crab.app.purl.model.ArchiveTestLimits;
import java.io.*;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ArchiveDiskBudgetTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final ArchiveDiskBudget budget = new ArchiveDiskBudget();
    private final ArchiveLimits large = ArchiveTestLimits.profile(128);

    @Test public void activeWritersAndCancelledReplacementsCompeteAcrossSessions() throws Exception {
        var blocked = new AtomicBoolean(true);
        var first = new ArchiveSnapshotSession(new File(temp.getRoot(), "a"));
        var second = new ArchiveSnapshotSession(new File(temp.getRoot(), "b"), path -> {
            if (blocked.get()) throw new IOException("disk unavailable");
            Files.delete(path);
        });
        var original = first.createStage(large, budget);
        var replacement = second.createStage(large, budget);
        second.close();
        assertEquals(ArchiveDiskBudget.MAX, budget.charged());
        assertThrows(IOException.class, () -> first.createStage(ArchiveLimits.current(), budget));
        replacement.close();
        assertEquals(ArchiveDiskBudget.MAX, budget.charged());
        assertEquals(1, second.status().failedFiles);
        blocked.set(false);
        second.retryCleanup();
        assertEquals(large.inputBytes, budget.charged());
        original.close();
        first.close();
        assertEquals(0, budget.charged());
    }

    @Test public void sealedBytesRemainChargedUntilLastReaderAndNewLimitsCannotReplaceThem() throws Exception {
        var owner = new ArchiveSnapshotSession(new File(temp.getRoot(), "a"));
        var stage = owner.createStage(large, budget);
        byte[] bytes = "<html>source".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var document = ArchiveDocument.read(new ByteArrayInputStream(bytes), () -> false);
        Files.write(stage.file().toPath(), bytes);
        owner.adopt(stage, "first", document);
        var reader = owner.acquireCurrent();
        assertEquals(bytes.length, budget.charged());
        try (var next = owner.createStage(large, budget)) {
            assertThrows(IOException.class, () -> owner.createStage(large, budget));
            bytes[bytes.length - 1] ^= 1;
            Files.write(next.file().toPath(), bytes);
            assertThrows(IOException.class, () -> owner.adopt(next, "mutated", document));
            assertSame(document, owner.current().document);
        }
        owner.close();
        assertEquals(bytes.length, budget.charged());
        reader.close();
        assertEquals(0, budget.charged());
    }

    @Test public void refusesLowSpaceAndPreservesSixteenOrdinaryReservations() throws Exception {
        assertEquals(ArchiveAdmissionException.Reason.SPACE, assertThrows(ArchiveAdmissionException.class,
                () -> budget.reserve(large, large.inputBytes)).reason);
        assertEquals(0, budget.charged());
        var all = new ArchiveDiskBudget.Charge[16];
        for (int i = 0; i < all.length; i++) all[i] = budget.reserve(crypto.crab.app.purl.model.ArchiveLimitsTest.legacyAllowance(), Long.MAX_VALUE);
        assertEquals(ArchiveDiskBudget.MAX, budget.charged());
        assertEquals(ArchiveAdmissionException.Reason.STAGE_FULL, assertThrows(ArchiveAdmissionException.class,
                () -> budget.reserve(crypto.crab.app.purl.model.ArchiveLimitsTest.legacyAllowance(), Long.MAX_VALUE)).reason);
        for (var entry : all) entry.release();
        assertEquals(0, budget.charged());
    }

    @Test public void exactAndOverflowCopiesUnderBothProfiles() throws Exception {
        for (int mib : new int[]{64, 128}) {
            int length = ArchiveTestLimits.profile(mib).inputBytes;
            var expected = MessageDigest.getInstance("SHA-256");
            byte[] zero = new byte[32768];
            for (int i = 0; i < length; i += zero.length) expected.update(zero);
            ArchiveTransferWorker.Output sink = () -> new OutputStream() {
                @Override public void write(int value) { fail(); }
                @Override public void write(byte[] b, int off, int count) { assertTrue(count <= 32768); }
            };
            var operation = new ArchiveTransferWorker.Operation();
            var receipt = ArchiveTransferWorker.copy(operation, () -> zeros(length), sink, length);
            receipt.verify(length, expected.digest());
            assertThrows(ArchiveTransferWorker.LimitExceeded.class,
                    () -> ArchiveTransferWorker.copy(operation, () -> zeros(length + 1), sink, length));
        }
    }

    private static InputStream zeros(int length) {
        return new InputStream() {
            int remaining = length;
            @Override public int read() { throw new AssertionError(); }
            @Override public int read(byte[] b, int offset, int count) {
                if (remaining == 0) return -1;
                int n = Math.min(count, remaining);
                java.util.Arrays.fill(b, offset, offset+n, (byte)0);
                remaining -= n;
                return n;
            }
        };
    }
}
