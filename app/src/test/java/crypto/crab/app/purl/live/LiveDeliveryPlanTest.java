package crypto.crab.app.purl.live;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.Test;

import crypto.crab.app.purl.utils.SharingServerConfig;

import static org.junit.Assert.*;

public class LiveDeliveryPlanTest {
    @Test public void oneCapturedCustomPairSurvivesSaveAndRestoreWithoutReread() throws Exception {
        final var original = SharingServerConfig.custom("wss://mail.example:8443/custom/v1", "relay.example", "4401");
        final var saved = new AtomicReference<>(original); final var reads = new AtomicInteger();
        final LiveDeliveryPlan.ConfigurationSource source = () -> { reads.incrementAndGet(); return saved.get(); };
        final var plan = LiveDeliveryPlan.captureSend(source, LiveDeliveryPlan.Content.SELECTED_POST, 500, 7,
                LiveDeliveryPlan.Route.DIRECT, null);
        saved.set(SharingServerConfig.custom("wss://other.example/changed", "other-relay.example", "7777"));
        saved.set(SharingServerConfig.official());
        assertEquals(1, reads.get()); assertSame(original, plan.servers());
        assertEquals("wss://mail.example:8443/custom/v1", plan.servers().mailboxUrl());
        assertEquals("mail.example:8443", plan.servers().mailbox().authority());
        assertEquals("relay.example:4401", plan.servers().fileRelay().authority());
        assertEquals(7, plan.contentGeneration()); assertEquals(500, plan.bytes()); assertTrue(plan.routeCurrent());
    }
    @Test public void readFailureAndNullRecordNeverBecomeOfficialDefaults() {
        assertThrows(IOException.class, () -> LiveDeliveryPlan.captureReceive(() -> { throw new IOException("synthetic"); },
                LiveDeliveryPlan.Route.DIRECT, null));
        assertThrows(IOException.class, () -> LiveDeliveryPlan.captureReceive(() -> null, LiveDeliveryPlan.Route.DIRECT, null));
    }
    @Test public void senderMetadataAdmissionPrecedesSettingsRead() {
        final var reads = new AtomicInteger();
        final LiveDeliveryPlan.ConfigurationSource source = () -> { reads.incrementAndGet(); return SharingServerConfig.official(); };
        for (long size : new long[]{0, -1, LiveDeliveryPlan.FILE_LIMIT + 1})
            assertThrows(IOException.class, () -> LiveDeliveryPlan.captureSend(source, LiveDeliveryPlan.Content.RAW_PAGE,
                    size, 1, LiveDeliveryPlan.Route.DIRECT, null));
        assertThrows(IOException.class, () -> LiveDeliveryPlan.captureSend(source, LiveDeliveryPlan.Content.NOT_YET_RECEIVED,
                1, 1, LiveDeliveryPlan.Route.DIRECT, null));
        assertEquals(0, reads.get());
    }
    @Test public void directOnionAndMissingRealTorAuthorityRefuseLocally() {
        final var onion = "pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";
        final var config = SharingServerConfig.custom("wss://" + onion + "/v1", "transit.example", "4001");
        assertThrows(SharingServerConfig.Invalid.class,
                () -> LiveDeliveryPlan.captureReceive(() -> config, LiveDeliveryPlan.Route.DIRECT, null));
        assertThrows(IOException.class,
                () -> LiveDeliveryPlan.captureReceive(() -> config, LiveDeliveryPlan.Route.TOR, null));
    }
}
