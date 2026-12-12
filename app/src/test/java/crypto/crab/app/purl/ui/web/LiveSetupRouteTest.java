package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.utils.SharingServerConfig;

import org.junit.Test;

import static crypto.crab.app.purl.ui.web.LiveSetupRoute.*;
import static org.junit.Assert.*;

public class LiveSetupRouteTest {
    private static final String ONION = "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";

    @Test public void eitherOnionEndpointRulesOutDirect() {
        assertEquals(DIRECT, direct(SharingServerConfig.official()));
        assertEquals(LiveSetupRoute.ONION, direct(SharingServerConfig.custom("wss://" + ONION, "relay.example", "4001")));
        assertEquals(LiveSetupRoute.ONION, direct(SharingServerConfig.custom("wss://mail.example", ONION, "4001")));
    }

    @Test public void startupFailureAndStaleReadyNeverPermitReview() {
        assertEquals(OFF, tor(false, TorController.State.STARTING, null, false));
        assertEquals(STARTING, tor(true, TorController.State.STARTING, null, false));
        assertEquals(FAILED, tor(true, TorController.State.FAILED, TorController.Failure.TIMEOUT, false));
        assertEquals(FAILED, tor(true, TorController.State.FAILED, TorController.Failure.UNAVAILABLE, false));
        assertEquals(RESTART, tor(true, TorController.State.FAILED, TorController.Failure.RESTART_REQUIRED, false));
        assertEquals(LOST, tor(true, TorController.State.READY, null, false));
        assertEquals(READY, tor(true, TorController.State.READY, null, true));
        for (LiveSetupRoute route : values())
            assertEquals(route == READY || route == DIRECT, route.allowsReview());
    }

    @Test public void compareCanonicalPairAndModeWithoutReplacingDraft() {
        final var original = SharingServerConfig.custom("wss://mail.example", "relay.example", "4001");
        assertTrue(sameServers(original, SharingServerConfig.custom("wss://MAIL.example:443/v1", "relay.example", "4001")));
        assertFalse(sameServers(original, SharingServerConfig.custom("wss://mail.example/v2", "relay.example", "4001")));
        assertFalse(sameServers(original, SharingServerConfig.custom("wss://mail.example", "relay.example", "4002")));
        final var official = SharingServerConfig.official();
        assertFalse(sameServers(official, SharingServerConfig.custom(official.mailboxUrl(), official.fileRelay().host(), "4001")));
        assertEquals("wss://mail.example:443/v1", original.mailboxUrl());
    }
}
