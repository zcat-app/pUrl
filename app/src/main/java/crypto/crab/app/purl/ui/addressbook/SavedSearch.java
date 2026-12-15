package crypto.crab.app.purl.ui.addressbook;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import crypto.crab.app.purl.model.UrlRecord;

/** Activity-local detached rows for one topic selection, ordering and book revision. */
final class SavedSearch {
    private final List<UrlRecord> ordered;

    SavedSearch(final List<UrlRecord> records, final int mode, final Locale locale) {
        ordered = new ArrayList<>(records);
        Comparator<UrlRecord> order;
        if (mode == 1 || mode == 2) {
            final var alphabet = Collator.getInstance(locale);
            order = Comparator.comparing(r -> r.name == null ? "" : r.name, alphabet);
            if (mode == 2) order = order.reversed();
        } else if (mode == 3 || mode == 4) {
            order = Comparator.comparingLong(r -> r.timestamp);
            if (mode == 3) order = order.reversed();
        } else {
            order = Comparator.comparing(SavedSearch::topicKey, String.CASE_INSENSITIVE_ORDER);
        }
        ordered.sort(order.thenComparing(r -> r.url == null ? "" : r.url));
    }

    static String topicKey(final UrlRecord record) {
        return record.topic == null || record.topic.isBlank() ? "" : record.topic.trim();
    }

    // Delete mutates the adapter list. Never give it the reusable backing list.
    List<UrlRecord> results(final String query) {
        if (query.isEmpty()) return new ArrayList<>(ordered);
        final var visible = new ArrayList<UrlRecord>();
        for (final var record : ordered) {
            if (contains(record.name, query) || contains(record.url, query)
                    || contains(record.description, query) || contains(record.topic, query)) {
                visible.add(record);
            }
        }
        return visible;
    }

    private static boolean contains(final String value, final String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
    }
}
