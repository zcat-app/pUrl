package crypto.crab.app.purl.ui.addressbook;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.Test;

import crypto.crab.app.purl.model.UrlRecord;

public final class SavedSearchTest {
    private static UrlRecord row(String url, String name, String topic, String note, long timestamp) {
        final var value = new UrlRecord();
        value.url = url;
        value.name = name;
        value.topic = topic;
        value.description = note;
        value.timestamp = timestamp;
        return value;
    }

    private final UrlRecord a = row("https://a.invalid/", "Zorro", " Tea ", "PŘÍLIŠ", 10);
    private final UrlRecord b = row("https://b.invalid/", "Alpha", "tea", null, 20);
    private final UrlRecord c = row("https://c.invalid/", "Alpha", null, "Note", 20);
    private final UrlRecord d = row("https://d.invalid/", null, "  ", null, Long.MIN_VALUE);
    private final List<UrlRecord> input = List.of(d, c, b, a);

    @Test public void stableUrlTieBreakInAllFiveOrders() {
        assertEquals(List.of(c,d,a,b), new SavedSearch(input,0,Locale.ENGLISH).results(""));
        assertEquals(List.of(d,b,c,a), new SavedSearch(input,1,Locale.ENGLISH).results(""));
        assertEquals(List.of(a,b,c,d), new SavedSearch(input,2,Locale.ENGLISH).results(""));
        assertEquals(List.of(b,c,a,d), new SavedSearch(input,3,Locale.ENGLISH).results(""));
        assertEquals(List.of(d,a,b,c), new SavedSearch(input,4,Locale.ENGLISH).results(""));
    }

    @Test public void localizedNameCollationAndRootSubstringMatchingAreIndependent() {
        final var ch = row("https://ch.invalid/", "Chata", null, null, 1);
        final var h = row("https://h.invalid/", "Hrad", null, null, 2);
        final var search = new SavedSearch(List.of(ch,h), 1, Locale.forLanguageTag("cs"));
        assertEquals(List.of(h,ch), search.results(""));
        assertEquals(List.of(h,ch), search.results("h"));
        assertEquals(List.of(ch,h), new SavedSearch(List.of(ch,h),1,Locale.ENGLISH).results("h"));
    }

    @Test public void narrowingBroadeningClearingAndMutatingVisibleResultsLeaveSourceIntact() {
        final var source = new ArrayList<>(input);
        final var search = new SavedSearch(source,0,Locale.ENGLISH);
        source.clear();
        assertEquals(List.of(a,b), search.results("tea"));
        assertEquals(List.of(a), search.results(" tea "));
        assertEquals(List.of(a), search.results("příliš"));
        assertEquals(List.of(c,b), search.results("lph"));
        assertEquals(List.of(d), search.results("d.invalid"));
        assertTrue(search.results("absent").isEmpty());
        search.results("tea").clear();
        search.results("").clear();
        assertEquals(List.of(c,d,a,b), search.results(""));
        assertSame(a, search.results("zorro").get(0));
    }
}
