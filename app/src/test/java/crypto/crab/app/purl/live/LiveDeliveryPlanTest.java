package crypto.crab.app.purl.live;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.Test;

import crypto.crab.app.purl.model.ArchiveLimits;
import crypto.crab.app.purl.model.ArchiveLimitsTest;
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
        for (long size : new long[]{0, -1, ArchiveLimits.current().supportedBytes + 1L})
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
    @Test public void frozenTransferCarriesOrdinaryFutureAndPreviouslyKeptRawRulesWithoutProtocolChange() throws Exception {
        final long mib = 1024L * 1024;
        final var reads = new AtomicInteger();
        final LiveDeliveryPlan.ConfigurationSource source = () -> { reads.incrementAndGet(); return SharingServerConfig.official(); };

        // Ordinary 16 MiB profile unchanged: 16 MiB Raw/Post allowed (5m), >16 MiB Raw refused, preview receive 5m, file-only 2h.
        final var ordinary128 = ArchiveLimitsTest.legacyAllowance().transfer(128, false);
        final var ordRaw = LiveDeliveryPlan.captureSend(source, LiveDeliveryPlan.Content.RAW_PAGE, 16 * mib, 1,
                LiveDeliveryPlan.Route.DIRECT, null, ordinary128);
        assertEquals(LiveFilePolicy.SHORT_SESSION_MS, ordRaw.sessionMillis());
        assertThrows(IOException.class, () -> LiveDeliveryPlan.captureSend(source, LiveDeliveryPlan.Content.RAW_PAGE,
                16 * mib + 1, 1, LiveDeliveryPlan.Route.DIRECT, null, ordinary128));
        final var ordRxPreview = LiveDeliveryPlan.captureReceive(source, LiveDeliveryPlan.Route.DIRECT, null, ordinary128);
        assertEquals(LiveFilePolicy.SHORT_SESSION_MS, ordRxPreview.sessionMillis());
        final var ordRxFileOnly = LiveDeliveryPlan.captureReceive(source, LiveDeliveryPlan.Route.DIRECT, null,
                ArchiveLimitsTest.legacyAllowance().transfer(1, true));
        assertEquals(LiveFilePolicy.MAX_SESSION_MS, ordRxFileOnly.sessionMillis());

        // Future 64 MiB profile (lowered intake): previously kept 128 MiB Raw still sends when File limit >= 128 MiB (2h),
        // Selected post remains capped at v1 16 MiB (5m), and file-only transfer cannot be used to send.
        final var future64 = ArchiveLimitsTest.lowerAllowance();
        final var send128 = future64.transfer(128, false);
        final var keptRaw128 = LiveDeliveryPlan.captureSend(source, LiveDeliveryPlan.Content.RAW_PAGE, 128 * mib, 2,
                LiveDeliveryPlan.Route.DIRECT, null, send128);
        assertEquals(LiveFilePolicy.MAX_SESSION_MS, keptRaw128.sessionMillis());
        assertSame(send128, keptRaw128.transfer());
        assertThrows(IOException.class, () -> LiveDeliveryPlan.captureSend(source, LiveDeliveryPlan.Content.RAW_PAGE,
                128 * mib + 1, 2, LiveDeliveryPlan.Route.DIRECT, null, send128));
        assertThrows(IOException.class, () -> LiveDeliveryPlan.captureSend(source, LiveDeliveryPlan.Content.RAW_PAGE,
                64 * mib + 1, 2, LiveDeliveryPlan.Route.DIRECT, null, future64.transfer(64, false)));
        final var post16 = LiveDeliveryPlan.captureSend(source, LiveDeliveryPlan.Content.SELECTED_POST, 16 * mib, 3,
                LiveDeliveryPlan.Route.DIRECT, null, send128);
        assertEquals(LiveFilePolicy.SHORT_SESSION_MS, post16.sessionMillis());
        assertThrows(IOException.class, () -> LiveDeliveryPlan.captureSend(source, LiveDeliveryPlan.Content.SELECTED_POST,
                16 * mib + 1, 3, LiveDeliveryPlan.Route.DIRECT, null, send128));
        assertThrows(IOException.class, () -> LiveDeliveryPlan.captureSend(source, LiveDeliveryPlan.Content.GENERIC_FILE,
                1024, 4, LiveDeliveryPlan.Route.DIRECT, null, future64.transfer(128, true)));

        // Receiver timeout chooses 5m for preview <=16 MiB and 2h for preview >16 MiB before size is known.
        assertEquals(LiveFilePolicy.SHORT_SESSION_MS, LiveDeliveryPlan.captureReceive(
                source, LiveDeliveryPlan.Route.DIRECT, null, future64.transfer(16, false)).sessionMillis());
        assertEquals(LiveFilePolicy.MAX_SESSION_MS, LiveDeliveryPlan.captureReceive(
                source, LiveDeliveryPlan.Route.DIRECT, null, future64.transfer(17, false)).sessionMillis());

        // Over-limit send refusal must happen before reading server settings.
        final int before = reads.get();
        assertThrows(IOException.class, () -> LiveDeliveryPlan.captureSend(source, LiveDeliveryPlan.Content.GENERIC_FILE,
                32 * mib + 1, 5, LiveDeliveryPlan.Route.DIRECT, null, future64.transfer(32, false)));
        assertEquals(before, reads.get());
    }
}
