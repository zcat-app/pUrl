package crypto.crab.app.purl.ui.cleaning;

import static org.junit.Assert.*;
import org.junit.Test;
import crypto.crab.app.purl.ui.cleaning.CleaningSession.Field;
import crypto.crab.app.purl.ui.cleaning.CleaningSession.Reason;

public class CleaningSessionTest {
    @Test public void unsupportedDraftNeverParsesQuestionMarksOrNestedTokens() {
        assertEquals(CleaningAddress.Problem.MISSING_HOST, CleaningAddress.problem("https://"));
        assertEquals(CleaningAddress.Problem.MISSING_HOST, CleaningAddress.problem("https://?x=1"));
        assertEquals(CleaningAddress.Problem.MISSING_SCHEME, CleaningAddress.problem("example.org/news?id=1"));
        final String[] inputs = {"Lunch? Meet at noon", "https://one.example/?a=1 https://two.example/",
                "ftp://files.example/?secret=1", "https://one.example,https://two.example/?x=1",
                "https://example.org/%zz?x=1"};
        final var problems = new CleaningAddress.Problem[]{CleaningAddress.Problem.TEXT, CleaningAddress.Problem.MULTIPLE,
                CleaningAddress.Problem.SCHEME, CleaningAddress.Problem.MALFORMED, CleaningAddress.Problem.MALFORMED};
        final var session = new CleaningSession("https://example.org/?x=1");
        for (int i = 0; i < inputs.length; i++) {
            final var raw = inputs[i];
            assertEquals(problems[i], CleaningAddress.problem(raw));
            session.edit(Field.SOURCE, raw);
            assertEquals(raw, session.state().output);
            assertTrue(session.state().occurrences.isEmpty());
            session.reset();
            assertEquals(raw, session.state().output);
            assertTrue(session.undo());
            assertEquals("https://example.org/", session.state().output);
        }
    }

    @Test public void paddingSurvivesEveryRebuildAndNestedDestinationsStayInOneValue() {
        final var left = " \u00a0\u0085";
        final var right = "\t\n ";
        final var base = "https://youtube.com/watch?v=abc";
        final var nested = "https://one.example/a,https://two.example/x";
        final var raw = left + base + "&next=" + nested + right;
        final var session = new CleaningSession(raw);
        assertEquals(CleaningAddress.Problem.NONE, CleaningAddress.problem(raw));
        assertEquals(left + base + right, session.state().output);
        assertEquals(nested, session.state().occurrences.get(1).value);
        session.toggle(1);
        assertEquals(raw, session.state().output);
        session.reset();
        assertEquals(left + base + right, session.state().output);
        assertTrue(session.undo());
        assertEquals(raw, session.state().output);
        final var fragment = new CleaningSession(left + "https://novinky.cz/p#x=1" + right);
        fragment.toggle(0);
        assertEquals(fragment.state().source, fragment.state().output);
    }

    @Test public void choosingAnotherLinkIsOneEditAndUndoRestoresTheWholeMessage() {
        final String link = "https://youtube.com/watch?v=abc&list=xyz&t=90&si=tracking";
        final String message = "Read " + link + " and https://example.org/";
        final var initial = CleaningSession.messageDraft(message, message, false, false);
        final var session = new CleaningSession(initial, message);
        session.selections(2, 5, 6, 9);
        session.chooseLink(link);
        assertEquals(1, session.historySize());
        assertEquals("https://youtube.com/watch?v=abc&list=xyz&t=90", session.state().output);
        session.toggle(0);
        session.toggle(1);
        session.toggle(2);
        final var manual = session.state();
        assertEquals("https://youtube.com/watch", manual.output);
        session.chooseLink(link);
        assertSame(manual, session.state());
        session.chooseLink("https://example.org/");
        assertTrue(session.undo());
        assertTrue(manual.sameContent(session.state()));
        for (int i = 0; i < 4; i++) assertTrue(session.undo());
        assertTrue(initial.sameContent(session.state()));
        assertEquals(2, session.state().sourceStart);
        assertEquals(9, session.state().outputEnd);
        session.reset();
        assertFalse(session.canUndo());
        assertEquals(message, session.state().output);
    }

    @Test public void pairedRuleExplainsEachSelectedKeyAndOnlyLaterDuplicates() {
        final var session = new CleaningSession("https://google.com/maps/search/?query=&api=1&query=X&query=Y");
        final var rows = session.state().occurrences;
        assertEquals(Reason.DEFAULT_DROP, rows.get(0).reason);
        assertEquals(Reason.RULE_KEEP, rows.get(1).reason);
        assertEquals("GOOGLE", rows.get(1).rule);
        assertEquals(Reason.RULE_KEEP, rows.get(2).reason);
        assertEquals("GOOGLE", rows.get(2).rule);
        assertEquals(Reason.RULE_LATER, rows.get(3).reason);
        session.toggle(1);
        assertEquals("https://google.com/maps/search/?query=X", session.state().output);
        assertTrue(session.undo());
        assertEquals("https://google.com/maps/search/?api=1&query=X", session.state().output);
    }

    @Test public void actualFirstRuleAndExplicitReturnToDefaultRemainDistinct() {
        final var session = new CleaningSession("https://youtube.com/watch?v=one&v=one&utm=x");
        assertEquals(Reason.RULE_KEEP, session.state().occurrences.get(0).reason);
        assertEquals("YOUTUBE", session.state().occurrences.get(0).rule);
        assertEquals(Reason.RULE_LATER, session.state().occurrences.get(1).reason);
        assertEquals(Reason.DEFAULT_DROP, session.state().occurrences.get(2).reason);
        session.toggle(0); session.toggle(0);
        assertEquals(Reason.MANUAL_KEEP, session.state().occurrences.get(0).reason);
        assertTrue(session.undo());
        assertEquals(Reason.MANUAL_DROP, session.state().occurrences.get(0).reason);
        assertTrue(session.undo());
        assertEquals(Reason.RULE_KEEP, session.state().occurrences.get(0).reason);
    }

    @Test public void undoRestoresOrderedRawFlagEmptyAndFragmentOccurrences() {
        final var source = "https://www.novinky.cz/p?a=%2f&flag&empty=&a=%2f#a=%2B&x=";
        final var session = new CleaningSession(source);
        for (int i = 0; i < 6; i++) session.toggle(i);
        final var all = session.state();
        assertEquals(source, all.output);
        assertNull(all.occurrences.get(1).value);
        assertEquals("", all.occurrences.get(2).value);
        assertFalse(all.occurrences.get(3).inFragment);
        assertTrue(all.occurrences.get(4).inFragment);
        session.toggle(3);
        assertEquals("https://www.novinky.cz/p?a=%2f&flag&empty=#a=%2B&x=", session.state().output);
        assertTrue(session.undo());
        assertTrue(all.sameContent(session.state()));
        assertEquals(source, session.state().source);
        assertEquals(source, session.state().output);
    }

    @Test public void outputGroupRestoresExactDraftWarningAndSelectionAcrossControl() {
        final var session = new CleaningSession("https://example.org/?x=1");
        session.selections(2, 5, 1, 3);
        final var original = session.state();
        session.edit(Field.OUTPUT, "raw://draft%2f");
        session.edit(Field.OUTPUT, "raw://draft%2f?flag&empty=");
        assertEquals(1, session.historySize()); assertTrue(session.state().directOutput);
        session.selections(2, 5, 6, 9);
        final var draft = session.state();
        session.toggle(0);
        assertFalse(session.state().directOutput);
        assertEquals(2, session.historySize());
        assertTrue(session.undo()); assertTrue(draft.sameContent(session.state()));
        assertEquals(6, session.state().outputStart); assertEquals(9, session.state().outputEnd);
        assertTrue(session.undo()); assertTrue(original.sameContent(session.state()));
        assertEquals(1, session.state().outputStart); assertEquals(3, session.state().outputEnd);
        assertFalse(session.canUndo());
    }

    @Test public void activeSourceTypingAndPasteUndoAsOneStepWithoutTimer() {
        final var session = new CleaningSession("");
        session.edit(Field.SOURCE, "h"); session.edit(Field.SOURCE, "https://example.org/?a=1");
        session.edit(Field.SOURCE, "https://example.org/?a=pasted");
        assertEquals(1, session.historySize());
        assertTrue(session.undo()); assertEquals("", session.state().source);
        assertEquals("", session.state().output); assertFalse(session.canUndo());
    }

    @Test public void fieldAndControlBoundariesDoNotMergeAndNoOpsDoNotRecord() {
        final var session = new CleaningSession("");
        session.reset(); session.edit(Field.SOURCE, ""); assertFalse(session.canUndo());
        session.edit(Field.SOURCE, "https://example.org/?x=1");
        session.closeField(); // focus loss / configuration boundary
        session.edit(Field.SOURCE, "https://example.org/?x=2");
        assertEquals(2, session.historySize());
        session.reset(); // closes group but automatic defaults already agree: no extra step
        assertEquals(2, session.historySize());
        session.toggle(0); assertEquals(3, session.historySize());
        session.reset(); assertEquals(4, session.historySize());
        session.reset(); assertEquals(4, session.historySize());
        assertTrue(session.undo()); assertEquals(Reason.MANUAL_KEEP, session.state().occurrences.get(0).reason);
        assertTrue(session.undo()); assertEquals("https://example.org/", session.state().output);
        assertTrue(session.undo()); assertEquals("https://example.org/?x=1", session.state().source);
        assertTrue(session.undo()); assertEquals("", session.state().source);
    }

    @Test public void netNoOpSourceGroupIsRemovedButDefaultProvenanceChangeIsReal() {
        final var session = new CleaningSession("https://example.org/?x=1");
        session.edit(Field.SOURCE, "different"); session.edit(Field.SOURCE, "https://example.org/?x=1");
        assertFalse(session.canUndo());
        session.toggle(0); session.toggle(0); // same output, explicit manual-drop provenance
        final var before = session.state();
        session.edit(Field.SOURCE, "different"); session.edit(Field.SOURCE, before.source);
        assertEquals(Reason.DEFAULT_DROP, session.state().occurrences.get(0).reason);
        assertTrue(session.undo()); assertTrue(before.sameContent(session.state()));
    }

    @Test public void oldestCompleteStepEvictionIncludesActivePredecessor() {
        final var session = new CleaningSession("0");
        for (int i = 1; i <= 25; i++) { session.closeField(); session.edit(Field.SOURCE, Integer.toString(i)); }
        assertEquals(20, session.historySize()); assertTrue(session.historyPayload() <= CleaningSession.MAX_PAYLOAD);
        for (int i = 24; i >= 5; i--) { assertTrue(session.undo()); assertEquals(Integer.toString(i), session.state().source); }
        assertFalse(session.undo());
    }

    @Test public void exactPayloadCapAcceptedAndOneCodeUnitOverEvictsWholeSnapshot() {
        final var first = CleaningSession.draft("", "a".repeat(65517), null, null, true, true, 0, 0, 0, 0);
        assertEquals(131072, first.payload());
        final var session = new CleaningSession(first);
        session.edit(Field.OUTPUT, "b".repeat(65517)); session.closeField();
        assertEquals(131072, session.state().payload());
        session.edit(Field.OUTPUT, "last");
        assertEquals(CleaningSession.MAX_PAYLOAD, session.historyPayload()); assertEquals(2, session.historySize());
        assertTrue(session.undo()); assertTrue(session.undo()); assertTrue(first.sameContent(session.state()));
        final var over = new CleaningSession(first);
        over.edit(Field.OUTPUT, "b".repeat(65518)); over.closeField(); over.edit(Field.OUTPUT, "last");
        assertEquals(1, over.historySize()); assertEquals(131074, over.historyPayload());
        assertTrue(over.undo()); assertEquals(65518, over.state().output.length()); assertFalse(over.undo());
    }

    @Test public void dismissalCreatesNoStepAndUndoRestoresItAfterEditResetOrToggle() {
        final var session = new CleaningSession("https://example.org/?drop=1");
        session.dismissOutputWarning();
        assertFalse(session.state().outputWarningDismissed);
        assertFalse(session.canUndo());

        session.edit(Field.OUTPUT, "https://example.org/first");
        final int stepsBeforeDismiss = session.historySize();
        session.dismissOutputWarning();
        session.dismissOutputWarning();
        session.selections(2, 4, 3, 5);
        final var dismissed = session.state();
        assertTrue(dismissed.directOutput);
        assertTrue(dismissed.outputWarningDismissed);
        assertEquals(stepsBeforeDismiss, session.historySize());

        session.edit(Field.OUTPUT, dismissed.output);
        assertTrue(session.state().outputWarningDismissed);
        session.edit(Field.OUTPUT, "https://example.org/second");
        assertFalse(session.state().outputWarningDismissed);
        assertTrue(session.undo());
        assertSame(dismissed, session.state());

        session.reset();
        assertFalse(session.state().directOutput);
        assertFalse(session.state().outputWarningDismissed);
        assertTrue(session.undo());
        assertSame(dismissed, session.state());

        session.toggle(0);
        assertFalse(session.state().directOutput);
        assertFalse(session.state().outputWarningDismissed);
        assertTrue(session.undo());
        assertSame(dismissed, session.state());
    }

    @Test public void undoKeepsAnUndismissedWarningVisibleAndOnlyAnExactStateIsANetNoOp() {
        final var session = new CleaningSession("https://example.org/");
        session.edit(Field.OUTPUT, "https://example.org/first");
        session.closeField();
        final var first = session.state();
        session.edit(Field.OUTPUT, "https://example.org/second");
        session.edit(Field.OUTPUT, first.output);
        assertEquals(1, session.historySize());
        assertTrue(first.sameContent(session.state()));

        session.edit(Field.OUTPUT, "https://example.org/second");
        assertTrue(session.undo());
        assertTrue(session.state().directOutput);
        assertFalse(session.state().outputWarningDismissed);

        session.dismissOutputWarning();
        session.edit(Field.OUTPUT, "https://example.org/second");
        session.edit(Field.OUTPUT, first.output);
        assertFalse(session.state().outputWarningDismissed);
        assertEquals(2, session.historySize());
        assertTrue(session.undo());
        assertTrue(session.state().outputWarningDismissed);
    }

    @Test public void oversizedPredecessorClearsContinuityWithoutTruncatingCurrentOrRestoredInput() {
        final var session = new CleaningSession("small");
        final var huge = "x".repeat(50000);
        session.edit(Field.SOURCE, huge); session.closeField();
        assertTrue(session.canUndo()); assertEquals(huge, session.state().source);
        session.edit(Field.SOURCE, "new");
        assertFalse(session.canUndo()); assertEquals(0, session.historyPayload());
        assertTrue(session.takeInterruption()); assertFalse(session.takeInterruption());
        session.edit(Field.SOURCE, "newer"); assertFalse(session.canUndo()); // interrupted same field group
        session.closeField(); session.edit(Field.SOURCE, "recordable");
        assertTrue(session.undo()); assertEquals("newer", session.state().source);
        final var permanentHuge = "x".repeat(70000);
        final var restore = new CleaningSession("small"); restore.edit(Field.SOURCE, permanentHuge);
        restore.closeField(); restore.edit(Field.OUTPUT, "short");
        assertTrue(restore.takeInterruption()); assertEquals(permanentHuge, restore.state().source);
        assertTrue("Source plus raw base alone exceed the predecessor payload limit",
                restore.state().payload() > CleaningSession.MAX_PAYLOAD);
        restore.closeField(); restore.edit(Field.OUTPUT, "later");
        assertFalse(restore.canUndo()); // source/raw base still make predecessor oversized
    }

    @Test public void draftOnlyRestorationPreservesManualProvenanceAndHasNoHistory() {
        final var session = new CleaningSession("https://youtube.com/watch?v=one&v=one");
        session.toggle(0); session.toggle(0); session.toggle(1);
        session.edit(Field.OUTPUT, "exact://manual?flag&empty=#opaque");
        session.dismissOutputWarning();
        final var state = session.state();
        final var restored = new CleaningSession(CleaningSession.draft(state.source, state.output,
                new boolean[]{true, true}, new boolean[]{true, true}, true, true, 1, 2, 3, 4));
        assertTrue(restored.state().sameContent(state)); assertFalse(restored.canUndo());
        assertEquals(Reason.MANUAL_KEEP, restored.state().occurrences.get(0).reason);
        assertEquals(Reason.MANUAL_KEEP, restored.state().occurrences.get(1).reason);
        assertTrue(restored.state().directOutput); assertEquals(3, restored.state().outputStart);
        assertTrue(restored.state().outputWarningDismissed);
        session.clear(); assertFalse(session.canUndo());
        assertEquals(state.output, session.state().output);
    }
}
