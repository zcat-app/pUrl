package crypto.crab.app.purl.i2p;

import static crypto.crab.app.purl.i2p.I2pNamingCodecTest.destination;
import static crypto.crab.app.purl.i2p.I2pNamingCodecTest.entry;
import static org.junit.Assert.*;
import org.junit.Test;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.Executor;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Controlled actual session/backend transactions. Retirement here is a fault model, not Android proof. */
public final class I2pNamingSessionTest {
    private static final I2pVisitDestination FULL = I2pVisitDestination.parse(
            "https://" + "a".repeat(52) + ".b32.i2p/path?q=1");

    private static I2pNamingSession.Editor emptyPreview(Fixture fixture) {
        final var owner = fixture.open();
        assertTrue(owner.preview(I2pNamingSession.Action.INITIALIZE_EMPTY, null, "", "", ""));
        fixture.jobs.run();
        assertEquals(I2pNamingSession.Phase.CONFIRMING, owner.view().phase);
        return owner;
    }

    @Test public void survivingRouterBlocksInitialReadAndBothAcceptedFirstUsePathsWithoutWriting() {
        for (boolean automatic : new boolean[]{true, false}) {
            final var f = new Fixture();
            final var owner = emptyPreview(f);
            f.freshRouter = false;
            assertTrue(automatic ? owner.acceptFirstVisit(FULL) : owner.accept(owner.view().confirmation));
            f.jobs.run();
            assertEquals(I2pNamingSession.Phase.FIRST_USE_BLOCKED, owner.view().phase);
            assertTrue(f.session.isUnused());
            final var reread = f.open();
            assertEquals(I2pNamingSession.Phase.FIRST_USE_BLOCKED, reread.view().phase);
            assertFalse(reread.preview(I2pNamingSession.Action.INITIALIZE_EMPTY, null, "", "", ""));
            assertTrue(f.session.isUnused());
            assertNull(f.disk.current);
            assertEquals(0, f.disk.writes);
        }
    }

    @Test public void fullVisitCannotAcceptReadableMappingCancelledOrForeignCandidate() throws Exception {
        final var f = new Fixture();
        final var owner = emptyPreview(f);
        assertFalse(owner.acceptFirstVisit(I2pVisitDestination.parse("http://demo.i2p/")));
        assertFalse(owner.acceptFirstVisit(I2pVisitDestination.parse("http://demo.b32.i2p/")));
        owner.close();
        assertFalse(owner.acceptFirstVisit(FULL));
        f.jobs.run();
        assertEquals(0, f.disk.writes);
        final var add = f.open();
        f.preview(add, I2pNamingSession.Action.ADD, null, "demo.i2p", 1, "source");
        assertFalse(add.acceptFirstVisit(FULL));
        add.close();
        f.jobs.run();
        assertNull(f.disk.current);
    }

    @Test public void fullVisitCommitsOnceAndCannotProceedBeforeActualRelease() throws Exception {
        final var f = new Fixture();
        final var owner = emptyPreview(f);
        assertTrue(owner.acceptFirstVisit(FULL));
        assertFalse(owner.acceptFirstVisit(FULL));
        owner.close();
        f.disk.beforeClose = () -> {
            assertEquals(I2pNamingSession.Phase.COMMITTED, owner.view().phase);
            assertEquals(-1, f.session.observedRevision(owner.view().snapshot));
            assertNull(f.session.tryOpen());
        };
        f.jobs.run();
        assertTrue(f.disk.closed);
        final long revision = f.session.observedRevision(owner.view().snapshot);
        assertTrue(f.session.stillObserved(revision));
        assertEquals(1, f.disk.writes);
        assertEquals(1, f.stored().generation);
        assertTrue(f.stored().entries.isEmpty());
        f.disk.beforeClose = null;
        final var again = f.open();
        assertFalse(f.session.stillObserved(revision));
        assertTrue(again.preview(I2pNamingSession.Action.INITIALIZE_EMPTY, null, "", "", ""));
        f.jobs.run();
        assertFalse(again.acceptFirstVisit(FULL));
        again.close();
        f.jobs.run();
        assertEquals(1, f.disk.writes);
    }

    @Test public void fullVisitNeverRebasesRacesOrRetriesUncertainWrites() throws Exception {
        final var f = new Fixture();
        final var owner = emptyPreview(f);
        assertTrue(owner.acceptFirstVisit(FULL));
        f.disk.enrolled = true;
        final byte[] existing = initialized().disk.current;
        f.disk.current = existing.clone();
        f.jobs.run();
        assertEquals(I2pNamingSession.Phase.STALE, owner.view().phase);
        assertArrayEquals(existing, f.disk.current);
        assertEquals(0, f.disk.writes);
        final var uncertain = new Fixture();
        final var other = emptyPreview(uncertain);
        uncertain.disk.failSync = true;
        assertTrue(other.acceptFirstVisit(FULL));
        uncertain.jobs.run();
        assertEquals(I2pNamingSession.Phase.UNCERTAIN, other.view().phase);
        assertEquals(-1, uncertain.session.observedRevision(other.view().snapshot));
        assertFalse(other.acceptFirstVisit(FULL));
        assertTrue(uncertain.jobs.queue.isEmpty());
        assertEquals(1, uncertain.disk.writes);
    }

    @Test public void firstAddRequiresTheExactDecisionAndCancelWritesNothing() throws Exception {
        final var f = new Fixture(); final var e = f.open();
        assertEquals(I2pNamingStore.Status.NEVER_INITIALIZED, e.view().status);
        final var c = f.preview(e, I2pNamingSession.Action.ADD, null, "first.i2p", 1, "my source\nčesky");
        assertEquals(destination(1), c.newEntry.destination); assertEquals(entry("first.i2p", 1, "").standardB32, c.newEntry.standardB32);
        assertEquals("my source\nčesky", c.newEntry.provenance); assertNull(f.disk.current); assertEquals(0, f.disk.writes);
        e.cancelPreview(); assertFalse(e.accept(c)); assertEquals(0, f.disk.writes);
        final var accepted = f.preview(e, I2pNamingSession.Action.ADD, null, "first.i2p", 1, "source");
        assertTrue(e.accept(accepted)); assertFalse(e.accept(accepted)); assertEquals(0, f.disk.writes);
        f.jobs.run(); assertEquals(I2pNamingSession.Phase.COMMITTED, e.view().phase);
        assertEquals(1, f.stored().generation); assertEquals("first.i2p", f.stored().entries.get(0).name); assertFalse(f.session.isBusy());
    }
    @Test public void heldAcceptedAOwnsFinishReopenUntilActualWorkerCloseAndDoesNotLoseSavedFeedback() throws Exception {
        final var f = new Fixture(); final var a = f.open();
        final var c = f.preview(a, I2pNamingSession.Action.ADD, null, "a.i2p", 1, "A");
        final var observations = new ArrayList<String>();
        final Runnable observed = () -> observations.add(a.view().phase + ":" + f.session.isBusy());
        final var watch = f.session.observe(observed);
        assertTrue(a.accept(c)); a.close(); // Activity destruction cannot cancel/release the accepted operation.
        assertNull(f.session.tryOpen()); assertTrue(f.session.isBusy()); assertNull(f.disk.current);
        f.jobs.run();
        assertTrue(observations.contains("COMMITTED:true")); assertEquals("COMMITTED:false", observations.get(observations.size() - 1));
        assertTrue(f.disk.closed); assertEquals("A", f.stored().entries.get(0).provenance);
        final var b = f.open(); assertEquals("a.i2p", b.view().snapshot.entries.get(0).name);
        b.close(); f.jobs.run(); watch.close(); assertFalse(f.session.isBusy());
    }
    @Test public void retainedPreviewIsSingleUseAndForeignOrEditedDecisionsCannotApply() throws Exception {
        final var f = initialized(); final var a = f.open();
        final var old = f.preview(a, I2pNamingSession.Action.REPLACE, "a.i2p", "a.i2p", 2, "new");
        final var retainedAfterRecreation = a; assertSame(old, retainedAfterRecreation.view().confirmation);
        a.cancelPreview(); assertFalse(a.accept(old));
        final var next = f.preview(a, I2pNamingSession.Action.REPLACE, "a.i2p", "a.i2p", 3, "later");
        final var foreign = initialized(); final var other = foreign.open();
        final var foreignDecision = foreign.preview(other, I2pNamingSession.Action.DELETE, "a.i2p", "a.i2p", 1, "");
        assertFalse(a.accept(foreignDecision)); assertTrue(a.accept(next)); f.jobs.run();
        assertEquals(destination(3), f.stored().entries.get(0).destination); other.close(); foreign.jobs.run();
    }
    @Test public void addWithAnExistingSelectionDoesNotDisplayOrPerformReplacement() throws Exception {
        final var f = initialized(); final var e = f.open();
        final var c = f.preview(e, I2pNamingSession.Action.ADD, "a.i2p", "b.i2p", 2, "additional");
        assertNull(c.oldEntry); assertEquals("b.i2p", c.newEntry.name); assertEquals(2, c.proposed.entries.size());
        assertTrue(e.accept(c)); f.jobs.run(); assertEquals(2, f.stored().entries.size());
        assertEquals(destination(1), f.stored().entries.get(0).destination); assertEquals(destination(2), f.stored().entries.get(1).destination);
    }
    @Test public void unchangedMappingHasSpecificFeedbackWithoutGrantingAConfirmation() throws Exception {
        final var f = initialized(); final var e = f.open();
        final var original = f.disk.current.clone();
        final var old = e.view().snapshot.entries.get(0);
        assertTrue(e.preview(I2pNamingSession.Action.REPLACE, old.name, old.name, old.destination, old.provenance));
        f.jobs.run();
        assertEquals(I2pNamingSession.Phase.INVALID, e.view().phase);
        assertEquals(I2pNamingSession.InvalidReason.UNCHANGED, e.view().invalidReason);
        assertNull(e.view().confirmation); assertArrayEquals(original, f.disk.current);
        assertTrue(e.preview(I2pNamingSession.Action.ADD, null, old.name, destination(2), "changed"));
        f.jobs.run();
        assertEquals(I2pNamingSession.InvalidReason.MAPPING, e.view().invalidReason);
        assertNull(e.view().confirmation); assertArrayEquals(original, f.disk.current);
        assertTrue(e.preview(I2pNamingSession.Action.REPLACE, old.name, old.name, destination(2), "changed"));
        f.jobs.run();
        assertEquals(I2pNamingSession.Phase.CONFIRMING, e.view().phase);
        assertEquals(I2pNamingSession.InvalidReason.NONE, e.view().invalidReason);
        assertNotNull(e.view().confirmation);
        e.cancelPreview(); assertArrayEquals(original, f.disk.current);
        e.close(); f.jobs.run();
    }

    @Test public void duplicateAliasesOversizeUtf8AndMissingOriginalLeaveExactRecordUnchanged() throws Exception {
        final var f = initialized(); final var e = f.open(); final var original = f.disk.current.clone();
        for (final var name : new String[]{"a.i2p", "A.i2p", "a.i2p.", "a.b32.i2p", "é.i2p", "a".repeat(254)}) {
            assertTrue(e.preview(I2pNamingSession.Action.ADD, null, name, destination(2), "")); f.jobs.run();
            assertEquals(I2pNamingSession.Phase.INVALID, e.view().phase); assertArrayEquals(original, f.disk.current);
        }
        for (final var provenance : new String[]{"a".repeat(4097), "é".repeat(2049), "\ud800"}) {
            assertTrue(e.preview(I2pNamingSession.Action.ADD, null, "b.i2p", destination(2), provenance)); f.jobs.run();
            assertEquals(I2pNamingSession.Phase.INVALID, e.view().phase);
        }
        assertFalse(e.preview(I2pNamingSession.Action.ADD, null, "b.i2p", "a".repeat(8195), ""));
        assertTrue(e.preview(I2pNamingSession.Action.REPLACE, "missing.i2p", "missing.i2p", destination(2), "")); f.jobs.run();
        assertEquals(I2pNamingSession.Phase.INVALID, e.view().phase); assertArrayEquals(original, f.disk.current);
        e.close(); f.jobs.run();
    }
    @Test public void staleInodeRevokesAuthorityAndRequiresNewExplicitReadDecision() throws Exception {
        final var f = initialized(); final var e = f.open();
        final var c = f.preview(e, I2pNamingSession.Action.DELETE, "a.i2p", "a.i2p", 1, "");
        f.disk.inode++; assertTrue(e.accept(c)); f.jobs.run();
        assertEquals(I2pNamingSession.Phase.STALE, e.view().phase); assertEquals(0, f.disk.writes);
        assertNull(f.session.tryJoin(f.session.revision(), 1)); assertFalse(e.accept(c));
        final var fresh = f.open(); fresh.close(); f.jobs.run();
        final var use = f.session.tryJoin(f.session.revision(), 1); assertNotNull(use); use.releaseAfterRetirement();
    }
    @Test public void namingExclusionRevokesHeldRoutesBeforeWriteAndCannotPretendTheyRetired() throws Exception {
        final var f = initialized(); final var read = f.open(); read.close(); f.jobs.run();
        final long previous = f.session.revision(); final var route = f.session.tryJoin(previous, 1); assertNotNull(route);
        final var edit = f.open(); final var c = f.preview(edit, I2pNamingSession.Action.DELETE, "a.i2p", "a.i2p", 1, "");
        assertTrue(edit.accept(c)); assertFalse(route.isCurrent()); assertNull(f.session.tryJoin(previous, 1));
        f.jobs.run(); assertEquals(I2pNamingSession.Phase.ROUTE_BLOCKED, edit.view().phase); assertEquals(0, f.disk.writes);
        assertFalse(edit.accept(c)); assertNull(f.session.tryJoin(f.session.revision(), 1));
        route.releaseAfterRetirement(); // This test stipulates a completed owner; no physical proof is claimed.
        final var later = f.open(); final var delete = f.preview(later, I2pNamingSession.Action.DELETE, "a.i2p", "a.i2p", 1, "");
        assertTrue(later.accept(delete)); f.jobs.run(); assertTrue(f.stored().entries.isEmpty()); assertEquals(2, f.stored().generation);
        assertFalse(route.isCurrent()); assertNull(f.session.tryJoin(previous, 2));
    }
    @Test public void possibleRenameAndFsyncFailureRemainUncertainUntilExplicitRefreshWithoutReplay() throws Exception {
        final var f = initialized(); final var e = f.open();
        final var c = f.preview(e, I2pNamingSession.Action.REPLACE, "a.i2p", "a.i2p", 2, "new");
        f.disk.failSync = true; assertTrue(e.accept(c)); f.jobs.run();
        assertEquals(I2pNamingSession.Phase.UNCERTAIN, e.view().phase); assertNull(e.view().snapshot);
        assertEquals(destination(2), f.stored().entries.get(0).destination); assertEquals(1, f.disk.writes);
        assertNull(f.session.tryJoin(f.session.revision(), 2)); assertFalse(e.accept(c));
        f.disk.failSync = false; final var read = f.open(); assertEquals(2, read.view().snapshot.generation);
        read.close(); f.jobs.run(); assertEquals(1, f.disk.writes); assertFalse(e.accept(c));
        final var route = f.session.tryJoin(f.session.revision(), 2); assertNotNull(route); route.releaseAfterRetirement();
    }
    @Test public void damagedAndUnavailableStatesNeverInitializeOrReset() throws Exception {
        for (int kind = 0; kind < 3; kind++) {
            final var f = initialized();
            if (kind == 0) f.disk.current[0] ^= 1; else if (kind == 1) f.disk.next = new byte[]{1}; else f.disk.failRead = true;
            final var e = f.open();
            assertEquals(kind == 0 ? I2pNamingStore.Status.CORRUPT : kind == 1 ? I2pNamingStore.Status.AMBIGUOUS
                    : I2pNamingStore.Status.UNAVAILABLE, e.view().status);
            assertNull(e.view().snapshot); e.preview(I2pNamingSession.Action.ADD, null, "new.i2p", destination(1), ""); f.jobs.run();
            assertEquals(I2pNamingSession.Phase.INVALID, e.view().phase); assertEquals(0, f.disk.writes);
            assertNotNull(f.disk.current); if (kind == 1) assertNotNull(f.disk.next); e.close(); f.jobs.run();
        }
    }
    @Test public void closeFailureOrSubmissionRefusalCannotCreateAReplacementWriter() throws Exception {
        final var openJobs = new Jobs();
        final var openFailure = new I2pNamingSession(() -> { throw new I2pNamingSession.OwnerCloseFailure(new IOException("Controlled failed open/close")); }, openJobs);
        final var opening = openFailure.tryOpen(); openJobs.run();
        assertEquals(I2pNamingSession.Phase.CLOSE_FAILED, opening.view().phase); assertTrue(openFailure.isWriterBlocked()); assertNull(openFailure.tryOpen());
        final var f = new Fixture(); final var e = f.open();
        final var c = f.preview(e, I2pNamingSession.Action.ADD, null, "a.i2p", 1, "");
        f.disk.failClose = true; assertTrue(e.accept(c)); f.jobs.run();
        assertEquals(I2pNamingSession.Phase.CLOSE_FAILED, e.view().phase); assertTrue(f.session.isWriterBlocked());
        assertEquals(1, f.stored().generation); assertNull(f.session.tryOpen()); assertNull(f.session.tryJoin(f.session.revision(), 1));
        final var initial = new Fixture(); initial.jobs.refuse = true; final var refused = initial.session.tryOpen();
        assertEquals(I2pNamingSession.Phase.UNAVAILABLE, refused.view().phase); assertFalse(initial.session.isBusy());
        initial.jobs.refuse = false; final var opened = initial.open(); final var accepted = initial.preview(opened, I2pNamingSession.Action.ADD, null, "a.i2p", 1, "");
        initial.jobs.refuse = true; assertTrue(opened.accept(accepted));
        assertEquals(I2pNamingSession.Phase.CLOSE_FAILED, opened.view().phase); assertEquals(0, initial.disk.writes);
        assertTrue(initial.session.isWriterBlocked()); assertNull(initial.session.tryOpen());
    }
    @Test public void freshCorruptObservationImmediatelyRevokesCachedRouteWithoutAnyWrite() throws Exception {
        final var f = initialized(); final var read = f.open(); read.close(); f.jobs.run();
        final long before = f.session.revision(); final var route = f.session.tryJoin(before, 1); assertNotNull(route);
        f.disk.current[0] ^= 1; final var observed = f.open();
        assertEquals(I2pNamingStore.Status.CORRUPT, observed.view().status); assertFalse(route.isCurrent());
        observed.close(); f.jobs.run(); assertNull(f.session.tryJoin(before, 1)); assertEquals(0, f.disk.writes);
        route.releaseAfterRetirement();
    }
    @Test public void emptyFirstUseRequiresExactConsentAndNeverInventsAMapping() throws Exception {
        final var f = new Fixture(); final var e = f.open();
        final var canceled = emptyPreview(f, e);
        assertEquals(1, canceled.proposed.generation); assertTrue(canceled.proposed.entries.isEmpty());
        assertNull(canceled.oldEntry); assertNull(canceled.newEntry); assertFalse(f.disk.enrolled);
        e.cancelPreview(); assertFalse(e.accept(canceled)); assertNull(f.disk.current); assertEquals(0, f.disk.writes);
        final var other = new Fixture(); final var foreign = other.open(); final var foreignConsent = emptyPreview(other, foreign);
        final var exact = emptyPreview(f, e); assertFalse(e.accept(foreignConsent));
        assertTrue(e.accept(exact)); assertFalse(e.accept(exact)); assertFalse(f.disk.enrolled);
        e.close(); assertNull(f.session.tryOpen()); assertTrue(f.session.isBusy());
        f.jobs.run(); assertEquals(I2pNamingSession.Phase.COMMITTED, e.view().phase);
        assertTrue(f.disk.closed); assertTrue(f.disk.enrolled); assertEquals(1, f.disk.writes);
        assertEquals(1, f.stored().generation); assertTrue(f.stored().entries.isEmpty());
        foreign.close(); other.jobs.run(); assertFalse(other.disk.enrolled); assertNull(other.disk.current);
        final var present = f.open(); assertEquals(I2pNamingStore.Status.PRESENT, present.view().status);
        assertTrue(present.preview(I2pNamingSession.Action.INITIALIZE_EMPTY, null, "", "", "")); f.jobs.run();
        assertEquals(I2pNamingSession.Phase.INVALID, present.view().phase); assertEquals(1, f.disk.writes);
        assertEquals(1, f.stored().generation); present.close(); f.jobs.run();
    }
    @Test public void emptyFirstUseRejectsDraftPayloadAndCloseDiscardsUnacceptedCandidate() throws Exception {
        final var f = new Fixture(); final var e = f.open();
        assertTrue(e.preview(I2pNamingSession.Action.INITIALIZE_EMPTY, null, "a.i2p", destination(1), "source")); f.jobs.run();
        assertEquals(I2pNamingSession.Phase.INVALID, e.view().phase); assertFalse(f.disk.enrolled);
        final var pending = emptyPreview(f, e); e.close(); f.jobs.run();
        assertFalse(e.accept(pending)); assertFalse(f.disk.enrolled); assertNull(f.disk.current); assertTrue(f.disk.closed);
        final var fresh = f.open(); assertNull(fresh.view().confirmation);
        assertEquals(I2pNamingStore.Status.NEVER_INITIALIZED, fresh.view().status); fresh.close(); f.jobs.run();
    }
    @Test public void emptyFirstUseCannotResetDamagedEnrolledMissingOrUnknownStages() throws Exception {
        for (int kind = 0; kind < 5; kind++) {
            final var f = initialized();
            if (kind == 0) f.disk.current[0] ^= 1;
            else if (kind == 1) f.disk.next = new byte[]{4, 5};
            else if (kind == 2) f.disk.failRead = true;
            else if (kind == 3) f.disk.current = null;
            else { f.disk.enrolled = false; f.disk.current = null; f.disk.next = new byte[]{6}; }
            final var original = f.disk.current == null ? null : f.disk.current.clone();
            final var staged = f.disk.next == null ? null : f.disk.next.clone(); final boolean enrolled = f.disk.enrolled;
            final var e = f.open(); assertNotEquals(I2pNamingStore.Status.NEVER_INITIALIZED, e.view().status);
            assertTrue(e.preview(I2pNamingSession.Action.INITIALIZE_EMPTY, null, "", "", "")); f.jobs.run();
            assertEquals(I2pNamingSession.Phase.INVALID, e.view().phase); assertNull(e.view().confirmation);
            assertEquals(0, f.disk.writes); assertEquals(enrolled, f.disk.enrolled);
            assertArrayEquals(original, f.disk.current); assertArrayEquals(staged, f.disk.next); e.close(); f.jobs.run();
        }
    }
    @Test public void interveningAcceptedMappingMakesEmptyFirstUseStaleWithoutRebase() throws Exception {
        final var f = new Fixture(); final var e = f.open(); final var exact = emptyPreview(f, e);
        // Fault-model external record change; this does not claim a concurrent Android writer is admitted.
        f.disk.enrolled = true;
        f.disk.current = I2pNamingCodec.encode(I2pNamingCodec.snapshot(1, Collections.singletonList(entry("a.i2p", 1, "accepted elsewhere"))));
        f.disk.inode++; final var original = f.disk.current.clone();
        assertTrue(e.accept(exact)); f.jobs.run(); assertEquals(I2pNamingSession.Phase.STALE, e.view().phase);
        assertArrayEquals(original, f.disk.current); assertEquals(0, f.disk.writes); assertFalse(e.accept(exact));
        assertNull(f.session.tryJoin(f.session.revision(), 1));
        final var fresh = f.open(); assertEquals("a.i2p", fresh.view().snapshot.entries.get(0).name);
        fresh.close(); f.jobs.run(); assertArrayEquals(original, f.disk.current);
    }
    @Test public void uncertainEmptyWriteNeedsFreshDurableReadAndNeverRecommits() throws Exception {
        final var f = new Fixture(); final var e = f.open(); final var exact = emptyPreview(f, e);
        f.disk.failSync = true; assertTrue(e.accept(exact)); f.jobs.run();
        assertEquals(I2pNamingSession.Phase.UNCERTAIN, e.view().phase); assertNull(e.view().snapshot);
        assertTrue(f.disk.enrolled); assertEquals(1, f.disk.writes); assertTrue(f.stored().entries.isEmpty());
        assertFalse(e.accept(exact)); assertNull(f.session.tryJoin(f.session.revision(), 1));
        // New session is a process-local state-loss model, not an OS process-death experiment.
        final var reopened = new I2pNamingSession(() -> new I2pNamingStore(f.disk), f.jobs);
        final var unavailable = reopened.tryOpen(); f.jobs.run();
        assertEquals(I2pNamingStore.Status.UNAVAILABLE, unavailable.view().status);
        unavailable.close(); f.jobs.run(); assertEquals(1, f.disk.writes);
        f.disk.failSync = false; final var read = reopened.tryOpen(); f.jobs.run();
        assertEquals(I2pNamingStore.Status.PRESENT, read.view().status);
        assertEquals(1, read.view().snapshot.generation); assertTrue(read.view().snapshot.entries.isEmpty());
        assertNull(read.view().confirmation); read.close(); f.jobs.run(); assertEquals(1, f.disk.writes);
    }
    @Test public void emptyAcceptedCloseFailureAndSubmissionRefusalKeepWriterBlocked() throws Exception {
        for (final boolean refusal : new boolean[]{false, true}) {
            final var f = new Fixture(); final var e = f.open(); final var exact = emptyPreview(f, e);
            if (refusal) f.jobs.refuse = true; else f.disk.failClose = true;
            assertTrue(e.accept(exact)); if (!refusal) f.jobs.run();
            assertEquals(I2pNamingSession.Phase.CLOSE_FAILED, e.view().phase);
            assertTrue(f.session.isWriterBlocked()); assertNull(f.session.tryOpen()); assertFalse(e.accept(exact));
            assertEquals(refusal ? 0 : 1, f.disk.writes); assertNull(f.session.tryJoin(f.session.revision(), 1));
        }
    }
    @Test public void clearAllCommitsEmptyAtNextGenerationAndRespectsRouteBarrier() throws Exception {
        final var f = new Fixture();
        // Refused on NEVER_INITIALIZED.
        final var uninit = f.open();
        assertTrue(uninit.preview(I2pNamingSession.Action.CLEAR_ALL, null, "", "", "")); f.jobs.run();
        assertEquals(I2pNamingSession.Phase.INVALID, uninit.view().phase);
        uninit.close(); f.jobs.run();
        // Seed generation 1 with one entry.
        f.disk.enrolled = true;
        f.disk.current = I2pNamingCodec.encode(I2pNamingCodec.snapshot(1, Collections.singletonList(entry("a.i2p", 1, "src"))));
        final var e1 = f.open();
        assertTrue(e1.preview(I2pNamingSession.Action.CLEAR_ALL, null, "", "", "")); f.jobs.run();
        assertEquals(I2pNamingSession.Phase.CONFIRMING, e1.view().phase);
        final var confirm = e1.view().confirmation;
        assertNotNull(confirm);
        assertEquals(2L, confirm.proposed.generation);
        assertTrue(confirm.proposed.entries.isEmpty());
        assertTrue(e1.accept(confirm)); f.jobs.run();
        assertEquals(I2pNamingSession.Phase.COMMITTED, e1.view().phase);
        assertEquals(2L, f.stored().generation);
        assertTrue(f.stored().entries.isEmpty());
        // Already empty PRESENT is refused.
        final var e2 = f.open();
        assertTrue(e2.preview(I2pNamingSession.Action.CLEAR_ALL, null, "", "", "")); f.jobs.run();
        assertEquals(I2pNamingSession.Phase.INVALID, e2.view().phase);
        assertFalse(f.session.isRetiring());
        final var busyAttempt = f.session.tryOpenOrRetiring();
        assertNull(busyAttempt.editor);
        assertFalse(busyAttempt.retiring);
        e2.close();
        assertTrue(f.session.isRetiring());
        final var retiringAttempt = f.session.tryOpenOrRetiring();
        assertNull(retiringAttempt.editor);
        assertTrue(retiringAttempt.retiring);
        f.jobs.run();
        assertFalse(f.session.isRetiring());
        final var openedAttempt = f.session.tryOpenOrRetiring();
        assertNotNull(openedAttempt.editor);
        assertFalse(openedAttempt.retiring);
        f.jobs.run();
        openedAttempt.editor.close();
        f.jobs.run();
        // Active RouteUse blocks CLEAR_ALL with ROUTE_BLOCKED.
        f.disk.current = I2pNamingCodec.encode(I2pNamingCodec.snapshot(3, Collections.singletonList(entry("b.i2p", 2, "src"))));
        f.disk.inode++;
        final var read = f.open(); read.close(); f.jobs.run();
        final var use = f.session.tryJoin(f.session.revision(), 3);
        assertNotNull(use);
        final var e3 = f.open();
        assertTrue(e3.preview(I2pNamingSession.Action.CLEAR_ALL, null, "", "", "")); f.jobs.run();
        assertTrue(e3.accept(e3.view().confirmation)); f.jobs.run();
        assertEquals(I2pNamingSession.Phase.ROUTE_BLOCKED, e3.view().phase);
        assertFalse(use.isCurrent());
        assertEquals(3L, f.stored().generation);
        use.releaseAfterRetirement();
    }

    @Test public void closeBeforeWorkerHandoffRetiresOnceAndPreservesAcceptedBytes() throws Exception {
        for (final boolean preview : new boolean[]{false, true}) closeAtWorkerCompletion(0, preview);
    }
    @Test public void closeAtWorkerHandoffCannotStrandReadOrPreviewOwnership() throws Exception {
        for (final boolean preview : new boolean[]{false, true}) closeAtWorkerCompletion(1, preview);
    }
    @Test public void closeAfterWorkerHandoffSchedulesExactlyOneRetirement() throws Exception {
        for (final boolean preview : new boolean[]{false, true}) closeAtWorkerCompletion(2, preview);
    }
    private static void closeAtWorkerCompletion(int ordering, boolean preview) throws Exception {
        final var atHandoff = new AtomicReference<Runnable>();
        final var f = new Fixture(() -> {
            final var action = atHandoff.getAndSet(null); if (action != null) action.run();
        });
        f.disk.enrolled = true;
        f.disk.current = I2pNamingCodec.encode(I2pNamingCodec.snapshot(1,
                Collections.singletonList(entry("a.i2p", 1, "previously accepted"))));
        final var original = f.disk.current.clone(); final var caller = Thread.currentThread();
        final var editor = f.session.tryOpen(); assertNotNull(editor);
        if (preview) {
            f.jobs.run();
            assertTrue(editor.preview(I2pNamingSession.Action.REPLACE, "a.i2p", "a.i2p", destination(2), "not accepted"));
        }
        final var paused = new CountDownLatch(1); final var resume = new CountDownLatch(1);
        final Runnable pause = () -> {
            assertFalse(Thread.holdsLock(f.session)); paused.countDown(); awaitBoundary(resume);
        };
        final var once = new AtomicBoolean();
        final Runnable observed = () -> {
            if (ordering == 0 && editor.view().phase == (preview
                    ? I2pNamingSession.Phase.CONFIRMING : I2pNamingSession.Phase.READY)
                    && once.compareAndSet(false, true)) pause.run();
        };
        final var watch = f.session.observe(observed);
        if (ordering == 1) atHandoff.set(pause);
        f.disk.beforeClose = () -> {
            assertNotSame(caller, Thread.currentThread()); assertFalse(Thread.holdsLock(f.session));
            assertTrue(editor.isWorking()); assertTrue(f.session.isBusy());
            assertNull(f.session.tryOpen()); assertNull(f.session.tryJoin(f.session.revision(), 1));
            assertArrayEquals(original, f.disk.current); assertEquals(0, f.disk.writes);
        };
        final var failure = new AtomicReference<Throwable>();
        final var worker = startJob(f, failure);
        try {
            if (ordering < 2) {
                awaitBoundary(paused);
                editor.close(); editor.close();
                assertTrue(editor.isWorking()); assertTrue(f.session.isBusy());
                assertNull(f.session.tryOpen()); assertEquals(0, f.disk.closes);
                // Before the handoff the current worker retires; afterwards a new job must own it.
                assertEquals(ordering == 0 ? 0 : 1, f.jobs.queue.size());
            }
        } finally { resume.countDown(); finishJob(worker, failure); }
        if (ordering == 2) { editor.close(); editor.close(); assertEquals(1, f.jobs.queue.size()); }
        if (ordering != 0) {
            assertTrue(f.session.isBusy()); assertTrue(editor.isWorking());
            assertNull(f.session.tryOpen()); assertEquals(0, f.disk.closes);
            finishJob(startJob(f, failure), failure);
        }
        watch.close(); java.lang.ref.Reference.reachabilityFence(observed);
        assertEquals(1, f.disk.closes); assertTrue(f.disk.closed);
        assertFalse(editor.isWorking()); assertFalse(f.session.isBusy()); assertFalse(f.session.isWriterBlocked());
        assertTrue(f.jobs.queue.isEmpty()); assertEquals(0, f.disk.writes); assertArrayEquals(original, f.disk.current);
        f.disk.beforeClose = null;
        final var fresh = f.open(); assertEquals(I2pNamingStore.Status.PRESENT, fresh.view().status);
        assertEquals(1, fresh.view().snapshot.generation); assertEquals("a.i2p", fresh.view().snapshot.entries.get(0).name);
        assertArrayEquals(original, f.disk.current); fresh.close(); f.jobs.run();
        assertEquals(2, f.disk.closes); assertArrayEquals(original, f.disk.current); assertEquals(0, f.disk.writes);
    }
    private static void awaitBoundary(CountDownLatch latch) {
        try { assertTrue("Worker completion boundary timed out", latch.await(5, TimeUnit.SECONDS)); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new AssertionError(interrupted); }
    }
    private static Thread startJob(Fixture f, AtomicReference<Throwable> failure) {
        final var thread = new Thread(() -> {
            try { f.jobs.run(); } catch (Throwable thrown) { failure.set(thrown); }
        }, "naming-completion-worker");
        thread.setDaemon(true); thread.start(); return thread;
    }
    private static void finishJob(Thread thread, AtomicReference<Throwable> failure) throws InterruptedException {
        thread.join(5000); assertFalse("Worker completion did not finish", thread.isAlive());
        if (failure.get() != null) throw new AssertionError("Naming worker failed", failure.get());
    }
    private static I2pNamingSession.Confirmation emptyPreview(Fixture f, I2pNamingSession.Editor e) {
        assertTrue(e.preview(I2pNamingSession.Action.INITIALIZE_EMPTY, null, "", "", "")); f.jobs.run();
        assertEquals(I2pNamingSession.Phase.CONFIRMING, e.view().phase); return e.view().confirmation;
    }
    @Test public void observedAcceptedCountIsDisplayOnlyAndUnknownUnlessTheOwnerHoldsAFreshAcceptedList() throws Exception {
        final var f = initialized(); final var session = f.session;
        // Cold process: nothing observed yet. Unknown is -1, never 0, and the question itself changes nothing.
        final long revision = session.revision();
        for (int i = 0; i < 3; i++) assertEquals(-1, session.observedAcceptedCount());
        assertEquals(revision, session.revision()); assertEquals(0, f.disk.writes); assertFalse(session.isBusy()); assertTrue(f.jobs.queue.isEmpty());
        // An Editor in flight (reading, ready) withholds the number; the accessor never takes or blocks the Editor.
        final var read = f.open(); assertEquals(-1, session.observedAcceptedCount()); assertNull(session.tryOpen());
        read.close(); f.jobs.run();
        assertEquals(1, session.observedAcceptedCount());
        assertEquals(revision, session.revision()); assertEquals(0, f.disk.writes);
        final var use = session.tryJoin(revision, 1); assertNotNull(use); use.releaseAfterRetirement(); // observation granted nothing and removed nothing
        // Accept: unknown at once (before the write), then the committed list, and never the cached old count.
        final var edit = f.open(); assertEquals(-1, session.observedAcceptedCount());
        final var add = f.preview(edit, I2pNamingSession.Action.ADD, null, "b.i2p", 2, "second");
        assertEquals(-1, session.observedAcceptedCount());
        assertTrue(edit.accept(add)); assertEquals(-1, session.observedAcceptedCount());
        f.jobs.run(); assertEquals(I2pNamingSession.Phase.COMMITTED, edit.view().phase);
        assertEquals(2, session.observedAcceptedCount()); assertEquals(2, f.stored().entries.size());
        // Deleting everything is an observed empty accepted list: a true zero, distinct from unknown.
        final var first = f.open(); final var dropA = f.preview(first, I2pNamingSession.Action.DELETE, "a.i2p", "a.i2p", 1, "");
        assertTrue(first.accept(dropA)); assertEquals(-1, session.observedAcceptedCount()); f.jobs.run(); assertEquals(1, session.observedAcceptedCount());
        final var second = f.open(); final var dropB = f.preview(second, I2pNamingSession.Action.DELETE, "b.i2p", "b.i2p", 2, "");
        assertTrue(second.accept(dropB)); f.jobs.run(); assertEquals(0, session.observedAcceptedCount()); assertTrue(f.stored().entries.isEmpty());
    }
    @Test public void observedAcceptedCountStaysUnknownAfterStaleUncertainCloseFailureAndNeverInitialized() throws Exception {
        // STALE: the accepted write did not happen and authority stays revoked until a fresh explicit read.
        final var stale = initialized(); final var a = stale.open();
        final var c = stale.preview(a, I2pNamingSession.Action.DELETE, "a.i2p", "a.i2p", 1, "");
        stale.disk.inode++; assertTrue(a.accept(c)); stale.jobs.run();
        assertEquals(I2pNamingSession.Phase.STALE, a.view().phase); assertEquals(-1, stale.session.observedAcceptedCount());
        final var fresh = stale.open(); fresh.close(); stale.jobs.run(); assertEquals(1, stale.session.observedAcceptedCount());
        // UNCERTAIN after a sync failure: no count until an explicit later read observes the disk.
        final var uncertain = initialized(); final var u = uncertain.open();
        final var replace = uncertain.preview(u, I2pNamingSession.Action.REPLACE, "a.i2p", "a.i2p", 2, "new");
        uncertain.disk.failSync = true; assertTrue(u.accept(replace)); uncertain.jobs.run();
        assertEquals(I2pNamingSession.Phase.UNCERTAIN, u.view().phase); assertEquals(-1, uncertain.session.observedAcceptedCount());
        uncertain.disk.failSync = false; final var again = uncertain.open(); again.close(); uncertain.jobs.run();
        assertEquals(1, uncertain.session.observedAcceptedCount());
        // Close failure blocks the writer: unknown, not the last count.
        final var failing = initialized(); final var seen = failing.open(); seen.close(); failing.jobs.run();
        assertEquals(1, failing.session.observedAcceptedCount());
        final var closing = failing.open(); failing.disk.failClose = true; closing.close(); failing.jobs.run();
        assertTrue(failing.session.isWriterBlocked()); assertEquals(-1, failing.session.observedAcceptedCount());
        // NEVER_INITIALIZED (nothing accepted) and a read failure are unknown, never "0 names".
        final var empty = new Fixture(); final var e = empty.open();
        assertEquals(I2pNamingStore.Status.NEVER_INITIALIZED, e.view().status); e.close(); empty.jobs.run();
        assertEquals(-1, empty.session.observedAcceptedCount()); assertNull(empty.disk.current); assertEquals(0, empty.disk.writes); assertFalse(empty.disk.enrolled);
        final var broken = initialized(); broken.disk.failRead = true; final var b = broken.session.tryOpen(); broken.jobs.run();
        assertEquals(-1, broken.session.observedAcceptedCount()); assertNotNull(b);
    }
    private static Fixture initialized() throws Exception {
        final var f = new Fixture(); f.disk.enrolled = true;
        f.disk.current = I2pNamingCodec.encode(I2pNamingCodec.snapshot(1, Collections.singletonList(entry("a.i2p", 1, "old")))); return f;
    }
    private static final class Fixture {
        final MemoryFiles disk = new MemoryFiles(); final Jobs jobs = new Jobs();
        final I2pNamingSession session;
        boolean freshRouter = true;
        Fixture() { this(null); }
        Fixture(Runnable afterJobHandoff) {
            session = new I2pNamingSession(new I2pNamingSession.Factory() {
                @Override public I2pNamingStore open() { disk.closed = false; return new I2pNamingStore(disk); }
                @Override public boolean firstUseAllowed() { return freshRouter; }
            }, jobs, afterJobHandoff);
        }
        I2pNamingSession.Editor open() { final var e = session.tryOpen(); assertNotNull(e); jobs.run(); return e; }
        I2pNamingSession.Confirmation preview(I2pNamingSession.Editor e, I2pNamingSession.Action action, String selected,
                String name, int identity, String provenance) throws Exception {
            assertTrue(e.preview(action, selected, name, destination(identity), provenance)); jobs.run();
            assertEquals(I2pNamingSession.Phase.CONFIRMING, e.view().phase); return e.view().confirmation;
        }
        I2pNamingCodec.Snapshot stored() throws Exception { return I2pNamingCodec.decode(disk.current); }
    }
    private static final class Jobs implements Executor {
        final ArrayDeque<Runnable> queue = new ArrayDeque<>(); boolean refuse;
        @Override public void execute(Runnable job) { if (refuse) throw new java.util.concurrent.RejectedExecutionException(); assertTrue(queue.isEmpty()); queue.add(job); }
        void run() { assertEquals(1, queue.size()); queue.remove().run(); }
    }
    private static final class MemoryFiles implements I2pNamingStore.Files {
        boolean enrolled, failRead, failSync, failClose, closed; byte[] current, next; long inode = 1; int writes, closes;
        Runnable beforeClose;
        @Override public I2pNamingStore.Disk read() throws IOException {
            if (failRead) throw new IOException("Controlled read failure"); return new I2pNamingStore.Disk(enrolled, next != null, false, current, current == null ? 0 : 1, inode);
        }
        @Override public void enroll() { enrolled = true; }
        @Override public void stage(byte[] bytes) throws IOException { if (next != null) throw new IOException("Occupied stage"); next = bytes.clone(); }
        @Override public void replace(I2pNamingStore.Disk expected) { current = next; next = null; inode++; writes++; }
        @Override public void syncDirectory() throws IOException { if (failSync) throw new IOException("Controlled directory failure"); }
        @Override public void close() throws IOException {
            if (beforeClose != null) beforeClose.run(); closes++;
            if (failClose) throw new IOException("Controlled close failure"); closed = true;
        }
    }
}
