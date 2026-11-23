package crypto.crab.app.purl.nym;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class NymCommandAdmissionTest {
    @Test public void revocationDuringThePreparationOfStartRefusesTheLaterClaim() throws Exception {
        final var admission = new NymCommandAdmission();
        final var preparing = new CountDownLatch(1);
        final var prepared = new CountDownLatch(1);
        try (final var executor = Executors.newSingleThreadExecutor()) {
            final var dispatched = executor.submit(() -> {
                preparing.countDown();
                assertTrue(prepared.await(2, TimeUnit.SECONDS));
                return admission.claimStart();
            });
            try {
                assertTrue(preparing.await(2, TimeUnit.SECONDS));
                assertFalse(admission.revoke());
            } finally {
                prepared.countDown();
            }
            assertFalse(dispatched.get(2, TimeUnit.SECONDS));
        }
    }

    @Test public void aClaimedStartIsOwnedUntilCancellationAndCannotClaimAgain() {
        final var admission = new NymCommandAdmission();
        assertFalse(admission.claimLoad());
        assertTrue(admission.claimStart());
        assertTrue(admission.startCurrent());
        assertFalse(admission.claimStart());
        assertTrue(admission.revoke());
        assertFalse(admission.startCurrent());
        assertFalse(admission.claimStart());
        assertFalse(admission.claimLoad());
    }

    @Test public void loadRequiresItsOwnSingleClaimOnACurrentStart() {
        final var admission = new NymCommandAdmission();
        assertTrue(admission.claimStart());
        assertTrue(admission.claimLoad());
        assertFalse(admission.claimLoad());
        assertTrue(admission.revoke());
        assertFalse(admission.claimLoad());
    }
}
