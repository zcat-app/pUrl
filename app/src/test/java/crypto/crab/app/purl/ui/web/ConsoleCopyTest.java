package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** The pure text contract of SPEC B-5a: row format, order, bound, and no mutation of the console list. */
public final class ConsoleCopyTest {
    private static WebConsoleItem row(String timestamp, String message) { return new WebConsoleItem(timestamp, message); }

    @Test public void emptyLogIsEmptyNotAnEmptyString() {
        assertEquals(ConsoleCopy.Kind.EMPTY, ConsoleCopy.build(List.of()).kind());
    }

    @Test public void rowsAreTimestampSpaceMessageInListOrderJoinedByOneNewlineWithoutTrailingNewline() {
        final var built = ConsoleCopy.build(List.of(row("19.10.26 14:02:10", "first"), row("19.10.26 14:02:11", "second"), row("19.10.26 14:02:12", "third")));
        assertEquals(ConsoleCopy.Kind.TEXT, built.kind());
        assertEquals("19.10.26 14:02:10 first\n19.10.26 14:02:11 second\n19.10.26 14:02:12 third", built.text());
        assertFalse(built.text().endsWith("\n"));
    }

    @Test public void aSingleRowHasNoSeparator() {
        assertEquals("19.10.26 14:02:10 only", ConsoleCopy.build(List.of(row("19.10.26 14:02:10", "only"))).text());
    }

    @Test public void messageLineBreaksAndSpecialCharactersAreKeptVerbatim() {
        final String message = "line one\nline two\r\n\ttabbed \\ \"quoted\" <b>& more</b>";
        assertEquals("t " + message, ConsoleCopy.build(List.of(row("t", message))).text());
    }

    @Test public void boundIsExactlySixtyFiveThousandFiveHundredThirtySixUnitsSeparatorsIncluded() {
        assertEquals(65_536, ConsoleCopy.MAX_UNITS);
        // one row: "t" + " " + message = 2 + message.length()
        final String fits = "x".repeat(65_536 - 2);
        final var accepted = ConsoleCopy.build(List.of(row("t", fits)));
        assertEquals(ConsoleCopy.Kind.TEXT, accepted.kind());
        assertEquals(65_536, accepted.text().length());
        assertEquals(ConsoleCopy.Kind.TOO_LONG, ConsoleCopy.build(List.of(row("t", fits + "x"))).kind());
    }

    @Test public void separatorsCountTowardTheBound() {
        // two rows: (1+1+a) + 1 newline + (1+1+b) = a + b + 5
        final String half = "y".repeat((65_536 - 5) / 2);
        final String rest = "y".repeat(65_536 - 5 - half.length());
        final var accepted = ConsoleCopy.build(List.of(row("t", half), row("t", rest)));
        assertEquals(ConsoleCopy.Kind.TEXT, accepted.kind());
        assertEquals(65_536, accepted.text().length());
        assertEquals(ConsoleCopy.Kind.TOO_LONG, ConsoleCopy.build(List.of(row("t", half), row("t", rest + "y"))).kind());
    }

    @Test public void surrogatePairsCountAsTwoUnitsEach() {
        final String pair = "😀"; // one code point, two UTF-16 units
        assertEquals(2, pair.length());
        final int pairs = (65_536 - 2) / 2;
        assertEquals(ConsoleCopy.Kind.TEXT, ConsoleCopy.build(List.of(row("t", pair.repeat(pairs)))).kind());
        assertEquals(ConsoleCopy.Kind.TOO_LONG, ConsoleCopy.build(List.of(row("t", pair.repeat(pairs + 1)))).kind());
    }

    @Test public void anOversizedLogIsRefusedWholeNeverTruncatedAndNeverMutated() {
        final List<WebConsoleItem> rows = new ArrayList<>();
        for (int i = 0; i < 400; i++) rows.add(row("19.10.26 14:02:10", "m".repeat(200) + i));
        final List<WebConsoleItem> before = List.copyOf(rows);
        final var built = ConsoleCopy.build(rows);
        assertEquals(ConsoleCopy.Kind.TOO_LONG, built.kind());
        assertEquals("", built.text());
        assertEquals(before, rows);
        for (int i = 0; i < rows.size(); i++) assertSame(before.get(i), rows.get(i));
    }

    @Test public void measuringStopsAtTheBoundInsteadOfScanningAHugeList() {
        final List<WebConsoleItem> rows = new ArrayList<>();
        rows.add(row("t", "z".repeat(65_536)));
        rows.add(null); // would throw if the scan continued past the row that already exceeds the bound
        assertEquals(ConsoleCopy.Kind.TOO_LONG, ConsoleCopy.build(rows).kind());
    }

    @Test public void theSensitiveHintExistsFromApi33Only() {
        assertFalse(ConsoleCopy.sensitiveHintSupported(30));
        assertFalse(ConsoleCopy.sensitiveHintSupported(32));
        assertTrue(ConsoleCopy.sensitiveHintSupported(33));
        assertTrue(ConsoleCopy.sensitiveHintSupported(36));
    }
}
