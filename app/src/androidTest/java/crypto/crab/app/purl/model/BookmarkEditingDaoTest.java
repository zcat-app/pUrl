package crypto.crab.app.purl.model;

import static org.junit.Assert.*;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.file.Files;

import io.realm.Realm;
import io.realm.RealmConfiguration;

@RunWith(AndroidJUnit4.class)
public class BookmarkEditingDaoTest {
    private static final String A = "https://example.invalid/a?q=%2f&q=2#part";
    private static final String B = "https://example.invalid/b";
    private File directory;
    private RealmConfiguration configuration;
    private RealmConfiguration previous;

    @Before public void setUp() throws Exception {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        directory = Files.createTempDirectory(context.getCacheDir().toPath(), "bookmark-edit-dao-").toFile();
        configuration = AddressBookDatabase.configuration(directory, "fixture.realm");
        previous = Realm.getDefaultConfiguration();
        Realm.setDefaultConfiguration(configuration);
    }

    @After public void tearDown() {
        Realm.setDefaultConfiguration(previous);
        if (configuration != null) Realm.deleteRealm(configuration);
        if (directory != null) {
            final var files = directory.listFiles();
            if (files != null) for (final var file : files) file.delete();
            directory.delete();
        }
    }

    @Test public void searchRevisionReusesReadableBookAndRetiresOnWrites() {
        final var empty = new UrlRecordDao.SearchRevision();
        assertTrue(empty.isCurrent());
        assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.create(record(A, "original", 10)));
        assertFalse(empty.isCurrent());

        final var loaded = new UrlRecordDao.SearchRevision();
        assertEquals(1, UrlRecordDao.findAllByTopics(java.util.Set.of("topic-original")).size());
        assertTrue(loaded.isCurrent());
        assertTrue(loaded.isCurrent());
        assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.edit(A, record(A, "edited", 20)));
        assertFalse(loaded.isCurrent());

        final var edited = new UrlRecordDao.SearchRevision();
        UrlRecordDao.updateOrCreate(record(A, "changed", 30));
        assertFalse(edited.isCurrent());

        final var changed = new UrlRecordDao.SearchRevision();
        assertEquals(UrlRecordDao.ImportResult.IMPORTED, UrlRecordDao.importNew(java.util.List.of(
                new BookmarkTransferRecord(B, "imported", null, null, 40, true))));
        assertFalse(changed.isCurrent());

        final var imported = new UrlRecordDao.SearchRevision();
        assertTrue(imported.isCurrent());
        UrlRecordDao.deleteAddress(B);
        assertFalse(imported.isCurrent());
    }

    @Test public void manualCreateAndRenameRefuseOversizedLinksWithoutReplacingOriginal() {
        final String at = B + "x".repeat(2048 - B.length() - 4) + "🌍";
        assertEquals(UrlRecordDao.SaveResult.INVALID_DRAFT, UrlRecordDao.create(record(at + "x", "over", 1)));
        assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.create(record(at, "exact", 2)));
        assertEquals(UrlRecordDao.SaveResult.INVALID_DRAFT, UrlRecordDao.edit(at, record(at + "x", "over", 3)));
        assertNull(UrlRecordDao.findByUrl(at + "x"));
        assertRecord(at, "exact", 2);
    }

    @Test public void unchangedLegacyFieldsSurviveAndCannotBeReplacedByAnotherOversizedValue() {
        final String key = A + "x".repeat(20000);
        final var legacy = record(key, "  ", 12);
        legacy.topic = " y ".repeat(1500);
        legacy.description = "x".repeat(65537);
        UrlRecordDao.updateOrCreate(legacy);
        final var draft = UrlRecordDao.findByUrl(key);
        draft.timestamp = 13;
        assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.edit(key,draft));
        draft.name = " ";
        assertEquals(UrlRecordDao.SaveResult.INVALID_DRAFT, UrlRecordDao.edit(key,draft));
        draft.name = "fixed";
        draft.description += "a";
        assertEquals(UrlRecordDao.SaveResult.INVALID_DRAFT, UrlRecordDao.edit(key,draft));
        final var preserved = UrlRecordDao.findByUrl(key);
        assertEquals(13, preserved.timestamp);
        assertEquals("  ", preserved.name);
        assertEquals(legacy.topic, preserved.topic);
        assertEquals(legacy.description, preserved.description);
        preserved.url = B;
        assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.edit(key,preserved));
        assertNull(UrlRecordDao.findByUrl(key));
        assertEquals(legacy.description, UrlRecordDao.findByUrl(B).description);
    }

    @Test public void invalidNewMetadataDoesNotCreateEvenAPartialRecord() {
        final var draft = record(B, "valid", 10);
        draft.name = "   ";
        assertEquals(UrlRecordDao.SaveResult.INVALID_DRAFT, UrlRecordDao.create(draft));
        draft.name = "a".repeat(4097);
        assertEquals(UrlRecordDao.SaveResult.INVALID_DRAFT, UrlRecordDao.create(draft));
        draft.name = "a".repeat(4096);
        draft.topic = "b".repeat(4097);
        assertEquals(UrlRecordDao.SaveResult.INVALID_DRAFT, UrlRecordDao.create(draft));
        draft.topic = "b".repeat(4096);
        draft.description = "x".repeat(65537);
        assertEquals(UrlRecordDao.SaveResult.INVALID_DRAFT, UrlRecordDao.create(draft));
        assertNull(UrlRecordDao.findByUrl(B));
        draft.description = "x".repeat(2049);
        assertEquals(UrlRecordDao.SaveResult.INVALID_DRAFT, UrlRecordDao.create(draft));
        draft.description = "x".repeat(2048);
        assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.create(draft));
        assertEquals(draft.description, UrlRecordDao.findByUrl(B).description);
    }

    @Test public void sameKeyUpdatesAndRenameReplaceOnlyOriginal() {
        assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.create(record(A, "original", 10)));
        final var unchangedKey = record(A, "metadata edit", 20);
        unchangedKey.topic = null;
        unchangedKey.description = null;
        assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.edit(A, unchangedKey));
        assertRecord(A, "metadata edit", 20);
        assertNull(UrlRecordDao.findByUrl(A).topic);
        assertNull(UrlRecordDao.findByUrl(A).description);
        assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.edit(A, record(B, "renamed", 30)));
        assertNull(UrlRecordDao.findByUrl(A));
        assertRecord(B, "renamed", 30);
        try (final var reopened = Realm.getInstance(configuration)) {
            assertEquals(1, reopened.where(UrlRecord.class).count());
            assertFalse(reopened.copyFromRealm(reopened.where(UrlRecord.class).findFirst()).isManaged());
        }
    }

    @Test public void occupiedDestinationAndDuplicateCreatePreserveBothRecords() {
        UrlRecordDao.create(record(A, "source", 10));
        // Destination becomes occupied after the caller has constructed its edit draft.
        final var draft = record(B, "unsaved", 30);
        UrlRecordDao.create(record(B, "destination", 20));
        assertEquals(UrlRecordDao.SaveResult.CONFLICT, UrlRecordDao.edit(A, draft));
        assertEquals(UrlRecordDao.SaveResult.CONFLICT, UrlRecordDao.create(draft));
        assertRecord(A, "source", 10);
        assertRecord(B, "destination", 20);
    }

    @Test public void missingOriginalIsNotRecreatedOrConvertedIntoAdd() {
        UrlRecordDao.create(record(A, "source", 10));
        UrlRecordDao.deleteAddress(A);
        assertEquals(UrlRecordDao.SaveResult.MISSING_ORIGINAL, UrlRecordDao.edit(A, record(B, "draft", 20)));
        assertEquals(UrlRecordDao.SaveResult.MISSING_ORIGINAL, UrlRecordDao.edit(A, record(A, "draft", 20)));
        assertNull(UrlRecordDao.findByUrl(A));
        assertNull(UrlRecordDao.findByUrl(B));
    }

    @Test public void exactEnteredKeysStayDistinct() {
        final var other = "https://example.invalid/a?q=%2F&q=2#part";
        assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.create(record(A, "lower escape", 10)));
        assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.create(record(other, "upper escape", 20)));
        assertRecord(A, "lower escape", 10);
        assertRecord(other, "upper escape", 20);
    }

    @Test public void realTransactionRollbackAfterRenameMutationRestoresOriginalAndNoDestination() {
        UrlRecordDao.create(record(A, "source", 10));
        try (final var realm = Realm.getInstance(configuration)) {
            try {
                realm.executeTransaction(database -> {
                    assertEquals(UrlRecordDao.SaveResult.SAVED,
                            UrlRecordDao.saveInTransaction(database, A, record(B, "staged", 20)));
                    assertNull(database.where(UrlRecord.class).equalTo("url", A).findFirst());
                    assertNotNull(database.where(UrlRecord.class).equalTo("url", B).findFirst());
                    throw new IllegalStateException("Synthetic failure before commit");
                });
                fail("The synthetic transaction failure must propagate");
            } catch (IllegalStateException expected) {
                assertEquals("Synthetic failure before commit", expected.getMessage());
            }
        }
        assertRecord(A, "source", 10);
        assertNull(UrlRecordDao.findByUrl(B));
    }

    @Test public void newSaveOperationsKeepRejectedDatabaseBoundary() {
        final var newer = new RealmConfiguration.Builder().directory(directory).name("fixture.realm")
                .schemaVersion(2).allowWritesOnUiThread(true).build();
        try (final var realm = Realm.getInstance(newer)) {
            realm.executeTransaction(database -> database.copyToRealm(record(A, "preserved", 10)));
        }
        final var revision = new UrlRecordDao.SearchRevision();
        assertStorageFailure(revision::isCurrent);
        assertStorageFailure(() -> UrlRecordDao.create(record(B, "draft", 20)));
        assertStorageFailure(() -> UrlRecordDao.edit(A, record(B, "draft", 20)));
        try (final var reopened = Realm.getInstance(newer)) {
            assertEquals(1, reopened.where(UrlRecord.class).count());
            assertEquals("preserved", reopened.copyFromRealm(reopened.where(UrlRecord.class).findFirst()).name);
        }
    }

    private static UrlRecord record(final String url, final String name, final long timestamp) {
        final var record = new UrlRecord();
        record.url = url;
        record.name = name;
        record.topic = "topic-" + name;
        record.description = "description-" + name;
        record.timestamp = timestamp;
        return record;
    }

    private static void assertRecord(final String url, final String name, final long timestamp) {
        final var record = UrlRecordDao.findByUrl(url);
        assertNotNull(record);
        assertFalse(record.isManaged());
        assertEquals(url, record.url);
        assertEquals(name, record.name);
        assertEquals(timestamp, record.timestamp);
        if (!name.equals("metadata edit")) {
            assertEquals("topic-" + name, record.topic);
            assertEquals("description-" + name, record.description);
        }
    }

    private static void assertStorageFailure(final Runnable action) {
        try {
            action.run();
            fail("Rejected database must not look like successful Save");
        } catch (AddressBookException expected) {
            assertEquals("Address book storage operation failed", expected.getMessage());
            assertNull(expected.getCause());
        }
    }
}
