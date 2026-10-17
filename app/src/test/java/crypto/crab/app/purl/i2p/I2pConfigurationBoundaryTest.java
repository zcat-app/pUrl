package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import static crypto.crab.app.purl.i2p.I2pParentAdmissionFacts.Signal.*;
import java.util.Map;
import org.junit.Test;
import crypto.crab.app.purl.ui.web.I2pRoutePolicy;

/** Reproduces the actual pre/post publication boundary; no Android/private-process proof claimed. */
public final class I2pConfigurationBoundaryTest {
    @Test public void exactPreStopDetachClosesDestinationsBeforeFenceRevocationWithoutEngineGap() {
        final var c = new Cell(); c.now = 100;
        final var receipt = c.admission.detachBeforeConfigurationStop(c.facts.snapshot());
        assertNotNull(receipt); assertFalse(c.admission.current()); assertTrue(c.admission.configurationGap());
        final var stopped = c.facts.stopped(c.registration, c.activity, true);
        // This is the interval where the old current||gap engine supplier used to become false.
        assertFalse(c.admission.current()); assertTrue(c.admission.configurationGap());
        c.admission.accept(stopped); assertNull(c.owner.snapshot().cause);
        assertNull(c.admission.detachAtConfigurationStop(stopped));
        final var replacement = new Object(); c.now = 10099;
        c.facts.created(c.registration, replacement); c.facts.started(c.registration, replacement);
        assertTrue(c.admission.reattachOwner(c.facts.snapshot(), receipt, replacement));
        assertTrue(c.admission.current()); assertFalse(c.admission.configurationGap());
    }
    @Test public void preStopDetachCannotRestartGraceOriginOrReattachAtExactDeadline() {
        final var c = new Cell(); c.now = 100;
        final var receipt = c.admission.detachBeforeConfigurationStop(c.facts.snapshot()); assertNotNull(receipt);
        c.facts.stopped(c.registration, c.activity, true); c.now = 9000;
        assertNull(c.admission.detachBeforeConfigurationStop(c.facts.snapshot()));
        c.now = 10100; final var replacement = new Object();
        c.facts.created(c.registration, replacement); c.facts.started(c.registration, replacement);
        assertFalse(c.admission.reattachOwner(c.facts.snapshot(), receipt, replacement));
        assertEquals(I2pGenerationOwner.Cause.OWNER_LOST, c.owner.snapshot().cause);
    }
    @Test public void realBackgroundAndNetworkLossStillCloseTheExactGeneration() {
        final var c = new Cell();
        assertNotNull(c.admission.detachBeforeConfigurationStop(c.facts.snapshot()));
        c.admission.accept(c.facts.stopped(c.registration, c.activity, false));
        assertEquals(I2pGenerationOwner.Cause.BACKGROUND, c.owner.snapshot().cause);
        final var n = new Cell(); assertNotNull(n.admission.detachBeforeConfigurationStop(n.facts.snapshot()));
        n.admission.accept(n.facts.lost(n.registration, n.network));
        assertEquals(I2pGenerationOwner.Cause.NETWORK_CHANGED, n.owner.snapshot().cause);
    }
    private static final class Cell {
        long now;
        final Object activity = new Object(), network = new Object();
        final I2pParentAdmissionFacts facts = new I2pParentAdmissionFacts();
        final I2pParentAdmissionFacts.Registration registration = facts.start(true, true);
        final I2pGenerationOwner owner;
        final I2pPreparationAdmission admission;
        Cell() {
            facts.created(registration, activity); facts.started(registration, activity); facts.device(registration, YES, YES);
            facts.available(registration, network); facts.capabilities(registration, network, YES, YES, YES, YES);
            facts.blocked(registration, network, false);
            owner = new I2pGenerationOwner(0, () -> now, new I2pRoutePolicy(1, Map.of()), facts.snapshot().network.token, activity);
            admission = new I2pPreparationAdmission(facts.snapshot(), owner);
        }
    }
}
