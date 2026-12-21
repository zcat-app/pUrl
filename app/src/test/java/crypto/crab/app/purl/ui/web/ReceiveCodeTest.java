package crypto.crab.app.purl.ui.web;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static crypto.crab.app.purl.ui.web.ReceiveCode.Status.*;
import static org.junit.Assert.assertEquals;

public class ReceiveCodeTest {
    @Test public void onlyWholeCodeInsertionTriggersEarlyFeedback() {
        String invalid = "7" + WORDS + "x";
        assertEquals(WORD, ReceiveCode.check(invalid));
        assertEquals(true, ReceiveCode.completeInsertion(invalid, invalid.length()));
        assertEquals(false, ReceiveCode.completeInsertion(invalid, 1));
        assertEquals(false, ReceiveCode.completeInsertion(invalid, 7));
        assertEquals(false, ReceiveCode.completeInsertion("7-one-two", 9));
    }

    private static final String WORDS = "-adroitness-aardvark-adviser-absurd-aftermath-accrue";

    @Test public void acceptsOnlyCanonicalPositiveUint32() {
        assertEquals(VALID, ReceiveCode.check("1" + WORDS));
        assertEquals(VALID, ReceiveCode.check("4294967295" + WORDS));
        for (String prefix : new String[]{"", "0", "01", " 1", "1 ", "+1", "-1", "１", "4294967296", "10000000000"})
            assertEquals(PREFIX, ReceiveCode.check(prefix + WORDS));
    }

    @Test public void distinguishesMissingAndMalformedWordsWithoutCorrectingInput() {
        assertEquals(EMPTY, ReceiveCode.check(""));
        assertEquals(EMPTY, ReceiveCode.check("   "));
        assertEquals(WORD_COUNT, ReceiveCode.check("1-adroitness-aardvark"));
        assertEquals(WORD_COUNT, ReceiveCode.check("1" + WORDS + "-"));
        assertEquals(WORD, ReceiveCode.check("1" + WORDS.replace("adviser", "")));
        assertEquals(WORD, ReceiveCode.check("1" + WORDS.replace("adviser", "Adviser")));
        assertEquals(WORD, ReceiveCode.check("1" + WORDS.replace("adviser", "notaword")));
        assertEquals(WORD, ReceiveCode.check("1" + WORDS + " "));
    }

    @Test public void countsOnlyEnteredWordsWithoutAcceptingEmptySlots() {
        assertEquals(6, ReceiveCode.wordsMissing("27"));
        assertEquals(4, ReceiveCode.wordsMissing("27-adroitness-aardvark"));
        assertEquals(4, ReceiveCode.wordsMissing("27-adroitness--aardvark-"));
        assertEquals(1, ReceiveCode.wordsMissing("1" + WORDS.replace("adviser", "")));
        assertEquals(0, ReceiveCode.wordsMissing("1" + WORDS + "-"));
        assertEquals(-2, ReceiveCode.wordsMissing("1" + WORDS + "-adviser-absurd"));
        assertEquals(WORD_COUNT, ReceiveCode.check("1" + WORDS + "-adviser-absurd"));
        assertEquals(WORD, ReceiveCode.check("1" + WORDS + "\n"));
    }

    @Test public void countsUtf8BytesBeforeParsing() {
        // No real six-word code is this long. At 255 bytes syntax must still be checked.
        assertEquals(PREFIX, ReceiveCode.check("1".repeat(255)));
        assertEquals(TOO_LONG, ReceiveCode.check("1".repeat(256)));
        assertEquals(PREFIX, ReceiveCode.check("é".repeat(127) + "1"));
        assertEquals(TOO_LONG, ReceiveCode.check("é".repeat(128)));
    }

    @Test public void everyPinnedPairUsesOddFirstAndEvenSecond() throws IOException {
        final Path root = Files.isDirectory(Path.of("liveDeliveryNative")) ? Path.of(".") : Path.of("..");
        final String source = Files.readString(root.resolve("liveDeliveryNative/src/main/go/core/wordlist/wordlist.go"));
        final var pairs = Pattern.compile("\\{\"([a-z]+)\", \"([a-z]+)\"\\}").matcher(source);
        int count = 0;
        while (pairs.find()) {
            final String even = pairs.group(1), odd = pairs.group(2);
            assertEquals(VALID, ReceiveCode.check("7" + ("-" + odd + "-" + even).repeat(3)));
            assertEquals(WORD, ReceiveCode.check("7" + ("-" + even + "-" + odd).repeat(3)));
            count++;
        }
        assertEquals(256, count);
    }
}
