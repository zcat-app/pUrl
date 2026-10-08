package crypto.crab.app.purl.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import io.realm.Realm;

/** Opens each operation independently and returns only detached records. */
public final class UrlRecordDao {
    public static void updateOrCreate(final UrlRecord urlRecord) {
        withRealm(realm -> {
            realm.executeTransaction(database -> database.copyToRealmOrUpdate(urlRecord));
            return null;
        });
    }

    public enum SaveResult { SAVED, CONFLICT, MISSING_ORIGINAL }

    public static SaveResult create(final UrlRecord draft) {
        return save(null, draft);
    }

    public static SaveResult edit(final String originalUrl, final UrlRecord draft) {
        if (originalUrl == null) throw new IllegalArgumentException("Original bookmark is required");
        return save(originalUrl, draft);
    }

    private static SaveResult save(final String originalUrl, final UrlRecord draft) {
        return withRealm(realm -> {
            final var result = new SaveResult[1];
            realm.executeTransaction(database -> result[0] = saveInTransaction(database, originalUrl, draft));
            return result[0];
        });
    }

    // Caller owns the transaction. Kept separate to exercise real rollback before commit.
    static SaveResult saveInTransaction(final Realm database, final String originalUrl,
                                        final UrlRecord draft) {
        final var source = originalUrl == null ? null : database.where(UrlRecord.class)
                .equalTo("url", originalUrl).findFirst();
        if (originalUrl != null && source == null) return SaveResult.MISSING_ORIGINAL;
        final var destination = database.where(UrlRecord.class).equalTo("url", draft.url).findFirst();
        if (destination != null && !draft.url.equals(originalUrl)) return SaveResult.CONFLICT;
        database.copyToRealmOrUpdate(draft);
        if (source != null && !draft.url.equals(originalUrl)) source.deleteFromRealm();
        return SaveResult.SAVED;
    }

    public static UrlRecord findByUrl(final String url) {
        return withRealm(realm -> {
            final var record = realm.where(UrlRecord.class).equalTo("url", url).findFirst();
            return record == null ? null : realm.copyFromRealm(record);
        });
    }

    public static List<String> findAllTopics() {
        return withRealm(realm -> realm.where(UrlRecord.class).distinct("topic").findAll().stream()
                .map(record -> record.topic)
                .sorted(Comparator.nullsFirst(Comparator.comparing(String::toLowerCase)))
                .collect(Collectors.toList()));
    }

    public static List<UrlRecord> findAllByTopics(final Set<String> topics) {
        return withRealm(realm -> {
            // Even an empty filter must not hide an unavailable database as an empty success.
            if (topics.isEmpty()) return new ArrayList<>();
            return realm.copyFromRealm(realm.where(UrlRecord.class)
                    .in("topic", topics.toArray(new String[0])).findAll());
        });
    }

    public static void deleteAddress(final String url) {
        withRealm(realm -> {
            realm.executeTransaction(database -> database.where(UrlRecord.class)
                    .equalTo("url", url).findAll().deleteAllFromRealm());
            return null;
        });
    }

    private static <T> T withRealm(final Function<Realm, T> operation) {
        try (final var realm = Realm.getDefaultInstance()) {
            return operation.apply(realm);
        } catch (RuntimeException failure) {
            // Realm errors can contain a file path or record value. Do not log or propagate them.
            throw new AddressBookException();
        }
    }

    private UrlRecordDao() { }
}
