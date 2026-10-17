package crypto.crab.app.purl.utils;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static org.junit.Assert.*;

/** Actual bounded record/atomic-file wrapper tests; no SharedPreferences mirror or Android durability claim. */
public class SharingServerStoreTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();
    private File file() { return new File(temporary.getRoot(), "sharing"); }
    private static SharingServerConfig custom() { return SharingServerConfig.custom("WSS://MAIL.Example.:08443/session", "TRANSIT.Example.", "04001"); }
    private static void install(Path pending, Path target) throws IOException { Files.move(pending, target, StandardCopyOption.ATOMIC_MOVE); }
    private static void clean(Path pending) throws IOException { Files.deleteIfExists(pending); }
    private static void pair(SharingServerConfig config, String mailbox, String transit) {
        assertEquals(mailbox, config.mailboxUrl()); assertEquals(transit, config.fileRelay().authority());
    }
    @Test public void missingAuthorityReturnsOfficialPairWithoutCreatingAFile() throws Exception {
        final var file = file(); final var result = SharingServerStore.read(file);
        assertEquals(SharingServerConfig.Mode.OFFICIAL, result.mode());
        pair(result, "wss://relay.magic-wormhole.io:443/v1", "transit.magic-wormhole.io:4001");
        assertFalse(file.exists()); assertFalse(SharingServerStore.pending(file).exists());
    }
    @Test public void writeAtomicReplaceFreshReadReturnsOneCompleteCanonicalPair() throws Exception {
        final var file = file(); assertTrue(SharingServerStore.write(file, custom()));
        final var fresh = SharingServerStore.read(new File(file.getPath()));
        assertEquals(SharingServerConfig.Mode.CUSTOM, fresh.mode()); pair(fresh, "wss://mail.example:8443/session", "transit.example:4001");
        assertArrayEquals("1\nCUSTOM\nwss://mail.example:8443/session\ntransit.example\n4001\n".getBytes(StandardCharsets.US_ASCII), Files.readAllBytes(file.toPath()));
        assertFalse(SharingServerStore.pending(file).exists());
        final var other = SharingServerConfig.custom("wss://other.example:9443/other", "different.example", "5001");
        assertTrue(SharingServerStore.write(file, other)); pair(SharingServerStore.read(file), "wss://other.example:9443/other", "different.example:5001");
    }
    @Test public void savedSnapshotAndBothEndpointsRemainImmutableAcrossEditsAndRestore() throws Exception {
        final var file = file(); assertTrue(SharingServerStore.write(file, custom()));
        final var captured = SharingServerStore.read(file);
        assertTrue(SharingServerStore.write(file, SharingServerConfig.custom("wss://new.example/v1", "new-transit.example", "5001")));
        assertTrue(SharingServerStore.write(file, SharingServerConfig.official()));
        pair(captured, "wss://mail.example:8443/session", "transit.example:4001"); assertEquals(SharingServerConfig.Mode.CUSTOM, captured.mode());
        final var fresh = SharingServerStore.read(file); assertEquals(SharingServerConfig.Mode.OFFICIAL, fresh.mode());
        pair(fresh, "wss://relay.magic-wormhole.io:443/v1", "transit.magic-wormhole.io:4001");
    }
    @Test public void invalidOrPartialPairCannotTouchEitherSavedEndpointOrPending() throws Exception {
        final var file = file(); assertTrue(SharingServerStore.write(file, custom())); final var before = Files.readAllBytes(file.toPath());
        assertThrows(SharingServerConfig.Invalid.class, () -> SharingServerStore.write(file,
                SharingServerConfig.custom("wss://new.example/v1", "transit.example", "0")));
        assertThrows(SharingServerConfig.Invalid.class, () -> SharingServerStore.write(file,
                SharingServerConfig.custom("ws://new.example/v1", "new-transit.example", "5001")));
        assertThrows(IllegalArgumentException.class, () -> SharingServerStore.write(file, null));
        assertArrayEquals(before, Files.readAllBytes(file.toPath())); assertFalse(SharingServerStore.pending(file).exists());
    }
    @Test public void pendingNeverAuthorizesADifferentPairOrMissingTarget() throws Exception {
        final var file = file(); final var pending = SharingServerStore.pending(file);
        Files.write(pending.toPath(), "1\nCUSTOM\nwss://other.example:443/v1\nother-transit.example\n5001\n".getBytes(StandardCharsets.US_ASCII));
        assertEquals(SharingServerConfig.Mode.OFFICIAL, SharingServerStore.read(file).mode()); assertFalse(file.exists());
        assertTrue(SharingServerStore.write(file, custom()));
        Files.write(pending.toPath(), new byte[]{0, 1, 2}); pair(SharingServerStore.read(file), "wss://mail.example:8443/session", "transit.example:4001");
    }
    @Test public void corruptTruncatedTrailingAndUnknownRecordsFailWithoutDefaultRewrite() throws Exception {
        final var file = file(); final String good = "1\nCUSTOM\nwss://mail.example:8443/session\ntransit.example\n4001\n";
        for (final var bad : new String[]{"", "1\nCUSTOM\n", good + "extra\n", good.replace("1\nCUSTOM", "2\nCUSTOM"), good.replace("CUSTOM", "UNKNOWN"), good.substring(0, good.length() - 1), good.replace("4001", "0"), good.replace("wss://", "ws://"), good + "\u0000"}) {
            final var bytes = bad.getBytes(StandardCharsets.UTF_8); Files.write(file.toPath(), bytes);
            assertThrows(IOException.class, () -> SharingServerStore.read(file)); assertArrayEquals(bytes, Files.readAllBytes(file.toPath()));
            assertFalse(SharingServerStore.pending(file).exists());
        }
    }
    @Test public void aliasesPartialOfficialAndNonAsciiPersistedValuesAreCorruption() throws Exception {
        final var file = file();
        for (final var bad : new String[]{"1\nCUSTOM\nwss://MAIL.example:8443/session\ntransit.example\n4001\n",
                "1\nCUSTOM\nwss://mail.example/session\ntransit.example\n4001\n",
                "1\nCUSTOM\nwss://mail.example:443/session\ntransit.example\n04001\n",
                "1\nOFFICIAL\nwss://custom.example:443/v1\ntransit.magic-wormhole.io\n4001\n",
                "1\nCUSTOM\nwss://bücher.example:443/v1\ntransit.example\n4001\n"}) {
            Files.write(file.toPath(), bad.getBytes(StandardCharsets.UTF_8)); assertThrows(IOException.class, () -> SharingServerStore.read(file));
            assertEquals(bad, Files.readString(file.toPath(), StandardCharsets.UTF_8));
        }
    }
    @Test public void boundedReadRejectsOversizedRecordAndAcceptsMaximumCanonicalPair() throws Exception {
        final var file = file(); Files.write(file.toPath(), new byte[SharingServerStore.RECORD_LIMIT + 1]);
        assertThrows(IOException.class, () -> SharingServerStore.read(file)); assertEquals(SharingServerStore.RECORD_LIMIT + 1, Files.size(file.toPath()));
        final var prefix = "wss://mail.example:443/";
        final var url = prefix + "a".repeat(SharingServerConfig.MAILBOX_LIMIT - prefix.length());
        final var host = "a".repeat(63) + "." + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(61);
        assertTrue(SharingServerStore.write(file, SharingServerConfig.custom(url, host, "65535")));
        pair(SharingServerStore.read(file), url, host + ":65535"); assertTrue(Files.size(file.toPath()) <= SharingServerStore.RECORD_LIMIT);
    }
    @Test public void partialPendingWriterFailurePreservesOldPairAfterFreshRead() throws Exception {
        final var file = file(); assertTrue(SharingServerStore.write(file, custom())); final var before = Files.readAllBytes(file.toPath());
        assertFalse(SharingServerStore.write(file, SharingServerConfig.official(), (pending, bytes) -> {
            Files.write(pending, new byte[]{bytes[0]}); throw new IOException("synthetic partial write");
        }, (pending, target) -> fail("No install after failed write"), SharingServerStoreTest::clean));
        assertArrayEquals(before, Files.readAllBytes(file.toPath())); pair(SharingServerStore.read(file), "wss://mail.example:8443/session", "transit.example:4001");
        assertFalse(SharingServerStore.pending(file).exists());
    }
    @Test public void syncOrCloseFailureCannotInstallEvenACompletePendingPair() throws Exception {
        final var file = file(); assertTrue(SharingServerStore.write(file, custom()));
        for (final var cut : new String[]{"sync", "close"}) {
            assertFalse(SharingServerStore.write(file, SharingServerConfig.official(), (pending, bytes) -> {
                ScreenCaptureStore.writePending(pending, bytes); throw new IOException("synthetic " + cut + " failure");
            }, (pending, target) -> fail("No install after failed producer"), SharingServerStoreTest::clean));
            pair(SharingServerStore.read(new File(file.getPath())), "wss://mail.example:8443/session", "transit.example:4001");
        }
    }
    @Test public void unsupportedAtomicInstallNeverFallsBackToPartialCopyOrDelete() throws Exception {
        final var file = file(); assertTrue(SharingServerStore.write(file, custom())); final var before = Files.readAllBytes(file.toPath());
        assertFalse(SharingServerStore.write(file, SharingServerConfig.official(), ScreenCaptureStore::writePending,
                (pending, target) -> { throw new AtomicMoveNotSupportedException(pending.toString(), target.toString(), "synthetic unsupported"); }, SharingServerStoreTest::clean));
        assertArrayEquals(before, Files.readAllBytes(file.toPath())); pair(SharingServerStore.read(file), "wss://mail.example:8443/session", "transit.example:4001");
    }
    @Test public void failedInstallAndCleanupLeavePendingNonAuthoritativeAndRecoverOnExplicitSave() throws Exception {
        final var file = file(); assertTrue(SharingServerStore.write(file, custom()));
        assertFalse(SharingServerStore.write(file, SharingServerConfig.official(), ScreenCaptureStore::writePending,
                (pending, target) -> { throw new IOException("synthetic rejected install"); }, pending -> { throw new IOException("synthetic cleanup failure"); }));
        assertTrue(SharingServerStore.pending(file).exists()); pair(SharingServerStore.read(file), "wss://mail.example:8443/session", "transit.example:4001");
        assertTrue(SharingServerStore.write(file, SharingServerConfig.official())); assertEquals(SharingServerConfig.Mode.OFFICIAL, SharingServerStore.read(file).mode());
    }
    @Test public void interruptedCandidatesCannotInstallAndInterruptionIsPreserved() throws Exception {
        final var file = file(); assertTrue(SharingServerStore.write(file, custom()));
        try {
            assertFalse(SharingServerStore.write(file, SharingServerConfig.official(), (pending, bytes) -> {
                ScreenCaptureStore.writePending(pending, bytes); Thread.currentThread().interrupt();
            }, (pending, target) -> fail("No install after interruption"), SharingServerStoreTest::clean));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
        pair(SharingServerStore.read(file), "wss://mail.example:8443/session", "transit.example:4001");
        try { Thread.currentThread().interrupt(); assertFalse(SharingServerStore.write(file, SharingServerConfig.official())); }
        finally { Thread.interrupted(); }
        assertFalse(SharingServerStore.pending(file).exists());
    }
    @Test public void acceptedAtomicInstallCannotBeRetractedByLateCleanupOrInterruption() throws Exception {
        final var file = file(); assertTrue(SharingServerStore.write(file, custom()));
        try {
            assertTrue(SharingServerStore.write(file, SharingServerConfig.official(), ScreenCaptureStore::writePending,
                    (pending, target) -> { install(pending, target); Thread.currentThread().interrupt(); }, pending -> { throw new IOException("synthetic late cleanup failure"); }));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
        assertEquals(SharingServerConfig.Mode.OFFICIAL, SharingServerStore.read(new File(file.getPath())).mode());
    }
    @Test public void realPendingPathFailureDoesNotChangeTheSavedPair() throws Exception {
        final var file = file(); assertTrue(SharingServerStore.write(file, custom())); final var pending = SharingServerStore.pending(file);
        assertTrue(pending.mkdir()); Files.write(new File(pending, "blocker").toPath(), new byte[]{1});
        assertFalse(SharingServerStore.write(file, SharingServerConfig.official())); pair(SharingServerStore.read(file), "wss://mail.example:8443/session", "transit.example:4001");
    }
    @Test public void corruptAuthorityRequiresExplicitRepairAndIsNeverSilentlyDefaulted() throws Exception {
        final var file = file(); final var corrupt = new byte[]{1, 2, 3}; Files.write(file.toPath(), corrupt);
        assertThrows(IOException.class, () -> SharingServerStore.read(file)); assertArrayEquals(corrupt, Files.readAllBytes(file.toPath()));
        assertTrue(SharingServerStore.write(file, SharingServerConfig.official())); assertEquals(SharingServerConfig.Mode.OFFICIAL, SharingServerStore.read(file).mode());
    }
}
