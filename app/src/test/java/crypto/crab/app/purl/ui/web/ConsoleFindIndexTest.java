package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import java.util.Collections;

public final class ConsoleFindIndexTest {
    @Test public void whitespaceAcrossLinesRetainsOriginalHighlight() throws Exception {
        final String message = "Request before sending\n   Waiting for Step";
        final var rows = List.of(new WebConsoleItem("09:00", message, WebConsoleItem.Phase.BEFORE_SEND));
        final var result = search(rows, "SENDING waiting", WebConsoleItem.Phase.BEFORE_SEND);
        assertEquals(1, result.hits().size());
        final var match = result.hits().getFirst();
        assertEquals("sending\n   Waiting", message.substring(match.start(), match.end()));
    }

    @Test public void phaseOnlyFindKeepsOriginalRowPositions() throws Exception {
        final var rows = List.of(new WebConsoleItem("09:00", "Ready"),
                new WebConsoleItem("09:01", "GET /field-notes", WebConsoleItem.Phase.BEFORE_SEND),
                new WebConsoleItem("09:02", "200", WebConsoleItem.Phase.RESPONSE));
        assertEquals(2, search(rows, "", WebConsoleItem.Phase.RESPONSE).hits().getFirst().row());
        assertTrue(search(rows, "GET", WebConsoleItem.Phase.RESPONSE).hits().isEmpty());
    }

    @Test public void literalSearchCountsEachOccurrenceWithinItsRow() throws Exception {
        final var rows = List.of(new WebConsoleItem("09:00", "[x] [X]"), new WebConsoleItem("09:01", "x"));
        final var matches = search(rows, "[x]", null);
        assertEquals(2, matches.hits().size());
        assertEquals(0, matches.hits().getLast().row());
        assertEquals(4, matches.hits().getLast().start());
    }

    @Test public void phaseOnlyFindBoundsRecentRowsAndKeepsAbsolutePositions() throws Exception {
        final var item = new WebConsoleItem("09:00", "ready", WebConsoleItem.Phase.RESPONSE);
        for (int extra : new int[] {-1, 0, 1}) {
            final var rows = Collections.nCopies(ConsoleFindIndex.MAX_ROWS + extra, item);
            final var result = search(rows, "", WebConsoleItem.Phase.RESPONSE);
            assertEquals(extra > 0, result.partial());
            assertEquals(Math.max(0, extra), result.hits().getFirst().row());
            assertEquals(rows.size() - 1, result.hits().getLast().row());
            assertEquals(Math.min(rows.size(), ConsoleFindIndex.MAX_ROWS), result.hits().size());
        }
    }

    @Test public void selectionFollowsTheExactRangeUntilItsRowLeavesTheWindow() throws Exception {
        final var hit = new WebConsoleItem("09:00", "hit hit");
        final var other = new WebConsoleItem("09:00", "other");
        final var rows = new java.util.ArrayList<>(Collections.nCopies(ConsoleFindIndex.MAX_ROWS, other));
        rows.set(0, hit);
        rows.set(1, hit);
        final var before = search(rows, "hit", null);
        final var selected = before.hits().getLast();
        assertEquals(3, before.positionOf(selected));
        rows.add(other);
        assertEquals(1, search(rows, "hit", null).positionOf(selected));
        rows.add(other);
        assertEquals(-1, search(rows, "hit", null).positionOf(selected));
    }

    @Test public void textBudgetsKeepRecentRowsAndRetainFullSource() throws Exception {
        final int max = ConsoleFindIndex.MAX_ROW_UNITS;
        final int batch = ConsoleFindIndex.MAX_TEXT_UNITS / max;
        for (int extra : new int[] {-1, 0, 1}) {
            final var row = new WebConsoleItem("09:00", "x".repeat(max + extra - 1) + "z");
            final var single = search(List.of(row), "z", null);
            assertEquals(extra > 0, single.partial());
            assertEquals(extra > 0 ? 0 : 1, single.hits().size());
            assertEquals(max + extra, row.message.length());
        }
        final var longRow = new WebConsoleItem("09:00", "z" + "x".repeat(max - 1));
        for (int extra : new int[] {-1, 0, 1}) {
            final var rows = Collections.nCopies(batch + extra, longRow);
            final var result = search(rows, "z", null);
            assertEquals(extra > 0, result.partial());
            assertEquals(Math.max(0, extra), result.hits().getFirst().row());
            assertEquals(Math.min(batch, rows.size()), result.hits().size());
        }
    }

    @Test public void repeatedMatchesBoundHighlightingPerRowAndInTotal() throws Exception {
        final int limit = ConsoleFindIndex.MAX_HITS_PER_ROW;
        for (int extra : new int[] {-1, 0, 1}) {
            final var row = new WebConsoleItem("09:00", "a".repeat(limit + extra));
            final var result = search(List.of(row), "a", null);
            assertEquals(extra > 0, result.partial());
            assertEquals(Math.min(limit, row.message.length()), result.hits().size());
        }
        final int total = ConsoleFindIndex.MAX_HITS;
        final var full = new WebConsoleItem("09:00", "a".repeat(limit));
        for (int extra : new int[] {-1, 0, 1}) {
            final var rows = new java.util.ArrayList<>(Collections.nCopies(total / limit, full));
            rows.add(new WebConsoleItem("09:01", "a".repeat(total % limit + extra)));
            final var result = search(rows, "a", null);
            assertEquals(extra > 0, result.partial());
            assertEquals(Math.min(total, total + extra), result.hits().size());
        }
    }

    @Test public void queryLimitAndCancellationPrecedeWork() throws Exception {
        final String query = "a".repeat(ConsoleFindIndex.MAX_QUERY_UNITS);
        final var rows = List.of(new WebConsoleItem("09:00", query));
        assertFalse(search(rows, query, null).partial());
        assertEquals(1, search(rows, query, null).hits().size());
        assertThrows(IllegalArgumentException.class, () -> search(rows, query + "a", null));
        Thread.currentThread().interrupt();
        try {
            assertThrows(InterruptedException.class, () -> search(rows, query, null));
        } finally {
            Thread.interrupted();
        }
    }

    private static ConsoleFindIndex.Result search(List<WebConsoleItem> rows, String query,
                                                   WebConsoleItem.Phase phase) throws InterruptedException {
        return ConsoleFindIndex.search(ConsoleFindIndex.snapshot(rows, !query.isBlank()), query, phase);
    }
}
