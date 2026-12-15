package crypto.crab.app.purl.model;

import java.util.ArrayList;
import java.io.IOException;
import java.io.Writer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import io.realm.Realm;
import io.realm.Sort;

/** Opens each operation independently and returns only detached records. */
public final class UrlRecordDao {
    private static final BookmarkWrites writes = new BookmarkWrites();

    /** Realm.getVersion() reports the schema only. No Realm or managed object survives a read. */
    public static final class SearchRevision {
        private final Object marker = writes.revision();
        private final io.realm.RealmConfiguration configuration = Realm.getDefaultConfiguration();

        public boolean isCurrent() {
            return writes.isCurrent(marker, () -> withRealm(realm -> {
                // Even a cached search must observe an unavailable book.
                realm.where(UrlRecord.class).count();
                return java.util.Objects.equals(configuration, realm.getConfiguration());
            }));
        }
    }

    private static void write(final Realm realm, final Realm.Transaction transaction) {
        writes.run(() -> realm.executeTransaction(transaction));
    }

    public static void updateOrCreate(final UrlRecord urlRecord) {
        withRealm(realm -> {
            write(realm, database -> database.copyToRealmOrUpdate(urlRecord));
            return null;
        });
    }

    public enum SaveResult { SAVED, CONFLICT, MISSING_ORIGINAL, INVALID_DRAFT }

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
            write(realm, database -> result[0] = saveInTransaction(database, originalUrl, draft));
            return result[0];
        });
    }

    // Caller owns the transaction. Kept separate to exercise real rollback before commit.
    static SaveResult saveInTransaction(final Realm database, final String originalUrl,
                                        final UrlRecord draft) {
        final var source = originalUrl == null ? null : database.where(UrlRecord.class)
                .equalTo("url", originalUrl).findFirst();
        if (originalUrl != null && source == null) return SaveResult.MISSING_ORIGINAL;
        if (!BookmarkSavePolicy.accepts(draft, source)) return SaveResult.INVALID_DRAFT;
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
            write(realm, database -> database.where(UrlRecord.class)
                    .equalTo("url", url).findAll().deleteAllFromRealm());
            return null;
        });
    }

    /** One owning read version, unfiltered native sort; no whole-book detached copy. */
    public static boolean exportAll(final Writer output) throws IOException {
        return export(output, false, ignored -> {}).legacyInvalid();
    }

    public record Omission(String label, long timestamp, int index, String fingerprint) { }
    public record Candidate(int included, List<Omission> omissions, boolean legacyInvalid) { }

    /** Only for private staging. A nonempty omissions list requires explicit review. */
    public static Candidate stageExport(Writer output, java.util.function.Consumer<String> failedName)
            throws IOException {
        return export(output, true, failedName);
    }

    private static Candidate export(Writer output, boolean review,
                                    java.util.function.Consumer<String> failedName) throws IOException {
        try (final var realm = Realm.getDefaultInstance()) {
            final var records = realm.where(UrlRecord.class).sort("url", Sort.ASCENDING).findAll();
            final var omissions = new ArrayList<Omission>();
            int included = 0;
            BookmarkTransferCodec.checkExportCount(records.size());
            BookmarkTransferCodec.start(output);
            boolean legacyInvalid = false;
            for (int i = 0; i < records.size(); i++) {
                final var record = records.get(i);
                final var value = new BookmarkTransferRecord(record.url, record.name, record.topic,
                        record.description, record.timestamp, true);
                try {
                    if (review && BookmarkTransferCodec.oversizedUrl(value, i + 1)) {
                        omissions.add(new Omission(label(value.name), value.timestamp, i, fingerprint(record)));
                        continue;
                    }
                    BookmarkTransferCodec.writeRecord(output, value, ++included);
                } catch (BookmarkTransferCodec.ExportFailure failure) {
                    if (failure.field != null) failedName.accept(label(value.name));
                    throw failure;
                }
                legacyInvalid |= !value.valid;
            }
            BookmarkTransferCodec.finish(output);
            return new Candidate(included, List.copyOf(omissions), legacyInvalid);
        } catch (RuntimeException failure) {
            throw new AddressBookException();
        }
    }

    // Keep only a short single-line label. Some legacy titles are URLs themselves.
    private static String label(String name) {
        if (name == null) return "";
        final var text = new StringBuilder();
        for (int i = 0; i < name.length();) {
            final int cp = name.codePointAt(i);
            i += Character.charCount(cp);
            if (text.length() >= 64) { text.append('…'); break; }
            if (Character.getType(cp) == Character.FORMAT || Character.getType(cp) == Character.SURROGATE)
                continue;
            text.appendCodePoint(Character.isISOControl(cp) || Character.isWhitespace(cp) ? ' ' : cp);
        }
        return text.indexOf("://") >= 0 ? "" : text.toString().trim();
    }

    /** Index is a lookup hint only. Reject a shifted, changed or deleted row. */
    public static UrlRecord resolveOmission(int index, String expected) {
        return withRealm(realm -> {
            final var records = realm.where(UrlRecord.class).sort("url", Sort.ASCENDING).findAll();
            if (index < 0 || index >= records.size()) return null;
            final var row = records.get(index);
            return fingerprint(row).equals(expected) ? realm.copyFromRealm(row) : null;
        });
    }

    // Length-prefixed UTF-16 code units avoid retaining unbounded keys or passing them via Binder.
    private static String fingerprint(UrlRecord row) {
        try {
            final var digest = java.security.MessageDigest.getInstance("SHA-256");
            final var buffer = java.nio.ByteBuffer.allocate(4096);
            buffer.putLong(row.timestamp);
            for (String value : new String[]{row.url, row.name, row.topic, row.description}) {
                if (buffer.remaining() < 4) {
                    buffer.flip();
                    digest.update(buffer);
                    buffer.clear();
                }
                buffer.putInt(value == null ? -1 : value.length());
                if (value == null) continue;
                for (int i = 0; i < value.length(); i++) {
                    if (buffer.remaining() < 2) {
                        buffer.flip();
                        digest.update(buffer);
                        buffer.clear();
                    }
                    buffer.putChar(value.charAt(i));
                }
            }
            buffer.flip();
            digest.update(buffer);
            return java.util.Base64.getEncoder().encodeToString(digest.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** Occupancy/equality only for bounded incoming identities, in one read version. */
    public static Map<String, BookmarkTransferRecord> transferOccupancy(
            final List<BookmarkTransferRecord> rows) {
        return withRealm(realm -> {
            final var saved = new HashMap<String, BookmarkTransferRecord>();
            final var checked = new HashSet<String>();
            for (final var row : rows) {
                if (row.url == null || !checked.add(row.url)) continue;
                final var existing = realm.where(UrlRecord.class).equalTo("url", row.url).findFirst();
                if (existing != null) {
                    // Do not retain large preexisting legacy values in a preview snapshot.
                    final boolean equal = java.util.Objects.equals(row.name, existing.name)
                            && java.util.Objects.equals(row.topic, existing.topic)
                            && java.util.Objects.equals(row.description, existing.description)
                            && row.timestamp == existing.timestamp;
                    saved.put(row.url, equal ? row
                            : new BookmarkTransferRecord(row.url, null, null, null, 0, false));
                }
            }
            return saved;
        });
    }

    public enum ImportResult { IMPORTED, CONFLICT }

    public static ImportResult importNew(final List<BookmarkTransferRecord> rows) {
        try (final var realm = Realm.getDefaultInstance()) {
            try {
                write(realm, database -> importInTransaction(database, rows));
                return ImportResult.IMPORTED;
            } catch (TransferConflict conflict) {
                return ImportResult.CONFLICT;
            }
        } catch (RuntimeException failure) {
            throw new AddressBookException();
        }
    }

    // Caller owns transaction; shared with rollback regressions.
    static void importInTransaction(final Realm database, final List<BookmarkTransferRecord> rows) {
        if (rows.isEmpty() || rows.size() > BookmarkTransferCodec.MAX_ROWS)
            throw new IllegalArgumentException("Invalid bookmark batch");
        final var identities = new HashSet<String>();
        for (final var row : rows) {
            if (!row.valid || !identities.add(row.url)) throw new IllegalArgumentException("Invalid bookmark batch");
            try {
                BookmarkTransferCodec.checkString(row.url, BookmarkTransferCodec.MAX_URL);
                BookmarkTransferCodec.checkString(row.name, BookmarkTransferCodec.MAX_NAME);
                BookmarkTransferCodec.checkString(row.topic, BookmarkTransferCodec.MAX_TOPIC);
                BookmarkTransferCodec.checkString(row.description, BookmarkTransferCodec.MAX_DESCRIPTION);
            } catch (IOException failure) { throw new IllegalArgumentException("Invalid bookmark batch"); }
            if (database.where(UrlRecord.class).equalTo("url", row.url).findFirst() != null)
                throw new TransferConflict();
        }
        for (final var row : rows) {
            final var record = database.createObject(UrlRecord.class, row.url);
            record.name = row.name; record.topic = row.topic; record.description = row.description;
            record.timestamp = row.timestamp;
        }
    }

    private static final class TransferConflict extends RuntimeException { }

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
