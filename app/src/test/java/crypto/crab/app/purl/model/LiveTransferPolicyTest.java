package crypto.crab.app.purl.model;

import crypto.crab.app.purl.live.LiveFilePolicy;
import crypto.crab.app.purl.live.OwnedLiveDeadline;
import org.junit.Test;

import java.io.IOException;
import java.util.UUID;

import static crypto.crab.app.purl.model.OwnedContentJournal.*;
import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static org.junit.Assert.*;

/**
 * Focused S5 A11 policy, boundary, and timing regressions across ArchiveLimits.Transfer,
 * pre-code send admission, pre-accept offer bounds, lowered archive allowance with previously
 * kept larger Raw items, Selected-post v1 16 MiB cap, and receiver/sender deadline rules.
 */
public final class LiveTransferPolicyTest {
    private static final long MIB = 1024L * 1024;
    private static final UUID BOOT = UUID.fromString("11111111-2222-4333-8444-555555555555");

    @Test public void ordinaryAndFutureProfilesEnforceExactReceiveCapacitiesTimeoutsAndOfferBounds() throws Exception {
        final var ordinary = ArchiveLimits.LEGACY;
        final var future64 = ArchiveLimits.current();
        final var future128 = ArchiveLimits.future(128);

        // Ordinary profile (16 MiB) unchanged: preview always <= 16 MiB and 5 min; file-only uses File limit and 2h.
        for (final int fileMiB : new int[]{1, 15, 16, 17, 64, 128, 2047}) {
            final var preview = ordinary.transfer(fileMiB, false);
            assertEquals(Math.min(fileMiB, 16) * MIB, preview.receiveBytes);
            assertEquals(LiveFilePolicy.SHORT_SESSION_MS, preview.receiveMillis);
            assertFalse(preview.fileOnly());
            assertEquals(16 * MIB, preview.supportedBytes());
            assertOfferBoundaries(preview);

            final var fileOnly = ordinary.transfer(fileMiB, true);
            assertEquals(fileMiB * MIB, fileOnly.receiveBytes);
            assertEquals(LiveFilePolicy.MAX_SESSION_MS, fileOnly.receiveMillis);
            assertTrue(fileOnly.fileOnly());
            assertOfferBoundaries(fileOnly);
        }

        // Future 64 MiB profile: preview min(File, 64), 5 min up to 16 MiB, 2h from 17 MiB upward.
        assertReceiveCell(future64, 1, false, 1 * MIB, LiveFilePolicy.SHORT_SESSION_MS);
        assertReceiveCell(future64, 16, false, 16 * MIB, LiveFilePolicy.SHORT_SESSION_MS);
        assertReceiveCell(future64, 17, false, 17 * MIB, LiveFilePolicy.MAX_SESSION_MS);
        assertReceiveCell(future64, 64, false, 64 * MIB, LiveFilePolicy.MAX_SESSION_MS);
        assertReceiveCell(future64, 65, false, 64 * MIB, LiveFilePolicy.MAX_SESSION_MS);
        assertReceiveCell(future64, 128, false, 64 * MIB, LiveFilePolicy.MAX_SESSION_MS);
        assertReceiveCell(future64, 2047, false, 64 * MIB, LiveFilePolicy.MAX_SESSION_MS);
        assertReceiveCell(future64, 1, true, 1 * MIB, LiveFilePolicy.MAX_SESSION_MS);
        assertReceiveCell(future64, 16, true, 16 * MIB, LiveFilePolicy.MAX_SESSION_MS);
        assertReceiveCell(future64, 2047, true, 2047 * MIB, LiveFilePolicy.MAX_SESSION_MS);

        // Future 128 MiB profile: preview min(File, 128), 5 min up to 16 MiB, 2h from 17 MiB upward.
        assertReceiveCell(future128, 16, false, 16 * MIB, LiveFilePolicy.SHORT_SESSION_MS);
        assertReceiveCell(future128, 17, false, 17 * MIB, LiveFilePolicy.MAX_SESSION_MS);
        assertReceiveCell(future128, 64, false, 64 * MIB, LiveFilePolicy.MAX_SESSION_MS);
        assertReceiveCell(future128, 128, false, 128 * MIB, LiveFilePolicy.MAX_SESSION_MS);
        assertReceiveCell(future128, 129, false, 128 * MIB, LiveFilePolicy.MAX_SESSION_MS);
        assertReceiveCell(future128, 2047, false, 128 * MIB, LiveFilePolicy.MAX_SESSION_MS);
        assertReceiveCell(future128, 1, true, 1 * MIB, LiveFilePolicy.MAX_SESSION_MS);
        assertReceiveCell(future128, 2047, true, 2047 * MIB, LiveFilePolicy.MAX_SESSION_MS);

        // Future profile admits 64 and 128 MiB only.
        for (final int invalid : new int[]{-1, 0, 16, 32, 63, 65, 127, 129, 256}) {
            assertThrows(IllegalArgumentException.class, () -> ArchiveLimits.future(invalid));
        }

        // Exact file-limit snapshot decoding (1..2047 MiB exact multiples only).
        assertEquals(1, ArchiveLimits.fileLimitMiB(MIB));
        assertEquals(2047, ArchiveLimits.fileLimitMiB(2047 * MIB));
        for (final long invalid : new long[]{-MIB, 0, MIB - 1, MIB + 1, 2048 * MIB, Integer.MAX_VALUE, Long.MAX_VALUE}) {
            assertThrows(IOException.class, () -> ArchiveLimits.fileLimitMiB(invalid));
        }
    }

    @Test public void preCodeSendAdmissionEnforcesFileLimitSupportedRawPost16AndLoweredArchive() throws Exception {
        final var ordinary = ArchiveLimits.LEGACY;
        final var future64 = ArchiveLimits.current();
        final var future128 = ArchiveLimits.future(128);
        final byte[] digest = new byte[32];

        // Client-layer pre-code validation on ordinary 16 MiB profile.
        final var ord128 = ordinary.transfer(128, false);
        OwnedLibraryClient.validateLiveReservation(review(1, OwnedLibraryClient.Kind.RAW_PAGE, 16 * MIB, digest), null, null, ord128);
        assertThrows(IOException.class, () -> OwnedLibraryClient.validateLiveReservation(
                review(1, OwnedLibraryClient.Kind.RAW_PAGE, 16 * MIB + 1, digest), null, null, ord128));
        OwnedLibraryClient.validateLiveReservation(review(2, OwnedLibraryClient.Kind.SELECTED_POST, 16 * MIB, digest), null, null, ord128);
        assertThrows(IOException.class, () -> OwnedLibraryClient.validateLiveReservation(
                review(2, OwnedLibraryClient.Kind.SELECTED_POST, 16 * MIB + 1, digest), null, null, ord128));
        // Lower File limit restricts reviewed send before code creation.
        final var ord10 = ordinary.transfer(10, false);
        OwnedLibraryClient.validateLiveReservation(review(3, OwnedLibraryClient.Kind.RAW_PAGE, 10 * MIB, digest), null, null, ord10);
        assertThrows(IOException.class, () -> OwnedLibraryClient.validateLiveReservation(
                review(3, OwnedLibraryClient.Kind.RAW_PAGE, 10 * MIB + 1, digest), null, null, ord10));
        // Generic / opaque file: 0 bytes through fileBytes allowed, fileBytes + 1 refused, unsafe name refused.
        OwnedLibraryClient.validateLiveReservation(null, new OwnedLibraryClient.Item(4, OwnedLibraryClient.Kind.OPAQUE, 0, digest), "empty.bin", ord10);
        OwnedLibraryClient.validateLiveReservation(null, new OwnedLibraryClient.Item(4, OwnedLibraryClient.Kind.OPAQUE, 10 * MIB, digest), "ok.bin", ord10);
        assertThrows(IOException.class, () -> OwnedLibraryClient.validateLiveReservation(
                null, new OwnedLibraryClient.Item(4, OwnedLibraryClient.Kind.OPAQUE, 10 * MIB + 1, digest), "big.bin", ord10));
        assertThrows(IOException.class, () -> OwnedLibraryClient.validateLiveReservation(
                null, new OwnedLibraryClient.Item(4, OwnedLibraryClient.Kind.OPAQUE, 100, digest), "../escape.bin", ord10));

        // Future 64 MiB profile (intake lowered from 128 MiB): previously kept 128 MiB Raw still sends with File >= 128 MiB,
        // refuses >128 MiB, refuses when File limit is lowered below its size, and keeps Selected post at v1 16 MiB.
        final var f64Send128 = future64.transfer(128, false);
        OwnedLibraryClient.validateLiveReservation(review(5, OwnedLibraryClient.Kind.RAW_PAGE, 128 * MIB, digest), null, null, f64Send128);
        assertThrows(IOException.class, () -> OwnedLibraryClient.validateLiveReservation(
                review(5, OwnedLibraryClient.Kind.RAW_PAGE, 128 * MIB + 1, digest), null, null, f64Send128));
        assertThrows(IOException.class, () -> OwnedLibraryClient.validateLiveReservation(
                review(5, OwnedLibraryClient.Kind.RAW_PAGE, 64 * MIB + 1, digest), null, null, future64.transfer(64, false)));
        OwnedLibraryClient.validateLiveReservation(review(6, OwnedLibraryClient.Kind.SELECTED_POST, 16 * MIB, digest), null, null, f64Send128);
        assertThrows(IOException.class, () -> OwnedLibraryClient.validateLiveReservation(
                review(6, OwnedLibraryClient.Kind.SELECTED_POST, 16 * MIB + 1, digest), null, null, f64Send128));

        // Ambiguous sources, wrong kinds, and file-only transfers are refused for send.
        final var rxFileOnly = future64.transfer(128, true);
        assertThrows(IOException.class, () -> OwnedLibraryClient.validateLiveReservation(
                review(7, OwnedLibraryClient.Kind.RAW_PAGE, MIB, digest), null, null, rxFileOnly));
        assertThrows(IOException.class, () -> OwnedLibraryClient.validateLiveReservation(
                null, new OwnedLibraryClient.Item(8, OwnedLibraryClient.Kind.OPAQUE, MIB, digest), "a.bin", rxFileOnly));
        assertThrows(IOException.class, () -> OwnedLibraryClient.validateLiveReservation(
                review(7, OwnedLibraryClient.Kind.RAW_PAGE, MIB, digest),
                new OwnedLibraryClient.Item(8, OwnedLibraryClient.Kind.OPAQUE, MIB, digest), "a.bin", f64Send128));
        assertThrows(IOException.class, () -> OwnedLibraryClient.validateLiveReservation(
                review(9, OwnedLibraryClient.Kind.OPAQUE, MIB, digest), null, null, f64Send128));
        // Receive (both null) is valid for both preview and file-only transfers.
        OwnedLibraryClient.validateLiveReservation(null, null, null, f64Send128);
        OwnedLibraryClient.validateLiveReservation(null, null, null, rxFileOnly);

        // Start-time preference drift checks:
        // Lowering archive allowance 128 -> 64 invalidates preview receive, keeps file-only receive, and keeps send.
        final var reviewed128 = future128.transfer(128, false);
        assertFalse(reviewed128.matchesStart(128, future64));
        assertTrue(reviewed128.matchesSendStart(128, future64));
        assertFalse(reviewed128.matchesSendStart(64, future64));
        assertTrue(future128.transfer(128, true).matchesStart(128, future64));
        assertFalse(future128.transfer(128, true).matchesStart(64, future64));
        // Switching back to ordinary 16 MiB profile (different supportedBytes) invalidates future send too.
        assertFalse(reviewed128.matchesSendStart(128, ordinary));
    }

    @Test public void storageServiceTransferIdentityAndLedgerPreservePreviouslyKept128MiBRawUnderLowered64MiB() throws Exception {
        // Ledger in ARCHIVE_SERVICE (v13) profile: seal a 128 MiB RAW_PAGE under future(128), keep it,
        // then evaluate send admission under lowered future(64) with File=128 vs File=64.
        final var ledger = new OwnedContentLedger();
        ledger.configureProfile(ARCHIVE_SERVICE);
        ledger.infrastructure(OwnedContentJournal.capacity(ARCHIVE_SERVICE));
        final var cap128 = ArchiveLimits.future(128);
        final var cap64 = ArchiveLimits.current();

        final var createOp = ledger.operation(ledger.epoch(), cap128);
        final var raw128 = ledger.reserve(createOp, Kind.RAW_PAGE, 128 * MIB);
        final var writer = ledger.writer(raw128);
        ledger.fileOpened(raw128, 1L, raw128.id);
        final var write = ledger.beginWrite(writer, 128 * MIB);
        write.completed(128 * MIB);
        writer.close();
        ledger.sealStored(raw128, new byte[32]);
        ledger.publishLibraryItem(raw128);

        final var sendOp = ledger.operation(ledger.epoch(), cap64);
        final var rawIdentity = ledger.storedIdentity(raw128, sendOp);

        // Under lowered archive allowance (64 MiB) with File limit 128 MiB:
        // reviewed send succeeds, service transfer reservation commits, and sender timeout is 2h.
        final var send128 = cap64.transfer(128, false);
        send128.requireSendIdentity(rawIdentity, true);
        assertEquals(LiveFilePolicy.MAX_SESSION_MS, send128.sendMillis(rawIdentity.length));
        final var reserved = ledger.reserveTransfer(sendOp, raw128, BOOT);
        assertNotNull(reserved);

        // Under File limit lowered to 64 MiB: pre-code identity admission refuses with LIMIT.
        final var send64 = cap64.transfer(64, false);
        final var refused = assertThrows(OwnedContentLedger.Refused.class,
                () -> send64.requireSendIdentity(rawIdentity, true));
        assertEquals(OwnedContentLedger.Reason.LIMIT, refused.reason);

        // Ordinary 16 MiB profile refuses >16 MiB Raw even if File limit is 128 MiB.
        final var ordinaryRefused = assertThrows(OwnedContentLedger.Refused.class,
                () -> ArchiveLimits.LEGACY.transfer(128, false).requireSendIdentity(rawIdentity, true));
        assertEquals(OwnedContentLedger.Reason.LIMIT, ordinaryRefused.reason);
    }

    @Test public void receiverAndSenderDeadlineGatesMatchFrozenTransferWindows() {
        final long connectAt = 10_000L;
        final var future64 = ArchiveLimits.current();
        final var preview16 = future64.transfer(16, false);
        final var preview17 = future64.transfer(17, false);
        final var fileOnly1 = ArchiveLimits.LEGACY.transfer(1, true);

        // Preview <= 16 MiB: 5-minute ceiling from Connect; 2-hour deadline refused.
        assertTrue(OwnedLiveDeadline.start(true, connectAt + 300_000L, connectAt, preview16.receiveMillis));
        assertFalse(OwnedLiveDeadline.start(true, connectAt + 300_001L, connectAt, preview16.receiveMillis));
        assertFalse(OwnedLiveDeadline.start(true, connectAt + 7_200_000L, connectAt, preview16.receiveMillis));

        // Preview > 16 MiB and file-only: 2-hour ceiling from Connect; +1ms refused.
        assertTrue(OwnedLiveDeadline.start(true, connectAt + 7_200_000L, connectAt, preview17.receiveMillis));
        assertFalse(OwnedLiveDeadline.start(true, connectAt + 7_200_001L, connectAt, preview17.receiveMillis));
        assertTrue(OwnedLiveDeadline.start(true, connectAt + 7_200_000L, connectAt, fileOnly1.receiveMillis));
        assertFalse(OwnedLiveDeadline.start(true, connectAt + 7_200_001L, connectAt, fileOnly1.receiveMillis));

        // Sender: Connect/Start takes deadline == 0; code creation window is 5 min <= 16 MiB else 2h.
        assertTrue(OwnedLiveDeadline.start(false, 0, connectAt, preview17.receiveMillis));
        assertFalse(OwnedLiveDeadline.start(false, connectAt + 300_000L, connectAt, preview17.receiveMillis));
        assertTrue(OwnedLiveDeadline.sendCodeRemaining(16 * MIB, 300_000));
        assertFalse(OwnedLiveDeadline.sendCodeRemaining(16 * MIB, 300_001));
        assertTrue(OwnedLiveDeadline.sendCodeRemaining(16 * MIB + 1, 7_200_000));
        assertFalse(OwnedLiveDeadline.sendCodeRemaining(16 * MIB + 1, 7_200_001));
    }

    private static void assertReceiveCell(ArchiveLimits limits, int fileMiB, boolean fileOnly,
                                          long expectedBytes, long expectedMillis) {
        final var transfer = limits.transfer(fileMiB, fileOnly);
        assertEquals(fileMiB * MIB, transfer.fileBytes);
        assertEquals(expectedBytes, transfer.receiveBytes);
        assertEquals(expectedMillis, transfer.receiveMillis);
        assertEquals(fileOnly, transfer.fileOnly());
        assertOfferBoundaries(transfer);
    }

    private static void assertOfferBoundaries(ArchiveLimits.Transfer transfer) {
        assertFalse(transfer.acceptsOffer(-1));
        assertTrue(transfer.acceptsOffer(0));
        assertTrue(transfer.acceptsOffer(transfer.receiveBytes - 1));
        assertTrue(transfer.acceptsOffer(transfer.receiveBytes));
        assertFalse(transfer.acceptsOffer(transfer.receiveBytes + 1));
        assertFalse(transfer.acceptsOffer(Long.MAX_VALUE));
    }

    private static OwnedLibraryClient.Review review(long id, OwnedLibraryClient.Kind kind, long length, byte[] digest) {
        return new OwnedLibraryClient.Review(UUID.randomUUID(), 1L, new OwnedLibraryClient.Item(id, kind, length, digest));
    }
}
