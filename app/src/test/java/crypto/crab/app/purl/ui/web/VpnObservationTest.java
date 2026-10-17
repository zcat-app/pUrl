package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import org.junit.Test;

public class VpnObservationTest {
    @Test public void absenceIncompleteCapabilitiesAndReportedTransportsStayDistinct() {
        final var state = new VpnObservation(); final var owner = state.start(); final Object network = new Object();
        assertEquals(VpnObservation.Result.UNKNOWN, state.result());
        assertTrue(state.observe(owner, null, null, null));
        assertEquals(VpnObservation.Result.NO_DEFAULT_NETWORK, state.result());
        assertTrue(state.observe(owner, network, network, null));
        assertEquals(VpnObservation.Result.UNKNOWN, state.result());
        assertTrue(state.observe(owner, network, network, true));
        assertEquals(VpnObservation.Result.VPN_REPORTED, state.result());
        assertFalse("Identical result has no repeated announcement", state.observe(owner, network, network, true));
        assertTrue(state.observe(owner, network, network, false));
        assertEquals(VpnObservation.Result.NO_VPN_REPORTED, state.result());
        assertTrue(state.unavailable(owner));
        assertEquals(VpnObservation.Result.UNKNOWN, state.result());
    }

    @Test public void replacementInvalidatesOldObservationBeforeDelayedOldCallback() {
        final var state = new VpnObservation(); final var owner = state.start();
        final Object oldNetwork = new Object(), currentNetwork = new Object();
        state.observe(owner, oldNetwork, oldNetwork, true);
        assertTrue(state.observe(owner, currentNetwork, oldNetwork, true));
        assertEquals("Old network cannot color replacement as VPN", VpnObservation.Result.UNKNOWN, state.result());
        state.observe(owner, currentNetwork, currentNetwork, false);
        for (final Boolean staleCapabilities : new Boolean[]{true, false, null}) {
            assertFalse(state.observe(owner, currentNetwork, oldNetwork, staleCapabilities));
            assertEquals("Delayed available/capability/lost cannot restore old network", VpnObservation.Result.NO_VPN_REPORTED, state.result());
        }
        state.observe(owner, null, oldNetwork, null);
        assertEquals(VpnObservation.Result.NO_DEFAULT_NETWORK, state.result());
    }

    @Test public void stoppedAndPriorRegistrationsCannotPublishEvenForSameNetwork() {
        final var state = new VpnObservation(); final Object network = new Object();
        final var previous = state.start(); state.observe(previous, network, network, true); state.stop();
        assertFalse(state.observe(previous, network, network, true));
        assertEquals(VpnObservation.Result.UNKNOWN, state.result());
        final var current = state.start(); state.observe(current, network, network, false);
        assertFalse(state.observe(previous, network, network, true));
        assertFalse(state.unavailable(previous));
        assertEquals(VpnObservation.Result.NO_VPN_REPORTED, state.result());
    }
}
