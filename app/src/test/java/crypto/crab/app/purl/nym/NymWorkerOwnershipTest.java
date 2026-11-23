package crypto.crab.app.purl.nym;

import crypto.crab.app.purl.i2p.I2pProcessIdentity;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class NymWorkerOwnershipTest {
    private static final String FIRST = "0123456789abcdef0123456789abcdef";
    private static final String NEXT = "fedcba9876543210fedcba9876543210";
    private static final int UID = 10999;

    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    @Test public void aFreshOwnerMustProveTheExactBoundProcessRetired() throws Exception {
        final var root = folder.getRoot().toPath();
        final var kernel = new Kernel();
        final var first = ownership(root, kernel);
        assertTrue(first.reserve(FIRST));
        assertTrue(first.claim(FIRST));

        final var fresh = ownership(root, kernel);
        assertFalse(fresh.reserve(NEXT));
        assertFalse(first.retire(FIRST));
        assertTrue(kernel.original().same(kernel.observed));
        assertFalse(fresh.claim(NEXT));

        kernel.gone = true;
        assertTrue(first.retire(FIRST));
        assertTrue(fresh.reserve(NEXT));
        assertFalse(first.claim(FIRST));
        assertFalse(first.retire(FIRST));
        assertTrue(fresh.claim(NEXT));
    }

    @Test public void aProvedRetiredPidIsNotProbedAgainAfterReuse() throws Exception {
        final var root = folder.getRoot().toPath();
        final var kernel = new Kernel();
        final var original = ownership(root, kernel);
        assertTrue(original.reserve(FIRST));
        assertTrue(original.claim(FIRST));

        kernel.gone = true;
        assertTrue(original.retire(FIRST));
        assertEquals("FENCED", Files.readAllLines(root.resolve("nym-worker-v1")).get(2));
        kernel.unavailable = true; // Re-observing the reused PID would fail.
        final var fresh = ownership(root, kernel);
        assertTrue(fresh.retire(FIRST));
        assertTrue(fresh.reserve(NEXT));
        assertFalse(original.claim(FIRST));
    }

    @Test public void pendingEpochCanBeSupersededButCannotClaimLate() throws Exception {
        final var root = folder.getRoot().toPath();
        final var kernel = new Kernel();
        final var first = ownership(root, kernel);
        final var fresh = ownership(root, kernel);
        assertTrue(first.reserve(FIRST));
        assertTrue(fresh.reserve(NEXT));
        assertFalse(first.claim(FIRST));
        assertTrue(fresh.claim(NEXT));
        assertEquals(1, kernel.claims);
        assertNull(kernel.observed);
    }

    @Test public void cancellationFencesPendingStartBeforeReleasingItsReservation() throws Exception {
        final var kernel = new Kernel();
        final var owner = ownership(folder.getRoot().toPath(), kernel);
        assertTrue(owner.reserve(FIRST));
        assertTrue(owner.retire(FIRST));
        assertTrue(owner.retire(FIRST));
        assertFalse(owner.claim(FIRST));
        assertTrue(owner.reserve(NEXT));
        assertTrue(owner.claim(NEXT));
        assertEquals(1, kernel.claims);
    }

    @Test public void rebootDiscardsOldWorkerIdentityWithoutProbingItsNumericPid() throws Exception {
        final var kernel = new Kernel();
        final var owner = ownership(folder.getRoot().toPath(), kernel);
        assertTrue(owner.reserve(FIRST));
        assertTrue(owner.claim(FIRST));
        kernel.boot = "abcd4321-1234-1234-1234-123456789abc";
        assertTrue(owner.reserve(NEXT));
        assertNull(kernel.observed);
        assertFalse(owner.claim(FIRST));
        assertTrue(owner.claim(NEXT));
    }

    @Test public void malformedStateAndUncertainKernelObservationsDoNotGrantOwnership() throws Exception {
        final var root = folder.getRoot().toPath();
        final var kernel = new Kernel();
        final var owner = ownership(root, kernel);
        assertTrue(owner.reserve(FIRST));
        assertTrue(owner.claim(FIRST));
        kernel.unavailable = true;
        assertThrows(IOException.class, () -> owner.reserve(NEXT));
        assertThrows(IOException.class, () -> owner.retire(FIRST));
        kernel.unavailable = false;
        assertFalse(owner.reserve(NEXT));

        Files.writeString(root.resolve("nym-worker-v1"), "truncated");
        assertThrows(IOException.class, () -> owner.reserve(NEXT));
        assertThrows(IOException.class, () -> owner.claim(FIRST));
    }

    private static NymWorkerOwnership ownership(Path root, Kernel kernel) {
        return new NymWorkerOwnership(root, UID, kernel);
    }

    private static final class Kernel implements NymWorkerOwnership.Kernel {
        String boot = "abc12345-1234-1234-1234-123456789abc";
        boolean gone;
        boolean unavailable;
        int claims;
        I2pProcessIdentity.Snapshot observed;

        I2pProcessIdentity.Snapshot original() throws IOException {
            return I2pProcessIdentity.retained(4321, UID, 98765432);
        }

        @Override public String bootId() { return boot; }
        @Override public I2pProcessIdentity.Snapshot ownWorker() throws IOException {
            claims++;
            return original();
        }
        @Override public boolean retired(I2pProcessIdentity.Snapshot worker) throws IOException {
            if (unavailable) throw new IOException("Kernel observation unavailable");
            observed = worker;
            return gone;
        }
    }
}
